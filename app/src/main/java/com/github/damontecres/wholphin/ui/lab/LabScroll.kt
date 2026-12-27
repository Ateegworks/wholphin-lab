package com.github.damontecres.wholphin.ui.lab

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Scrolls only when the focused item is about to leave the screen. The TV
 * default keeps the focused item at a fixed spot, which moves the whole row
 * on every key press.
 */
@OptIn(ExperimentalFoundationApi::class)
class LabEdgeBringIntoViewSpec(
    private val startPx: Float,
    private val endPx: Float,
) : BringIntoViewSpec {
    override fun calculateScrollDistance(
        offset: Float,
        size: Float,
        containerSize: Float,
    ): Float {
        val before = offset - startPx
        val after = offset + size + endPx - containerSize
        return when {
            before < 0f -> before
            after > 0f -> after
            else -> 0f
        }
    }
}

/** Wrap a horizontal row so it only slides near its edges, keeping a peek of the next card. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LabEdgeScroll(
    margin: Dp = 48.dp,
    content: @Composable () -> Unit,
) {
    val px = with(LocalDensity.current) { margin.toPx() }
    CompositionLocalProvider(
        LocalBringIntoViewSpec provides remember(px) { LabEdgeBringIntoViewSpec(px, px) },
        content = content,
    )
}
