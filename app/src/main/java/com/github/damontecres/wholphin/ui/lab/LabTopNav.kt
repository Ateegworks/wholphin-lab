package com.github.damontecres.wholphin.ui.lab

import androidx.compose.foundation.layout.Column
import androidx.tv.material3.Icon
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.Icons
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
 * Wholphin Lab top navigation bar, compact TV style: logo, a Search icon,
 * text tabs, then Settings and the profile on the right. Focus entering the
 * bar lands on the selected tab.
 */
@Composable
fun LabTopNav(
    items: List<LabNavItem>,
    profileInitial: String,
    onProfileClick: () -> Unit,
    modifier: Modifier = Modifier,
    onSearchClick: (() -> Unit)? = null,
    onSettingsClick: (() -> Unit)? = null,
    searchSelected: Boolean = false,
) {
    val requesters = remember(items.size) { List(items.size) { FocusRequester() } }
    val searchRequester = remember { FocusRequester() }
    val selectedIndex = items.indexOfFirst { it.selected }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier =
            modifier
                .fillMaxWidth()
                .height(LabDimens.topNavHeight)
                .background(
                    androidx.compose.ui.graphics.Brush.verticalGradient(
                        listOf(LabColors.Background, LabColors.Background.copy(alpha = 0f)),
                    ),
                ).padding(horizontal = LabDimens.pagePadding)
                .focusGroup()
                .focusProperties {
                    onEnter = {
                        if (searchSelected) {
                            searchRequester.tryRequestFocus()
                        } else {
                            requesters.getOrNull(selectedIndex.coerceAtLeast(0))?.tryRequestFocus()
                        }
                    }
                },
    ) {
        LabLogo()
        onSearchClick?.let {
            LabIconButton(
                icon = Icons.Default.Search,
                description = "Search",
                selected = searchSelected,
                onClick = it,
                modifier = Modifier.focusRequester(searchRequester),
            )
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items.forEachIndexed { index, item ->
                LabNavTab(
                    item = item,
                    modifier = Modifier.focusRequester(requesters[index]),
                )
            }
        }
        Spacer(Modifier.weight(1f))
        onSettingsClick?.let {
            LabIconButton(icon = Icons.Default.Settings, description = "Settings", selected = false, onClick = it)
        }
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
                            androidx.compose.foundation.BorderStroke(2.dp, LabColors.Accent),
                        ),
                ),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.1f),
            modifier = Modifier.size(28.dp),
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(28.dp)) {
                Text(profileInitial, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun LabIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(CircleShape),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = if (selected) LabColors.SelectedTab else androidx.compose.ui.graphics.Color.Transparent,
                contentColor = if (selected) LabColors.OnSelectedTab else LabColors.TextSoft,
                focusedContainerColor = LabColors.Accent,
                focusedContentColor = LabColors.OnAccent,
            ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.08f),
        modifier = modifier.size(30.dp),
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(30.dp)) {
            Icon(icon, contentDescription = description, modifier = Modifier.size(18.dp))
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
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = androidx.compose.ui.graphics.Color.Transparent,
                contentColor = if (item.selected) LabColors.Text else LabColors.TextMuted,
                focusedContainerColor = LabColors.Accent,
                focusedContentColor = LabColors.OnAccent,
            ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.04f),
        modifier = modifier,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 4.dp),
        ) {
            Text(
                text = item.label,
                fontSize = 13.sp,
                fontWeight = if (item.selected) FontWeight.Bold else FontWeight.Medium,
            )
            // Selected tab: small accent underline (stays visible when focus is elsewhere)
            Box(
                Modifier
                    .padding(top = 2.dp)
                    .size(width = 16.dp, height = 2.dp)
                    .background(if (item.selected) LabColors.Accent else androidx.compose.ui.graphics.Color.Transparent, RoundedCornerShape(1.dp)),
            )
        }
    }
}

@Composable
fun LabLogo(modifier: Modifier = Modifier) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier,
    ) {
        Canvas(Modifier.size(20.dp)) {
            // Sahra logo: gold crescent with a play triangle
            val s = size.minDimension
            val r = s * 0.42f
            val cx = s * 0.5f + r * 0.18f
            val cy = s * 0.5f
            drawCircle(LabColors.Accent, radius = r, center = Offset(cx, cy))
            val off = r * 0.42f
            drawCircle(LabColors.Background, radius = r, center = Offset(cx + off * 1.25f, cy - off * 0.35f))
            val t = r * 0.48f
            val px = cx - r * 0.05f
            val py = cy + r * 0.05f
            val p =
                Path().apply {
                    moveTo(px - t * 0.45f, py - t * 0.6f)
                    lineTo(px - t * 0.45f, py + t * 0.6f)
                    lineTo(px + t * 0.6f, py)
                    close()
                }
            drawPath(p, LabColors.Accent)
        }
        Text("Sahra", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = LabColors.Text)
        Spacer(Modifier.width(4.dp))
    }
}
