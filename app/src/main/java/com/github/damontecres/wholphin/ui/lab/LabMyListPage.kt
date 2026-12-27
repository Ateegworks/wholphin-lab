package com.github.damontecres.wholphin.ui.lab

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.model.DiscoverItem
import com.github.damontecres.wholphin.preferences.UserPreferences
import com.github.damontecres.wholphin.services.NavigationManager
import com.github.damontecres.wholphin.services.SeerrService
import com.github.damontecres.wholphin.ui.cards.DiscoverItemCard
import com.github.damontecres.wholphin.ui.components.ErrorMessage
import com.github.damontecres.wholphin.ui.components.LoadingPage
import com.github.damontecres.wholphin.ui.detail.CardGrid
import com.github.damontecres.wholphin.ui.detail.FavoritesPage
import com.github.damontecres.wholphin.ui.discover.SeerrRequestsPage
import com.github.damontecres.wholphin.ui.launchIO
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.util.DataLoadingState
import com.github.damontecres.wholphin.util.LabSafety
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import timber.log.Timber
import javax.inject.Inject

@HiltViewModel
class LabMyListViewModel
    @Inject
    constructor(
        seerrService: SeerrService,
        private val watchLater: LabWatchLaterService,
        val navigationManager: NavigationManager,
    ) : ViewModel() {
        /** null until it is known whether Seerr is connected */
        val seerrActive = seerrService.active.stateIn(viewModelScope, SharingStarted.Eagerly, null)
        val items = MutableStateFlow<DataLoadingState<List<DiscoverItem>>>(DataLoadingState.Pending)

        init {
            viewModelScope.launchIO {
                watchLater.version.collect {
                    items.value =
                        try {
                            DataLoadingState.Success(watchLater.items().filterNot { LabSafety.isBlocked(it) })
                        } catch (ex: CancellationException) {
                            throw ex
                        } catch (ex: Exception) {
                            Timber.w(ex, "Watch later page failed")
                            DataLoadingState.Error(ex)
                        }
                }
            }
        }
    }

private enum class MyListTab(
    val stringRes: Int,
) {
    WATCH_LATER(R.string.lab_watch_later),
    FAVORITES(R.string.favorites),
    REQUESTS(R.string.lab_requests),
}

/** My list: Watch later, Jellyfin favorites and Seerr requests in one place. */
@Composable
fun LabMyListPage(
    preferences: UserPreferences,
    modifier: Modifier = Modifier,
    viewModel: LabMyListViewModel = hiltViewModel(),
) {
    val seerrActive by viewModel.seerrActive.collectAsStateWithLifecycle()
    if (seerrActive != true) {
        // Watch later and requests live in Seerr; without it this is the favorites page
        FavoritesPage(preferences = preferences, modifier = modifier)
        return
    }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var takeFocus by remember { mutableStateOf(true) }
    val tabFocus = remember { FocusRequester() }
    Column(modifier = modifier) {
        LabChipRow(modifier = Modifier.padding(start = 8.dp, top = 20.dp, bottom = 4.dp)) {
            MyListTab.entries.forEachIndexed { index, entry ->
                item(key = entry.name) {
                    LabChip(
                        text = stringResource(entry.stringRes),
                        active = index == tab,
                        onClick = {
                            takeFocus = false
                            tab = index
                        },
                        modifier = if (index == tab) Modifier.focusRequester(tabFocus) else Modifier,
                    )
                }
            }
        }
        when (MyListTab.entries[tab]) {
            MyListTab.WATCH_LATER -> LabWatchLaterGrid(viewModel, takeFocus, tabFocus, Modifier.fillMaxSize())
            MyListTab.FAVORITES -> FavoritesPage(preferences = preferences, modifier = Modifier.fillMaxSize())
            MyListTab.REQUESTS -> SeerrRequestsPage(focusRequesterOnEmpty = tabFocus, positionCallback = { _, _ -> }, modifier = Modifier.fillMaxSize())
        }
    }
}

@Composable
private fun LabWatchLaterGrid(
    viewModel: LabMyListViewModel,
    takeFocus: Boolean,
    tabFocus: FocusRequester,
    modifier: Modifier = Modifier,
) {
    val items by viewModel.items.collectAsStateWithLifecycle()
    val menu = rememberLabDiscoverMenu()
    when (val state = items) {
        is DataLoadingState.Error -> {
            ErrorMessage(state.message, state.exception, modifier)
        }

        is DataLoadingState.Success<List<DiscoverItem>> -> {
            val gridFocus = remember { FocusRequester() }
            LaunchedEffect(Unit) {
                if (state.data.isEmpty()) {
                    tabFocus.tryRequestFocus()
                } else if (takeFocus) {
                    gridFocus.tryRequestFocus()
                }
            }
            if (state.data.isEmpty()) {
                Text(
                    text = stringResource(R.string.lab_watch_later_empty),
                    fontSize = 16.sp,
                    color = LabColors.TextSoft,
                    modifier = Modifier.padding(start = 8.dp, top = 24.dp),
                )
            } else {
                CardGrid(
                    pager = state.data,
                    onClickItem = { _, item -> viewModel.navigationManager.navigateTo(item.destination) },
                    onLongClickItem = { _, item -> menu.item = item },
                    onClickPlay = { _, _ -> },
                    letterPosition = { 0 },
                    gridFocusRequester = gridFocus,
                    showJumpButtons = false,
                    showLetterButtons = false,
                    columns = LAB_GRID_COLUMNS,
                    spacing = LabDimens.cardGap,
                    cardContent = { (item, _, onClick, onLongClick, _, mod) ->
                        DiscoverItemCard(
                            item = item,
                            onClick = onClick,
                            onLongClick = onLongClick,
                            modifier = mod,
                            width = Dp.Unspecified,
                        )
                    },
                    modifier = modifier,
                )
            }
        }

        else -> {
            LoadingPage(modifier)
        }
    }
}
