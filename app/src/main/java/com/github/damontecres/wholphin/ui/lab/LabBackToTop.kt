package com.github.damontecres.wholphin.ui.lab

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState

/**
 * Wholphin Lab: Back on Home and Browse first goes to the top of the page
 * (first row / first item); a second Back goes to the navigation bar.
 *
 * The visible page registers a handler. It returns true when it moved to the
 * top, false when it was already there (then the nav bar takes focus).
 * Layout-independent: the nav (top bar now, side bar later) only calls [handle].
 */
object LabBackToTop {
    private val handlers = ArrayDeque<() -> Boolean>()

    @Synchronized
    fun register(handler: () -> Boolean) {
        handlers.addLast(handler)
    }

    @Synchronized
    fun unregister(handler: () -> Boolean) {
        handlers.remove(handler)
    }

    /** True when the page scrolled/moved to its top. */
    fun handle(): Boolean = synchronized(this) { handlers.lastOrNull() }?.invoke() ?: false
}

@Composable
fun LabBackToTopEffect(onBack: () -> Boolean) {
    val current by rememberUpdatedState(onBack)
    DisposableEffect(Unit) {
        val handler: () -> Boolean = { current() }
        LabBackToTop.register(handler)
        onDispose { LabBackToTop.unregister(handler) }
    }
}
