package com.github.damontecres.wholphin.ui.lab

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.data.model.DiscoverItem
import com.github.damontecres.wholphin.data.model.HomeRowConfig
import com.github.damontecres.wholphin.data.model.HomeRowViewOptions
import com.github.damontecres.wholphin.data.model.SeerrItemType
import com.github.damontecres.wholphin.ui.AspectRatio
import com.github.damontecres.wholphin.ui.Cards
import com.github.damontecres.wholphin.ui.cards.ItemRow
import com.github.damontecres.wholphin.ui.cards.ViewMoreCard
import com.github.damontecres.wholphin.ui.components.CircularProgress
import com.github.damontecres.wholphin.ui.components.FocusableItemRow
import com.github.damontecres.wholphin.ui.components.rememberLogoUrl
import com.github.damontecres.wholphin.ui.data.RowColumn
import com.github.damontecres.wholphin.ui.discover.DiscoverRow
import com.github.damontecres.wholphin.ui.main.HomePageCardContent
import com.github.damontecres.wholphin.ui.playback.isPlayKeyUp
import com.github.damontecres.wholphin.ui.playback.playable
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.ui.util.LocalClock
import com.github.damontecres.wholphin.util.DataLoadingState
import com.github.damontecres.wholphin.util.HomeRowLoadingState
import com.github.damontecres.wholphin.util.LabHidden
import com.github.damontecres.wholphin.util.LoadingState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jellyfin.sdk.model.api.BaseItemKind

/** A title offered at the top of home. Exactly one of [library] and [suggestion] is set. */
data class LabHeroPick(
    val reason: String,
    val library: BaseItem? = null,
    val suggestion: DiscoverItem? = null,
)

private const val HERO_KEY = "hero"

/** Row title, gap and room for the focus ring: what must stay visible above a focused card */
internal val rowHeaderSpace = 45.dp

@OptIn(ExperimentalFoundationApi::class)
internal class LabHomeBringIntoViewSpec(
    private val spaceAbovePx: Float,
    private val heroFocused: () -> Boolean,
) : BringIntoViewSpec {
    // The hero scrolls itself to the very top; rows land with their title at the top
    override fun calculateScrollDistance(
        offset: Float,
        size: Float,
        containerSize: Float,
    ): Float = if (heroFocused()) 0f else offset - spaceAbovePx
}

/**
 * Sahra home: one title picked for you on top, then the library rows and the
 * suggestion rows. Moving down brings one row at a time to the top of the
 * screen; the artwork behind dims so the posters stay the focus.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LabHomeContent(
    homeRows: List<HomeRowLoadingState>,
    discover: LabHomeDiscoverState,
    onClickItem: (RowColumn, BaseItem) -> Unit,
    onLongClickItem: (RowColumn, BaseItem) -> Unit,
    onClickPlay: (RowColumn, BaseItem) -> Unit,
    onClickViewMore: (RowColumn, HomeRowLoadingState.Success) -> Unit,
    onClickDiscover: (DiscoverItem) -> Unit,
    onClickDiscoverMore: (LabHomeRow) -> Unit,
    onUpdateBackdrop: (BaseItem) -> Unit,
    onUpdateDiscoverBackdrop: (DiscoverItem) -> Unit,
    onDimBackdrop: (Boolean) -> Unit,
    showClock: Boolean,
    showLogo: Boolean,
    modifier: Modifier = Modifier,
    refreshState: LoadingState? = null,
    takeFocus: Boolean = true,
) {
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    // Which part of the page had focus, kept while a title page is open
    var focusKey by rememberSaveable { mutableStateOf(HERO_KEY) }
    val requesters = remember { mutableMapOf<String, FocusRequester>() }

    fun requester(key: String) = requesters.getOrPut(key) { FocusRequester() }

    val picks = remember(discover.picks, homeRows) { discover.picks.ifEmpty { libraryPicks(homeRows) } }
    var pickIndex by rememberSaveable { mutableIntStateOf(0) }
    val pick = picks.getOrNull(if (picks.isEmpty()) 0 else pickIndex % picks.size)

    if (takeFocus) {
        LaunchedEffect(Unit) {
            // The saved row may need a moment to be laid out again
            repeat(20) {
                if (requesters[focusKey]?.tryRequestFocus() == true) return@LaunchedEffect
                delay(50)
            }
            focusKey = HERO_KEY
            listState.scrollToItem(0)
            requester(HERO_KEY).tryRequestFocus()
        }
    }
    val heroFocused = focusKey == HERO_KEY
    val currentHeroFocused by rememberUpdatedState(heroFocused)
    LaunchedEffect(heroFocused) { onDimBackdrop(!heroFocused) }
    // Only home dims the artwork; the title page opened from a row shows it in full
    DisposableEffect(Unit) { onDispose { onDimBackdrop(false) } }
    LaunchedEffect(heroFocused, pick) {
        if (heroFocused) {
            pick?.library?.let(onUpdateBackdrop)
            pick?.suggestion?.let(onUpdateDiscoverBackdrop)
        }
    }

    LabBackToTopEffect {
        if (currentHeroFocused && listState.firstVisibleItemIndex == 0) {
            false
        } else {
            scope.launch {
                listState.scrollToItem(0)
                requester(HERO_KEY).tryRequestFocus()
            }
            true
        }
    }

    val spaceAbovePx = with(LocalDensity.current) { (rowHeaderSpace).toPx() }
    val spec = remember(spaceAbovePx) { LabHomeBringIntoViewSpec(spaceAbovePx) { focusKey == HERO_KEY } }
    val hiddenKeys by LabHidden.keys.collectAsState()

    Box(modifier = modifier) {
        CompositionLocalProvider(LocalBringIntoViewSpec provides spec) {
            LazyColumn(
                state = listState,
                verticalArrangement = Arrangement.spacedBy(14.dp),
                contentPadding = PaddingValues(bottom = 280.dp),
                modifier = Modifier.fillMaxSize().focusRestorer(requester(HERO_KEY)),
            ) {
                item(key = HERO_KEY) {
                    LabHomeHero(
                        pick = pick,
                        showClock = showClock,
                        showLogo = showLogo,
                        hasMore = picks.size > 1,
                        onView = {
                            pick?.library?.let { onClickItem(RowColumn(-1, -1), it) }
                            pick?.suggestion?.let(onClickDiscover)
                        },
                        onAnother = { pickIndex = (pickIndex + 1) % picks.size },
                        focusRequester = requester(HERO_KEY),
                        modifier =
                            Modifier.onFocusChanged {
                                if (it.hasFocus && focusKey != HERO_KEY) {
                                    focusKey = HERO_KEY
                                    scope.launch { listState.animateScrollToItem(0) }
                                }
                            },
                    )
                }
                homeRows.forEachIndexed { rowIndex, row ->
                    val key = "library_$rowIndex"
                    val rowModifier = Modifier.fillMaxWidth().onFocusChanged { if (it.hasFocus) focusKey = key }
                    when (row) {
                        is HomeRowLoadingState.Success -> {
                            if (row.items.isNotEmpty()) {
                                item(key = key) {
                                    LabLibraryRow(
                                        rowIndex = rowIndex,
                                        row = row,
                                        onClickItem = onClickItem,
                                        onLongClickItem = onLongClickItem,
                                        onClickPlay = onClickPlay,
                                        onClickViewMore = onClickViewMore,
                                        onFocusItem = onUpdateBackdrop,
                                        modifier = rowModifier.focusGroup().focusRequester(requester(key)),
                                    )
                                }
                            }
                        }

                        is HomeRowLoadingState.Error -> {
                            item(key = key) {
                                FocusableItemRow(
                                    title = row.title.getString(),
                                    subtitle = row.localizedMessage,
                                    isError = true,
                                    modifier = rowModifier,
                                )
                            }
                        }

                        else -> {
                            item(key = key) {
                                FocusableItemRow(
                                    title = row.title.getString(),
                                    subtitle = stringResource(R.string.loading),
                                    modifier = rowModifier,
                                )
                            }
                        }
                    }
                }
                discover.rows.forEach { homeRow ->
                    val key = "discover_${homeRow.key}"
                    item(key = key) {
                        val shownRow =
                            remember(homeRow, hiddenKeys) {
                                val items = (homeRow.row.items as? DataLoadingState.Success<List<DiscoverItem>>)?.data
                                if (items == null) {
                                    homeRow.row
                                } else {
                                    homeRow.row.copy(items = DataLoadingState.Success(items.filterNot { LabHidden.isHidden(it) }))
                                }
                            }
                        DiscoverRow(
                            row = shownRow,
                            onClickItem = { _, item -> onClickDiscover(item) },
                            onLongClickItem = { _, _ -> },
                            onCardFocus = { index ->
                                (shownRow.items as? DataLoadingState.Success<List<DiscoverItem>>)
                                    ?.data
                                    ?.getOrNull(index)
                                    ?.let(onUpdateDiscoverBackdrop)
                            },
                            focusRequester = requester(key),
                            enableViewMore = homeRow.more != null,
                            onClickViewMore = { onClickDiscoverMore(homeRow) },
                            ranked = homeRow.ranked,
                            modifier = Modifier.fillMaxWidth().onFocusChanged { if (it.hasFocus) focusKey = key },
                        )
                    }
                }
            }
        }
        if (refreshState == LoadingState.Pending || refreshState == LoadingState.Loading) {
            CircularProgress(Modifier.align(Alignment.TopEnd).padding(top = 52.dp, end = 20.dp).size(24.dp))
        }
    }
}

/** Until suggestions arrive (or without Seerr) the top of home offers what is already in the library. */
private fun libraryPicks(rows: List<HomeRowLoadingState>): List<LabHeroPick> =
    rows
        .filterIsInstance<HomeRowLoadingState.Success>()
        .flatMap { row -> row.items.take(3).filterNotNull().map { row to it } }
        .filter { (_, item) -> item.type in labCardTypes }
        .distinctBy { (_, item) -> item.data.seriesId ?: item.id }
        .take(6)
        .map { (row, item) ->
            LabHeroPick(
                reason = if (row.rowType.isWatching) "Continue watching" else "In your library",
                library = item,
            )
        }

private val HomeRowConfig?.isWatching: Boolean
    get() =
        this is HomeRowConfig.ContinueWatching ||
            this is HomeRowConfig.NextUp ||
            this is HomeRowConfig.ContinueWatchingCombined

@Composable
private fun LabHomeHero(
    pick: LabHeroPick?,
    showClock: Boolean,
    showLogo: Boolean,
    hasMore: Boolean,
    onView: () -> Unit,
    onAnother: () -> Unit,
    focusRequester: FocusRequester,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val libraryLogo = rememberLogoUrl(pick?.library)
    var info by remember(pick) { mutableStateOf<LabTitleInfo?>(null) }
    LaunchedEffect(pick) {
        pick?.suggestion?.let { info = LabTitleInfoCache.get(context, it.type, it.id) }
    }
    val model =
        remember(pick, info, libraryLogo) {
            pick?.library?.let { labHeroModel(it, pick.reason).copy(logoUrl = libraryLogo) }
                ?: pick?.suggestion?.let { labHeroModel(it, info, pick.reason) }
        }
    Box(modifier = modifier.fillMaxWidth().height(346.dp)) {
        if (showClock) {
            val time by LocalClock.current.timeString
            Text(
                text = time,
                fontSize = 15.sp,
                color = LabColors.TextSoft,
                modifier = Modifier.align(Alignment.TopEnd).padding(top = 24.dp, end = 20.dp),
            )
        }
        Column(
            verticalArrangement = Arrangement.spacedBy(18.dp),
            modifier = Modifier.padding(start = 8.dp, top = 52.dp).widthIn(max = 460.dp),
        ) {
            if (model != null) LabHero(model, showLogo = showLogo)
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.focusGroup(),
            ) {
                LabButton(
                    text = stringResource(if (model == null) R.string.loading else R.string.lab_view_title),
                    onClick = onView,
                    modifier = Modifier.focusRequester(focusRequester),
                )
                if (pick != null) LabWatchLaterButton(pick)
                if (hasMore) LabButton(text = stringResource(R.string.lab_another_pick), onClick = onAnother)
            }
        }
    }
}

@Composable
private fun LabWatchLaterButton(pick: LabHeroPick) {
    val tmdbId = pick.suggestion?.id ?: pick.library?.takeIf { it.type != BaseItemKind.EPISODE }?.labTmdbId() ?: return
    val type = pick.suggestion?.type ?: pick.library?.labSeerrType() ?: SeerrItemType.MOVIE
    LabWatchLaterButton(tmdbId, type, pick.suggestion?.title ?: pick.library?.title)
}

/** "Watch later", or "In Watch later" once it is saved. */
@Composable
fun LabWatchLaterButton(
    tmdbId: Int,
    type: SeerrItemType,
    title: String?,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { LabActions.loadWatchLater(context) }
    val ids by remember { LabActions.watchLaterIds(context) }.collectAsState()
    val saved = tmdbId in ids
    LabButton(
        text = stringResource(if (saved) R.string.lab_in_watch_later else R.string.lab_watch_later),
        active = saved,
        onClick = { LabActions.toggleWatchLater(context, tmdbId, type, title) },
        modifier = modifier,
    )
}

@Composable
private fun LabLibraryRow(
    rowIndex: Int,
    row: HomeRowLoadingState.Success,
    onClickItem: (RowColumn, BaseItem) -> Unit,
    onLongClickItem: (RowColumn, BaseItem) -> Unit,
    onClickPlay: (RowColumn, BaseItem) -> Unit,
    onClickViewMore: (RowColumn, HomeRowLoadingState.Success) -> Unit,
    onFocusItem: (BaseItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val watching = row.rowType.isWatching
    // Sahra sizes, unless the row's size was changed in Customize home
    val viewOptions =
        remember(row.viewOptions, watching) {
            val base = row.viewOptions
            if (base.heightDp != Cards.HEIGHT_2X3_DP) {
                base
            } else if (watching) {
                base.copy(
                    heightDp = LabDimens.wideHeight.value.toInt(),
                    aspectRatio = AspectRatio.WIDE,
                    episodeAspectRatio = AspectRatio.WIDE,
                )
            } else {
                base.copy(heightDp = LabDimens.posterHeight.value.toInt())
            }
        }
    ItemRow(
        title = row.title.getString(),
        items = row.items,
        onClickItem = { index, item -> onClickItem(RowColumn(rowIndex, index), item) },
        onLongClickItem = { index, item -> onLongClickItem(RowColumn(rowIndex, index), item) },
        modifier = modifier,
        cardContent = { index, item, cardModifier, onClick, onLongClick ->
            HomePageCardContent(
                index = index,
                item = item,
                onClick = onClick,
                onLongClick = onLongClick,
                viewOptions = viewOptions,
                modifier =
                    cardModifier
                        .onFocusChanged { if (it.hasFocus) item?.let(onFocusItem) }
                        .onKeyEvent {
                            if (isPlayKeyUp(it) && item?.type?.playable == true) {
                                onClickPlay(RowColumn(rowIndex, index), item)
                                true
                            } else {
                                false
                            }
                        },
            )
        },
        showViewMore = row.showViewMore,
        viewMoreCardContent = { cardModifier ->
            LabViewMoreCard(viewOptions, { onClickViewMore(RowColumn(rowIndex, row.items.size), row) }, cardModifier)
        },
    )
}

@Composable
private fun LabViewMoreCard(
    viewOptions: HomeRowViewOptions,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val height = viewOptions.heightDp.dp
    ViewMoreCard(
        onClick = onClick,
        onLongClick = {},
        aspectRatio = viewOptions.aspectRatio,
        size = DpSize(width = height * viewOptions.aspectRatio.ratio, height = height),
        modifier = modifier,
    )
}
