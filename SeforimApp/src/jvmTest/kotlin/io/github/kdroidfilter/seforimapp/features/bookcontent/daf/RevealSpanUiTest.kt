package io.github.kdroidfilter.seforimapp.features.bookcontent.daf

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * A segment or a comment of the daf brought into view by the least scroll ([revealSpan]): the next one below the view
 * comes in at the view's bottom, its end there, not at the view's top (request 80 of docs/DESKTOP_STAGE3_PLAN.md: "הקטע
 * הבא עדיין נכנס בראש התצוגה. המפה של צורת הדף יודעת איפה קטע מתחיל, אבל לא איפה הוא נגמר"). And the rest of the one
 * read, where the view cuts it, shown before the arrows step on ([showRestOfSpan], request 112).
 */
@OptIn(ExperimentalTestApi::class)
class RevealSpanUiTest {
    @Test
    fun `a span below the view comes in at its bottom, one above or taller than the view at its top`() =
        runComposeUiTest {
            val listState = LazyListState()
            // The span asked for: its start and its end, each an item and the pixels down it
            var span by mutableStateOf<Pair<Pair<Int, Float>, Pair<Int, Float>>?>(null)
            setContent {
                // Amudim 500 high in a view 200 high
                Box(Modifier.height(200.dp)) {
                    LazyColumn(state = listState) {
                        items(10) { Box(Modifier.fillMaxWidth().height(500.dp)) }
                    }
                }
                LaunchedEffect(span) { span?.let { (start, end) -> listState.revealSpan(start, end, MARGIN) } }
            }
            waitForIdle()
            val view = listState.layoutInfo.viewportEndOffset.toFloat()

            fun reveal(
                start: Pair<Int, Float>,
                end: Pair<Int, Float>,
            ) {
                span = start to end
                waitForIdle()
            }

            fun at(
                item: Int,
                y: Float,
            ): Float =
                listState.layoutInfo.visibleItemsInfo
                    .first { it.index == item }
                    .let { it.offset + minOf(y, it.size.toFloat()) }

            fun assertNear(
                expected: Float,
                actual: Float,
                message: String,
            ) = assertTrue(abs(expected - actual) <= 1f, "$message: $actual, not $expected")

            // In view: not scrolled
            reveal(0 to view * 0.2f, 0 to view * 0.6f)
            assertEquals(0, listState.firstVisibleItemScrollOffset, "a span in view is not scrolled to")
            // Partly below: its end at the view's bottom, the list a little on, not a view
            reveal(0 to view * 0.7f, 0 to view * 1.2f)
            assertNear(view - MARGIN, at(0, view * 1.2f), "its end at the view's bottom")
            // Far below: its end at the view's bottom too, its start in view above it
            reveal(2 to view * 0.1f, 2 to view * 0.5f)
            assertNear(view - MARGIN, at(2, view * 0.5f), "the next span's end at the view's bottom")
            assertTrue(at(2, view * 0.1f) >= MARGIN, "and its start in view")
            // Taller than the view: its start at the view's top
            reveal(4 to view * 0.5f, 4 to view * 2f)
            assertNear(MARGIN, at(4, view * 0.5f), "a span taller than the view at its top")
            // Above: at the view's top
            reveal(1 to view * 0.3f, 1 to view * 0.5f)
            assertNear(MARGIN, at(1, view * 0.3f), "a span above the view at its top")
            // Going on into the next item: its end, there, at the view's bottom
            reveal(5 to view * 2.2f, 6 to view * 0.3f)
            assertNear(view - MARGIN, at(6, view * 0.3f), "a span ending in the next item")
            // To its item's end
            reveal(7 to view * 2.3f, 7 to Float.MAX_VALUE)
            assertNear(view - MARGIN, at(7, Float.MAX_VALUE), "a span to its item's end")
        }

    @Test
    fun `the rest of a span the view cuts is shown a page at a time before the arrows step on`() =
        runComposeUiTest {
            val listState = LazyListState()
            // The span asked about and the way, asked again with each count; and whether the list scrolled for it
            var asked by mutableIntStateOf(0)
            var ask: Triple<Pair<Int, Float>, Pair<Int, Float>, Boolean>? = null
            var scrolled: Boolean? = null
            setContent {
                // Amudim 500 high in a view 200 high
                Box(Modifier.height(200.dp)) {
                    LazyColumn(state = listState) {
                        items(10) { Box(Modifier.fillMaxWidth().height(500.dp)) }
                    }
                }
                LaunchedEffect(asked) {
                    val (start, end, forward) = ask ?: return@LaunchedEffect
                    val page = listState.layoutInfo.viewportEndOffset * PAGE
                    scrolled = listState.showRestOfSpan(start, end, forward, page, MARGIN)
                }
            }
            waitForIdle()
            val view = listState.layoutInfo.viewportEndOffset.toFloat()
            val item =
                listState.layoutInfo.visibleItemsInfo
                    .first()
                    .size
                    .toFloat()

            // Where the view's top is down the whole list, and a place there as an item and the pixels down it
            fun position(): Float = listState.firstVisibleItemIndex * item + listState.firstVisibleItemScrollOffset

            fun place(at: Float): Pair<Int, Float> = (at / item).toInt() to at % item

            fun showRest(
                start: Float,
                end: Float,
                forward: Boolean = true,
            ): Boolean {
                ask = Triple(place(start), place(end), forward)
                scrolled = null
                asked++
                waitForIdle()
                return assertNotNull(scrolled, "the list was asked")
            }

            fun assertNear(
                expected: Float,
                actual: Float,
                message: String,
            ) = assertTrue(abs(expected - actual) <= 1f, "$message: $actual, not $expected")

            // In view: nothing to show, the arrows step on
            assertFalse(showRest(view * 0.2f, view * 0.6f), "a span in view has no rest")
            assertEquals(0f, position(), "and is not scrolled to")
            // Its end below the view: on to it, at the view's bottom; then the arrows step on
            assertTrue(showRest(view * 0.7f, view * 1.2f), "a span cut at the view's bottom")
            assertNear(view * 1.2f - view + MARGIN, position(), "its end at the view's bottom")
            assertFalse(showRest(view * 0.7f, view * 1.2f), "shown whole, the arrows step on")
            // Longer than a page, going on into the next item: a page at a time until its end is at the view's bottom
            val from = position()
            val start = from + view * 0.5f
            val end = start + view * 2.5f
            assertTrue(showRest(start, end), "a long span's first page")
            assertNear(from + view * PAGE, position(), "a page on")
            assertTrue(showRest(start, end), "its start above the view, its end still below")
            assertNear(from + 2 * view * PAGE, position(), "another page on")
            assertTrue(showRest(start, end), "its last part")
            assertNear(end - view + MARGIN, position(), "its end at the view's bottom")
            assertFalse(showRest(start, end), "then the arrows step on")
            // Going back: toward its start, a page at a time, until its start is at the view's top
            val back = position()
            assertTrue(showRest(start, end, forward = false), "back through it")
            assertNear(back - view * PAGE, position(), "a page back")
            assertTrue(showRest(start, end, forward = false), "back to its start")
            assertNear(start - MARGIN, position(), "its start at the view's top")
            assertFalse(showRest(start, end, forward = false), "then the arrows step back")
            // Out of the view, below it or above it: the arrows step on
            val now = position()
            assertFalse(showRest(now + view * 1.5f, now + view * 2f), "a span below the view")
            assertFalse(showRest(0f, now - view * 0.5f, forward = false), "a span above the view")
            assertEquals(now, position(), "neither is scrolled to")
            // At the list's end: no more to show, the arrows step on
            var steps = 0
            while (showRest(position() + view * 0.5f, item * 10 - 1f) && steps < 40) steps++
            assertFalse(listState.canScrollForward, "the list at its end")
        }

    private companion object {
        const val MARGIN = 10f
        const val PAGE = 0.9f
    }
}
