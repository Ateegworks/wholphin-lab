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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.TextUnit
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.shape.CircleShape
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
    /** Suggestion that is already in the library: green play mark */
    val ready: Boolean = false,
    /** Short status on the artwork, such as "Requested" */
    val sourceLabel: String? = null,
    /** Second line under the name, such as the episode or the time left */
    val note: String? = null,
    val placeholder: Color = LabColors.Surface3,
)

/**
 * Sahra card: artwork, then the title, then ratings and runtime. The card
 * keeps its size: focus is only a cream ring, so nothing grows or shrinks
 * while moving through a row.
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
        modifier = if (fillAspectRatio != null) modifier.fillMaxWidth() else modifier.width(width),
    ) {
        LabCardSurface(
            onClick = onClick,
            onLongClick = onLongClick,
            interactionSource = interactionSource,
            containerColor = model.placeholder,
            modifier =
                if (fillAspectRatio != null) {
                    Modifier.fillMaxWidth().aspectRatio(fillAspectRatio)
                } else {
                    Modifier.size(width, height)
                },
        ) {
            LabCardFace(model)
        }
        LabCardText(model, Modifier.padding(top = 8.dp))
    }
}

/** The one focus treatment for every card: a 3dp cream ring just outside the artwork, no scaling. */
@Composable
fun LabCardSurface(
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    interactionSource: MutableInteractionSource? = null,
    containerColor: Color = LabColors.Surface3,
    shape: Shape = RoundedCornerShape(LabDimens.cardRadius),
    content: @Composable () -> Unit,
) {
    Card(
        onClick = onClick,
        onLongClick = onLongClick,
        interactionSource = interactionSource,
        shape = CardDefaults.shape(shape),
        colors = CardDefaults.colors(containerColor = containerColor),
        scale = CardDefaults.scale(focusedScale = 1f),
        border =
            CardDefaults.border(
                focusedBorder = Border(BorderStroke(3.dp, LabColors.Focus), inset = 2.dp, shape = shape),
            ),
        glow = CardDefaults.glow(),
        modifier = modifier,
        content = { content() },
    )
}

/** Name (up to two lines) and one line of ratings. The block has a fixed height so rows never move. */
@Composable
private fun LabCardText(
    model: LabCardModel,
    modifier: Modifier = Modifier,
) {
    val blockHeight = with(LocalDensity.current) { 31.sp.toDp() + 2.dp + 17.sp.toDp() }
    Column(modifier = modifier.fillMaxWidth().height(blockHeight)) {
        Text(
            text = model.title,
            color = LabColors.Text,
            fontSize = 12.5.sp,
            lineHeight = 15.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = if (model.note == null) 2 else 1,
            overflow = TextOverflow.Ellipsis,
        )
        model.note?.let {
            Text(
                text = it,
                color = LabColors.TextMuted,
                fontSize = 11.5.sp,
                lineHeight = 15.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
        ) {
            LabRatings(model.rating, model.critic)
            if (model.rating == null && model.critic == null) {
                model.meta?.let { LabMetaText(it, Modifier.weight(1f, fill = false)) }
            }
            Box(Modifier.weight(1f))
            model.runtime?.let { LabMetaText(it) }
        }
    }
}

@Composable
private fun LabMetaText(
    text: String,
    modifier: Modifier = Modifier,
) = Text(
    text = text,
    color = LabColors.TextSoft,
    fontSize = 11.sp,
    lineHeight = 15.sp,
    maxLines = 1,
    overflow = TextOverflow.Ellipsis,
    modifier = modifier,
)

/** IMDb score in its yellow box and the Rotten Tomatoes score, at any text size. */
@Composable
fun LabRatings(
    rating: String?,
    critic: Int?,
    fontSize: TextUnit = 11.sp,
) {
    val lineHeight = fontSize * 1.35f
    rating?.let {
        Text(
            text = it,
            color = Color(0xFF111111),
            fontSize = fontSize,
            lineHeight = lineHeight,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            modifier =
                Modifier
                    .background(LabColors.ImdbYellow, RoundedCornerShape(3.dp))
                    .padding(horizontal = 4.dp),
        )
    }
    critic?.let { score ->
        Row(
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(
                painter =
                    painterResource(
                        if (score >= 60) R.drawable.ic_rotten_tomatoes_fresh else R.drawable.ic_rotten_tomatoes_rotten,
                    ),
                contentDescription = null,
                modifier = Modifier.size(with(LocalDensity.current) { fontSize.toDp() }),
            )
            Text(
                "$score%",
                color = LabColors.TextSoft,
                fontSize = fontSize,
                lineHeight = lineHeight,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
        }
    }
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
        model.sourceLabel?.let {
            LabMark(it, Modifier.align(Alignment.TopStart).padding(6.dp))
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.align(Alignment.TopEnd).padding(6.dp),
        ) {
            if (model.favorite) LabMark("\u2665", contentColor = Color(0xFFFF7A7E))
            when {
                model.watched -> LabMark("\u2713", contentColor = LabColors.Ready)
                model.unwatchedCount > 0 -> LabMark("${model.unwatchedCount}", contentColor = LabColors.AccentSoft)
                model.ready -> LabReadyMark()
            }
        }
        val progress = model.progress
        if (progress != null && progress > 0f && progress < 1f) {
            Box(
                Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .height(4.dp)
                    .background(Color(0x80000000)),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(progress)
                        .height(4.dp)
                        .background(LabColors.Accent),
                )
            }
        }
    }
}

@Composable
private fun LabMark(
    text: String,
    modifier: Modifier = Modifier,
    contentColor: Color = LabColors.Text,
) = Text(
    text = text,
    color = contentColor,
    fontSize = 10.5.sp,
    lineHeight = 14.sp,
    fontWeight = FontWeight.SemiBold,
    maxLines = 1,
    modifier =
        modifier
            .background(Color(0xD9090B12), CircleShape)
            .padding(horizontal = 6.dp, vertical = 2.dp),
)

/** Green play triangle on a dark disc: this title plays right now. */
@Composable
private fun LabReadyMark() {
    Canvas(Modifier.size(18.dp)) {
        drawCircle(Color(0xD9090B12))
        val s = size.minDimension
        drawPath(
            Path().apply {
                moveTo(s * .39f, s * .29f)
                lineTo(s * .39f, s * .71f)
                lineTo(s * .72f, s * .5f)
                close()
            },
            LabColors.Ready,
        )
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
    val remaining =
        if (progress != null && progress > 0f && progress < 1f) {
            data.runTimeTicks?.let { labRemaining(it, data.userData?.playbackPositionTicks ?: 0L) }
        } else {
            null
        }
    return LabCardModel(
        title = (if (isEpisode) data.seriesName else null) ?: item.name ?: "",
        meta = meta,
        imageUrl = imageUrl,
        rating = badges?.rating,
        critic = badges?.critic,
        runtime = if (remaining == null) badges?.runtime else null,
        progress = progress,
        watched = item.played && (progress == null || progress <= 0f || progress >= 1f),
        favorite = item.favorite,
        unwatchedCount = data.userData?.unplayedItemCount ?: 0,
        note = listOfNotNull(if (isEpisode) item.subtitle else null, remaining).joinToString(" \u00b7 ").ifBlank { null },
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
            model = LabCardModel(title = "", meta = null, imageUrl = null),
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
