package io.github.kdroidfilter.seforimapp.features.bookcontent.daf

import io.github.kdroidfilter.seforimapp.features.pdf.PdfOutlineEntry
import io.github.kdroidfilter.seforimapp.features.search.domain.reference.ReferenceParser
import io.github.kdroidfilter.seforimlibrary.core.models.TocEntry
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * Desktop's ScanSourceTest and DafScansTest on what the Android variants keep word for word: a tractate's amudim, its
 * daf ב. guessed by its bookmarks or the tractates before it, a scan's names read as tractates, and an amud's page in a
 * scan. Not the cases of a file (a document's address, which Android's classes give none of in a JVM test), nor of a
 * folder of files, here a document tree.
 */
class ScanSourceTest {
    // A table of contents from daf ב. to [lastDaf] amud b
    private fun toc(
        bookId: Long,
        lastDaf: Int,
    ): List<TocEntry> =
        (2..lastDaf).flatMap { daf ->
            listOf(".", ":").map { mark ->
                TocEntry(id = daf * 2L, bookId = bookId, text = "דף ${ReferenceParser.hebrewNumeral(daf)}$mark", level = 0)
            }
        }

    @Test
    fun `a tractate's amudim are counted by its table of contents`() {
        assertEquals(126, amudCount(toc(1, 64)), "2a to 64b")
        assertNull(amudCount(listOf(TocEntry(id = 1, bookId = 1, text = "הקדמה", level = 0))))
    }

    @Test
    fun `in a file of several, a tractate begins after the amudim of those named before it`() {
        val amuds = mapOf("עבודה זרה" to 151, "הוריות" to 27)

        assertEquals(0, firstByName("עבודה זרה", listOf("עבודה זרה", "הוריות"), amuds::get))
        assertEquals(151, firstByName("הוריות", listOf("עבודה זרה", "הוריות"), amuds::get))
        assertNull(firstByName("הוריות", listOf("שבועות", "הוריות"), amuds::get), "a tractate before it not known")
        assertNull(firstByName("מכות", listOf("עבודה זרה", "הוריות"), amuds::get))
        val set = mapOf("עבודה זרה" to 2)
        assertEquals(153, firstByName("הוריות", listOf("עבודה זרה", "הוריות"), amuds::get, set::get), "from the page set before it")
    }

    @Test
    fun `the bookmarks give a tractate's daf ב, under the tractate's own or anywhere in a file of it alone`() {
        val joined =
            listOf(
                PdfOutlineEntry("שער", 0),
                PdfOutlineEntry("מסכת עבודה זרה", 2, listOf(PdfOutlineEntry("ב.", 4), PdfOutlineEntry("ב:", 5))),
                PdfOutlineEntry("מסכת הוריות", 160),
            )
        assertEquals(4, firstByBookmarks("עבודה זרה", joined, alone = false))
        assertEquals(160, firstByBookmarks("הוריות", joined, alone = false), "the tractate's own bookmark, with none under it")
        assertNull(firstByBookmarks("שבועות", joined, alone = false))

        val alone = listOf(PdfOutlineEntry("שער", 0), PdfOutlineEntry("הקדמה", 1), PdfOutlineEntry("דף ב עמוד א", 3))
        assertEquals(3, firstByBookmarks("ברכות", alone, alone = true))
        assertNull(firstByBookmarks("ברכות", alone, alone = false))
    }

    @Test
    fun `a scan's name is read as the tractates it holds`() {
        val tractates = listOf("ברכות", "מכות", "בבא קמא", "בבא מציעא", "עבודה זרה", "הוריות", "עירובין")

        assertEquals(ScanFit.EXACT, ScanNames.fit("03 ברכות.pdf", "ברכות", tractates))
        assertEquals(ScanFit.ALONE, ScanNames.fit("ברכות מורחב.pdf", "ברכות", tractates))
        assertEquals(ScanFit.JOINED, ScanNames.fit("18 - עבודה זרה הוריות.pdf", "הוריות", tractates))
        assertNull(ScanNames.fit("מכות.pdf", "ברכות", tractates), "ברכות is not found in מכות")
        assertNull(ScanNames.fit("בבא מציעא.pdf", "בבא קמא", tractates))
        assertEquals(ScanFit.ALONE, ScanNames.fit("ערובין.pdf", "עירובין", tractates), "found with yod and vav left aside")
        assertEquals(listOf("עבודה זרה", "הוריות"), ScanNames.tractatesIn("18 - עבודה זרה הוריות.pdf", tractates))
    }

    @Test
    fun `an amud's page in a scan, whose first page is 2a`() {
        assertEquals(0, scanPageOf("2a"))
        assertEquals(1, scanPageOf("2b"))
        assertEquals(67, scanPageOf("35b"))
        assertNull(scanPageOf("1b"))
        assertEquals("35b", amudOfScanPage(67))
        assertEquals("2a", amudOfScanPage(0))
    }
}
