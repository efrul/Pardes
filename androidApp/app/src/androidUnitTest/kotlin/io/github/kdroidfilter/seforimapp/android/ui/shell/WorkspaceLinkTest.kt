package io.github.kdroidfilter.seforimapp.android.ui.shell

import io.github.kdroidfilter.seforimapp.android.ui.Destination
import io.github.kdroidfilter.seforimapp.features.pdf.myBookId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

// Port of Pardes desktop's core/deeplink/DesktopLinkTest.kt (1da53fc2), its cases of the link's form, over Android's tab
// links: the same links as desktop's, so that one copied on the computer opens on the phone. The cases of where a tab
// stands and of the library's books test the app's view models, not the form.
class WorkspaceLinkTest {
    private fun book(
        id: Long,
        line: Long? = null,
    ): String? = Destination.Book(bookId = id, lineId = line).toShareLink()

    private fun search(query: String): String? = Destination.Search(query).toShareLink()

    // What a link says of its tabs
    private fun List<Destination>.places() =
        map {
            when (it) {
                is Destination.Book -> "book ${it.bookId} line ${it.lineId}"
                is Destination.Search -> "search ${it.query}"
                else -> it::class.simpleName.orEmpty()
            }
        }

    @Test
    fun `a workspace's link names it and lists its tabs as their own links, and reads back`() {
        val link = workspaceShareLink("D2", listOf(book(12, 345), book(7), search("a b&c=d/e")), selected = 2)

        assertEquals("zayit://desktop/D2?t=book/12/line/345&t=book/7&t=search/a+b%26c%3Dd%2Fe&s=2", link)
        val read = parseWorkspaceLink(link.orEmpty())
        assertEquals("D2", read?.name)
        assertEquals(listOf("book 12 line 345", "book 7 line null", "search a b&c=d/e"), read?.tabs?.places())
        assertEquals(2, read?.selected)
    }

    @Test
    fun `a Hebrew name and Hebrew words read back as they were`() {
        val link = workspaceShareLink("עיון א׳", listOf(search("שור שנגח את הפרה"), book(3)))

        val read = parseWorkspaceLink(link.orEmpty())
        assertEquals("עיון א׳", read?.name)
        assertEquals(listOf("search שור שנגח את הפרה", "book 3 line null"), read?.tabs?.places())
        assertEquals(0, read?.selected)
    }

    @Test
    fun `tabs with no link of their own are left out, and the tab shown is still the one shown`() {
        val tabs = listOf(Destination.Home.toShareLink(), book(3), Destination.History.toShareLink(), book(5, 9), book(-1))

        assertEquals("zayit://desktop/D?t=book/3&t=book/5/line/9&s=1", workspaceShareLink("D", tabs, selected = 3))
        // The Home shown: the link opens on its first tab
        assertEquals("zayit://desktop/D?t=book/3&t=book/5/line/9", workspaceShareLink("D", tabs, selected = 0))
        assertNull(workspaceShareLink("D", listOf(Destination.Home.toShareLink(), book(-1))))
    }

    // Android's own case: a PDF book's tab is a book's, by an id of its own, and has no link (Pardes desktop a57b46c3)
    @Test
    fun `a PDF book's tab has no link, its file being on this device`() {
        assertNull(book(myBookId(1)))
        assertEquals("zayit://desktop/D?t=book/3", workspaceShareLink("D", listOf(book(myBookId(1), 5), book(3))))
    }

    @Test
    fun `a link carries no more than its first forty tabs, and reads no more`() {
        val many = (1L..45L).map { book(it) }

        val link = workspaceShareLink("D", many, selected = 44).orEmpty()
        assertEquals((1L..40L).map { "book $it line null" }, parseWorkspaceLink(link)?.tabs?.places())
        // The tab shown is past them
        assertEquals(0, parseWorkspaceLink(link)?.selected)

        val written = "zayit://desktop/D?" + (1..45).joinToString("&") { "t=book/$it" }
        assertEquals(MAX_LINKED_TABS, parseWorkspaceLink(written)?.tabs?.size)
    }

    @Test
    fun `what is no workspace's link reads as none, and a careless one is read as far as it goes`() {
        assertNull(parseWorkspaceLink("zayit://book/5"))
        assertNull(parseWorkspaceLink("desktop/D?t=book/5"))
        assertNull(parseWorkspaceLink("zayit://desktop/D"))
        assertNull(parseWorkspaceLink("zayit://desktop/D?t=nothing/5&t=book/x"))
        assertNull(parseWorkspaceLink("שור שנגח"))

        val careless = parseWorkspaceLink("zayit://desktop/a+very+long+name?x=1&t=book/5&t=nothing&s=9")
        assertEquals("a very l", careless?.name)
        assertEquals(listOf("book 5 line null"), careless?.tabs?.places())
        assertEquals(0, careless?.selected)
        assertEquals("", parseWorkspaceLink("zayit://desktop/?t=book/5")?.name)
    }
}
