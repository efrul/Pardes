package io.github.kdroidfilter.seforimapp.features.biographies

// Pardes: the works a biography's "mentioned in" names (MentionRefs.kt), with the library's titles they are, as the
// library spells them: the tractates in each of their families, the midrashim, the Zohar, and the books of the Tanakh.

/** How a work's places follow its name: none it links to, numbered (פרשה, פרק, פיסקא), or by the Torah's parashot. */
internal enum class MentionSections { NONE, NUMBERED, NAMED }

/**
 * A work a mention may name: its [names], each split into its words, the library's [titles] it is (the first it has
 * wins), its [sections], and whether a number after a parasha's name is its siman ([simanim], as the Tanchuma's are).
 */
internal class MentionWork(
    names: List<String>,
    val titles: List<String>,
    val sections: MentionSections,
    val simanim: Boolean = false,
    /** A tractate: [titles] are its spellings, its books' titles those of its family ([tractateTitles]). */
    val tractate: Boolean = false,
    /** The book of each book of the Torah's parashot, for a work in several (Sifrei): its name alone then links nowhere. */
    val torahBooks: Map<Int, String> = emptyMap(),
) {
    val names: List<List<String>> = names.map { it.bareWords() }
}

/** The families of a tractate's books: the Bavli (the Mishnah where it has none), the Mishnah, Tosefta, Yerushalmi. */
internal enum class MentionFamily { BAVLI, MISHNAH, TOSEFTA, YERUSHALMI, TANAKH }

/** The library's titles of a tractate's [spellings] in [family], the likeliest first. */
internal fun tractateTitles(
    spellings: List<String>,
    family: MentionFamily,
): List<String> =
    when (family) {
        MentionFamily.BAVLI, MentionFamily.TANAKH -> spellings + spellings.map { "משנה $it" }
        MentionFamily.MISHNAH -> spellings.map { "משנה $it" }
        // Kelim's Tosefta is in three books, each its own title
        MentionFamily.TOSEFTA -> spellings.flatMap { listOf("תוספתא $it", "תוספתא $it קמא") }
        MentionFamily.YERUSHALMI -> spellings.map { "תלמוד ירושלמי $it" }
    }

/** The tractates, each with its spellings: the families' books spell some otherwise (עדיות, עדויות). */
internal val TRACTATES: List<MentionWork> =
    """
    ברכות, פאה, דמאי, כלאים|כלאיים, שביעית, תרומות, מעשרות, מעשר שני, חלה, ערלה, ביכורים|בכורים, שבת, עירובין|ערובין, פסחים
    שקלים, יומא, סוכה, ביצה, ראש השנה, תענית, מגילה, מועד קטן, חגיגה, יבמות, כתובות, נדרים, נזיר, סוטה, גיטין, קידושין|קדושין
    בבא קמא, בבא מציעא, בבא בתרא, סנהדרין, מכות, שבועות, עדיות|עדויות, עבודה זרה, אבות, הוריות, זבחים, מנחות, חולין, בכורות
    ערכין, תמורה, כריתות, מעילה, תמיד, מדות|מידות, קינים|קנים, כלים, אהלות|אוהלות, נגעים, פרה, טהרות, מקואות|מקוואות, נדה|נידה
    מכשירין, זבים, טבול יום, ידים|ידיים, עוקצים|עוקצין
    """.trimIndent().spellings().map { spellings ->
        // Avot's chapters are named for it as well
        val aliases = if (spellings.first() == "אבות") listOf("פרקי אבות") else emptyList()
        MentionWork(spellings + aliases, spellings, MentionSections.NUMBERED, tractate = true)
    }

/** Tractates whose name is also a word of every day ("תמיד"): named only as a tractate is, after "מסכת" or with a place. */
internal val EVERYDAY_TRACTATES = setOf("תמיד", "כלים", "פרה", "חלה", "ביצה", "נזיר", "ידים")

/** The midrashim, the Zohar and the other works a mention names, with the library's titles. */
internal val WORKS: List<MentionWork> =
    listOf(
        numbered("בראשית רבה"),
        numbered("שמות רבה"),
        numbered("ויקרא רבה"),
        numbered("במדבר רבה"),
        numbered("דברים רבה"),
        numbered("שיר השירים רבה", "שה\"ש רבה"),
        numbered("רות רבה"),
        numbered("איכה רבה"),
        numbered("אסתר רבה"),
        MentionWork(listOf("קוהלת רבה", "קהלת רבה"), listOf("קוהלת רבה"), MentionSections.NUMBERED),
        MentionWork(listOf("מדרש תהילים", "מדרש תהלים", "מדרש שוחר טוב", "שוחר טוב"), listOf("מדרש תהילים"), MentionSections.NUMBERED),
        numbered("מדרש משלי"),
        numbered("מדרש שמואל"),
        numbered("פסיקתא דרב כהנא"),
        numbered("פסיקתא רבתי"),
        numbered("ספרי במדבר"),
        numbered("ספרי דברים"),
        numbered("אבות דרבי נתן", "אבות דר\"נ"),
        numbered("פרקי דרבי אליעזר", "פרקי דר\"א"),
        MentionWork(listOf("תנא דבי אליהו", "תנא דבי אליהו רבה", "סדר אליהו רבה"), listOf("תנא דבי אליהו רבה"), MentionSections.NUMBERED),
        MentionWork(listOf("בן סירא", "ספר בן סירא"), listOf("בן סירא"), MentionSections.NUMBERED),
        MentionWork(
            listOf("מדרש תנחומא", "תנחומא", "מדרש תנחומא הישן", "תנחומא הישן"),
            listOf("מדרש תנחומא"),
            MentionSections.NAMED,
            simanim = true,
        ),
        MentionWork(listOf("תנחומא בובר", "מדרש תנחומא בובר"), listOf("תנחומא בובר"), MentionSections.NAMED, simanim = true),
        MentionWork(listOf("ספר הזוהר", "הזוהר", "זוהר", "ספר הזהר", "הזהר", "זהר"), listOf("ספר הזהר"), MentionSections.NAMED),
        MentionWork(listOf("זוהר חדש", "הזוהר החדש"), listOf("זוהר חדש"), MentionSections.NONE),
        MentionWork(listOf("תיקוני הזוהר", "תקוני הזהר", "תיקוני זוהר"), listOf("תקוני הזהר"), MentionSections.NONE),
        MentionWork(listOf("מכילתא", "מכילתא דרבי ישמעאל"), listOf("מכילתא דרבי ישמעאל"), MentionSections.NONE),
        MentionWork(listOf("ספרא", "תורת כהנים"), listOf("ספרא"), MentionSections.NAMED),
        // Numbered by piska only: a parasha tells its book, and no place in it
        MentionWork(
            listOf("ספרי"),
            listOf("ספרי במדבר", "ספרי דברים"),
            MentionSections.NAMED,
            torahBooks = mapOf(3 to "ספרי במדבר", 4 to "ספרי דברים"),
        ),
        plain("מגילת תענית"),
        plain("אגדת בראשית"),
        MentionWork(listOf("סדר עולם", "סדר עולם רבה"), listOf("סדר עולם רבה"), MentionSections.NONE),
        MentionWork(
            listOf("אגרת רב שרירא גאון", "איגרת רב שרירא גאון", "אגרת רב שרירא", "איגרת רב שרירא", "אגרת רש\"ג", "איגרת רש\"ג"),
            listOf("אגרת רב שרירא גאון"),
            MentionSections.NONE,
        ),
        numbered("מסכת דרך ארץ זוטא", "דרך ארץ זוטא"),
        numbered("מסכת דרך ארץ רבה", "דרך ארץ רבה"),
        numbered("מסכת סופרים"),
        numbered("מסכת שמחות"),
        numbered("מסכת כלה"),
    )

/** The books of the Tanakh, named in a mention after "ספר" or "ספרי": a book named as a whole is its first part. */
internal val TANAKH: List<MentionWork> =
    """
    בראשית, שמות, ויקרא, במדבר, דברים, יהושע, שופטים, שמואל א|שמואל, שמואל ב, מלכים א|מלכים, מלכים ב, ישעיהו|ישעיה
    ירמיהו|ירמיה, יחזקאל, הושע, יואל, עמוס, עובדיה|עבדיה, יונה, מיכה, נחום, חבקוק, צפניה, חגי, זכריה, מלאכי, תהילים|תהלים
    משלי, איוב, שיר השירים, רות, איכה, קהלת|קוהלת, אסתר, דניאל, עזרא, נחמיה, דברי הימים א|דברי הימים, דברי הימים ב
    """.trimIndent().spellings().map { names -> MentionWork(names, listOf(names.first()), MentionSections.NUMBERED) }

// The Torah's parashot, a book of the Torah to a line, then the Zohar's introduction, a part of its own as a parasha
private val PARASHA_LINES: List<List<List<String>>> =
    """
    בראשית, נח, לך לך, וירא, חיי שרה, תולדות, ויצא, וישלח, וישב, מקץ, ויגש, ויחי
    שמות, וארא, בא, בשלח, יתרו, משפטים, תרומה, תצוה|תצווה, כי תשא|תשא, ויקהל, פקודי
    ויקרא, צו, שמיני, תזריע, מצורע, אחרי מות|אחרי, קדושים, אמור, בהר, בחקותי|בחוקתי|בחוקותי|בחקתי
    במדבר, נשא, בהעלותך, שלח לך|שלח, קרח|קורח, חקת|חוקת, בלק, פנחס|פינחס, מטות, מסעי
    דברים, ואתחנן, עקב, ראה, שופטים, כי תצא|תצא, כי תבוא|תבוא, נצבים, וילך, האזינו, וזאת הברכה|וזאת
    הקדמה
    """.trimIndent().lines().map {
        it.spellings()
    }

/** The Torah's parashot as the Zohar and the Tanchuma name their parts, each with its other spellings, theirs first. */
internal val PARASHOT: List<List<String>> = PARASHA_LINES.flatten()

/** The book of the Torah (0 to 4) of a parasha's [spellings]; null for the Zohar's introduction. */
internal fun torahBookOf(spellings: List<String>): Int? =
    PARASHA_LINES.indexOfFirst { spellings in it }.takeIf { it in 0 until TORAH_BOOKS }

private const val TORAH_BOOKS = 5

// The names of a list written as text: separated by commas and lines, each name's spellings by "|"
private fun String.spellings(): List<List<String>> =
    lines()
        .flatMap { it.split(',') }
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .map { it.split('|') }

/** A name's words, as a word's [MentionWord.bare] letters are: without quotation marks. */
internal fun String.bareWords(): List<String> = split(' ').map { word -> word.filter { it != '"' && it != '\'' } }

private fun numbered(vararg names: String) = MentionWork(names.toList(), listOf(names.first()), MentionSections.NUMBERED)

private fun plain(name: String) = MentionWork(listOf(name), listOf(name), MentionSections.NONE)
