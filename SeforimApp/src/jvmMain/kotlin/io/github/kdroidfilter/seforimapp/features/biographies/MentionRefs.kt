package io.github.kdroidfilter.seforimapp.features.biographies

import androidx.compose.runtime.Immutable

// Pardes (the user's request of 2026-12-09, "ביוגרפיה, כל מקום שמוזכר שם יוכלו ללחוץ עליו ויפתח"): the places a
// biography's "mentioned in" names, read from its text as a reader reads it. A tractate and its daf ("ברכות לד:",
// "חולין נה: וקכב:"), its chapter and halacha ("ירושלמי סוכה פ"ד ה"ו"), a midrash's parasha ("בראשית רבה פרשה סא"), a
// parasha of the Zohar or the Tanchuma, a book of the Tanakh after "ספר". A word of a family before the names ("במשנה",
// "בתוספתא", "בירושלמי") makes them that family's until another comes or the clause ends. In the card's other texts (its
// summary, what to remember) only a place written as one is taken. Where each opens is BiographyPlaces'.

/** A place a biography's "mentioned in" names: its letters in the text, from [start] to [end], and where it sends. */
@Immutable
data class Mention(
    val start: Int,
    val end: Int,
    val target: MentionTarget,
)

/**
 * Where a mention sends: the library's [books] it may be, the likeliest first (a tractate's spellings, the Mishnah after
 * a tractate the Bavli lacks), and its [places] in them, the most precise first, as their lines' heRefs name them after
 * the title, without commas ("לד:", "ד ו", "וירא כב"); none for the book's start.
 */
@Immutable
data class MentionTarget(
    val books: List<String>,
    val places: List<String> = emptyList(),
)

/** The places of a biography's "mentioned in" ([parse]), and of its other texts ([prose]). */
object MentionRefs {
    fun parse(text: String): List<Mention> = MentionScan(text, mentionWords(text)).run()

    /**
     * The places a biography's own text names (its summary, what to remember): those [parse] reads that are written as
     * places, with a daf's amud, an abbreviation or a place's own word ("פרק", "בפרשת"), or in brackets ("(אבות ה, ג)");
     * not a name alone, nor the words a sentence goes on with ("ונהג לצום מוצאי שבת עד ערב שבת").
     */
    fun prose(text: String): List<Mention> {
        val words = mentionWords(text)
        return MentionScan(text, words).run().filter { mention ->
            val within = words.indices.filter { words[it].start >= mention.start && words[it].end <= mention.end }
            mention.target.places.isNotEmpty() && (inBrackets(text, mention) || within.any { writtenAsPlace(words, it) })
        }
    }
}

// Whether [mention] is in brackets, a reference given aside: "(מגילה טז)"
private fun inBrackets(
    text: String,
    mention: Mention,
): Boolean = text.lastIndexOf('(', mention.start) > text.lastIndexOf(')', mention.start) && text.indexOf(')', mention.start) >= 0

// Whether word [at] of [words] writes a place as a place: a daf with its amud ("מח:"), a number abbreviated ("פ"ב",
// "כ"א"), or a place's own word ("דף", "פרק", "בפרשת")
private fun writtenAsPlace(
    words: List<MentionWord>,
    at: Int,
): Boolean {
    val word = words[at]
    return dafOf(word, conjunction = true) != null ||
        (word.text != word.bare && hebrewNumber(word.bare) != null) ||
        placeWordAt(words, at) ||
        word.bare in PARASHA_WORD_FORMS
}

// One reading of a text, word by word: at each, a work's name and its place, a chapter before its tractate's name, a
// family's word, or a place continuing the reference before it
private class MentionScan(
    private val text: String,
    private val words: List<MentionWord>,
) {
    private val found = mutableListOf<Mention>()
    private var family = MentionFamily.BAVLI

    // What a place standing alone continues: the Bavli tractate just named, whose dafs follow ("חולין נה: וקכב:"), the
    // books whose chapter or section was just named ("פרק ה ופרק ט"), or the work just named, whose parashot follow
    // ("מדרש תנחומא, פרשות וירא ותולדות")
    private var dafsOf: MentionWork? = null
    private var sectionsOf: List<String>? = null
    private var parashotOf: MentionWork? = null

    // Whether a parasha's name may come now: right after its work, after "פרשת", or after another parasha's name; and
    // the first word of its mention, when words before its name are part of it ("ספרי פרשת נשא", "בתחילת פרשת בהר")
    private var parashaNext = false
    private var parashaFrom: Int? = null

    // The words of the last family's word, which a link of "שם" right after it takes ("ובירושלמי שם")
    private var familyWords: IntRange? = null

    // The last word of the last mention: a tractate right after it is one of a list ("במסכתות שבת, עירובין")
    private var lastMentioned = -2

    // The tractate named last, which "שם" names again ("במשנה סנהדרין פרק י, ובגמרא שם דף קה."), clause after clause
    private var lastTractate: MentionWork? = null

    // A chapter's books are its family's, the Mishnah's for the Bavli's, whose heRefs number its dafs, not its chapters
    private val chapterFamily get() = if (family == MentionFamily.BAVLI) MentionFamily.MISHNAH else family

    fun run(): List<Mention> {
        var at = 0
        while (at < words.size) {
            val next = if (words[at].quoted) at + 1 else step(at)
            val last = words[next - 1]
            // A clause's end: a ";", or a sentence's "." after a word that is no daf
            if (last.stop || (last.mark == '.' && dafOf(last, conjunction = true) == null)) reset()
            at = next
        }
        return found
    }

    private fun step(at: Int): Int =
        name(at) ?: placeFirst(at) ?: ibid(at) ?: familyWord(at) ?: continued(at) ?: (at + 1).also {
            parashaNext = false
            parashaFrom = null
        }

    // A work's name at [at], with the place written after it: the index after its mention, or null when none is there
    private fun name(at: Int): Int? {
        val named = named(words, at, NAMES)
        val book = if (family == MentionFamily.TANAKH) named(words, at, TANAKH_NAMES) else null
        val (work, size) = listOfNotNull(named, book).maxByOrNull { it.second } ?: return null
        return when {
            // "ספרי" before a book of the Tanakh is its family's word ("ספרי עזרא ונחמיה"), not the Sifrei
            work.torahBooks.isNotEmpty() && named(words, at + size, TANAKH_NAMES) != null -> null
            !work.tractate -> work(at, size, work)
            work.titles.first() in EVERYDAY_TRACTATES && !asTractate(at, size) -> null
            else -> tractate(at, size, work)
        }
    }

    // Whether a tractate's name that is also an everyday word ("ותמיד משמו של רב") is the tractate's: after "מסכת" or
    // another mention, or with a place after it
    private fun asTractate(
        at: Int,
        size: Int,
    ): Boolean = words.getOrNull(at - 1)?.bare in TRACTATE_WORDS || at - 1 == lastMentioned || locationAt(words, at + size) != null

    // A tractate's mention, words [at] to [at] + [size] its name: the Bavli's for a daf, its family's book for a chapter
    // ([chapterFamily]), the book's start otherwise
    private fun tractate(
        at: Int,
        size: Int,
        work: MentionWork,
    ): Int {
        if (family == MentionFamily.TANAKH) family = MentionFamily.BAVLI
        val location = locationAt(words, at + size)
        val bareNumber = location?.kind == MentionLocation.Kind.SECTION
        val daf =
            when {
                location == null -> null
                // A number alone after a tractate in the Bavli is its daf's
                location.kind == MentionLocation.Kind.DAF || (bareNumber && family == MentionFamily.BAVLI && location.number >= 2) ->
                    location.daf()
                else -> null
            }
        val chapters = tractateTitles(work.titles, chapterFamily)
        parashotOf = null
        lastTractate = work
        dafsOf = work.takeIf { daf != null }
        sectionsOf = chapters.takeIf { daf == null && location != null }
        // A number alone is also a chapter, of the Mishnah a tractate the Bavli lacks opens ("(אבות ד, א)")
        val chapter = location?.takeIf { bareNumber }?.places().orEmpty()
        return when {
            daf != null && location != null ->
                emit(at, location.last, tractateTitles(work.titles, MentionFamily.BAVLI), listOf(daf) + chapter)
            location != null -> emit(at, location.last, chapters, location.places())
            else -> emit(at, at + size - 1, tractateTitles(work.titles, family), emptyList())
        }
    }

    // Another work's mention: at its numbered section when one follows, its start otherwise; its parashot may follow
    private fun work(
        at: Int,
        size: Int,
        work: MentionWork,
    ): Int {
        dafsOf = null
        parashotOf = work.takeIf { it.sections == MentionSections.NAMED }
        parashaNext = parashotOf != null
        // The Sifrei, in a book for each book of the Torah, numbers its piskaot alone: its parasha tells its book, and
        // its name alone none ("ספרי פרשת נשא")
        parashaFrom = at.takeIf { work.torahBooks.isNotEmpty() }
        val location =
            locationAt(words, at + size)?.takeIf { work.sections == MentionSections.NUMBERED && it.kind != MentionLocation.Kind.DAF }
        sectionsOf = work.titles.takeIf { location != null }
        return when {
            parashaFrom != null -> at + size
            location != null -> emit(at, location.last, work.titles, location.places())
            else -> emit(at, at + size - 1, work.titles)
        }
    }

    // A daf or a chapter named before its tractate (or a chapter before its work): "בדף ב' של מסכת ברכות", "בפרק ו של
    // ברכות"
    private fun placeFirst(at: Int): Int? {
        val location =
            locationAt(words, at)?.takeIf { it.kind != MentionLocation.Kind.SECTION && words.getOrNull(it.last + 1)?.bare == "של" }
                ?: return null
        val daf = location.kind == MentionLocation.Kind.DAF
        val of = location.last + if (words.getOrNull(location.last + 2)?.bare == "מסכת") 3 else 2
        val (work, size) =
            named(words, of, NAMES)?.takeIf { (work, _) -> work.tractate || (!daf && work.sections == MentionSections.NUMBERED) }
                ?: return null
        val titles =
            when {
                !work.tractate -> work.titles
                daf -> tractateTitles(work.titles, MentionFamily.BAVLI)
                else -> tractateTitles(work.titles, chapterFamily)
            }
        dafsOf = work.takeIf { daf }
        sectionsOf = titles.takeUnless { daf }
        parashotOf = null
        if (work.tractate) lastTractate = work
        return emit(at, of + size - 1, titles, if (daf) listOf(location.daf()) else location.places())
    }

    // "שם", the tractate named last in the family named last, with its place or right after the family's word, whose
    // link takes it: "ובגמרא שם דף קה.", "ובירושלמי שם פ"ד ה"ב", "ובירושלמי שם"
    private fun ibid(at: Int): Int? {
        val tractate = lastTractate?.takeIf { words[at].bare in IBID_WORDS } ?: return null
        val location = locationAt(words, at + 1)
        val first = familyWords?.takeIf { it.last == at - 1 }?.first ?: at
        // A number alone after "שם" may be any word's ("ושם נ")
        val placed = if (location == null) first < at else location.kind != MentionLocation.Kind.SECTION || placeWordAt(words, at + 1)
        return if (placed) tractate(first, at + 1 - first, tractate) else null
    }

    // A word of a family ("בירושלמי", "במשנה", "תלמוד בבלי"), or "ספר" before a book of the Tanakh: the names after it are
    // that family's
    private fun familyWord(at: Int): Int? {
        val bare = words[at].bare
        val root =
            FAMILY_PREFIXES.firstNotNullOfOrNull { prefix ->
                bare.removePrefix(prefix).takeIf {
                    bare.startsWith(prefix) &&
                        it in ROOTS
                }
            }
        val after = words.getOrNull(at + 1)?.bare?.removePrefix("ה")
        val (chosen, size) =
            when (root) {
                null -> return null
                "תלמוד" -> if (after == "ירושלמי") MentionFamily.YERUSHALMI to 2 else MentionFamily.BAVLI to if (after == "בבלי") 2 else 1
                "ספר", "ספרי" -> if (named(words, at + 1, TANAKH_NAMES) != null) MentionFamily.TANAKH to 1 else return null
                else -> ROOTS.getValue(root) to 1
            }
        reset()
        family = chosen
        familyWords = at until at + size
        return at + size
    }

    // A place standing alone after a reference: a daf of the Bavli tractate just named ("וקכב:", "ודף קלט:"), a chapter
    // or section of the books just named, after its word ("ופרק ט", "ופרשה מד"), or a parasha of the work just named
    private fun continued(at: Int): Int? =
        dafsOf?.let { dafAfter(at, it) }
            ?: sectionsOf?.let { books ->
                locationAt(words, at)
                    ?.takeIf { placeWordAt(words, at) && it.kind != MentionLocation.Kind.DAF }
                    ?.let { emit(at, it.last, books, it.places()) }
            }
            ?: parashotOf?.let { parashaAt(at, it) }

    private fun dafAfter(
        at: Int,
        tractate: MentionWork,
    ): Int? {
        val word = words[at]
        val location = locationAt(words, at)?.takeIf { word.bare in DAF_WORDS && it.kind == MentionLocation.Kind.DAF }
        val daf = location?.daf() ?: dafOf(word, conjunction = true)
        return daf?.let { emit(at, location?.last ?: at, tractateTitles(tractate.titles, MentionFamily.BAVLI), listOf(it)) }
    }

    // A parasha of [work]: its name after "פרשת" (and "ריש", "בתחילת"...), right after the work or after another
    // parasha's
    private fun parashaAt(
        at: Int,
        work: MentionWork,
    ): Int? {
        val bare = words[at].bare
        if (bare in EDGE_WORDS || bare in PARASHA_WORD_FORMS) {
            if (parashaFrom == null) parashaFrom = at
            parashaNext = true
            return at + 1
        }
        if (!parashaNext) return null
        val (name, spellings) = PARASHA_NAMES.firstOrNull { (name, _) -> matches(words, at, name, PARASHA_PREFIXES) } ?: return null
        return parasha(at, at + name.size - 1, spellings, work)
    }

    // The mention of the parasha [spellings], written from word [at] to [nameEnd], and its siman after it in a work that
    // numbers them ("תנחומא חיי שרה ו", "וירא (סימן כ"ה)"); in the Sifrei, the book of its book of the Torah
    private fun parasha(
        at: Int,
        nameEnd: Int,
        spellings: List<String>,
        work: MentionWork,
    ): Int {
        val from = parashaFrom ?: at
        parashaFrom = null
        parashaNext = true
        if (work.torahBooks.isNotEmpty()) {
            val book = torahBookOf(spellings)?.let { work.torahBooks[it] }
            return if (book != null) emit(from, nameEnd, listOf(book)) else nameEnd + 1
        }
        val siman = if (work.simanim) simanAfter(words, nameEnd + 1) else null
        val places = siman?.let { (number, _) -> spellings.map { "$it ${hebrewNumeral(number)}" } }.orEmpty() + spellings
        return emit(from, siman?.second ?: nameEnd, work.titles, places)
    }

    // The mention of words [first] to [last]: a daf's mark with it, a sentence's not; a place in brackets after its name
    // takes its closing bracket ("סוכה (מט:)")
    private fun emit(
        first: Int,
        last: Int,
        books: List<String>,
        places: List<String> = emptyList(),
    ): Int {
        val start = words[first].start
        val word = words[last]
        val letters = if (word.mark != null && dafOf(word, conjunction = true) == null) word.end - 1 else word.end
        val end = letters.let { end -> if (text.getOrNull(end) == ')' && '(' in text.substring(start, end)) end + 1 else end }
        found += Mention(start, end, MentionTarget(books, places))
        lastMentioned = last
        return last + 1
    }

    private fun reset() {
        family = MentionFamily.BAVLI
        dafsOf = null
        sectionsOf = null
        parashotOf = null
        parashaNext = false
        parashaFrom = null
    }
}

// The work named from word [at] of [words], with how many words its name takes, the longest name first
private fun named(
    words: List<MentionWord>,
    at: Int,
    names: List<Pair<List<String>, MentionWork>>,
): Pair<MentionWork, Int>? =
    names.firstOrNull { (name, _) -> matches(words, at, name, NAME_PREFIXES) }?.let { (name, work) ->
        work to
            name.size
    }

// Whether [name]'s words are those from [at], its first after one of [prefixes] (ו, ב, וב...)
private fun matches(
    words: List<MentionWord>,
    at: Int,
    name: List<String>,
    prefixes: List<String>,
): Boolean {
    if (at + name.size > words.size || words[at].quoted) return false
    val first = words[at].bare
    return prefixes.any { first == it + name[0] } && (1 until name.size).all { words[at + it].bare == name[it] && !words[at + it].quoted }
}

// The siman written from word [at] ("ו", "סימן כ"ה"), with the index of its last word
private fun simanAfter(
    words: List<MentionWord>,
    at: Int,
): Pair<Int, Int>? {
    val word = words.getOrNull(at)?.takeUnless { it.quoted || it.mark != null } ?: return null
    val named = word.bare in SIMAN_WORDS
    val number = if (named) words.getOrNull(at + 1)?.let { hebrewNumber(it.bare) } else hebrewNumber(word.bare)
    return number?.takeIf { it <= MAX_SIMAN }?.let { it to if (named) at + 1 else at }
}

// Every name of a tractate or a work with its work, the longest first: "אבות דרבי נתן" before "אבות"
private val NAMES = (TRACTATES + WORKS).flatMap { work -> work.names.map { it to work } }.sortedByDescending { it.first.size }
private val TANAKH_NAMES = TANAKH.flatMap { work -> work.names.map { it to work } }.sortedByDescending { it.first.size }
private val PARASHA_NAMES =
    PARASHOT
        .flatMap { spellings ->
            spellings.map { it.bareWords() to spellings }
        }.sortedByDescending { it.first.size }

private val NAME_PREFIXES = listOf("", "ו", "ב", "וב", "מ", "ומ", "ש")
private val FAMILY_PREFIXES = listOf("", "ו", "ב", "וב", "ה", "וה")
private val PARASHA_PREFIXES = listOf("", "ו", "ב", "ל", "וב", "ול")
private val PARASHA_WORDS = setOf("פרשת", "פרשות")

// "פרשת" and "פרשות" with the letters before them ("בפרשת", "ופרשות")
private val PARASHA_WORD_FORMS = PARASHA_PREFIXES.flatMap { prefix -> PARASHA_WORDS.map { prefix + it } }.toSet()
private val SIMAN_WORDS = setOf("סימן", "בסימן")
private val TRACTATE_WORDS = setOf("מסכת", "ומסכת", "במסכת", "ובמסכת", "מסכתות", "במסכתות", "ובמסכתות")
private val IBID_WORDS = setOf("שם", "ושם")

private val ROOTS =
    mapOf(
        "ירושלמי" to MentionFamily.YERUSHALMI,
        "בבלי" to MentionFamily.BAVLI,
        "גמרא" to MentionFamily.BAVLI,
        "שס" to MentionFamily.BAVLI,
        "תלמוד" to MentionFamily.BAVLI,
        "משנה" to MentionFamily.MISHNAH,
        "משניות" to MentionFamily.MISHNAH,
        "תוספתא" to MentionFamily.TOSEFTA,
        "ספר" to MentionFamily.TANAKH,
        "ספרי" to MentionFamily.TANAKH,
    )

private const val MAX_SIMAN = 200
