package io.github.kdroidfilter.seforimapp.core.presentation.window

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import io.github.kdroidfilter.seforimapp.framework.desktop.LocalOpenWindow
import io.github.kdroidfilter.seforimapp.framework.desktop.OpenWindow
import java.util.WeakHashMap

// Pardes (request 100 of docs/DESKTOP_STAGE3_PLAN.md): a window's parts the focus keys stop at (FocusStops.kt), kept
// beside the window, and the modifier of one; kept apart from FocusStops.kt, which Pardes for Android compiles as it
// is, its trees' keys with it (TreeKeys.kt).

private val stopsByWindow = WeakHashMap<OpenWindow, FocusStops>()

/** This window's parts the focus keys stop at: kept beside the window, as its tabs' list of Ctrl+Tab is. */
internal val OpenWindow.focusStops: FocusStops
    get() = synchronized(stopsByWindow) { stopsByWindow.getOrPut(this) { FocusStops() } }

/**
 * A part of the window the focus keys stop at while it is [shown] (every tab of a window stays composed: only the
 * selected one's text is a stop), taking the focus by [focus]: for the modifier of what takes its keys, before its
 * `focusable` (it reads the part's place and focus, and the keys that came up to it unused).
 */
@Composable
internal fun rememberFocusStop(
    shown: Boolean,
    focus: () -> Unit,
): Modifier {
    val stops = LocalOpenWindow.current.focusStops
    val current by rememberUpdatedState(focus)
    val stop = remember { FocusStop { current() } }
    DisposableEffect(stops, stop, shown) {
        if (shown) stops.add(stop)
        onDispose { stops.remove(stop) }
    }
    return remember(stop) {
        Modifier
            .onGloballyPositioned { stop.bounds = it.boundsInWindow() }
            .onFocusChanged { stop.focused = it.hasFocus }
            .onKeyEvent(stop::key)
    }
}
