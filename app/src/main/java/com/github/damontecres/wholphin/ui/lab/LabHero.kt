package com.github.damontecres.wholphin.ui.lab

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.ui.cards.labBadgeData
import org.jellyfin.sdk.model.api.BaseItemKind

@Immutable
data class LabHeroModel(
    val kicker: List<String>,
    val title: String,
    val subtitle: String?,
    val rating: String?,
    val critic: Int?,
    val meta: String?,
    val overview: String?,
)

fun labHeroModel(item: BaseItem): LabHeroModel {
    val data = item.data
    val badges = labBadgeData(item)
    val isEpisode = item.type == BaseItemKind.EPISODE || item.type == BaseItemKind.SEASON
    val title = (if (isEpisode) data.seriesName else null) ?: item.name ?: ""
    val subtitle = if (isEpisode) listOfNotNull(item.subtitle).firstOrNull() else null
    val kicker =
        buildList {
            add("In library")
            val progress = data.userData?.playedPercentage ?: 0.0
            if (progress > 0 && progress < 100) add("RESUME")
            if (item.type == BaseItemKind.SERIES && (data.userData?.unplayedItemCount ?: 0) > 0) {
                add("${data.userData?.unplayedItemCount} UNWATCHED")
            }
        }
    val meta =
        listOfNotNull(
            data.productionYear?.toString(),
            data.genres?.take(2)?.joinToString(", ")?.ifBlank { null },
            data.productionLocations?.firstOrNull(),
            badges?.runtime,
            data.officialRating,
        ).joinToString(" · ").ifBlank { null }
    return LabHeroModel(
        kicker = kicker,
        title = title,
        subtitle = subtitle,
        rating = badges?.rating,
        critic = badges?.critic,
        meta = meta,
        overview = data.overview,
    )
}

/**
 * Home header in the prototype style: source/status pills, a large bold title,
 * rating chips with year, genres, country and runtime, and two lines of story.
 * It follows the focused card, over Wholphin's backdrop.
 */
@Composable
fun LabHero(
    model: LabHeroModel?,
    modifier: Modifier = Modifier,
    showOverview: Boolean = true,
    widthFraction: Float = .62f,
    contentPadding: androidx.compose.foundation.layout.PaddingValues =
        androidx.compose.foundation.layout.PaddingValues(start = LabDimens.pagePadding - 24.dp, top = 18.dp, bottom = 8.dp),
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier =
            modifier
                .fillMaxWidth(widthFraction)
                .padding(contentPadding),
    ) {
        if (model == null) {
            Column(Modifier.height(150.dp)) {}
            return
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            model.kicker.forEach { label ->
                if (label == "In library") {
                    LabSourcePill(label)
                } else {
                    Text(
                        label,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = LabColors.OnAccent,
                        modifier =
                            Modifier
                                .background(LabColors.Accent, RoundedCornerShape(5.dp))
                                .padding(horizontal = 7.dp, vertical = 2.dp),
                    )
                }
            }
        }
        Text(
            text = model.title,
            fontSize = 32.sp,
            lineHeight = 36.sp,
            fontWeight = FontWeight.ExtraBold,
            color = LabColors.Text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        model.subtitle?.let {
            Text(it, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = LabColors.TextSoft, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            model.rating?.let {
                Text(
                    "IMDb $it",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color(0xFF111111),
                    modifier =
                        Modifier
                            .background(LabColors.ImdbYellow, RoundedCornerShape(4.dp))
                            .padding(horizontal = 6.dp, vertical = 1.dp),
                )
            }
            model.critic?.let { score ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Image(
                        painter =
                            painterResource(
                                if (score >= 60) R.drawable.ic_rotten_tomatoes_fresh else R.drawable.ic_rotten_tomatoes_rotten,
                            ),
                        contentDescription = null,
                        modifier = Modifier.size(15.dp),
                    )
                    Text("$score%", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = LabColors.Text)
                }
            }
            model.meta?.let {
                Text(it, fontSize = 14.sp, color = LabColors.TextSoft, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (!showOverview) return
        Text(
            text = model.overview ?: "",
            fontSize = 14.sp,
            lineHeight = 20.sp,
            color = LabColors.TextSoft,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.width(560.dp).height(40.dp),
        )
    }
}

@Composable
fun LabHero(
    item: BaseItem?,
    modifier: Modifier = Modifier,
) {
    val model = remember(item?.id, item?.data?.userData) { item?.let(::labHeroModel) }
    LabHero(model, modifier)
}

/** Title block for detail pages: pills, big title, rating chips and meta. */
@Composable
fun LabDetailTitle(
    item: BaseItem,
    modifier: Modifier = Modifier,
) {
    val model = remember(item.id, item.data.userData) { labHeroModel(item) }
    LabHero(
        model = model,
        modifier = modifier,
        showOverview = false,
        widthFraction = .8f,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 8.dp, top = 4.dp, bottom = 6.dp),
    )
}
