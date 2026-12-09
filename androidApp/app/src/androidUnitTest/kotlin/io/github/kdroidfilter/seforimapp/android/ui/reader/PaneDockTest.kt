package io.github.kdroidfilter.seforimapp.android.ui.reader

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import io.github.kdroidfilter.seforimapp.features.bookcontent.ui.panes.commentatorPaneId
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

// A tablet's docking of the reader's panes (PaneDock.kt), by Pardes desktop's rules (request ב): where the panes are at
// first, where a drop puts one, which band owns the corners, and how a saved layout reads. The area is 1100 by 600 dp,
// a 1280 by 800 tablet's room between the rails with its navigation columns closed.
class PaneDockTest {
    private val rashi = commentatorPaneId("רש\"י")
    private val opened = listOf(PaneIds.TARGUM, PaneIds.TOPICS, PaneIds.SOURCES, PaneIds.COMMENTS)

    private fun PaneDock.laidOut(shown: List<String> = opened) = arrange(shown, PaneSizes(), fit = 1f, width = WIDTH, height = HEIGHT)

    private fun assertNear(
        expected: Rect,
        actual: Rect?,
    ) {
        assertNotNull(actual)
        assertEquals(expected.left, actual.left, 0.01f)
        assertEquals(expected.top, actual.top, 0.01f)
        assertEquals(expected.right, actual.right, 0.01f)
        assertEquals(expected.bottom, actual.bottom, 0.01f)
    }

    @Test
    fun `at first the panes are where a tablet always had them, columns left of the text and a row under both`() {
        val laid = PaneDock().laidOut()

        // The targumim at the rail, the topics beside the text, each with its handle (8 dp) toward the text
        assertNear(Rect(0f, 0f, 300f, 338f), laid.panes[PaneIds.TARGUM])
        assertNear(Rect(308f, 0f, 628f, 338f), laid.panes[PaneIds.TOPICS])
        assertNear(Rect(636f, 0f, 1100f, 338f), laid.text)
        // The sources at the row's start (the right), the commentaries after them, twice as wide, under the whole width
        assertNear(Rect(736f, 348f, 1100f, 600f), laid.panes[PaneIds.SOURCES])
        assertNear(Rect(0f, 348f, 728f, 600f), laid.panes[PaneIds.COMMENTS])
    }

    @Test
    fun `a commentator taken out by its button opens beside the text, on its left`() {
        val laid = PaneDock().laidOut(opened + rashi)

        val pane = assertNotNull(laid.panes[rashi])
        assertEquals(laid.panes.getValue(PaneIds.TOPICS).right + 8f, pane.left, 0.01f)
        assertEquals(laid.text.left - 8f, pane.right, 0.01f)
    }

    @Test
    fun `a pane dropped on the left rail runs the full height, and the row under the text gets shorter`() {
        val shown = listOf(PaneIds.TARGUM, PaneIds.REFERENCES, PaneIds.SOURCES, PaneIds.COMMENTS)
        val start = PaneDock()
        val to = start.dropTarget(start.laidOut(shown), PaneIds.REFERENCES, DropZone.LeftEdge, Offset(-20f, 300f))
        assertEquals(PaneDrop(PaneSide.Left, outer = true, index = 0), to)

        val dock = start.moved(PaneIds.REFERENCES, assertNotNull(to))
        val laid = dock.laidOut(shown)
        assertNear(Rect(0f, 0f, 400f, 600f), laid.panes[PaneIds.REFERENCES])
        assertEquals(408f, laid.panes.getValue(PaneIds.COMMENTS).left, 0.01f)
        assertEquals(716f, laid.text.left, 0.01f)
    }

    @Test
    fun `where two outer bands meet, the corner is the one dropped into last`() {
        val shown = listOf(PaneIds.TARGUM, PaneIds.REFERENCES, PaneIds.SOURCES, PaneIds.COMMENTS)
        val left = PaneDock().moved(PaneIds.REFERENCES, PaneDrop(PaneSide.Left, outer = true, index = 0))
        val to = left.dropTarget(left.laidOut(shown), PaneIds.COMMENTS, DropZone.Crumbs, Offset(500f, 620f))
        assertEquals(PaneDrop(PaneSide.Bottom, outer = true, index = 0), to)

        val bottom = left.moved(PaneIds.COMMENTS, assertNotNull(to))
        assertEquals(listOf(PaneSide.Bottom, PaneSide.Left), bottom.outerOrder)
        val under = bottom.laidOut(shown)
        assertNear(Rect(0f, 420f, 1100f, 600f), under.panes[PaneIds.COMMENTS])
        assertEquals(410f, under.panes.getValue(PaneIds.REFERENCES).bottom, 0.01f)
        // The row under the text takes its share of the height left above the commentaries, 410 dp, not of the whole
        assertNear(Rect(408f, 410f - 0.42f * 410f, 1100f, 410f), under.panes[PaneIds.SOURCES])

        val again = bottom.moved(PaneIds.TARGUM, PaneDrop(PaneSide.Left, outer = true, index = 0))
        val beside = again.laidOut(shown)
        assertEquals(listOf(PaneIds.TARGUM, PaneIds.REFERENCES), again.band(PaneSide.Left, outer = true))
        assertEquals(600f, beside.panes.getValue(PaneIds.REFERENCES).bottom, 0.01f)
        assertEquals(716f, beside.panes.getValue(PaneIds.COMMENTS).left, 0.01f)
    }

    @Test
    fun `dropped on a pane, a pane goes before or after it by the half the finger is on`() {
        val dock = PaneDock()
        val laid = dock.laidOut()

        // Left of the text, before is toward the rail (the left half)
        assertEquals(PaneDrop(PaneSide.Left, false, 1), dock.dropTarget(laid, PaneIds.COMMENTS, DropZone.Dock, Offset(50f, 100f)))
        assertEquals(PaneDrop(PaneSide.Left, false, 2), dock.dropTarget(laid, PaneIds.COMMENTS, DropZone.Dock, Offset(250f, 100f)))
        // Under the text, before is toward the row's start (the right half)
        assertEquals(PaneDrop(PaneSide.Bottom, false, 0), dock.dropTarget(laid, PaneIds.TOPICS, DropZone.Dock, Offset(1000f, 500f)))
        assertEquals(PaneDrop(PaneSide.Bottom, false, 1), dock.dropTarget(laid, PaneIds.TOPICS, DropZone.Dock, Offset(800f, 500f)))

        val moved = dock.moved(PaneIds.COMMENTS, PaneDrop(PaneSide.Left, false, 2))
        val expected = listOf(PaneIds.BOOK_DETAILS, PaneIds.TARGUM, PaneIds.COMMENTS, PaneIds.REFERENCES, PaneIds.TOPICS, PaneIds.RELATED)
        assertEquals(expected, moved.band(PaneSide.Left, false))
        assertEquals(listOf(PaneIds.SOURCES, PaneIds.LINK_SOURCE), moved.band(PaneSide.Bottom, false))
    }

    @Test
    fun `dropped on the text, a pane goes beside it on the side the finger is nearest, under it by the finger's place`() {
        val dock = PaneDock()
        val laid = dock.laidOut()

        assertEquals(PaneDrop(PaneSide.Left, false, 5), dock.dropTarget(laid, PaneIds.SOURCES, DropZone.Dock, Offset(650f, 150f)))
        assertEquals(PaneDrop(PaneSide.Right, false, 1), dock.dropTarget(laid, PaneIds.SOURCES, DropZone.Dock, Offset(1090f, 150f)))
        // Near its bottom, between the sources (their middle at 918) and the commentaries
        assertEquals(PaneDrop(PaneSide.Bottom, false, 1), dock.dropTarget(laid, PaneIds.TARGUM, DropZone.Dock, Offset(900f, 330f)))
    }

    @Test
    fun `nothing takes a drop off the panes, nor a commentator torn off back on the commentaries, and a pane on itself stays`() {
        val dock = PaneDock()
        val laid = dock.laidOut()

        assertNull(dock.dropTarget(laid, PaneIds.TARGUM, DropZone.None, Offset(1200f, 100f)))
        assertNull(dock.dropTarget(laid, rashi, DropZone.Dock, Offset(300f, 500f), refused = PaneIds.COMMENTS))
        val own = dock.dropTarget(laid, PaneIds.TARGUM, DropZone.Dock, Offset(150f, 100f))
        assertEquals(dock.placeOf(PaneIds.TARGUM), own)
        assertSame(dock, dock.moved(PaneIds.TARGUM, assertNotNull(own)))
    }

    @Test
    fun `the columns give way so that the text keeps its least width`() {
        val shown = listOf(PaneIds.BOOK_DETAILS, PaneIds.TARGUM, PaneIds.REFERENCES, PaneIds.TOPICS, rashi, commentatorPaneId("רמב\"ן"))
        val laid = PaneDock().laidOut(shown)

        assertEquals(160f, laid.text.width, 0.01f)
        assertTrue(laid.panes.values.all { it.width > 0f })
    }

    @Test
    fun `the columns give way so that the text keeps 42 percent of the room, the panes under the text taking none of it`() {
        // A 1280 dp tablet's room between its rails, the books and the contents open
        val room = PaneRoom(1128f, nav = 470f, navCount = 2)
        assertEquals(1128f * 0.58f / 1122f, room.fit(PaneDock(), opened, PaneSizes()), 0.0001f)

        val under = PaneDock().moved(PaneIds.TARGUM, PaneDrop(PaneSide.Bottom, false, 0))
        assertEquals(1128f * 0.58f / 814f, room.fit(under, opened, PaneSizes()), 0.0001f)
        assertEquals(1f, PaneRoom(1128f).fit(PaneDock(), opened, PaneSizes()))
    }

    @Test
    fun `a saved layout reads with every pane once, its commentators' places kept and an unknown pane dropped`() {
        val saved =
            PaneDock(
                bands =
                    listOf(
                        PaneBand(PaneSide.Bottom, panes = listOf(PaneIds.COMMENTS, "search-area", PaneIds.TARGUM)),
                        PaneBand(PaneSide.Left, panes = listOf(PaneIds.BOOK_DETAILS, PaneIds.TARGUM, PaneIds.REFERENCES, rashi)),
                        PaneBand(PaneSide.Bottom, outer = true, panes = listOf(PaneIds.SOURCES)),
                    ),
                outerOrder = listOf(PaneSide.Bottom, PaneSide.Bottom),
            )

        val read = Json.decodeFromString(PaneDock.serializer(), Json.encodeToString(PaneDock.serializer(), saved)).normalized()
        // The related book's pane, which an older layout has not, at the end of its home band, left of the text
        val left = listOf(PaneIds.BOOK_DETAILS, PaneIds.TARGUM, PaneIds.REFERENCES, rashi, PaneIds.TOPICS, PaneIds.RELATED)
        assertEquals(left, read.band(PaneSide.Left, false))
        assertEquals(listOf(PaneIds.FIND_RESULTS), read.band(PaneSide.Right, false))
        // The link pane, which an older layout has not, at the end of its home band, under the text
        assertEquals(listOf(PaneIds.COMMENTS, PaneIds.LINK_SOURCE), read.band(PaneSide.Bottom, false))
        assertEquals(listOf(PaneIds.SOURCES), read.band(PaneSide.Bottom, true))
        assertEquals(listOf(PaneSide.Bottom), read.outerOrder)
        assertEquals(PaneDock(), PaneDock().normalized())
    }

    @Test
    fun `a dock keeps the places of 24 commentators`() {
        val many = (1..30).map { commentatorPaneId("מפרש $it") }
        val read = PaneDock(bands = listOf(PaneBand(PaneSide.Right, panes = many))).normalized()

        assertEquals(many.take(MAX_PLACED_COMMENTATORS) + PaneIds.FIND_RESULTS, read.band(PaneSide.Right, false))
    }

    @Test
    fun `a handle's drag resizes its column, the row's height, or the weights of the two panes beside it`() {
        val sizes = PaneSizes()

        // On the right of the text, a drag to the left widens the column
        assertEquals(320f, sizes.resized(PaneResize.Width(PaneIds.TARGUM, -1f), -20f).width(PaneIds.TARGUM), 0.01f)
        assertEquals(520f, sizes.resized(PaneResize.Width(PaneIds.TARGUM, 1f), 900f).width(PaneIds.TARGUM), 0.01f)
        assertEquals(0.52f, sizes.resized(PaneResize.Height(false, 1f / 600f), -60f).bottom(false), 0.001f)
        assertEquals(0.8f, sizes.resized(PaneResize.Height(false, 1f / 600f), -900f).bottom(false), 0.001f)

        val weights = PaneResize.Weights(PaneIds.SOURCES, PaneIds.COMMENTS, perDp = 3f / 1092f)
        val dragged = sizes.resized(weights, 100f)
        assertEquals(3f, dragged.weight(PaneIds.SOURCES) + dragged.weight(PaneIds.COMMENTS), 0.001f)
        assertTrue(dragged.weight(PaneIds.SOURCES) < 1f)
        assertEquals(120f * 3f / 1092f, sizes.resized(weights, 1000f).weight(PaneIds.SOURCES), 0.001f)
    }

    private companion object {
        const val WIDTH = 1100f
        const val HEIGHT = 600f
    }
}
