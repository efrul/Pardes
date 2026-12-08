package io.github.kdroidfilter.seforimapp.core.presentation.tabs

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import io.github.kdroidfilter.seforimapp.core.presentation.window.TabKeyAction
import io.github.kdroidfilter.seforimapp.core.presentation.window.tabKeyAction

// Pardes (request 95 of docs/DESKTOP_STAGE3_PLAN.md): the keys of the tabs' list of Ctrl+Tab (TabSwitcher.kt), kept
// apart from it, which Pardes for Android compiles as they are, in a list of its own.

/**
 * The tab marked after a key, [mark] before it (null: no list): while Ctrl or Cmd is [held], the one a press of Tab
 * marks ([next]), else the one marked still; with neither held, none: the Ctrl let go, or whatever comes after one that
 * was missed.
 */
internal fun tabSwitcherMark(
    mark: Int?,
    held: Boolean,
    next: Int?,
): Int? = if (held) next ?: mark else null

/**
 * What a key does to the tabs' list: the tab it leaves marked ([mark], null: no list), the one it selects ([select]),
 * and whether it is taken ([taken]).
 */
internal class TabSwitcherStep(
    val mark: Int?,
    val select: Int?,
    val taken: Boolean,
)

/**
 * A key [event] of a window's tabs' list, [mark] the tab marked before it, in a strip of [count] tabs, [selected] the
 * one selected, read right to left when [rtl]: Ctrl+Tab marks the next tab (Shift: the one before), from the one marked
 * or the selected one, and is taken; while the list is shown, Down marks the row under the one marked and Up the row
 * above it, round the list as Tab goes (request 107 of docs/DESKTOP_STAGE3_PLAN.md); the Ctrl let go selects the tab
 * marked; Escape lets the list go, taken too.
 */
internal fun tabSwitcherStep(
    event: KeyEvent,
    rtl: Boolean,
    mark: Int?,
    selected: Int,
    count: Int,
): TabSwitcherStep {
    val held = event.isCtrlPressed || event.isMetaPressed
    val down = event.type == KeyEventType.KeyDown
    if (mark != null && down && event.key == Key.Escape) return TabSwitcherStep(mark = null, select = null, taken = true)
    val pressed = down && held && !event.isAltPressed
    val tab = pressed && event.key == Key.Tab
    // While the list is shown, an arrow's way: the rows are listed in the order Tab goes through them
    val back = if (tab) event.isShiftPressed else ARROW_BACK[event.key]?.takeIf { pressed && mark != null }
    val from = mark ?: selected
    val next = back?.let { (tabKeyAction(Key.Tab, it, from, count, rtl) as? TabKeyAction.Select)?.index }
    val after = tabSwitcherMark(mark, held, next)
    val select = mark?.takeIf { after == null && it in 0 until count }
    return TabSwitcherStep(after, select, back != null)
}

// Whether each arrow marks the row above the one marked (back) or the row under it
private val ARROW_BACK = mapOf(Key.DirectionUp to true, Key.DirectionDown to false)
