package io.github.kdroidfilter.seforimapp.features.sefaria

import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * A source of a topic or a person read in place (the user's approval of 2026-12-04, docs/DESKTOP_STAGE3_PLAN.md ›
 * 103–110): a click shows it below the list, the arrows the next or the one before, and Enter, a second click on it or
 * Ctrl+click opens it in a new tab.
 */
@OptIn(InternalComposeUiApi::class)
class SourcePeekTest {
    private val sources = (1..3).map { PeekSource(bookId = 7, lineId = it.toLong(), lineIndex = it, book = "ברכות", place = "ב.") }
    private val opened = mutableListOf<PeekSource>()
    private val peek = SourcePeek { opened += it }.apply { list(sources) }

    @Test
    fun `a click shows a source, a second one on it opens it, unless it comes after the double click's time`() {
        peek.click(sources[1], newTab = false, time = 1_000, doubleClick = 500)
        assertEquals(sources[1], peek.shown)
        assertTrue(opened.isEmpty(), "shown, not opened")
        peek.click(sources[1], newTab = false, time = 2_000, doubleClick = 500)
        assertTrue(opened.isEmpty(), "a click on it long after: still shown")
        peek.click(sources[1], newTab = false, time = 2_300, doubleClick = 500)
        assertEquals(listOf(sources[1]), opened, "a double click opens it")
        // A quick click on another source shows that one: it is no double click
        peek.click(sources[2], newTab = false, time = 2_400, doubleClick = 500)
        assertEquals(sources[2], peek.shown)
        assertEquals(1, opened.size)
    }

    @Test
    fun `a second press where a click showed a source opens it, though its row moved from under the pointer`() {
        val at = Offset(100f, 400f)
        assertFalse(peek.press(at, time = 1_000, doubleClick = 500, slop = 8f), "a first press is the row's")
        peek.click(sources[1], newTab = false, time = 1_100, doubleClick = 500)
        assertTrue(peek.press(at + Offset(3f, 2f), time = 1_300, doubleClick = 500, slop = 8f), "the second, over the peek now")
        assertEquals(listOf(sources[1]), opened)
        // Too late, too far, or after a click that opened rather than showed: the press is the list's
        peek.press(at, time = 2_000, doubleClick = 500, slop = 8f)
        peek.click(sources[2], newTab = false, time = 2_100, doubleClick = 500)
        assertFalse(peek.press(at, time = 2_700, doubleClick = 500, slop = 8f), "too late")
        peek.click(sources[0], newTab = false, time = 2_800, doubleClick = 500)
        assertFalse(peek.press(at + Offset(0f, 40f), time = 2_900, doubleClick = 500, slop = 8f), "too far")
        peek.click(sources[1], newTab = true, time = 3_000, doubleClick = 500)
        assertFalse(peek.press(at + Offset(0f, 40f), time = 3_100, doubleClick = 500, slop = 8f), "after Ctrl+click")
        assertEquals(listOf(sources[1], sources[1]), opened)
        assertEquals(sources[0], peek.shown)
    }

    @Test
    fun `Ctrl+click opens a source in a new tab, as a click did before, and shows nothing`() {
        peek.click(sources[0], newTab = true, time = 1_000, doubleClick = 500)
        assertEquals(listOf(sources[0]), opened)
        assertNull(peek.shown)
    }

    @Test
    fun `the arrows go through the list's sources in its order, and stop at its ends`() {
        assertTrue(peek.onKey(press(Key.DirectionDown)), "none shown: the first")
        assertEquals(sources[0], peek.shown)
        assertTrue(peek.onKey(press(Key.DirectionDown)))
        assertTrue(peek.onKey(press(Key.DirectionDown)))
        assertEquals(sources[2], peek.shown)
        assertFalse(peek.onKey(press(Key.DirectionDown)), "past the last: the key is left to others")
        assertEquals(sources[2], peek.shown, "the last kept")
        assertTrue(peek.onKey(press(Key.DirectionUp)))
        assertEquals(sources[1], peek.shown)
        assertFalse(peek.onKey(KeyEvent(Key.DirectionUp, KeyEventType.KeyUp)), "a key let go does nothing")
        assertEquals(sources[1], peek.shown)
    }

    @Test
    fun `Enter opens the source shown and Escape closes it`() {
        assertFalse(peek.onKey(press(Key.Enter)), "nothing shown, nothing opened")
        peek.click(sources[2], newTab = false, time = 1_000, doubleClick = 500)
        assertTrue(peek.onKey(press(Key.Enter)))
        assertEquals(listOf(sources[2]), opened)
        assertTrue(peek.onKey(press(Key.Escape)))
        assertNull(peek.shown)
        assertFalse(peek.onKey(press(Key.Escape)), "nothing more to close")
    }

    @Test
    fun `a line of the library is named as its list names it, its book apart from its place`() {
        val line = SefariaLine(id = 5, bookId = 7, lineIndex = 12, heRef = "ברכות ב., ג", content = "", bookTitle = "ברכות")
        assertEquals(PeekSource(bookId = 7, lineId = 5, lineIndex = 12, book = "ברכות", place = "ב., ג"), line.peekSource())
    }

    private fun press(key: Key) = KeyEvent(key, KeyEventType.KeyDown)
}
