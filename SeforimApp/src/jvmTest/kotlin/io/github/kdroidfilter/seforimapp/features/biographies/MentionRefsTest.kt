package io.github.kdroidfilter.seforimapp.features.biographies

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class MentionRefsTest {
    // Each mention as its text, the book it tries first and its places
    private fun read(text: String): List<Triple<String, String, List<String>>> =
        MentionRefs.parse(text).map { Triple(text.substring(it.start, it.end), it.target.books.first(), it.target.places) }

    @Test
    fun `a tractate's daf opens the Bavli, and the dafs after it the same tractate`() {
        assertEquals(
            listOf(
                Triple("בחולין נה:", "חולין", listOf("נה:")),
                Triple("וקכב:", "חולין", listOf("קכב:")),
                Triple("ודף ג", "חולין", listOf("ג.")),
            ),
            read("מוזכר בחולין נה: וקכב: ודף ג"),
        )
    }

    @Test
    fun `a family's word makes the tractates after it its own until the clause ends`() {
        assertEquals(
            listOf(
                Triple("ברכות פ\"ב ה\"ג", "תלמוד ירושלמי ברכות", listOf("ב ג", "ב")),
                Triple("שבת פרק ד", "תוספתא שבת", listOf("ד")),
                Triple("יומא כ.", "יומא", listOf("כ.")),
            ),
            read("בירושלמי ברכות פ\"ב ה\"ג, ובתוספתא שבת פרק ד; יומא כ."),
        )
    }

    @Test
    fun `a chapter of a tractate opens its Mishnah, and the chapters after it the same`() {
        assertEquals(
            listOf(Triple("בברכות פרק ה", "משנה ברכות", listOf("ה")), Triple("ופרק ט", "משנה ברכות", listOf("ט"))),
            read("נזכר בברכות פרק ה ופרק ט"),
        )
    }

    @Test
    fun `a place before its tractate's name takes it`() {
        assertEquals(
            listOf(Triple("בתחילת פרק ג' של מסכת אבות", "משנה אבות", listOf("ג")), Triple("ובדף ה' של שבת", "שבת", listOf("ה."))),
            read("בתחילת פרק ג' של מסכת אבות, ובדף ה' של שבת"),
        )
    }

    @Test
    fun `a midrash's sections and the parashot of the Zohar and the Tanchuma`() {
        assertEquals(
            listOf(
                Triple("בבראשית רבה (פרשה סא)", "בראשית רבה", listOf("סא")),
                Triple("ופרשה סב", "בראשית רבה", listOf("סב")),
                Triple("ובספר הזהר", "ספר הזהר", emptyList()),
                Triple("פרשת וירא", "ספר הזהר", listOf("וירא")),
                Triple("ופרשת חיי שרה", "ספר הזהר", listOf("חיי שרה")),
                Triple("מדרש תנחומא", "מדרש תנחומא", emptyList()),
                Triple("בתחילת פרשת בהר (סימן ג)", "מדרש תנחומא", listOf("בהר ג", "בהר")),
            ),
            read("בבראשית רבה (פרשה סא) ופרשה סב, ובספר הזהר פרשת וירא ופרשת חיי שרה. מדרש תנחומא, בתחילת פרשת בהר (סימן ג)"),
        )
    }

    @Test
    fun `"פ'" numbers a section, which "פ"ז" alone would read as a chapter`() {
        assertEquals(listOf(Triple("בויקרא רבה (פ' פ\"ז)", "ויקרא רבה", listOf("פז"))), read("בויקרא רבה (פ' פ\"ז)"))
    }

    @Test
    fun `the start and end of a chapter are the chapter`() {
        assertEquals(
            listOf(Triple("ברכות רפ\"ד", "משנה ברכות", listOf("ד")), Triple("ובכלאים ספ\"ב", "משנה כלאים", listOf("ב"))),
            read("במשנה ברכות רפ\"ד ובכלאים ספ\"ב"),
        )
    }

    @Test
    fun `"שם" names again the tractate named last, in the family named last`() {
        assertEquals(
            listOf(
                Triple("סנהדרין פרק י", "משנה סנהדרין", listOf("י")),
                Triple("ובגמרא שם דף צ.", "סנהדרין", listOf("צ.")),
                Triple("ובירושלמי שם", "תלמוד ירושלמי סנהדרין", emptyList()),
            ),
            read("במשנה סנהדרין פרק י, ובגמרא שם דף צ., ובירושלמי שם. ושם נקרא בשם אחר"),
        )
    }

    @Test
    fun `the Sifrei's parasha tells its book, and "ספרי" before a book of the Tanakh is no Sifrei`() {
        assertEquals(
            listOf(
                Triple("וספרי פרשת בלק", "ספרי במדבר", emptyList()),
                Triple("ופרשת עקב", "ספרי דברים", emptyList()),
                Triple("עזרא", "עזרא", emptyList()),
                Triple("ונחמיה", "נחמיה", emptyList()),
            ),
            read("וספרי פרשת בלק ופרשת עקב; ספרי עזרא ונחמיה"),
        )
    }

    @Test
    fun `a number alone after a tractate is its daf, or the chapter of a tractate the Bavli lacks`() {
        assertEquals(
            listOf(Triple("מגילה טז", "מגילה", listOf("טז.", "טז")), Triple("אבות ד", "אבות", listOf("ד.", "ד"))),
            read("(מגילה טז) ו(אבות ד, א)"),
        )
    }

    @Test
    fun `a minor tractate's chapter`() {
        assertEquals(listOf(Triple("ובמסכת שמחות פרק ח", "מסכת שמחות", listOf("ח"))), read("ובמסכת שמחות פרק ח"))
    }

    @Test
    fun `an everyday word is a tractate only as a tractate is named`() {
        assertEquals(emptyList(), read("ותמיד היה אומר משמו של רב"))
        assertEquals(listOf(Triple("תמיד", "תמיד", emptyList())), read("במסכת תמיד"))
        assertEquals(emptyList(), read("נקרא בפי העם \"ראש השנה\""))
    }

    @Test
    fun `a card's own text links a place written as one, or in brackets, and no name alone`() {
        fun prose(text: String) = MentionRefs.prose(text).map { text.substring(it.start, it.end) }
        assertEquals(listOf("בחגיגה (יג.)", "פרשת וירא", "אבות ה"), prose("כדבריו בחגיגה (יג.) ובזוהר פרשת וירא, וכלשונו (אבות ה, ג)"))
        assertEquals(listOf("בבראשית רבה פרשה סא"), prose("דרש בבראשית רבה פרשה סא ובשבת ובעירובין"))
        assertEquals(emptyList(), prose("ונהג לצום משבת עד שבת, ואחרי שלמד בזוהר כתב בשבת לא"))
    }

    @Test
    fun `Hebrew numbers are read and written as the library writes them`() {
        assertEquals(122, hebrewNumber("קכב"))
        assertEquals(15, hebrewNumber("ט\"ו"))
        assertEquals(16, hebrewNumber("טז"))
        assertNull(hebrewNumber("ספד"))
        assertNull(hebrewNumber("ברכות"))
        assertEquals(listOf("טו", "טז", "קכב", "תריג"), listOf(15, 16, 122, 613).map(::hebrewNumeral))
    }
}
