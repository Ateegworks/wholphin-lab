package com.github.damontecres.wholphin.ui.lab

import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.ui.formatTime
import com.github.damontecres.wholphin.ui.util.LocalClock
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.data.model.DiscoverItem
import com.github.damontecres.wholphin.data.model.SeerrItemType
import com.github.damontecres.wholphin.ui.cards.formatLabRuntime
import com.github.damontecres.wholphin.ui.cards.labBadgeData
import com.github.damontecres.wholphin.ui.components.rememberLogoUrl
import org.jellyfin.sdk.model.api.BaseItemKind
import kotlin.time.Duration.Companion.minutes

/** The big title block: why it is here, the title or its logo, the facts and the story. */
@Immutable
data class LabHeroModel(
    val title: String,
    val reason: String? = null,
    val subtitle: String? = null,
    val rating: String? = null,
    val critic: Int? = null,
    val meta: String? = null,
    val overview: String? = null,
    val logoUrl: String? = null,
)

fun labHeroModel(
    item: BaseItem,
    reason: String? = null,
): LabHeroModel {
    val data = item.data
    val badges = labBadgeData(item)
    val isEpisode = item.type == BaseItemKind.EPISODE || item.type == BaseItemKind.SEASON
    val left = if (item.type == BaseItemKind.SERIES) data.userData?.unplayedItemCount ?: 0 else 0
    return LabHeroModel(
        title = (if (isEpisode) data.seriesName else null) ?: item.name ?: "",
        reason = reason,
        subtitle = if (isEpisode) item.subtitle else null,
        rating = badges?.rating,
        critic = badges?.critic,
        meta =
            listOfNotNull(
                data.productionYear?.toString(),
                badges?.runtime,
                data.officialRating,
                data.genres?.take(3)?.joinToString(", ")?.ifBlank { null },
                if (left > 0 && !item.played) "$left to watch" else null,
            ).joinToString("   ").ifBlank { null },
        overview = data.overview,
    )
}

fun labHeroModel(
    item: DiscoverItem,
    info: LabTitleInfo?,
    reason: String? = null,
): LabHeroModel =
    LabHeroModel(
        title = item.title ?: "",
        reason = reason,
        rating = formatLabRating(item.voteAverage ?: info?.rating),
        meta =
            listOfNotNull(
                item.releaseDate?.year?.toString(),
                info?.runtimeMinutes?.minutes?.let(::formatLabRuntime)?.let {
                    if (item.type == SeerrItemType.TV) "~$it/ep" else it
                },
                if (item.type == SeerrItemType.TV) "Series" else "Film",
            ).joinToString("   ").ifBlank { null },
        overview = item.overview,
        logoUrl = item.logoUrl,
    )

@Composable
fun LabHero(
    model: LabHeroModel,
    modifier: Modifier = Modifier,
    showLogo: Boolean = true,
    overviewLines: Int = 2,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier,
    ) {
        model.reason?.let {
            Text(it, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = LabColors.Accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        LabHeroTitle(model.title, model.logoUrl.takeIf { showLogo })
        model.subtitle?.let {
            Text(it, fontSize = 16.sp, fontWeight = FontWeight.Medium, color = LabColors.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        LabFacts(model.rating, model.critic, model.meta)
        if (overviewLines > 0) {
            Text(
                text = model.overview ?: "",
                fontSize = 14.sp,
                lineHeight = 21.sp,
                color = LabColors.TextSoft,
                maxLines = overviewLines,
                minLines = overviewLines,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 400.dp),
            )
        }
    }
}

/** The title's own logo when there is one, otherwise the name, smaller as it gets longer. */
@Composable
fun LabHeroTitle(
    title: String,
    logoUrl: String?,
    modifier: Modifier = Modifier,
) {
    var logoFailed by remember(logoUrl) { mutableStateOf(false) }
    if (logoUrl != null && !logoFailed) {
        AsyncImage(
            model = logoUrl,
            contentDescription = title,
            contentScale = ContentScale.Fit,
            alignment = Alignment.CenterStart,
            onError = { logoFailed = true },
            modifier = modifier.height(88.dp).widthIn(max = 340.dp),
        )
    } else {
        val size =
            when {
                title.length <= 14 -> 54.sp
                title.length <= 26 -> 42.sp
                else -> 32.sp
            }
        Text(
            text = title,
            fontSize = size,
            lineHeight = size * 1.08f,
            fontWeight = FontWeight.SemiBold,
            color = LabColors.Text,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = modifier,
        )
    }
}

/** One line of facts: IMDb, Rotten Tomatoes, year, runtime, genres. */
@Composable
fun LabFacts(
    rating: String?,
    critic: Int?,
    meta: String?,
    modifier: Modifier = Modifier,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.heightIn(min = 20.dp),
    ) {
        LabRatings(rating, critic, fontSize = 14.sp)
        meta?.let {
            Text(it, fontSize = 14.sp, color = LabColors.TextSoft, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Title block for a library title's own page. */
@Composable
fun LabDetailTitle(
    item: BaseItem,
    modifier: Modifier = Modifier,
    showLogo: Boolean = true,
) {
    val logoUrl = rememberLogoUrl(item)
    val model = remember(item, logoUrl) { labHeroModel(item).copy(logoUrl = logoUrl) }
    LabHero(model = model, modifier = modifier, showLogo = showLogo, overviewLines = 0)
}

/** "Start now, ends at 21:40", from where the film would resume. */
@Composable
fun LabEndsAt(
    item: BaseItem,
    modifier: Modifier = Modifier,
) {
    val runtimeTicks = item.data.runTimeTicks ?: return
    val now by LocalClock.current.now
    val left = (runtimeTicks - (item.data.userData?.playbackPositionTicks ?: 0L)).coerceAtLeast(0L) / 10_000_000L
    Text(
        text = stringResource(R.string.lab_start_now_ends_at, formatTime(LocalContext.current, now.plusSeconds(left))),
        fontSize = 13.sp,
        color = LabColors.TextMuted,
        modifier = modifier,
    )
}
