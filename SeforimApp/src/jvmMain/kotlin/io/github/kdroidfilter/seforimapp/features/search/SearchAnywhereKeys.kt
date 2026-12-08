package io.github.kdroidfilter.seforimapp.features.search

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.isAltPressed
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isMetaPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.platform.LocalWindowInfo
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource

// Pardes (requests 85 and 96 of docs/DESKTOP_STAGE3_PLAN.md): the keys of the search from anywhere (SearchAnywhere.kt),
// kept apart from it, which Pardes for Android compiles as they are, over a bar of its own.

/** Ctrl/Cmd+L alone, a browser's key to its address bar: it opens the search from anywhere, and closes it. */
internal fun isSearchAnywhereKey(event: KeyEvent): Boolean =
    event.type == KeyEventType.KeyDown &&
        event.key == Key.L &&
        (event.isCtrlPressed || event.isMetaPressed) &&
        !event.isShiftPressed &&
        !event.isAltPressed

/** Where what the bar found opens: the tab it was opened over, a new tab, or a new window. */
internal enum class OpensIn { Place, NewTab, NewWindow }

/**
 * Where what the bar found opens, by the keys held as it was chosen, as a browser's address bar reads them: [shift], a
 * new window; [alt], a new tab, and so Ctrl or Cmd ([ctrl]) with a click (with Enter they are the bar's own key, its
 * search in every book: [byEnter]); else the tab the bar was opened over.
 */
internal fun opensIn(
    ctrl: Boolean,
    alt: Boolean,
    shift: Boolean,
    byEnter: Boolean,
): OpensIn =
    when {
        shift -> OpensIn.NewWindow
        alt || (ctrl && !byEnter) -> OpensIn.NewTab
        else -> OpensIn.Place
    }

/**
 * The keys held as a row of the bar is chosen. What the row opens comes a moment after (a book is read, a reference
 * resolved), so a key let go since still counts: each is remembered [HELD] long, and so is Enter, by which a row was
 * chosen rather than by a click.
 */
internal class HeldKeys(
    private val now: () -> TimeMark = TimeSource.Monotonic::markNow,
) {
    private var ctrl: TimeMark? = null
    private var alt: TimeMark? = null
    private var shift: TimeMark? = null
    private var enter: TimeMark? = null
    private var last = Keys()

    /** The modifier keys as they are now ([keys]): those held, or just let go, are noted. */
    fun note(keys: Keys) {
        val at = now()
        if (keys.ctrl || last.ctrl) ctrl = at
        if (keys.alt || last.alt) alt = at
        if (keys.shift || last.shift) shift = at
        last = keys
    }

    /** Enter was pressed in the bar. */
    fun noteEnter() {
        enter = now()
    }

    /** Where what was just chosen opens. */
    fun opensIn(): OpensIn =
        opensIn(ctrl.isRecent() || last.ctrl, alt.isRecent() || last.alt, shift.isRecent() || last.shift, enter.isRecent())

    private fun TimeMark?.isRecent() = this != null && elapsedNow() < HELD

    /** The modifier keys held: Ctrl or Cmd, Alt, Shift. */
    data class Keys(
        val ctrl: Boolean = false,
        val alt: Boolean = false,
        val shift: Boolean = false,
    )

    private companion object {
        val HELD = 700.milliseconds
    }
}

/** The keys held in the window while the bar is open, for where a row chosen opens ([HeldKeys]). */
@Composable
internal fun rememberHeldKeys(): HeldKeys {
    val held = remember { HeldKeys() }
    val windowInfo = LocalWindowInfo.current
    LaunchedEffect(held, windowInfo) {
        snapshotFlow { windowInfo.keyboardModifiers }.collect { keys ->
            held.note(HeldKeys.Keys(keys.isCtrlPressed || keys.isMetaPressed, keys.isAltPressed, keys.isShiftPressed))
        }
    }
    return held
}

/** Escape, or the key that opened the bar: the window's own handler does not get the keys while the bar has them. */
internal fun closesSearchAnywhere(event: KeyEvent): Boolean =
    isSearchAnywhereKey(event) || (event.type == KeyEventType.KeyDown && event.key == Key.Escape)
