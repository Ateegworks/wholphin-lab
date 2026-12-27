package com.github.damontecres.wholphin.ui.lab

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.ui.ifElse
import com.github.damontecres.wholphin.ui.tryRequestFocus

@Immutable
data class LabMenuOption(
    val label: String,
    val selected: Boolean,
    val onClick: () -> Unit,
)

/**
 * A chip that opens its list right under itself. Long lists use columns so
 * everything is on screen at once. With [stayOpen] several can be picked
 * before Back closes the list.
 */
@Composable
fun LabMenuChip(
    text: String,
    active: Boolean,
    options: List<LabMenuOption>,
    modifier: Modifier = Modifier,
    columns: Int = 1,
    columnWidth: Dp = 200.dp,
    stayOpen: Boolean = false,
) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        LabChip(text = text, active = active, opensList = true, onClick = { open = true })
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            offset = DpOffset(0.dp, 6.dp),
            shape = RoundedCornerShape(16.dp),
            containerColor = LabColors.Surface3,
        ) {
            LabMenuOptions(
                options = options,
                columns = columns,
                columnWidth = columnWidth,
                onPicked = { if (!stayOpen) open = false },
            )
        }
    }
}

@Composable
fun LabMenuOptions(
    options: List<LabMenuOption>,
    columns: Int,
    columnWidth: Dp,
    onPicked: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val firstFocus = remember { FocusRequester() }
    val focusIndex = remember { options.indexOfFirst { it.selected }.coerceAtLeast(0) }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        firstFocus.tryRequestFocus()
    }
    val perColumn = (options.size + columns - 1) / columns
    Row(modifier = modifier.padding(horizontal = 8.dp)) {
        options.chunked(perColumn.coerceAtLeast(1)).forEachIndexed { column, chunk ->
            Column(modifier = Modifier.width(columnWidth)) {
                chunk.forEachIndexed { row, option ->
                    LabMenuItem(
                        option = option,
                        onClick = {
                            option.onClick()
                            onPicked()
                        },
                        modifier =
                            Modifier.ifElse(
                                column * perColumn + row == focusIndex,
                                Modifier.focusRequester(firstFocus),
                            ),
                    )
                }
            }
        }
    }
}

@Composable
private fun LabMenuItem(
    option: LabMenuOption,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = Color.Transparent,
                contentColor = if (option.selected) LabColors.Accent else LabColors.Text,
                focusedContainerColor = LabColors.Focus,
                focusedContentColor = LabColors.OnFocus,
                pressedContainerColor = LabColors.Focus,
                pressedContentColor = LabColors.OnFocus,
            ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        modifier = modifier.height(34.dp),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxHeight().padding(horizontal = 12.dp),
        ) {
            Text(
                text = option.label,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (option.selected) LabCheck() else Spacer(Modifier.width(12.dp))
        }
    }
}

@Composable
private fun LabCheck() {
    val color = LocalContentColor.current
    Canvas(Modifier.size(12.dp)) {
        val stroke = 2.dp.toPx()
        val corner = Offset(size.width * .38f, size.height * .8f)
        drawLine(color, Offset(size.width * .06f, size.height * .5f), corner, stroke, StrokeCap.Round)
        drawLine(color, corner, Offset(size.width * .95f, size.height * .2f), stroke, StrokeCap.Round)
    }
}
