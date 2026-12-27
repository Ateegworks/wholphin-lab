package com.github.damontecres.wholphin.ui.lab

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ClickableSurfaceColors
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ProvideTextStyle
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.ui.theme.AppTypography

@Composable
fun labButtonColors(active: Boolean = false): ClickableSurfaceColors =
    ClickableSurfaceDefaults.colors(
        containerColor = LabColors.Button,
        contentColor = if (active) LabColors.AccentSoft else LabColors.Text,
        focusedContainerColor = LabColors.Focus,
        focusedContentColor = LabColors.OnFocus,
        pressedContainerColor = LabColors.Focus,
        pressedContentColor = LabColors.OnFocus,
        disabledContainerColor = LabColors.Button.copy(alpha = .4f),
        disabledContentColor = LabColors.TextMuted,
    )

/** Sahra pill button for hero and title pages: always shows its name, turns cream on focus. */
@Composable
fun LabButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    enabled: Boolean = true,
    onLongClick: (() -> Unit)? = null,
    interactionSource: MutableInteractionSource? = null,
    content: @Composable RowScope.() -> Unit,
) {
    Surface(
        onClick = onClick,
        onLongClick = onLongClick,
        enabled = enabled,
        interactionSource = interactionSource,
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(19.dp)),
        colors = labButtonColors(active),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.05f),
        modifier = modifier.height(38.dp),
    ) {
        ProvideTextStyle(AppTypography.labelLarge.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxHeight().padding(horizontal = 18.dp),
                content = content,
            )
        }
    }
}

@Composable
fun LabButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    active: Boolean = false,
) = LabButton(onClick = onClick, modifier = modifier, active = active) { Text(text, maxLines = 1) }
