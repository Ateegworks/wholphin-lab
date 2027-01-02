package com.github.damontecres.wholphin.ui.lab

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.ui.tryRequestFocus

@Immutable
data class LabNavItem(
    val key: String,
    val label: String,
    val icon: ImageVector,
    val selected: Boolean,
    val onClick: () -> Unit,
)

private const val RAIL_ANIM_MS = 220
private val RAIL_SCRIM = Color(0xFF06070C)

/**
 * Sahra's left navigation: a slim column of icons. When it has focus it opens
 * over the page (the page itself never moves) and shows the names. Focus
 * enters on the current page's item, and Right goes back into the page.
 *
 * @param bottomItems shown above the profile
 * @param forceOpen draws the open state without focus, for screenshots
 */
@Composable
fun LabRail(
    items: List<LabNavItem>,
    profileName: String,
    onProfileClick: () -> Unit,
    contentFocus: FocusRequester,
    modifier: Modifier = Modifier,
    onFocusChange: (Boolean) -> Unit = {},
    forceOpen: Boolean = false,
    bottomItems: List<LabNavItem> = emptyList(),
) {
    var hasFocus by remember { mutableStateOf(false) }
    val open = hasFocus || forceOpen
    val openFraction by animateFloatAsState(if (open) 1f else 0f, tween(RAIL_ANIM_MS), label = "rail")
    val requesters = remember(items.size) { List(items.size) { FocusRequester() } }
    val selectedIndex = items.indexOfFirst { it.selected }.coerceAtLeast(0)

    Box(modifier = modifier.fillMaxHeight()) {
        if (openFraction > 0f) {
            Box(
                Modifier
                    .fillMaxHeight()
                    .width(420.dp)
                    .alpha(openFraction)
                    .background(
                        Brush.horizontalGradient(
                            0f to RAIL_SCRIM.copy(alpha = .97f),
                            .42f to RAIL_SCRIM.copy(alpha = .97f),
                            .65f to RAIL_SCRIM.copy(alpha = .75f),
                            1f to RAIL_SCRIM.copy(alpha = 0f),
                        ),
                    ),
            )
        }
        Column(
            verticalArrangement = Arrangement.spacedBy(3.dp),
            modifier =
                Modifier
                    .fillMaxHeight()
                    .padding(top = 18.dp, bottom = 14.dp)
                    .onFocusChanged {
                        hasFocus = it.hasFocus
                        onFocusChange(it.hasFocus)
                    }.focusProperties {
                        onEnter = { requesters.getOrNull(selectedIndex)?.tryRequestFocus() }
                    }.focusGroup(),
        ) {
            LabLogo(
                showName = open,
                modifier = Modifier.padding(start = 16.dp, bottom = 17.dp).height(32.dp),
            )
            items.forEachIndexed { index, item ->
                LabRailItem(
                    label = item.label,
                    open = open,
                    selected = item.selected,
                    onClick = item.onClick,
                    modifier =
                        Modifier
                            .focusRequester(requesters[index])
                            .focusProperties {
                                right = contentFocus
                                left = FocusRequester.Cancel
                                if (index == 0) up = FocusRequester.Cancel
                            },
                ) {
                    Icon(item.icon, contentDescription = item.label, modifier = Modifier.size(20.dp))
                }
            }
            Spacer(Modifier.weight(1f))
            bottomItems.forEach { item ->
                LabRailItem(
                    label = item.label,
                    open = open,
                    selected = item.selected,
                    onClick = item.onClick,
                    modifier =
                        Modifier.focusProperties {
                            right = contentFocus
                            left = FocusRequester.Cancel
                        },
                ) {
                    Icon(item.icon, contentDescription = item.label, modifier = Modifier.size(20.dp))
                }
            }
            LabRailItem(
                label = profileName,
                open = open,
                selected = false,
                onClick = onProfileClick,
                modifier =
                    Modifier.focusProperties {
                        right = contentFocus
                        left = FocusRequester.Cancel
                        down = FocusRequester.Cancel
                    },
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(22.dp).background(LabColors.ProfileBlue, CircleShape),
                ) {
                    Text(
                        profileName.take(1).uppercase(),
                        fontSize = 11.sp,
                        lineHeight = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = LabColors.Text,
                    )
                }
            }
        }
    }
}

@Composable
private fun LabRailItem(
    label: String,
    open: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: @Composable () -> Unit,
) {
    val width by animateDpAsState(if (open) 176.dp else 40.dp, tween(RAIL_ANIM_MS), label = "railItem")
    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(19.dp)),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = Color.Transparent,
                contentColor = if (selected) LabColors.Accent else LabColors.TextSoft,
                focusedContainerColor = LabColors.Focus,
                focusedContentColor = LabColors.OnFocus,
                pressedContainerColor = LabColors.Focus,
                pressedContentColor = LabColors.OnFocus,
            ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        modifier = modifier.padding(start = 10.dp).size(width = width, height = 38.dp),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxHeight().padding(start = 9.dp),
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(22.dp)) { icon() }
            if (open) {
                Text(
                    text = label,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
fun LabLogo(
    modifier: Modifier = Modifier,
    showName: Boolean = true,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier,
    ) {
        Icon(LabIcons.Logo, contentDescription = "Sahra", tint = Color.Unspecified, modifier = Modifier.size(28.dp))
        if (showName) {
            Text("Sahra", fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = LabColors.Text)
        }
    }
}
