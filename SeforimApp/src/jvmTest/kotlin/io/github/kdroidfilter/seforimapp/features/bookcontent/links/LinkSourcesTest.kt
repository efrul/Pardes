package io.github.kdroidfilter.seforimapp.features.bookcontent.links

import io.github.kdroidfilter.seforim.tabs.TabItem
import io.github.kdroidfilter.seforim.tabs.TabsDestination
import io.github.kdroidfilter.seforim.tabs.TabsState
import io.github.kdroidfilter.seforimapp.features.sefaria.PeekSource
import io.github.kdroidfilter.seforimlibrary.core.models.Book
import io.github.kdroidfilter.seforimlibrary.core.models.Line
import io.github.kdroidfilter.seforimlibrary.dao.repository.SeforimRepository
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * A link of the texts followed in the link pane of the tab it was clicked in, a book's or a search's, and in a new tab
 * with Ctrl (⌘) held, or from another tab (request 114 of docs/DESKTOP_STAGE3_PLAN.md: "לחיצה על קישורים מתוך הטקסט כמו
 * פסוקים או גמרות ייפתחו בחלונית צד, גם בספר וגם מתוך תוצואת חיפוש, ורק עם קונטרול ולחציה יפתחו בכרטיסיה חדשה").
 */
class LinkSourcesTest {
    private fun tabs(
        vararg destinations: TabsDestination,
        selected: Int = 0,
    ) = TabsState(destinations.mapIndexed { i, destination -> TabItem(i, destination = destination) }, selected)

    @Test
    fun `a link is read in the pane of the tab selected, a book's or a search's, and with Ctrl in a new tab`() {
        val book = TabsDestination.BookContent(bookId = 1, tabId = "book")
        val search = TabsDestination.Search(searchQuery = "שבת", tabId = "search")
        val notes = TabsDestination.Notes(tabId = "notes")
        assertEquals("book", linkPaneTab(tabs(book, search), newTab = false))
        assertEquals("search", linkPaneTab(tabs(book, search, selected = 1), newTab = false))
        assertNull(linkPaneTab(tabs(book, search), newTab = true), "Ctrl held: a new tab")
        assertNull(linkPaneTab(tabs(book, notes, selected = 1), newTab = false), "a tab with no reader's panes: a new tab")
        assertNull(linkPaneTab(tabs(), newTab = false), "no tab")
    }

    @Test
    fun `each tab reads its own source, named by its book and place, until its pane is closed`() =
        runBlocking {
            val repository =
                mockk<SeforimRepository> {
                    coEvery { getLine(7) } returns Line(id = 7, bookId = 2, lineIndex = 30, content = "", heRef = "בראשית א, ה")
                    coEvery { getLine(8) } returns null
                    coEvery { getBookCore(2) } returns Book(id = 2, categoryId = 1, sourceId = 1, title = "בראשית")
                }
            val links = LinkSources(repository)
            assertNull(links.of("a"), "none until a link is clicked")
            assertTrue(links.show("a", 7))
            assertEquals(PeekSource(bookId = 2, lineId = 7, lineIndex = 30, book = "בראשית", place = "א, ה"), links.of("a"))
            assertNull(links.of("b"), "another tab's pane reads nothing")
            assertFalse(links.show("b", 8), "a line the library has not")
            assertNull(links.of("b"))
            links.close("a")
            assertNull(links.of("a"))
        }
}
