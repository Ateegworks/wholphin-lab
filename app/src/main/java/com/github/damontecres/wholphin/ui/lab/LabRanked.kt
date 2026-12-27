package com.github.damontecres.wholphin.ui.lab

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.ui.theme.ReadexPro

/** A big outlined 1, 2, 3... tucked behind the left edge of the poster; gold while its title has focus. */
@Composable
fun LabRanked(
    rank: Int,
    card: @Composable (focusModifier: Modifier) -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val stroke = with(LocalDensity.current) { 3.5.dp.toPx() }
    val style =
        TextStyle(
            fontFamily = ReadexPro,
            fontWeight = FontWeight.SemiBold,
            fontSize = 104.sp,
            lineHeight = 84.sp,
            letterSpacing = (-.07).em,
            platformStyle = PlatformTextStyle(includeFontPadding = false),
            lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
        )
    Row(horizontalArrangement = Arrangement.spacedBy((-13).dp)) {
        Box(contentAlignment = Alignment.BottomEnd, modifier = Modifier.height(LabDimens.posterHeight)) {
            if (focused) {
                Text("$rank", style = style, color = LabColors.Accent, softWrap = false)
            } else {
                Text(
                    "$rank",
                    style = style.copy(drawStyle = Stroke(stroke)),
                    color = LabColors.Focus.copy(alpha = .6f),
                    softWrap = false,
                )
                // Covers the font's inner outlines, leaving only the outside edge
                Text("$rank", style = style, color = LabColors.Background, softWrap = false)
            }
        }
        card(Modifier.onFocusChanged { focused = it.hasFocus })
    }
}
