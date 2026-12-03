package io.github.kdroidfilter.seforimapp.android.ui.reader

import io.github.kdroidfilter.seforimapp.features.bookcontent.find.FoundLine
import io.github.kdroidfilter.seforimapp.features.bookcontent.find.foundLines
import io.github.kdroidfilter.seforimapp.features.bookcontent.usecases.BookFindMatches
import io.github.kdroidfilter.seforimlibrary.core.models.TocEntry
import kotlin.test.Test
import kotlin.test.assertEquals

// Port of Pardes desktop's features/bookcontent/find/FindResultsTest.kt and FindResultsSearchTest.kt (ec08be05,
// 705bc172), their cases of what Android's pane lays out the same (FindResultsPane.kt): the lines found, their entries,
// their pieces, the entries' places and the pane's search. The hub's, the keys', a PDF book's and the meaning's cases
// test what Android has not, or needs mockk, which its tests have not.
class FindResultsTest {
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

    private fun entry(
        id: Long,
        parent: Long?,
        text: String,
    ) = TocEntry(id = id, bookId = 5, parentId = parent, text = text, level = 0)

    @Test
    fun `an entry's place is its titles from the top, without the book's own title over them`() {
        val toc = listOf(entry(1, null, "רש\"י על בראשית"), entry(2, 1, "פרק כ"), entry(3, 2, "פסוק יז"))
        val paths = entryPaths(toc, "רש\"י על בראשית")
        assertEquals("פרק כ, פסוק יז", paths[3])
        assertEquals("פרק כ", paths[2])
        assertEquals("רש\"י על בראשית", paths[1], "a line of the book's own entry keeps it")
        assertEquals("בראשית, פרק כ", entryPaths(listOf(entry(1, null, "בראשית"), entry(2, 1, "פרק כ")), "אור החיים")[2])
    }

    @Test
    fun `an entry that is its own ancestor still has a place`() {
        val paths = entryPaths(listOf(entry(1, 2, "א"), entry(2, 1, "ב")), null)
        assertEquals(true, paths[1]?.endsWith("ב, א"))
    }

    // Lines 3, 7 and 9 under two chapters' verses
    private val lines = listOf(FoundLine(3, 103, 1), FoundLine(7, 107, 2), FoundLine(9, 109, 1))
    private val rows =
        listOf(
            FindRow.Entry("פרק כ, פסוק יז"),
            FindRow.Found(lines[0]),
            FindRow.Found(lines[1]),
            FindRow.Entry("פרק כא, פסוק א"),
            FindRow.Found(lines[2]),
        )

    @Test
    fun `the search keeps the lines under the titles it matches, as the contents' search matches them`() {
        val result = filterFindRows(rows, "כא")
        assertEquals(listOf(rows[3], rows[4]), result.rows)
        assertEquals(mapOf(0 to listOf(4..5)), result.highlights, "the title's words matched, by the entry's place")
        assertEquals(rows, filterFindRows(rows, "פסוק").rows)
        assertEquals(emptyList(), filterFindRows(rows, "סימן").rows)
        assertEquals(FindFilterResult(), filterFindRows(rows, " ,"), "no word typed")
    }

    @Test
    fun `Enter goes to the first line of the entry with the most whole words`() {
        // "כ" is a whole word of the first title and only the start of the second's כא
        assertEquals(3, filterFindRows(rows, "כ").bestMatch)
        assertEquals(9, filterFindRows(rows, "א").bestMatch)
    }

    @Test
    fun `a piece cut after the line's own number keeps it first`() {
        val verse = "(יז) וַיִּתְפַּלֵּל אַבְרָהָם אֶל הָאֱלֹהִים " + "וַיִּרְפָּא ".repeat(20) + "אֶת אֲבִימֶלֶךְ וְאֶת אִשְׁתּוֹ"
        val piece = findSnippet(verse, "אבימלך ואת אשתו")
        assertEquals(true, piece.startsWith("(יז) …"), piece)
        assertEquals("(יז) וַיִּתְפַּלֵּל", findSnippet("(יז) וַיִּתְפַּלֵּל", "ויתפלל"), "not cut: as it is")
        assertEquals("…מילה", withOwnNumber("בלי מספר מילה", "…מילה"))
        assertEquals("(קכ\"ג) ...שם", withOwnNumber("(קכ\"ג) הלכה שם", "...שם"), "a geresh, and the search's dots")
    }
}
