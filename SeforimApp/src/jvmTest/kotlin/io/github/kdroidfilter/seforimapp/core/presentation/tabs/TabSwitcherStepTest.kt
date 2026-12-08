package io.github.kdroidfilter.seforimapp.core.presentation.tabs

import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The arrows in the tabs' list of Ctrl+Tab: while the list is shown, they mark the next row or the one before (request
 * 107 of stage 3). Desktop's alone: its key events are built with desktop's constructor, which Android's tests lack
 * (Android runs [TabSwitcherTest] as it is).
 */
@OptIn(InternalComposeUiApi::class)
class TabSwitcherStepTest {
    @Test
    fun `while the list is shown, Down marks the next row and Up the one before, round the list`() {
        val down = tabSwitcherStep(press(Key.DirectionDown), rtl = false, mark = 1, selected = 0, count = 4)
        assertEquals(2, down.mark, "Down")
        assertTrue(down.taken, "taken, the reader does not step through its lines too")
        assertNull(down.select, "nothing selected while Ctrl is held")
        assertEquals(0, tabSwitcherStep(press(Key.DirectionUp), rtl = false, mark = 1, selected = 0, count = 4).mark, "Up")
        assertEquals(0, tabSwitcherStep(press(Key.DirectionDown), rtl = false, mark = 3, selected = 0, count = 4).mark, "the last row")
        assertEquals(3, tabSwitcherStep(press(Key.DirectionUp), rtl = false, mark = 0, selected = 0, count = 4).mark, "the first row")
        // Read from the right, the rows go from the strip's right end: the next row is the tab on the left
        assertEquals(1, tabSwitcherStep(press(Key.DirectionDown), rtl = true, mark = 2, selected = 3, count = 4).mark, "right to left")
    }

    @Test
    fun `the arrows are the page's with no list shown, and without Ctrl`() {
        val noList = tabSwitcherStep(press(Key.DirectionDown), rtl = false, mark = null, selected = 0, count = 4)
        assertNull(noList.mark, "no list")
        assertFalse(noList.taken, "Ctrl+Down with no list")
        val noCtrl = tabSwitcherStep(press(Key.DirectionDown, ctrl = false), rtl = false, mark = 1, selected = 0, count = 4)
        assertFalse(noCtrl.taken, "Down alone")
        assertEquals(1, noCtrl.select, "a let go that was missed: the tab marked is selected")
    }

    // A key pressed, with Ctrl held unless [ctrl] is false
    private fun press(
        key: Key,
        ctrl: Boolean = true,
    ) = KeyEvent(key, KeyEventType.KeyDown, isCtrlPressed = ctrl)
}
