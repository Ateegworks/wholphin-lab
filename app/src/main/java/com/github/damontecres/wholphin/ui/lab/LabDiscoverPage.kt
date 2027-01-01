package com.github.damontecres.wholphin.ui.lab

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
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
import com.github.damontecres.wholphin.data.model.DiscoverItem
import com.github.damontecres.wholphin.data.model.SeerrAvailability
import com.github.damontecres.wholphin.data.model.SeerrItemType
import com.github.damontecres.wholphin.services.ImageUrlService
import com.github.damontecres.wholphin.services.NavigationManager
import com.github.damontecres.wholphin.services.SeerrApi
import com.github.damontecres.wholphin.services.SeerrService
import com.github.damontecres.wholphin.ui.cards.DiscoverItemCard
import com.github.damontecres.wholphin.ui.components.ErrorMessage
import com.github.damontecres.wholphin.ui.components.LoadingPage
import com.github.damontecres.wholphin.ui.detail.CardGrid
import com.github.damontecres.wholphin.ui.launchIO
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.util.DataLoadingState
import com.github.damontecres.wholphin.util.DiscoverRequestHandler
import com.github.damontecres.wholphin.util.DiscoverRequestPager
import com.github.damontecres.wholphin.util.LabRatingFilter
import com.github.damontecres.wholphin.util.TrendingRequestHandler
import com.github.damontecres.wholphin.util.UpcomingMovieRequestHandler
import com.github.damontecres.wholphin.util.UpcomingTvRequestHandler
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.itemsApi
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ImageType
import org.jellyfin.sdk.model.api.ItemFields
import org.jellyfin.sdk.model.api.ItemSortBy
import org.jellyfin.sdk.model.api.SortOrder
import org.jellyfin.sdk.model.api.request.GetItemsRequest
import timber.log.Timber
import java.text.NumberFormat
import java.util.Locale
import javax.inject.Inject

data class LabDiscoverPageState(
    val query: LabDiscoverQuery = LabDiscoverQuery(),
    val results: DataLoadingState<List<DiscoverItem?>> = DataLoadingState.Pending,
    val services: List<LabWhere> = listOf(LabWhere.AppleTv, LabWhere.Osn),
    /** The name search on this page, or null while browsing */
    val search: LabDiscoverSearch? = null,
)

data class LabDiscoverSearch(
    val text: String,
    val results: DataLoadingState<LabNameResults>,
)

@HiltViewModel
class LabDiscoverPageViewModel
    @Inject
    constructor(
        private val seerrService: SeerrService,
        private val seerrApi: SeerrApi,
        private val api: ApiClient,
        private val serverRepository: ServerRepository,
        private val imageUrlService: ImageUrlService,
        private val nameSearch: LabNameSearch,
        val navigationManager: NavigationManager,
    ) : ViewModel() {
        val state = MutableStateFlow(LabDiscoverPageState(query = defaultQuery()))

        private var job: Job? = null

        init {
            load()
            viewModelScope.launchIO {
                try {
                    seerrService.active.first { it }
                    val main = listOf(LabWhere.AppleTv, LabWhere.Osn)
                    val others =
                        seerrService.api.otherApi
                            .watchprovidersMoviesGet(LAB_REGION)
                            .mapNotNull { provider ->
                                val id = provider.id ?: return@mapNotNull null
                                LabWhere(id, provider.name ?: return@mapNotNull null)
                            }.filter { other -> main.none { it.id == other.id } }
                            .distinctBy { it.name }
                            .take(MAX_OTHER_SERVICES)
                    state.update { it.copy(services = main + others) }
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.w(ex, "Lab discover: streaming services not loaded")
                }
            }
        }

        fun change(query: LabDiscoverQuery) {
            if (query == state.value.query) return
            state.update { it.copy(query = query) }
            load()
        }

        fun reset() = change(defaultQuery())

        private var searchJob: Job? = null

        /** Searches by title, person or studio; blank text goes back to browsing. */
        fun search(text: String) {
            val query = text.trim()
            val current = state.value.search
            if (query == current?.text.orEmpty() && current?.results !is DataLoadingState.Error) return
            searchJob?.cancel()
            if (query.isEmpty()) {
                state.update { it.copy(search = null) }
                return
            }
            state.update { it.copy(search = LabDiscoverSearch(query, DataLoadingState.Loading)) }
            searchJob =
                viewModelScope.launchIO {
                    val results =
                        try {
                            DataLoadingState.Success(nameSearch.search(query))
                        } catch (ex: CancellationException) {
                            throw ex
                        } catch (ex: Exception) {
                            Timber.e(ex, "Lab discover search failed")
                            DataLoadingState.Error(ex)
                        }
                    state.update { if (it.search?.text == query) it.copy(search = LabDiscoverSearch(query, results)) else it }
                }
        }

        /** Starts from the standing rules: released since 1990 and, when that setting is on, rated 6 and up. */
        fun defaultQuery() = LabDiscoverQuery(minRating = if (LabRatingFilter.enabled) LabRatingFilter.MIN_RATING.toInt() else null)

        private fun load() {
            job?.cancel()
            state.update { it.copy(results = DataLoadingState.Loading) }
            val query = state.value.query
            job =
                viewModelScope.launchIO {
                    val results =
                        try {
                            DataLoadingState.Success(
                                when {
                                    query.show == LabShow.TRENDING -> pager(TrendingRequestHandler)
                                    query.show == LabShow.UPCOMING_FILMS -> pager(UpcomingMovieRequestHandler)
                                    query.show == LabShow.UPCOMING_SERIES -> pager(UpcomingTvRequestHandler)
                                    query.where == LabWhere.Ready -> library(query)
                                    else -> pager(LabMixedRequestHandler(query))
                                },
                            )
                        } catch (ex: CancellationException) {
                            throw ex
                        } catch (ex: Exception) {
                            Timber.e(ex, "Lab discover failed: %s", query)
                            DataLoadingState.Error(ex)
                        }
                    state.update { if (it.query == query) it.copy(results = results) else it }
                }
        }

        private suspend fun <T : Any> pager(handler: DiscoverRequestHandler<T>): List<DiscoverItem?> =
            DiscoverRequestPager(
                api = seerrApi,
                requestHandler = handler,
                transform = { seerrService.createDiscoverItem(it as Any) },
                scope = viewModelScope,
            ).init(0)

        /** "Ready to watch": the same filters over the Jellyfin library. */
        private suspend fun library(query: LabDiscoverQuery): List<DiscoverItem> =
            api.itemsApi
                .getItems(
                    GetItemsRequest(
                        userId = serverRepository.currentUser?.id,
                        recursive = true,
                        includeItemTypes = listOf(BaseItemKind.MOVIE, BaseItemKind.SERIES),
                        sortBy =
                            listOf(
                                when (query.sort) {
                                    LabSort.POPULAR -> ItemSortBy.DATE_CREATED
                                    LabSort.BEST -> ItemSortBy.COMMUNITY_RATING
                                    LabSort.NEWEST -> ItemSortBy.PREMIERE_DATE
                                },
                            ),
                        sortOrder = listOf(SortOrder.DESCENDING),
                        fields = listOf(ItemFields.PROVIDER_IDS, ItemFields.GENRES, ItemFields.PRODUCTION_LOCATIONS, ItemFields.OVERVIEW),
                        enableTotalRecordCount = false,
                    ),
                ).content.items
                .filter(query::matchesLibrary)
                .map { dto ->
                    val item = BaseItem(dto, false)
                    DiscoverItem(
                        // Titles without a TMDB id still need an id of their own; they open by jellyfinItemId
                        id = item.labTmdbId() ?: -(dto.id.hashCode() and Int.MAX_VALUE),
                        type = if (dto.type == BaseItemKind.SERIES) SeerrItemType.TV else SeerrItemType.MOVIE,
                        title = dto.name,
                        subtitle = null,
                        overview = dto.overview,
                        availability = SeerrAvailability.AVAILABLE,
                        releaseDate = dto.premiereDate?.toLocalDate(),
                        posterUrl = imageUrlService.getItemImageUrl(item, ImageType.PRIMARY),
                        backDropUrl = imageUrlService.getItemImageUrl(item, ImageType.BACKDROP),
                        logoUrl = null,
                        jellyfinItemId = dto.id,
                        voteAverage = dto.communityRating?.toDouble(),
                    )
                }

        private companion object {
            const val MAX_OTHER_SERVICES = 8
        }
    }

/** Discover: one row of filter buttons, each opens its own list, over one grid of films and series. */
@Composable
fun LabDiscoverPage(
    modifier: Modifier = Modifier,
    viewModel: LabDiscoverPageViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    // The grid takes focus when the page opens, never after changing a filter
    var takeFocus by remember { mutableStateOf(true) }
    val menu = rememberLabDiscoverMenu()
    var text by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(text) {
        if (text.isNotBlank()) delay(SEARCH_DELAY_MS)
        viewModel.search(text)
    }

    Column(modifier = modifier) {
        LabSearchField(
            value = text,
            onValueChange = {
                takeFocus = false
                text = it
            },
            onSearch = {
                viewModel.search(text)
                takeFocus = true
            },
            modifier = Modifier.padding(start = 8.dp, top = 18.dp),
        )
        if (text.isNotBlank()) {
            LabDiscoverSearchResults(
                search = state.search?.takeIf { it.text == text.trim() },
                takeFocus = takeFocus,
                onFocusTaken = { takeFocus = false },
                onNavigate = viewModel.navigationManager::navigateTo,
                onLeave = {
                    takeFocus = true
                    text = ""
                },
                modifier = Modifier.fillMaxSize(),
            )
            return@Column
        }
        LabDiscoverFilters(
            query = state.query,
            defaultQuery = viewModel.defaultQuery(),
            services = state.services,
            onChange = {
                takeFocus = false
                viewModel.change(it)
            },
            onReset = {
                takeFocus = false
                viewModel.reset()
            },
            modifier = Modifier.fillMaxWidth().padding(start = 8.dp, top = 12.dp),
        )
        val results = state.results
        LabResultCount(
            text =
                (results as? DataLoadingState.Success<List<DiscoverItem?>>)
                    ?.let { labCountText(it.data.size, state.query) }
                    .orEmpty(),
            modifier = Modifier.padding(start = 8.dp, top = 10.dp),
        )
        when (results) {
            is DataLoadingState.Error -> {
                ErrorMessage(results.message, results.exception, Modifier.focusable())
            }

            is DataLoadingState.Success<List<DiscoverItem?>> -> {
                val gridFocus = remember { FocusRequester() }
                if (takeFocus) {
                    LaunchedEffect(Unit) {
                        gridFocus.tryRequestFocus()
                        takeFocus = false
                    }
                }
                CardGrid(
                    pager = results.data,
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
                    modifier = Modifier.fillMaxSize(),
                )
            }

            else -> {
                LoadingPage(Modifier)
            }
        }
    }
}

const val LAB_GRID_COLUMNS = 7
private const val SEARCH_DELAY_MS = 750L

/** Results in place of the grid. Back returns to browsing with the filters as they were. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LabDiscoverSearchResults(
    search: LabDiscoverSearch?,
    takeFocus: Boolean,
    onFocusTaken: () -> Unit,
    onNavigate: (Destination) -> Unit,
    onLeave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LabBackToTopEffect {
        onLeave()
        true
    }
    when (val results = search?.results) {
        is DataLoadingState.Error -> {
            ErrorMessage(results.message, results.exception, modifier.focusable())
        }

        is DataLoadingState.Success<LabNameResults> -> {
            if (results.data.isEmpty) {
                Text(
                    text = stringResource(R.string.no_results),
                    fontSize = 16.sp,
                    color = LabColors.TextSoft,
                    modifier = Modifier.padding(start = 8.dp, top = 24.dp),
                )
                return
            }
            val focusRequester = remember { FocusRequester() }
            var hasFocus by remember { mutableStateOf(false) }
            LaunchedEffect(takeFocus, results) {
                if (takeFocus) {
                    // The rows may need a moment to be laid out; until then a request does nothing
                    repeat(20) {
                        if (!hasFocus) {
                            focusRequester.tryRequestFocus()
                            delay(50)
                        }
                    }
                    onFocusTaken()
                }
            }
            // Keeps the row title above the card and its name and rating below it on screen
            val density = LocalDensity.current
            val spec = remember(density) { with(density) { LabEdgeBringIntoViewSpec(44.dp.toPx(), 64.dp.toPx()) } }
            CompositionLocalProvider(LocalBringIntoViewSpec provides spec) {
                LazyColumn(
                    contentPadding = PaddingValues(top = 14.dp, bottom = 60.dp),
                    modifier = modifier.onFocusChanged { hasFocus = it.hasFocus },
                ) {
                    item(key = search.text) {
                        LabNameRows(results = results.data, onNavigate = onNavigate, focusRequester = focusRequester)
                    }
                }
            }
        }

        else -> {
            LoadingPage(modifier, focusEnabled = false)
        }
    }
}

private fun labCountText(
    count: Int,
    query: LabDiscoverQuery,
): String {
    val number = NumberFormat.getIntegerInstance(Locale.US).format(count)
    val titles = if (count == 1) "1 title" else "$number titles"
    return if (query.show.filterable && query.fromYear != null) "$titles since ${query.fromYear}" else titles
}

@Composable
fun LabResultCount(
    text: String,
    modifier: Modifier = Modifier,
) = Text(
    text = text,
    fontSize = 14.sp,
    lineHeight = 18.sp,
    fontWeight = FontWeight.SemiBold,
    color = LabColors.TextSoft,
    modifier = modifier,
)

@Composable
fun LabDiscoverFilters(
    query: LabDiscoverQuery,
    defaultQuery: LabDiscoverQuery,
    services: List<LabWhere>,
    onChange: (LabDiscoverQuery) -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LabChipRow(modifier) {
        item(key = "show") {
            LabMenuChip(
                text = if (query.show == LabShow.EVERYTHING) "Show" else query.show.label,
                active = query.show != LabShow.EVERYTHING,
                options = LabShow.entries.map { LabMenuOption(it.label, it == query.show) { onChange(query.copy(show = it)) } },
            )
        }
        if (query.show.filterable) {
            item(key = "genre") {
                val names = query.genres.sorted().map { it.label }
                LabMenuChip(
                    text =
                        when {
                            names.isEmpty() -> "Genre"
                            names.size <= 2 -> names.joinToString(", ")
                            else -> names.take(2).joinToString(", ") + " +${names.size - 2}"
                        },
                    active = names.isNotEmpty(),
                    columns = 3,
                    columnWidth = 150.dp,
                    stayOpen = true,
                    options =
                        listOf(LabMenuOption("Any genre", names.isEmpty()) { onChange(query.copy(genres = emptySet())) }) +
                            LabGenre.entries
                                .filter {
                                    it in query.genres ||
                                        when (query.show) {
                                            LabShow.FILMS -> it.movieId != null
                                            LabShow.SERIES -> it.tvId != null
                                            else -> true
                                        }
                                }.map { genre ->
                                    val on = genre in query.genres
                                    LabMenuOption(genre.label, on) {
                                        onChange(query.copy(genres = if (on) query.genres - genre else query.genres + genre))
                                    }
                                },
                )
            }
            item(key = "rating") {
                LabMenuChip(
                    text = query.minRating?.let { "$it and up" } ?: "Rating",
                    active = query.minRating != null,
                    options =
                        listOf(LabMenuOption("Any rating", query.minRating == null) { onChange(query.copy(minRating = null)) }) +
                            (6..9).map { LabMenuOption("$it and up", it == query.minRating) { onChange(query.copy(minRating = it)) } },
                )
            }
            item(key = "era") {
                LabMenuChip(
                    text = query.fromYear?.let { "$it to today" } ?: "Era",
                    active = query.fromYear != null,
                    options =
                        listOf(LabMenuOption("Any year", query.fromYear == null) { onChange(query.copy(fromYear = null)) }) +
                            (1960..2020 step 10).map {
                                LabMenuOption("$it to today", it == query.fromYear) { onChange(query.copy(fromYear = it)) }
                            },
                )
            }
            item(key = "country") {
                LabMenuChip(
                    text = query.country?.label ?: "Country",
                    active = query.country != null,
                    columns = 2,
                    options =
                        listOf(LabMenuOption("Any country", query.country == null) { onChange(query.copy(country = null)) }) +
                            LabCountry.entries.map {
                                LabMenuOption(it.label, it == query.country) { onChange(query.copy(country = it)) }
                            },
                )
            }
            item(key = "where") {
                LabMenuChip(
                    text = query.where?.name ?: "Where",
                    active = query.where != null,
                    options =
                        listOf(LabMenuOption("Anywhere", query.where == null) { onChange(query.copy(where = null)) }) +
                            (listOf(LabWhere.Ready) + services).map {
                                LabMenuOption(it.name, it == query.where) { onChange(query.copy(where = it)) }
                            },
                )
            }
            item(key = "length") {
                LabMenuChip(
                    text = query.length?.label ?: "Length",
                    active = query.length != null,
                    options =
                        listOf(LabMenuOption("Any length", query.length == null) { onChange(query.copy(length = null)) }) +
                            LabLength.entries.map {
                                LabMenuOption(it.label, it == query.length) { onChange(query.copy(length = it)) }
                            },
                )
            }
            item(key = "sort") {
                LabMenuChip(
                    text = if (query.sort == LabSort.POPULAR) "Sort" else query.sort.label,
                    active = query.sort != LabSort.POPULAR,
                    options = LabSort.entries.map { LabMenuOption(it.label, it == query.sort) { onChange(query.copy(sort = it)) } },
                )
            }
        }
        if (query != defaultQuery) {
            item(key = "reset") { LabChip(text = "Reset", onClick = onReset) }
        }
    }
}
