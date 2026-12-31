package com.github.damontecres.wholphin.ui.lab

import android.content.Context
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.preferences.AppPreferences
import com.github.damontecres.wholphin.preferences.UserPreferences
import com.github.damontecres.wholphin.services.FavoriteWatchManager
import com.github.damontecres.wholphin.services.MediaManagementService
import com.github.damontecres.wholphin.services.NavDrawerService
import com.github.damontecres.wholphin.services.NavigationManager
import com.github.damontecres.wholphin.services.ServerReportService
import com.github.damontecres.wholphin.services.deleteItem
import com.github.damontecres.wholphin.ui.SlimItemFields
import com.github.damontecres.wholphin.ui.cards.ItemRow
import com.github.damontecres.wholphin.ui.components.ContextMenuProvider
import com.github.damontecres.wholphin.ui.components.ErrorMessage
import com.github.damontecres.wholphin.ui.components.LoadingPage
import com.github.damontecres.wholphin.ui.components.rememberContextMenu
import com.github.damontecres.wholphin.ui.launchIO
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.ui.nav.NavDrawerItem
import com.github.damontecres.wholphin.ui.nav.ServerNavDrawerItem
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.util.ApiRequestPager
import com.github.damontecres.wholphin.util.DataLoadingState
import com.github.damontecres.wholphin.util.GetItemsRequestHandler
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.CollectionType
import org.jellyfin.sdk.model.api.ItemSortBy
import org.jellyfin.sdk.model.api.SortOrder
import org.jellyfin.sdk.model.api.request.GetItemsRequest
import timber.log.Timber
import java.util.UUID
import javax.inject.Inject

/** One library on the Library page, with every title in it */
data class LabLibraryRowState(
    val id: UUID,
    val name: String,
    val items: List<BaseItem?>,
)

/**
 * The libraries that get a row: films first, then series, then anime.
 * Music, photos and the like stay on their own pages.
 */
fun labLibraryRowOrder(items: List<NavDrawerItem>): List<ServerNavDrawerItem> =
    items
        .filterIsInstance<ServerNavDrawerItem>()
        .filter { it.type in labRowLibraryTypes }
        .sortedBy {
            when {
                it.name.contains("anime", ignoreCase = true) || it.name.contains("أنمي") || it.name.contains("انمي") -> 3
                it.type == CollectionType.MOVIES -> 0
                it.type == CollectionType.TVSHOWS -> 1
                else -> 2
            }
        }

private val labRowLibraryTypes = setOf(CollectionType.MOVIES, CollectionType.TVSHOWS, CollectionType.UNKNOWN)

/** Everything in the library, newest first. No rating or year limits: this is your own collection. */
fun labLibraryRequest(libraryId: UUID) =
    GetItemsRequest(
        parentId = libraryId,
        recursive = true,
        includeItemTypes = listOf(BaseItemKind.MOVIE, BaseItemKind.SERIES),
        fields = SlimItemFields,
        enableUserData = true,
        collapseBoxSetItems = false,
        sortBy = listOf(ItemSortBy.DATE_CREATED, ItemSortBy.SORT_NAME),
        sortOrder = listOf(SortOrder.DESCENDING, SortOrder.ASCENDING),
    )

@HiltViewModel
class LabLibraryViewModel
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        private val api: ApiClient,
        private val serverRepository: ServerRepository,
        private val navDrawerService: NavDrawerService,
        private val favoriteWatchManager: FavoriteWatchManager,
        private val mediaManagementService: MediaManagementService,
        private val serverReportService: ServerReportService,
        private val navigationManager: NavigationManager,
    ) : ViewModel(),
        ContextMenuProvider {
        private val _rows = MutableStateFlow<DataLoadingState<List<LabLibraryRowState>>>(DataLoadingState.Pending)
        val rows: StateFlow<DataLoadingState<List<LabLibraryRowState>>> = _rows

        private var loadJob: Job? = null

        /** Called each time the page opens; rows already shown stay until the new ones are ready. */
        fun load() {
            loadJob?.cancel()
            loadJob =
                viewModelScope.launchIO {
                    try {
                        val drawer = navDrawerService.state.first { state -> state.items.any { it is ServerNavDrawerItem } || state.moreItems.any { it is ServerNavDrawerItem } }
                        val libraries = labLibraryRowOrder(drawer.items + drawer.moreItems)
                        val rows =
                            coroutineScope {
                                libraries
                                    .map { library ->
                                        async {
                                            val pager = ApiRequestPager(api, labLibraryRequest(library.itemId), GetItemsRequestHandler, viewModelScope).init()
                                            LabLibraryRowState(library.itemId, library.name, pager)
                                        }
                                    }.awaitAll()
                            }
                        _rows.value = DataLoadingState.Success(rows.filter { it.items.isNotEmpty() })
                    } catch (ex: CancellationException) {
                        throw ex
                    } catch (ex: Exception) {
                        Timber.w(ex, "Library page failed")
                        if (_rows.value !is DataLoadingState.Success) _rows.value = DataLoadingState.Error(ex)
                    }
                }
        }

        override fun isAdministrator(): Boolean = serverRepository.currentUserDto?.policy?.isAdministrator == true

        override fun navigateTo(destination: Destination) = navigationManager.navigateTo(destination)

        override fun canDelete(
            item: BaseItem,
            appPreferences: AppPreferences,
        ): Boolean = mediaManagementService.canDelete(item, appPreferences)

        override fun deleteItem(
            index: Int,
            item: BaseItem,
        ) {
            deleteItem(context, mediaManagementService, item) { load() }
        }

        override fun setWatched(
            position: Int,
            itemId: UUID,
            played: Boolean,
        ) {
            viewModelScope.launchIO {
                favoriteWatchManager.setWatched(itemId, played)
                load()
            }
        }

        override fun setFavorite(
            position: Int,
            itemId: UUID,
            favorite: Boolean,
        ) {
            viewModelScope.launchIO {
                favoriteWatchManager.setFavorite(itemId, favorite)
                load()
            }
        }

        override fun sendReportFor(itemId: UUID) = serverReportService.sendMediaReportFor(itemId)
    }

/** Library: everything you have on one page, a row for each library. */
@Composable
fun LabLibraryPage(
    preferences: UserPreferences,
    modifier: Modifier = Modifier,
    viewModel: LabLibraryViewModel = hiltViewModel(),
) {
    LaunchedEffect(Unit) { viewModel.load() }
    val rows by viewModel.rows.collectAsStateWithLifecycle()
    val menu = rememberContextMenu(preferences, viewModel)
    when (val state = rows) {
        is DataLoadingState.Error -> {
            ErrorMessage(state.message, state.exception, modifier)
        }

        is DataLoadingState.Success<List<LabLibraryRowState>> -> {
            if (state.data.isEmpty()) {
                Text(
                    text = stringResource(R.string.lab_library_empty),
                    fontSize = 16.sp,
                    color = LabColors.TextSoft,
                    modifier = Modifier.padding(start = 8.dp, top = 24.dp),
                )
            } else {
                LabLibraryRows(
                    rows = state.data,
                    onClickItem = { viewModel.navigateTo(it.destination()) },
                    onLongClickItem = menu::showContextMenu,
                    modifier = modifier,
                )
            }
        }

        else -> {
            LoadingPage(modifier)
        }
    }
    menu.Compose()
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LabLibraryRows(
    rows: List<LabLibraryRowState>,
    onClickItem: (BaseItem) -> Unit,
    onLongClickItem: (Int, BaseItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val requesters = remember { mutableMapOf<String, FocusRequester>() }

    fun requester(key: String) = requesters.getOrPut(key) { FocusRequester() }
    val firstKey = rows.first().id.toString()

    // The row you were on, kept while a title page is open
    var focusKey by rememberSaveable { mutableStateOf(firstKey) }
    LaunchedEffect(Unit) {
        // The saved row may need a moment to be laid out again
        repeat(20) {
            if (requesters[focusKey]?.tryRequestFocus() == true) return@LaunchedEffect
            delay(50)
        }
        listState.scrollToItem(0)
        requester(firstKey).tryRequestFocus()
    }
    LabBackToTopEffect {
        if (focusKey == firstKey) {
            false
        } else {
            scope.launch {
                listState.scrollToItem(0)
                requester(firstKey).tryRequestFocus()
            }
            true
        }
    }

    val spaceAbovePx = with(LocalDensity.current) { rowHeaderSpace.toPx() }
    val spec = remember(spaceAbovePx) { LabHomeBringIntoViewSpec(spaceAbovePx) { false } }
    CompositionLocalProvider(LocalBringIntoViewSpec provides spec) {
        LazyColumn(
            state = listState,
            verticalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(top = 14.dp, bottom = 280.dp),
            modifier = modifier.fillMaxSize(),
        ) {
            itemsIndexed(rows, key = { _, row -> row.id.toString() }) { _, row ->
                val key = row.id.toString()
                ItemRow(
                    title = "${row.name}  ·  ${row.items.size}",
                    items = row.items,
                    onClickItem = { _, item -> onClickItem(item) },
                    onLongClickItem = onLongClickItem,
                    cardContent = { _, item, cardModifier, onClick, onLongClick ->
                        LabItemCard(item = item, onClick = onClick, onLongClick = onLongClick, modifier = cardModifier)
                    },
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .onFocusChanged { if (it.hasFocus) focusKey = key }
                            .focusGroup()
                            .focusRequester(requester(key)),
                )
            }
        }
    }
}
