package io.github.kdroidfilter.seforimapp.android.ui.shell

import io.github.kdroidfilter.seforimapp.features.search.domain.reference.ReferenceSource
import io.github.kdroidfilter.seforimapp.features.search.domain.reference.TocNode
import io.github.kdroidfilter.seforimapp.framework.search.titles.BookTitleIndex
import io.github.kdroidfilter.seforimapp.framework.search.titles.TitleBook
import io.github.kdroidfilter.seforimlibrary.core.models.Book
import io.github.kdroidfilter.seforimlibrary.core.models.Line
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** The words of a link that names a source as people say it, on a small library of the library's own titles and headings. */
class SaidSourceTest {
    private data class Shelf(
        val book: Book,
        val acronyms: List<String>,
        val toc: List<TocNode>,
    )

    // Each heading is [text, line], those of a second level under the one before them, their text after a "/"
    private fun shelf(
        id: Long,
        title: String,
        base: Boolean,
        vararg headings: Pair<String, Long>,
        acronyms: List<String> = emptyList(),
    ): Shelf {
        var parent: Long? = null
        val nodes =
            headings.mapIndexed { i, (text, line) ->
                val node = TocNode(id * 100 + i, if (text.startsWith("/")) parent else null, text.removePrefix("/"), line)
                if (!text.startsWith("/")) parent = node.id
                node
            }
        return Shelf(Book(id = id, categoryId = 1, sourceId = 1, title = title, order = id.toFloat(), isBaseBook = base), acronyms, nodes)
    }

    private val shelves =
        listOf(
            shelf(0, "רש\"י על ברכות", false, "דף נח." to 58L),
            shelf(1, "בראשית", true, "פרק א" to 11L, "פרק כג" to 1023L),
            shelf(2, "שבת", true, "דף ב." to 21L, "דף לא." to 2031L, "דף לא:" to 2032L),
            shelf(
                3,
                "משנה תורה, הלכות שבת",
                true,
                "פרק א" to 31L,
                "פרק ב" to 3002L,
                "/הלכה א" to 3003L,
                "/הלכה ג" to 3005L,
                acronyms = listOf("רמב\"ם הלכות שבת", "רמבם הלכות שבת", "רמב\"ם", "משנה תורה הלכות שבת"),
            ),
            shelf(4, "משנה תורה, הלכות תפילה וברכת כהנים", true, "פרק א" to 41L, acronyms = listOf("רמב\"ם")),
            shelf(5, "שולחן ערוך, אורח חיים", true, "סימן א" to 51L, "סימן שכח" to 5328L, acronyms = listOf("שולחן ערוך אורח חיים")),
            shelf(6, "שולחן ערוך, יורה דעה", true, "סימן פז" to 6087L, "/סעיף א" to 6088L),
            shelf(7, "משנה אבות", true, "פרק א" to 71L, "פרק ב" to 72L),
            shelf(8, "רש\"י על בראשית", false, "פרק א" to 81L, "פרק כג" to 8023L),
            shelf(
                9,
                "חובות הלבבות",
                true,
                "שער ראשון - שער היחוד" to 91L,
                "/פרק ב" to 912L,
                "שער שני - שער הבחינה" to 92L,
                "/פרק ב" to 922L,
            ),
            shelf(10, "מסילת ישרים", true, "הקדמה" to 101L, "פרק א" to 102L, "פרק יט" to 1019L),
            shelf(11, "ביאור על בראשית א", false, "פרק ג" to 113L),
            shelf(12, "טור", true, "אורח חיים" to 121L, "/סימן א" to 122L, "יורה דעה" to 1211L, "/סימן א" to 1212L),
            shelf(13, "כפי אהרן על טור אורח חיים", false, "סימן א" to 131L),
            shelf(21, "משנה ברורה", true, "סימן א" to 211L, "/סעיף א" to 212L, "/סעיף ב" to 213L),
            shelf(25, "מדרש תהילים", true, "מזמור כג" to 251L),
            shelf(28, "תהילים", true, "פרק כג" to 281L),
            shelf(26, "ים של שלמה על ביצה", false, "פרק א" to 261L),
            shelf(27, "משנה תורה, סדר התפילה", true, "פרק א" to 271L, acronyms = listOf("משנה תורה הלכות תפילה")),
            shelf(29, "ראש השנה", true, "דף ב." to 291L),
            shelf(30, "פסקי הרא\"ש על ברכות", false, "פרק א" to 301L),
            shelf(31, "תשובות הרא\"ש", false, "כלל א" to 311L),
            shelf(32, "רשב״א על ברכות", false, "דף ב." to 321L),
            shelf(33, "שו\"ת הרשב\"א חלק א", false, "סימן א" to 331L),
            shelf(34, "אזהרות לרבי שלמה אבן גבירול", false, "אות א" to 341L),
            shelf(22, "מלכים ב", true, "פרק א" to 221L),
            shelf(23, "משנה לחם", true, "אות א" to 231L),
            shelf(24, "לחם משנה על משנה תורה, הלכות עירובין", false, "פרק א" to 241L),
            shelf(14, "ערוך השולחן", true, "אורח חיים" to 141L, "/סימן א" to 142L, "יורה דעה" to 1411L, "/סימן א" to 1412L),
            shelf(16, "לבוש מרדכי", false, "שבת" to 161L),
            shelf(17, "דרך ה'", false, "חלק ראשון" to 171L, "/בבורא יתברך" to 172L),
            shelf(18, "דרך חיים", false, "פרק ה" to 181L, "/משנה א" to 182L),
            shelf(19, "מגיד משנה על משנה תורה, הלכות עירובין", false, "פרק א" to 191L),
            shelf(20, "מגיד משנה על משנה תורה, הלכות חמץ", false, "פרק א" to 201L),
            shelf(
                15,
                "פירוש על משנה תורה, הלכות שבת",
                false,
                "פרק ב" to 152L,
                acronyms = listOf("משנה תורה הלכות שבת", "הלכות שבת"),
            ),
        )

    private val library =
        object : ReferenceSource {
            override suspend fun booksNamed(normalizedName: String): List<Book> =
                shelves.filter { it.book.title == normalizedName || normalizedName in it.acronyms }.map { it.book }

            override suspend fun titleStartsWith(normalizedPrefix: String): Boolean = error("only for a name being typed")

            override suspend fun toc(bookId: Long): List<TocNode> = shelves.single { it.book.id == bookId }.toc

            // The parashos of רש״י על בראשית
            override suspend fun altTocs(bookId: Long): List<List<TocNode>> =
                if (bookId == 8L) listOf(listOf(TocNode(890, null, "בראשית", 81), TocNode(891, null, "נח", 8069))) else emptyList()

            override suspend fun linesOf(tocEntryId: Long): List<Line> = emptyList()
        }

    private val index =
        BookTitleIndex(
            shelves.map { (book, acronyms) ->
                TitleBook(book.id, book.title, 1, book.order, book.isBaseBook, listOf("ספרייה"), emptyList(), acronyms)
            },
            emptyList(),
        )

    private fun find(
        said: String,
        titles: (String) -> List<TitleBook> = { name -> index.searchBooks(name, 200).map { it.book } },
    ): Pair<String, Long?>? =
        runBlocking { SaidSource(library, titles, { id -> shelves.single { it.book.id == id }.book }).find(said) }
            ?.let { it.book.title to it.lineId }

    @Test
    fun `a book and its place, as the library writes them`() {
        assertEquals("בראשית" to 1023L, find("בראשית כג"))
        assertEquals("משנה תורה, הלכות שבת" to 3002L, find("רמב״ם הלכות שבת פרק ב"))
        assertEquals("משנה תורה, הלכות שבת" to 3005L, find("רמבם הלכות שבת פרק ב הלכה ג"))
        assertEquals("שולחן ערוך, אורח חיים" to 5328L, find("שולחן ערוך אורח חיים סימן 328"))
        assertEquals("מסילת ישרים" to 102L, find("מסילת ישרים פרק א"))
    }

    @Test
    fun `an amud is said in words`() {
        assertEquals("שבת" to 2032L, find("שבת דף לא עמוד ב"))
        assertEquals("שבת" to 2032L, find("מסכת שבת דף ל״א עמוד ב׳"))
        assertEquals("שבת" to 2031L, find("שבת דף 31 עמוד 1"))
        assertEquals("שבת" to 2032L, find("שבת דף ל״א עמוד שני"))
        assertEquals("שבת" to 2032L, find("שבת לא:"))
    }

    @Test
    fun `a name is found as people say it, with no comma and no על`() {
        assertEquals("שולחן ערוך, יורה דעה" to 6088L, find("שולחן ערוך יורה דעה סימן פז סעיף א"))
        assertEquals("רש\"י על בראשית" to 8023L, find("רש״י בראשית כג"))
        assertEquals("משנה תורה, הלכות תפילה וברכת כהנים" to 41L, find("משנה תורה הלכות תפילה פרק א"))
        assertEquals("משנה אבות" to 72L, find("מסכת אבות פרק ב"))
        // A slip of the ear, and another spelling
        assertEquals("שולחן ערוך, יורה דעה" to 6087L, find("שולחן ארוך יורה דעה סימן פז"))
        assertEquals("מסילת ישרים" to 102L, find("מסילות ישרים פרק א"))
    }

    @Test
    fun `a number is said by its order, and read so where the book writes it`() {
        assertEquals("משנה תורה, הלכות שבת" to 3002L, find("רמב״ם הלכות שבת פרק שני"))
        assertEquals("חובות הלבבות" to 92L, find("חובות הלבבות שער ב"))
        assertEquals("חובות הלבבות" to 91L, find("חובות הלבבות שער ראשון"))
        assertEquals("חובות הלבבות" to 922L, find("חובות הלבבות שער ב פרק ב"))
        assertEquals("חובות הלבבות" to 922L, find("חובות הלבבות שער הבחינה פרק שני"))
        assertEquals("חובות הלבבות" to 92L, find("חובות הלבבות השער השני"))
    }

    @Test
    fun `a number is said in words`() {
        assertEquals("שולחן ערוך, אורח חיים" to 5328L, find("שולחן ערוך אורח חיים סימן שלוש מאות עשרים ושמונה"))
        assertEquals("בראשית" to 1023L, find("בראשית פרק עשרים ושלוש"))
        assertEquals("שבת" to 2032L, find("שבת דף שלושים ואחת עמוד ב"))
        assertEquals("משנה תורה, הלכות שבת" to 3005L, find("רמב״ם הלכות שבת פרק שתיים הלכה שלוש"))
        assertEquals(listOf(11, 215, 10), SaidWords.steps("פרק אחד עשר סימן מאתיים וחמש עשרה סעיף עשירי".split(' ')).map { it.number })
    }

    @Test
    fun `a number near the one said is not taken for it`() {
        // The same letters but for a vowel letter, which is only another spelling in a word
        assertEquals("מסילת ישרים" to 1019L, find("מסילת ישרים פרק י״ט"))
        assertEquals("מסילת ישרים" to null, find("מסילת ישרים פרק ט"))
    }

    @Test
    fun `the place is said before the book`() {
        assertEquals("מסילת ישרים" to 102L, find("פרק א במסילת ישרים"))
        assertEquals("משנה תורה, הלכות שבת" to 3002L, find("פרק ב ברמב״ם הלכות שבת"))
    }

    @Test
    fun `the words after a book's title are first looked for in its headings`() {
        assertEquals("טור" to 122L, find("טור אורח חיים סימן א"))
        assertEquals("טור" to 1212L, find("טור יורה דעה סימן א"))
        assertEquals("ערוך השולחן" to 1412L, find("ערוך השולחן יורה דעה סימן א"))
        // The halachos are not in the headings, the siman is
        assertEquals("טור" to 122L, find("טור הלכות הנהגת אדם בבוקר סימן א"))
        // A commentary that says the Rambam's words of itself does not hide the Rambam
        assertEquals("משנה תורה, הלכות שבת" to 3002L, find("משנה תורה הלכות שבת פרק ב"))
        assertEquals("משנה תורה, הלכות שבת" to null, find("הלכות שבת"))
    }

    @Test
    fun `the five chumashim are said as one`() {
        assertEquals("רש\"י על בראשית" to null, find("רש״י על התורה"))
        assertEquals("רש\"י על בראשית" to 8069L, find("רש״י על התורה פרשת נח"))
        // And not at daf נח
        assertEquals("רש\"י על בראשית" to 8069L, find("רש״י פרשת נח"))
    }

    @Test
    fun `what the book is said to be is not a part of its name`() {
        assertEquals("שבת" to 2032L, find("גמרא שבת דף לא עמוד ב"))
        assertEquals("שבת" to 2031L, find("תלמוד בבלי מסכת שבת דף לא"))
        assertEquals("בראשית" to 1023L, find("חומש בראשית פרק כג"))
        assertEquals("משנה אבות" to 72L, find("פרקי אבות פרק ב"))
        assertEquals("משנה אבות" to 72L, find("אבות פרק ב"))
        assertEquals("משנה אבות" to 72L, find("פרק ב בפרקי אבות"))
        assertEquals("משנה תורה, הלכות תפילה וברכת כהנים" to 41L, find("רמב״ם הלכות תפילה פרק א"))
    }

    @Test
    fun `a name is the title it says, and not a word of another`() {
        assertEquals("דרך ה'" to 171L, find("דרך ה׳ חלק א פרק א"))
        assertEquals("דרך ה'" to null, find("דרך השם"))
        assertNull(find("מרדכי שבת"))
        // The volumes of one work: the first of them on the shelf, and not the one with the shortest name
        assertEquals("מגיד משנה על משנה תורה, הלכות עירובין" to null, find("מגיד משנה"))
        assertEquals("לחם משנה על משנה תורה, הלכות עירובין" to null, find("לחם משנה"))
    }

    @Test
    fun `a number after a name is a place, and not the title of a book that ends with one`() {
        assertEquals("בראשית" to 11L, find("בראשית א"))
        assertEquals("בראשית" to 11L, find("בראשית א ג"))
    }

    @Test
    fun `of two books the one with the kind of place that is said`() {
        // מ״ב is both of them
        assertEquals("משנה ברורה" to 211L, find("מ״ב סימן א"))
        assertEquals("מלכים ב" to 221L, find("מלכים ב פרק א"))
        assertEquals("משנה ברורה" to 213L, find("משנה ברורה סימן א סעיף קטן ב"))
        // The title to the letter comes before
        assertEquals("תהילים" to 281L, find("תהילים מזמור כג"))
        assertEquals("מדרש תהילים" to 251L, find("מדרש תהילים פרק כג"))
        assertEquals("משנה ברורה" to 213L, find("משנה ברורה סי׳ א ס״ק ב"))
    }

    @Test
    fun `responsa are not a commentary of the same name`() {
        assertEquals("תשובות הרא\"ש" to 311L, find("שו״ת הרא״ש כלל א"))
        assertEquals("שו\"ת הרשב\"א חלק א" to null, find("שו״ת הרשב״א"))
        assertEquals("שו\"ת הרשב\"א חלק א" to 331L, find("שו״ת הרשב״א חלק א סימן א"))
        assertEquals("רשב״א על ברכות" to null, find("הרשב״א"))
        // And הרא״ש is not the beginning of ראש השנה
        assertEquals("פסקי הרא\"ש על ברכות" to 301L, find("הרא״ש ברכות פרק א"))
        assertEquals("פסקי הרא\"ש על ברכות" to null, find("הרא״ש"))
        assertEquals("ראש השנה" to 291L, find("ראש השנה דף ב"))
    }

    @Test
    fun `a place is followed as far as the book goes, and a place it does not have is its beginning`() {
        assertEquals("שולחן ערוך, אורח חיים" to 51L, find("שולחן ערוך אורח חיים סימן א שורה ב"))
        assertEquals("מסילת ישרים" to null, find("מסילת ישרים פרק צט"))
        assertEquals("מסילת ישרים" to null, find("מסילת ישרים מידת הזהירות"))
        assertEquals("מסילת ישרים" to null, find("מסילת ישרים"))
        assertEquals("שולחן ערוך, אורח חיים" to null, find("שולחן ערוך אורח חיים"))
    }

    @Test
    fun `words that are no book's name find none`() {
        for (said in listOf("מה אומרים על קידוש החודש", "שבת בבוקר הולכים לבית הכנסת", "קידוש לבנה", "")) assertNull(find(said), said)
        // Nor a volume the library does not have, or a few words of a longer title
        for (said in listOf("ים של שלמה בבא קמא", "אבן שלמה")) assertNull(find(said), said)
    }

    @Test
    fun `without the title index a book is found by the library's own names`() {
        assertEquals("משנה תורה, הלכות שבת" to 3002L, find("רמב״ם הלכות שבת פרק ב") { emptyList() })
        assertNull(find("שולחן ערוך יורה דעה סימן פז") { emptyList() })
    }
}
