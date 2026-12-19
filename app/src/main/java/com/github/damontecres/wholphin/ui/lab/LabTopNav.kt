package com.github.damontecres.wholphin.ui.lab

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.ui.tryRequestFocus

@Immutable
data class LabNavItem(
    val key: String,
    val label: String,
    val selected: Boolean,
    val onClick: () -> Unit,
)

/**
 * Wholphin Lab top navigation bar: logo, text tabs and the profile button.
 * Focus entering the bar lands on the selected tab.
 */
@Composable
fun LabTopNav(
    items: List<LabNavItem>,
    profileInitial: String,
    onProfileClick: () -> Unit,
    modifier: Modifier = Modifier,
    trailing: @Composable () -> Unit = {},
) {
    val requesters = remember(items.size) { List(items.size) { FocusRequester() } }
    val selectedIndex = items.indexOfFirst { it.selected }.coerceAtLeast(0)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(20.dp),
        modifier =
            modifier
                .fillMaxWidth()
                .height(LabDimens.topNavHeight)
                .background(LabColors.Background)
                .padding(horizontal = LabDimens.pagePadding),
    ) {
        LabLogo()
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier =
                Modifier
                    .focusGroup()
                    .focusProperties {
                        onEnter = { requesters.getOrNull(selectedIndex)?.tryRequestFocus() }
                    },
        ) {
            items.forEachIndexed { index, item ->
                LabNavTab(
                    item = item,
                    modifier = Modifier.focusRequester(requesters[index]),
                )
            }
        }
        Spacer(Modifier.weight(1f))
        trailing()
        Surface(
            onClick = onProfileClick,
            shape = ClickableSurfaceDefaults.shape(CircleShape),
            colors =
                ClickableSurfaceDefaults.colors(
                    containerColor = LabColors.ProfileBlue,
                    focusedContainerColor = LabColors.ProfileBlue,
                    contentColor = LabColors.Text,
                    focusedContentColor = LabColors.Text,
                ),
            border =
                ClickableSurfaceDefaults.border(
                    focusedBorder =
                        androidx.tv.material3.Border(
                            androidx.compose.foundation.BorderStroke(3.dp, LabColors.Accent),
                        ),
                ),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.08f),
            modifier = Modifier.size(38.dp),
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(38.dp)) {
                Text(profileInitial, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun LabNavTab(
    item: LabNavItem,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = item.onClick,
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = if (item.selected) LabColors.SelectedTab else androidx.compose.ui.graphics.Color.Transparent,
                contentColor = if (item.selected) LabColors.OnSelectedTab else LabColors.TextSoft,
                focusedContainerColor = LabColors.Accent,
                focusedContentColor = LabColors.OnAccent,
            ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.04f),
        modifier = modifier,
    ) {
        Text(
            text = item.label,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
    }
}

@Composable
fun LabLogo(modifier: Modifier = Modifier) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier,
    ) {
        Canvas(Modifier.size(26.dp)) {
            val s = size.minDimension
            drawRoundRect(
                color = LabColors.Accent,
                topLeft = Offset(s * 0.04f, s * 0.04f),
                size = Size(s * 0.92f, s * 0.92f),
                cornerRadius = CornerRadius(s * 0.27f),
                style = Stroke(width = s * 0.07f),
            )
            val p =
                Path().apply {
                    moveTo(s * 0.40f, s * 0.30f)
                    lineTo(s * 0.70f, s * 0.50f)
                    lineTo(s * 0.40f, s * 0.70f)
                    close()
                }
            drawPath(p, LabColors.Accent)
        }
        Text("Wholphin Lab", fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, color = LabColors.Text)
        Spacer(Modifier.width(4.dp))
    }
}
