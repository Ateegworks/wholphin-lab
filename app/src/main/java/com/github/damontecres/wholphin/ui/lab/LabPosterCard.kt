package com.github.damontecres.wholphin.ui.lab

import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.ui.LocalImageUrlService
import com.github.damontecres.wholphin.ui.cards.labBadgeData
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ImageType

/** Everything a Lab card shows, independent of where the data came from. */
@Immutable
data class LabCardModel(
    val title: String,
    val meta: String?,
    val imageUrl: String?,
    val rating: String? = null,
    val critic: Int? = null,
    val runtime: String? = null,
    val progress: Float? = null,
    val watched: Boolean = false,
    val favorite: Boolean = false,
    val unwatchedCount: Int = 0,
    val sourceLabel: String? = "In library",
    val note: String? = null,
    val placeholder: Color = LabColors.Surface3,
)

/**
 * Prototype-style card: rounded image with the title and meta on a bottom
 * gradient, rating badges top-left, runtime bottom-right, a yellow progress
 * bar, and a source pill under the image. Focus = yellow ring + 5% zoom.
 */
@Composable
fun LabPosterCard(
    model: LabCardModel,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    width: Dp = LabDimens.posterWidth,
    height: Dp = LabDimens.posterHeight,
    fillAspectRatio: Float? = null,
    interactionSource: MutableInteractionSource? = null,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = if (fillAspectRatio != null) modifier.fillMaxWidth() else modifier.width(width),
    ) {
        Card(
            onClick = onClick,
            onLongClick = onLongClick,
            interactionSource = interactionSource,
            shape = CardDefaults.shape(RoundedCornerShape(LabDimens.cardRadius)),
            colors = CardDefaults.colors(containerColor = model.placeholder),
            scale = CardDefaults.scale(focusedScale = 1.05f),
            border =
                CardDefaults.border(
                    focusedBorder = Border(BorderStroke(3.dp, LabColors.Accent), shape = RoundedCornerShape(LabDimens.cardRadius)),
                ),
            glow = CardDefaults.glow(),
            modifier =
                if (fillAspectRatio != null) {
                    Modifier.fillMaxWidth().aspectRatio(fillAspectRatio)
                } else {
                    Modifier.size(width, height)
                },
        ) {
            LabCardFace(model)
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (model.title.isNotBlank()) {
                Text(
                    text = model.title,
                    color = LabColors.Text,
                    fontSize = 14.sp,
                    lineHeight = 17.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                model.sourceLabel?.let { LabSourcePill(it) }
                (model.note ?: model.meta)?.let {
                    Text(it, fontSize = 12.sp, color = LabColors.TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
fun LabSourcePill(
    label: String,
    modifier: Modifier = Modifier,
) {
    val (bg, fg) =
        when (label) {
            "In library" -> LabColors.Library to LabColors.OnLibrary
            "Apple TV+" -> Color(0xFFE6E6E6) to Color(0xFF111111)
            "OSN+" -> Color(0xFF5B2A86) to Color.White
            else -> LabColors.Surface3 to LabColors.Text
        }
    Text(
        text = label,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        color = fg,
        maxLines = 1,
        modifier =
            modifier
                .background(bg, RoundedCornerShape(5.dp))
                .padding(horizontal = 7.dp, vertical = 2.dp),
    )
}

@Composable
private fun LabCardFace(model: LabCardModel) {
    var imageError by remember(model.imageUrl) { mutableStateOf(false) }
    Box(Modifier.fillMaxSize()) {
        if (model.imageUrl != null && !imageError) {
            AsyncImage(
                model = model.imageUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                onError = { imageError = true },
                modifier = Modifier.fillMaxSize(),
            )
        }
        // Bottom gradient so the title stays readable on any artwork
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .fillMaxHeight(0.3f)
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0x99000000)))),
        )
        // Top row: ratings, watched / unwatched
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier =
                Modifier
                    .align(Alignment.TopStart)
                    .fillMaxWidth()
                    .padding(8.dp),
        ) {
            model.rating?.let {
                Text(
                    text = it,
                    color = Color(0xFF111111),
                    fontSize = 10.sp,
                    lineHeight = 12.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier =
                        Modifier
                            .background(LabColors.ImdbYellow, RoundedCornerShape(4.dp))
                            .padding(horizontal = 5.dp, vertical = 1.dp),
                )
            }
            model.critic?.let { score ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier =
                        Modifier
                            .background(Color(0x9E000000), RoundedCornerShape(4.dp))
                            .padding(start = 3.dp, end = 5.dp, top = 1.dp, bottom = 1.dp),
                ) {
                    Image(
                        painter =
                            painterResource(
                                if (score >= 60) R.drawable.ic_rotten_tomatoes_fresh else R.drawable.ic_rotten_tomatoes_rotten,
                            ),
                        contentDescription = null,
                        modifier = Modifier.size(12.dp),
                    )
                    Text("$score%", color = LabColors.Text, fontSize = 10.sp, lineHeight = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
            Box(Modifier.weight(1f))
            if (model.favorite) {
                Text("♥", color = Color(0xFFFF5A5F), fontSize = 13.sp, lineHeight = 13.sp)
            }
            if (model.watched) {
                Text(
                    "✓",
                    color = Color.White,
                    fontSize = 11.sp,
                    lineHeight = 12.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier =
                        Modifier
                            .background(LabColors.Watched, RoundedCornerShape(5.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                )
            } else if (model.unwatchedCount > 0) {
                Text(
                    "${model.unwatchedCount}",
                    color = LabColors.OnAccent,
                    fontSize = 11.sp,
                    lineHeight = 12.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier =
                        Modifier
                            .background(LabColors.Accent, RoundedCornerShape(5.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
        }
        // Runtime pill bottom-right (title and meta sit under the card, the artwork already has the name)
        val hasProgress = model.progress != null && model.progress > 0f && model.progress < 1f
        model.runtime?.let {
            Text(
                text = it,
                color = LabColors.Text,
                fontSize = 11.sp,
                lineHeight = 12.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                modifier =
                    Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 8.dp, bottom = if (hasProgress) 12.dp else 8.dp)
                        .background(Color(0xB8000000), RoundedCornerShape(5.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
        if (hasProgress) {
            Box(
                Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .height(4.dp)
                    .background(Color(0x80000000)),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(model.progress!!)
                        .height(4.dp)
                        .background(LabColors.Accent),
                )
            }
        }
    }
}

/** Builds the card model for a Jellyfin item. */
fun labCardModel(
    item: BaseItem,
    imageUrl: String?,
): LabCardModel {
    val badges = labBadgeData(item)
    val data = item.data
    val isEpisode = item.type == BaseItemKind.EPISODE
    val meta =
        if (isEpisode) {
            item.subtitle
        } else {
            listOfNotNull(data.productionYear?.toString(), data.childCount?.takeIf { item.type == BaseItemKind.SERIES }?.let { if (it == 1) "1 season" else "$it seasons" })
                .joinToString(" · ")
                .ifBlank { null }
        }
    val progress = data.userData?.playedPercentage?.let { (it / 100.0).toFloat() }
    return LabCardModel(
        title = (if (isEpisode) data.seriesName else null) ?: item.name ?: "",
        meta = meta,
        imageUrl = imageUrl,
        rating = badges?.rating,
        critic = badges?.critic,
        runtime = badges?.runtime,
        progress = progress,
        watched = item.played && (progress == null || progress <= 0f || progress >= 1f),
        favorite = item.favorite,
        unwatchedCount = data.userData?.unplayedItemCount ?: 0,
        sourceLabel = "In library",
        note = if (progress != null && progress > 0f && progress < 1f) data.runTimeTicks?.let { ticks -> labRemaining(ticks, data.userData?.playbackPositionTicks ?: 0L) } else null,
    )
}

private fun labRemaining(
    total: Long,
    position: Long,
): String? {
    val minutes = ((total - position) / 600_000_000L)
    if (minutes <= 0) return null
    return if (minutes >= 60) "${minutes / 60}h ${minutes % 60}m left" else "${minutes}m left"
}

/** [LabPosterCard] for a Jellyfin item; wide cards use the thumb/backdrop. */
@Composable
fun LabItemCard(
    item: BaseItem?,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    wide: Boolean = item?.type == BaseItemKind.EPISODE,
    height: Dp = if (wide) LabDimens.wideHeight else LabDimens.posterHeight,
    fillWidth: Boolean = false,
    interactionSource: MutableInteractionSource? = null,
) {
    val fillRatio = if (fillWidth) (if (wide) 16f / 9f else 2f / 3f) else null
    val width = if (wide) height * (16f / 9f) else height * (2f / 3f)
    if (item == null) {
        LabPosterCard(
            model = LabCardModel(title = "", meta = null, imageUrl = null, sourceLabel = null),
            onClick = onClick,
            onLongClick = onLongClick,
            modifier = modifier,
            width = width,
            height = height,
            fillAspectRatio = fillRatio,
            interactionSource = interactionSource,
        )
        return
    }
    val imageUrlService = LocalImageUrlService.current
    val density = LocalDensity.current
    val fillHeight = with(density) { height.roundToPx() }
    val model =
        remember(item, wide, fillHeight) {
            val isEpisode = item.type == BaseItemKind.EPISODE
            val imageType = if (wide && !isEpisode) ImageType.THUMB else ImageType.PRIMARY
            val url =
                item.imageUrlOverride
                    ?: imageUrlService.getItemImageUrl(item, imageType, fillHeight = fillHeight, useSeriesForPrimary = !wide)
            labCardModel(item, url)
        }
    // Ratings missing in Jellyfin (common for anime and series): fill in from TMDB
    val needsRating = model.rating == null && (item.type == BaseItemKind.SERIES || item.type == BaseItemKind.MOVIE)
    val tmdbId = remember(item) { if (needsRating) item.labTmdbId() else null }
    val seerrType = if (item.type == BaseItemKind.SERIES) com.github.damontecres.wholphin.data.model.SeerrItemType.TV else com.github.damontecres.wholphin.data.model.SeerrItemType.MOVIE
    var fallback by androidx.compose.runtime.remember(tmdbId) {
        androidx.compose.runtime.mutableStateOf(tmdbId?.let { LabTitleInfoCache.peek(seerrType, it) })
    }
    if (tmdbId != null && fallback == null) {
        val context = androidx.compose.ui.platform.LocalContext.current
        androidx.compose.runtime.LaunchedEffect(tmdbId) { fallback = LabTitleInfoCache.get(context, seerrType, tmdbId) }
    }
    val shownModel = remember(model, fallback) { fallback?.rating?.let { model.copy(rating = formatLabRating(it)) } ?: model }
    LabPosterCard(
        model = shownModel,
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier,
        width = width,
        height = height,
        fillAspectRatio = fillRatio,
        interactionSource = interactionSource,
    )
}
