package io.github.kdroidfilter.seforimapp.features.bookcontent.find

import io.github.kdroidfilter.seforimapp.features.bookcontent.usecases.BookFindMatches
import io.github.kdroidfilter.seforimapp.features.pdf.PdfOutlineEntry
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * A book's find in its results pane (request 55), its rows: its lines, under their contents' entries, each with its
 * piece, and a PDF book's matches under its bookmarks. Apart from FindResultsTest, which mocks the hub and the search,
 * so that Pardes for Android compiles it as it is.
 */
class FindRowsTest {
    // Lines 3, 7 and 9 of a book, matched once, twice and once
    private val matches = BookFindMatches(intArrayOf(3, 7, 9), longArrayOf(103, 107, 109), intArrayOf(0, 1, 3, 4))

    @Test
    fun `the lines found are listed once each, in reading order, with their counts`() {
        assertEquals(
            listOf(FoundLine(3, 103, 1), FoundLine(7, 107, 2), FoundLine(9, 109, 1)),
            matches.foundLines(),
        )
        assertEquals(emptyList(), BookFindMatches.Empty.foundLines())
    }

    @Test
    fun `each run of lines comes under the entry of the contents it belongs to`() {
        val lines = matches.foundLines()
        val rows = findRows(lines, mapOf(103L to "דף ב.", 107L to "דף ב.", 109L to "דף ג."))
        assertEquals(
            listOf(
                FindRow.Entry("דף ב."),
                FindRow.Found(lines[0]),
                FindRow.Found(lines[1]),
                FindRow.Entry("דף ג."),
                FindRow.Found(lines[2]),
            ),
            rows,
        )
        assertEquals(lines.map(FindRow::Found), findRows(lines, emptyMap()), "a book with no contents")
    }

    @Test
    fun `a line's piece is cut around its first match at words, nikud aside, and its start when nothing matches`() {
        val text = "אמר רבי יוחנן " + "מילה ".repeat(40) + "בָּרוּךְ שאמר והיה העולם " + "סוף ".repeat(40)
        val piece = findSnippet(text, "ברוך שאמר")
        assertEquals(true, piece.startsWith("…") && piece.endsWith("…"))
        assertEquals(true, "בָּרוּךְ שאמר" in piece)
        assertEquals(false, piece.contains("  "))
        assertEquals("קצר", findSnippet("קצר", "אחר"))
    }

    @Test
    fun `a PDF book's matches come under the bookmark before them, and under their page before the first or with none`() {
        val found = listOf(PdfFound(0, "א"), PdfFound(4, "ב"), PdfFound(5, "ג"), PdfFound(9, "ד"))
        val bookmarks = listOf(PdfOutlineEntry("פרק א", 3, listOf(PdfOutlineEntry("סימן ב", 5))), PdfOutlineEntry("בלי עמוד", null))
        assertEquals(
            listOf(
                FindRow.Entry("עמוד 1"),
                FindRow.InPage(0, found[0]),
                FindRow.Entry("פרק א"),
                FindRow.InPage(1, found[1]),
                FindRow.Entry("סימן ב"),
                FindRow.InPage(2, found[2]),
                FindRow.InPage(3, found[3]),
            ),
            pdfFindRows(found, bookmarks) { "עמוד ${it + 1}" },
        )
        assertEquals(FindRow.Entry("עמוד 10"), pdfFindRows(found, emptyList()) { "עמוד ${it + 1}" }[6], "a book with no bookmarks")
    }
}
