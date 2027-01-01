package com.github.damontecres.wholphin.ui.lab

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.ui.LocalImageUrlService
import com.github.damontecres.wholphin.ui.cards.ItemRowTitle
import com.github.damontecres.wholphin.ui.cards.labBadgeData
import com.github.damontecres.wholphin.ui.detail.discover.RequestSeason
import com.github.damontecres.wholphin.ui.detail.series.EpisodeList
import com.github.damontecres.wholphin.ui.formatSeasonNumber
import com.github.damontecres.wholphin.ui.tryRequestFocus
import org.jellyfin.sdk.model.api.ImageType

private val episodeWidth = 200.dp
private val episodeHeight = 112.dp

/** Image, name and room for the ring: the row keeps this height while a season loads */
private val episodeRowHeight = 184.dp

/** Season buttons and the chosen season's episodes, right on the series page. */
@Composable
fun LabSeasonEpisodes(
    seasons: List<BaseItem?>,
    seasonIndex: Int,
    episodes: EpisodeList,
    onChangeSeason: (Int) -> Unit,
    onOpenSeason: (Int, BaseItem) -> Unit,
    onLongClickSeason: (Int, BaseItem) -> Unit,
    onClickEpisode: (BaseItem) -> Unit,
    onLongClickEpisode: (Int, BaseItem) -> Unit,
    modifier: Modifier = Modifier,
    missingSeasons: List<RequestSeason> = emptyList(),
    onClickMissing: (RequestSeason) -> Unit = {},
) {
    val episodesFocus = remember { FocusRequester() }
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier =
            modifier.focusProperties {
                onEnter = { episodesFocus.tryRequestFocus() }
            }.focusGroup(),
    ) {
        ItemRowTitle(stringResource(R.string.lab_episodes))
        LabChipRow(Modifier.fillMaxWidth().padding(start = 8.dp)) {
            itemsIndexed(seasons) { index, season ->
                LabChip(
                    text = season?.name ?: season?.data?.indexNumber?.let { formatSeasonNumber(it) } ?: "",
                    active = index == seasonIndex,
                    onClick = { onChangeSeason(index) },
                    onLongClick = { season?.let { onLongClickSeason(index, it) } },
                )
            }
            // Seasons that are not in the library yet: a press requests them
            items(missingSeasons, key = { "missing_${it.season.seasonNumber}" }) { missing ->
                val name = missing.season.name ?: formatSeasonNumber(missing.season.seasonNumber ?: 0)
                LabChip(
                    text = if (missing.canDownload) name else stringResource(R.string.lab_season_requested, name),
                    iconStringRes = if (missing.canDownload) R.string.fa_download else R.string.fa_clock,
                    onClick = { onClickMissing(missing) },
                )
            }
            item(key = "season_page") {
                // Versions, guest stars and extras of each episode live on the season's own page
                LabChip(
                    text = stringResource(R.string.lab_season_page),
                    onClick = { seasons.getOrNull(seasonIndex)?.let { onOpenSeason(seasonIndex, it) } },
                )
            }
        }
        when (episodes) {
            is EpisodeList.Success -> {
                LabEpisodeRow(episodes, onClickEpisode, onLongClickEpisode, episodesFocus)
            }

            is EpisodeList.Error -> {
                LabEpisodeMessage(episodes.message ?: episodes.exception?.localizedMessage ?: stringResource(R.string.no_results))
            }

            EpisodeList.Loading -> {
                LabEpisodeMessage(stringResource(R.string.loading))
            }
        }
    }
}

@Composable
private fun LabEpisodeMessage(text: String) =
    Text(
        text = text,
        fontSize = 14.sp,
        color = LabColors.TextMuted,
        modifier = Modifier.height(episodeRowHeight).padding(start = 8.dp, top = 12.dp),
    )

@Composable
private fun LabEpisodeRow(
    list: EpisodeList.Success,
    onClick: (BaseItem) -> Unit,
    onLongClick: (Int, BaseItem) -> Unit,
    focusRequester: FocusRequester,
) {
    val episodes = list.episodes
    val listState = rememberLazyListState()
    val firstFocus = remember { FocusRequester() }
    // Starts at the first episode that isn't watched yet, then remembers where you were
    var position by rememberSaveable(list.seasonId.toString()) { mutableIntStateOf(-1) }
    var placed by remember(list.seasonId) { mutableStateOf(false) }
    LaunchedEffect(list.seasonId) {
        if (position < 0) {
            position =
                episodes.indices
                    .take(50)
                    .firstOrNull {
                        episodes.getOrNull(it)?.data?.userData?.played == false
                    } ?: 0
        }
        if (!placed) {
            listState.scrollToItem(position)
            placed = true
        }
    }
    LabEdgeScroll {
        LazyRow(
            state = listState,
            horizontalArrangement = Arrangement.spacedBy(LabDimens.cardGap),
            contentPadding = PaddingValues(start = 8.dp, end = 24.dp, top = 5.dp, bottom = 5.dp),
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(episodeRowHeight)
                    .focusRequester(focusRequester)
                    .focusRestorer(firstFocus)
                    .focusGroup(),
        ) {
            itemsIndexed(episodes) { index, episode ->
                LabEpisodeCard(
                    episode = episode,
                    onClick = {
                        position = index
                        episode?.let(onClick)
                    },
                    onLongClick = {
                        position = index
                        episode?.let { onLongClick(index, it) }
                    },
                    modifier =
                        (if (index == position) Modifier.focusRequester(firstFocus) else Modifier)
                            .onFocusChanged { if (it.hasFocus) position = index },
                )
            }
        }
    }
}

@Composable
private fun LabEpisodeCard(
    episode: BaseItem?,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val imageUrlService = LocalImageUrlService.current
    val heightPx = with(LocalDensity.current) { episodeHeight.roundToPx() }
    val model =
        remember(episode, heightPx) {
            if (episode == null) {
                LabCardModel(title = "", meta = null, imageUrl = null)
            } else {
                val number = episode.data.indexNumber
                val progress = episode.data.userData?.playedPercentage?.let { (it / 100.0).toFloat() }
                LabCardModel(
                    title = listOfNotNull(number?.toString(), episode.name).joinToString(". "),
                    meta = null,
                    imageUrl =
                        imageUrlService.getItemImageUrl(
                            episode,
                            ImageType.PRIMARY,
                            fillHeight = heightPx,
                            useSeriesForPrimary = false,
                        ),
                    rating = labBadgeData(episode)?.rating,
                    runtime = labBadgeData(episode)?.runtime,
                    progress = progress,
                    watched = episode.played,
                )
            }
        }
    LabPosterCard(
        model = model,
        onClick = onClick,
        onLongClick = onLongClick,
        width = episodeWidth,
        height = episodeHeight,
        modifier = modifier,
    )
}
