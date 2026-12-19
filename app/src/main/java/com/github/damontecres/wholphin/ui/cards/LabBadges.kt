package com.github.damontecres.wholphin.ui.cards

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.model.BaseItem
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.extensions.ticks
import java.util.Locale
import kotlin.time.Duration

private val ImdbYellow = Color(0xFFF5C518)
private val PillBlack = Color(0xB8000000)

/**
 * Wholphin Lab card badges: IMDb-style rating (number in a yellow box),
 * Rotten Tomatoes score (tomato icon + percent) at the bottom left and the
 * runtime at the bottom right. Series show the episode runtime as "~50m/ep".
 */
data class LabBadgeData(
    val rating: String?,
    val critic: Int?,
    val runtime: String?,
)

fun labBadgeData(item: BaseItem?): LabBadgeData? {
    if (item == null) return null
    val type = item.type
    val showRatings = type == BaseItemKind.MOVIE || type == BaseItemKind.SERIES
    val rating =
        if (showRatings) {
            item.data.communityRating
                ?.takeIf { it > 0f }
                ?.let { String.format(Locale.US, "%.1f", it) }
        } else {
            null
        }
    val critic = if (showRatings) item.data.criticRating?.toInt()?.takeIf { it in 0..100 } else null
    val runtime =
        when (type) {
            BaseItemKind.MOVIE, BaseItemKind.EPISODE, BaseItemKind.VIDEO, BaseItemKind.MUSIC_VIDEO ->
                item.data.runTimeTicks?.ticks?.let(::formatLabRuntime)

            BaseItemKind.SERIES ->
                item.data.runTimeTicks?.ticks?.let { "~${formatLabRuntime(it)}/ep" }

            else -> null
        }
    if (rating == null && critic == null && runtime == null) return null
    return LabBadgeData(rating, critic, runtime)
}

fun formatLabRuntime(duration: Duration): String? {
    val minutes = duration.inWholeMinutes
    if (minutes <= 0) return null
    val h = minutes / 60
    val m = minutes % 60
    return when {
        h == 0L -> "${m}m"
        m == 0L -> "${h}h"
        else -> "${h}h ${m}m"
    }
}

@Composable
fun BoxScope.LabBadges(
    item: BaseItem?,
    modifier: Modifier = Modifier,
    bottomPadding: Dp = 6.dp,
    showRatings: Boolean = true,
) {
    val data = remember(item) { labBadgeData(item) } ?: return
    if (showRatings && (data.rating != null || data.critic != null)) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier =
                modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 6.dp, bottom = bottomPadding),
        ) {
            data.rating?.let {
                Text(
                    text = it,
                    color = Color.Black,
                    fontSize = 11.sp,
                    lineHeight = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier =
                        Modifier
                            .background(ImdbYellow, RoundedCornerShape(3.dp))
                            .padding(horizontal = 4.dp, vertical = 1.dp),
                )
            }
            data.critic?.let { score ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier =
                        Modifier
                            .background(PillBlack, RoundedCornerShape(3.dp))
                            .padding(horizontal = 4.dp, vertical = 1.dp),
                ) {
                    Image(
                        painter =
                            painterResource(
                                if (score >= 60) R.drawable.ic_rotten_tomatoes_fresh else R.drawable.ic_rotten_tomatoes_rotten,
                            ),
                        contentDescription = null,
                        modifier = Modifier.size(11.dp),
                    )
                    Text(
                        text = "$score%",
                        color = Color.White,
                        fontSize = 11.sp,
                        lineHeight = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
    data.runtime?.let {
        Text(
            text = it,
            color = Color.White,
            fontSize = 11.sp,
            lineHeight = 12.sp,
            fontWeight = FontWeight.SemiBold,
            modifier =
                modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 6.dp, bottom = bottomPadding)
                    .background(PillBlack, RoundedCornerShape(3.dp))
                    .padding(horizontal = 5.dp, vertical = 1.dp),
        )
    }
}
