package io.github.kdroidfilter.seforimapp.features.pdf

import io.github.kdroidfilter.seforimapp.features.bookcontent.usecases.buildTocFilter
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * A PDF book's bookmarks as the contents pane shows them ([pdfOutlineToc]), and searched as a book's contents are, kept
 * apart from [PdfOutlineTest], whose bookmarks PDFium reads, so that Pardes for Android runs them as they are.
 */
class PdfOutlineTocTest {
    @Test
    fun `the bookmarks as contents, counted in the book's order, and the entry read at each page`() {
        val toc =
            pdfOutlineToc(
                bookId = 7,
                outline =
                    listOf(
                        PdfOutlineEntry("א", 0, listOf(PdfOutlineEntry("א1", 1), PdfOutlineEntry("", 3))),
                        PdfOutlineEntry("ב", 3, listOf(PdfOutlineEntry("ב1", null, listOf(PdfOutlineEntry("ב1א", 5))))),
                    ),
            ) { page -> "עמוד ${page?.plus(1)}" }

        assertEquals(listOf(1L, 4L), toc.roots.map { it.id })
        assertEquals(listOf("א1", "עמוד 4"), toc.children[1]?.map { it.text })
        assertEquals(listOf(false, true), toc.children[1]?.map { it.isLastChild })
        assertEquals(listOf(true, true), toc.roots.map { it.hasChildren })
        assertEquals(1, toc.children[4]?.single()?.level)
        assertEquals(setOf(5L, 4L), toc.pathTo(6))
        assertEquals(setOf(5L, 6L), toc.below(4))
        assertNull(toc.pageOf(5))
        // Page 3 is where both "עמוד 4" (id 3) and "ב" (id 4) start: the later one in the book is read there
        assertEquals(listOf(1L, 2L, 2L, 4L, 4L, 6L, 6L), (0..6).map { toc.entryAt(it) })
    }

    @Test
    fun `the contents searched as a book's, a bookmark by its words and a page by its number`() {
        val toc =
            pdfOutlineToc(
                bookId = 7,
                outline =
                    listOf(
                        PdfOutlineEntry("פרק ראשון", 0, listOf(PdfOutlineEntry("סימן א", 1), PdfOutlineEntry("סימן ב", 2))),
                        PdfOutlineEntry("פרק שני", 3, listOf(PdfOutlineEntry("סימן ג", 4))),
                    ),
            ) { page -> "עמוד ${page?.plus(1)}" }

        assertEquals(listOf("פרק ראשון", "סימן א", "סימן ב", "פרק שני", "סימן ג"), toc.entries.map { it.text })
        val found = buildTocFilter(toc.entries, "סימן ב")
        assertEquals(listOf(3L), found.matchIds)
        assertEquals(listOf(3L), found.roots.map { it.id }, "a lone chapter above it left out, as Zayit's search leaves it")
        assertEquals(2, found.bestMatchId?.let(toc::pageOf))

        val pages = pdfOutlineToc(7, List(130) { page -> PdfOutlineEntry("עמוד ${page + 1}", page) }) { "" }
        val twelve = buildTocFilter(pages.entries, "12")
        assertEquals(11, twelve.bestMatchId?.let(pages::pageOf), "the page whose number is the one typed, before 120 to 129")
        assertEquals(11, twelve.matchIds.size)
    }
}
