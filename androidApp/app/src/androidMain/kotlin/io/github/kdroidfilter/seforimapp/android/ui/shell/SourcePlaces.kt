package io.github.kdroidfilter.seforimapp.android.ui.shell

import io.github.kdroidfilter.seforimapp.features.search.domain.reference.Amud
import io.github.kdroidfilter.seforimapp.features.search.domain.reference.ReferenceParser
import io.github.kdroidfilter.seforimapp.features.search.domain.reference.TocNode
import io.github.kdroidfilter.seforimapp.framework.search.titles.TitleText
import kotlin.math.abs

// Pardes's own, for SourceWords.kt: the place a source is said at ("פרק ב", "סימן שלוש מאות") among a book's headings.

/** A word of a place: its number, and what it is the number (or the name) of, "פרק" in "פרק ב" and in "פרק אלו מציאות". */
internal data class SaidStep(
    val word: String,
    val number: Int?,
    val amud: Amud? = null,
    val of: String? = null,
) {
    val isParasha: Boolean get() = of == "פרשת"
}

/** A heading found: how many steps of the place it and the headings above it say, and how far from them their words are. */
internal class FoundHeading(
    val node: TocNode,
    val steps: Int,
    val cost: Int,
)

internal fun better(
    a: FoundHeading,
    b: FoundHeading,
): FoundHeading = if (b.steps > a.steps || (b.steps == a.steps && b.cost < a.cost)) b else a

/** One table of contents of a book, for finding the place said. */
internal class SaidHeadings(
    nodes: List<TocNode>,
) {
    private class Heading(
        val node: TocNode,
        val names: List<List<SaidStep>>,
    )

    private val under: Map<Long?, List<Heading>> = nodes.map { Heading(it, namesOf(it.text)) }.groupBy { it.node.parentId }

    // The book's own title, over all its headings
    private val root = under[null]?.singleOrNull()?.node?.id

    /** The heading that says the most of [said] from its first step, the nearest in its words, the first of these. */
    fun find(said: List<SaidStep>): FoundHeading? = if (said.isEmpty()) null else find(null, said, 0)

    private fun find(
        parent: Long?,
        said: List<SaidStep>,
        at: Int,
    ): FoundHeading? {
        var best: FoundHeading? = null

        fun offer(
            found: FoundHeading?,
            cost: Int,
        ) {
            if (found == null) return
            val next = FoundHeading(found.node, found.steps, found.cost + cost)
            best = best?.let { better(it, next) } ?: next
        }
        for (heading in under[parent].orEmpty()) {
            for (name in heading.names) {
                val cost = cost(name, said, at) ?: continue
                val steps = minOf(at + name.size, said.size)
                if (heading.node.lineId != null) offer(FoundHeading(heading.node, steps, 0), cost)
                if (steps < said.size) offer(find(heading.node.id, said, steps), cost)
            }
            // A heading that is not said: "שולחן ערוך הרב סימן א", which is under אורח חיים
            offer(find(heading.node.id, said, at), if (heading.node.id == root) 0 else NOT_SAID)
        }
        return best
    }

    // How far [name] is from the steps of [said] from [at] on; null when it is not what they say. The end of a long name
    // may be left out, at the end of the place
    private fun cost(
        name: List<SaidStep>,
        said: List<SaidStep>,
        at: Int,
    ): Int? {
        val whole = at + name.size <= said.size
        if (!whole && name[0].number != null) return null
        var cost = if (whole) 0 else CUT
        for (i in 0 until minOf(name.size, said.size - at)) {
            val a = name[i]
            val b = said[at + i]
            val same =
                if (a.number != null && b.number != null) {
                    a.number == b.number && (a.amud == null || b.amud == null || a.amud == b.amud)
                } else {
                    SaidWords.same(a.word, TitleText.clean(b.word))
                }
            // "פרשת נח" is no 58 of another kind
            if (!same || (b.isParasha && a.of != null && a.of != b.of)) return null
            cost += if (a.of == b.of) 0 else if (a.of == null || b.of == null) UNSAID else OTHER_KIND
        }
        return cost
    }

    // "שער ראשון - שער הייחוד" is said whole, by its number or by its name
    private fun namesOf(text: String): List<List<SaidStep>> {
        val all = SaidWords.steps(text.split(' ')).map { it.copy(word = TitleText.clean(it.word)) }.filter { it.word.isNotEmpty() }
        if (all.size < 2 || all[0].number == null) return listOf(all).filter { it.isNotEmpty() }
        return listOf(all, all.take(1), all.drop(1))
    }

    companion object {
        /** The cost of a heading of another kind than the one said: a perek for a siman. All other costs are less. */
        const val OTHER_KIND = 100
        private const val UNSAID = 1
        private const val NOT_SAID = 2
        private const val CUT = 3
    }
}

/** The words of a source as they are said, and as the library writes them. */
internal object SaidWords {
    private val BREAKS = Regex("[\\s,;־–-]+")
    private val AMUD_SAID = Regex("""(?<=\s)עמוד\s+(א|1|ראשון|ב|2|שני)['׳]?(?=\s|$)""")
    private val AMUD = Regex("^ע[\"'׳״’”]([אב])$")

    // What a place in a book is called
    private val PLACES =
        setOf(
            "דף", "עמוד", "פרק", "פסוק", "סימן", "סעיף", "הלכה", "הלכות", "משנה", "אות", "פרשת", "פרשה", "מזמור", "שער", "חלק",
            "מאמר", "מצוה", "כלל", "תשובה", "שאלה", "רמז", "קטע", "פסקה", "פירוש", "דרוש", "נתיב", "ענף", "שורש", "תורה",
            "שנה",
        )

    // These of them are in books' names too: "מגיד משנה", "הלכות תשובה"
    private val IN_NAMES = setOf("הלכות", "משנה", "מצוה", "תשובה", "שאלה", "תורה")

    // The numbers in words, after "פרק" and its like: "פרק שני", "סימן שלוש מאות עשרים ושמונה"
    private val UNITS =
        listOf(
            "ראשון ראשונה אחד אחת",
            "שני שניה שנייה שתיים שתים שניים שנים",
            "שלישי שלישית שלוש שלושה",
            "רביעי רביעית ארבע ארבעה",
            "חמישי חמישית חמש חמישה",
            "ששי שישי ששית שישית שש שישה ששה",
            "שביעי שביעית שבע שבעה",
            "שמיני שמינית שמונה",
            "תשיעי תשיעית תשע תשעה",
            "עשירי עשירית עשר עשרה",
        ).flatMapIndexed { i, words -> words.split(' ').map { it to i + 1 } }.toMap()
    private val TENS =
        mapOf(
            "עשרים" to 20, "שלושים" to 30, "ארבעים" to 40, "חמישים" to 50, "שישים" to 60, "ששים" to 60, "שבעים" to 70,
            "שמונים" to 80, "תשעים" to 90, "מאה" to 100, "מאתיים" to 200, "מאתים" to 200,
        )

    // The library's word for one people say or write, and its name for a work known by another
    private val WRITTEN =
        mapOf(
            "משניות" to "משנה", "מצווה" to "מצוה", "ירמיה" to "ירמיהו", "ישעיה" to "ישעיהו", "הל" to "הלכות", "סי" to "סימן",
            "סק" to "סעיף",
        )
    private val NAMES =
        listOf(
            "רמבם הלכות" to "משנה תורה הלכות",
            "הראש" to "פסקי הראש",
            "פרקי אבות" to "משנה אבות",
            "מגילת איכה" to "איכה",
            "אמונות ודעות" to "האמונות והדעות",
            "שלה" to "שני לוחות הברית",
            "סמג" to "ספר מצוות גדול",
            "כלבו" to "כל בו",
        ).map { (said, written) -> said.split(' ') to written.split(' ') }

    // Said before a book's name, and not of it: "גמרא שבת", "חומש שמות"
    private val BEFORE = setOf("גמרא", "בבלי", "חומש")
    private val CHUMASHIM = listOf("בראשית", "שמות", "ויקרא", "במדבר", "דברים")

    // Letters that sound alike, for a word written as it was heard ("שולחן ארוך")
    private val ALIKE = setOf("אע", "אה", "הע", "חכ", "כק", "סש", "טת", "בו")

    /** The words of [said], quotes left only in ע״א and ע״ב. */
    fun of(said: String): List<String> {
        val text = AMUD_SAID.replace(said) { if (it.groupValues[1] in FIRST) "ע״א" else "ע״ב" }
        val words =
            text.split(BREAKS).flatMap { raw ->
                val word = plain(raw)
                when {
                    AMUD.matches(raw) -> listOf(raw)
                    word.isEmpty() -> emptyList()
                    // "חולין יב:", as a daf's second side is written
                    raw.endsWith(":") && numberOf(word) != null -> listOf(word, "ע״ב")
                    else -> listOf(WRITTEN[word] ?: word)
                }
            }
        val before = if (words.take(2) == listOf("תלמוד", "בבלי")) 2 else if (words.firstOrNull() in BEFORE) 1 else 0
        return written(words.drop(before).ifEmpty { words })
    }

    private fun written(words: List<String>): List<String> {
        val (name, written) =
            NAMES.firstOrNull { (name, _) ->
                words.take(name.size).let { it == name || it == listOf("ה" + name[0]) + name.drop(1) }
            } ?: return words
        return written + words.drop(name.size)
    }

    /** [words] that say the place before the book, turned: "פרק א במסילת ישרים" is "מסילת ישרים פרק א". */
    fun placeFirst(words: List<String>): List<List<String>> {
        if (words.firstOrNull() !in PLACES) return emptyList()
        val books = (2 until words.size).filter { words[it].length > 2 && words[it].startsWith("ב") }
        return books.map { written(listOf(words[it].drop(1)) + words.drop(it + 1)) + words.take(it) }
    }

    /**
     * [words] that say the five chumashim as one, or their commentaries, with each of them: "פרשת נח", "רש״י על התורה";
     * first as they are, for a book that is on all five.
     */
    fun inChumashim(words: List<String>): List<List<String>> {
        val torah = words.indexOf("התורה")
        return when {
            words.size > 1 && words[0] == "פרשת" -> CHUMASHIM.map { listOf(it) + words }
            torah > 0 -> listOf(words) + CHUMASHIM.map { words.take(torah) + it + words.drop(torah + 1) }
            else -> emptyList()
        }
    }

    /** Whether [word] is of a place, and not of a book's name: a number, "פרק". */
    fun isOfPlace(word: String): Boolean = word in PLACES - IN_NAMES || numberOf(word) != null || AMUD.matches(word)

    /**
     * Whether a place may begin at the word [at] of [words]: at "פרק", at "תשובה" with a number after it, or at a number
     * with nothing but a place after it (של is 330 too, and not in "ים של שלמה").
     */
    fun isPlace(
        words: List<String>,
        at: Int,
    ): Boolean {
        val next = words.getOrNull(at + 1)
        return when (words[at]) {
            in IN_NAMES -> steps(words.drop(at)).first().number != null
            in PLACES -> true
            else -> isOfPlace(words[at]) && (next == null || next in PLACES || isOfPlace(next))
        }
    }

    fun steps(words: List<String>): List<SaidStep> {
        val steps = ArrayList<SaidStep>()
        val plain = words.map { plain(it.trimEnd('.', ':')) }
        var of: String? = null
        var i = 0
        while (i < words.size) {
            val word = plain[i].takeIf { it != "על" }.orEmpty()
            val amud = AMUD.find(words[i])?.groupValues?.get(1)
            val last = steps.lastOrNull()
            val place = listOf(word, word.removePrefix("ה")).firstOrNull { it in PLACES }
            var used = 1
            if (amud != null && last?.number != null) {
                steps[steps.lastIndex] = last.copy(amud = if (amud == "א") Amud.A else Amud.B)
            } else if (word == "קטן" && of == "סעיף") {
                // "סעיף קטן ב" is what a סעיף is called in the commentaries
            } else if (place != null) {
                of?.let { steps += SaidStep(it, null) }
                of = place
            } else if (word.isNotEmpty()) {
                val counted = if (of == null) null else counted(plain, i)
                val mark = words[i].last().takeIf { of == "דף" }
                used = counted?.second ?: 1
                steps +=
                    SaidStep(word, counted?.first ?: numberOf(word), if (mark == ':') Amud.B else if (mark == '.') Amud.A else null, of)
                of = null
            }
            i += used
        }
        of?.let { steps += SaidStep(it, null) }
        return steps
    }

    // The number the words from [from] on say, and how many of them say it
    private fun counted(
        words: List<String>,
        from: Int,
    ): Pair<Int, Int>? {
        var sum = 0
        var below = Int.MAX_VALUE
        var at = from
        while (at < words.size) {
            val word = words[at].let { if (it in UNITS || it in TENS) it else it.removePrefix(if (at == from) "ה" else "ו") }
            val unit = UNITS[word]
            val next = words.getOrNull(at + 1)
            val hundreds = unit != null && next == "מאות"
            val teens = unit != null && unit < TEN && (next == "עשר" || next == "עשרה")
            val value = if (hundreds) unit * HUNDRED else if (teens) unit + TEN else unit ?: TENS[word] ?: break
            if (value >= below) break
            sum += value
            below = if (value >= HUNDRED) HUNDRED else if (value >= 2 * TEN) TEN else 0
            at += if (hundreds || teens) 2 else 1
        }
        return if (at == from) null else sum to at - from
    }

    /** The numbers of a line's citation: 23 and 2 of "בראשית כג, ב". */
    fun citation(heRef: String): List<Int> =
        heRef.split(", ").mapNotNull { part -> numberOf(plain(part.substringAfterLast(' ').trimEnd('.', ':'))) }

    /** Whether [said] is the word [written] of the library: with the article or without it, in another spelling, or as heard. */
    fun same(
        written: String,
        said: String,
    ): Boolean {
        if (written == said) return true
        if (abs(written.length - said.length) > 2) return false
        // One vowel letter more or less is a spelling, two are often another word (סידור, סדר)
        return TitleText.articleForms(said).any {
            it == written ||
                (abs(written.length - it.length) == 1 && TitleText.spellingVariants(TitleText.skeleton(written), TitleText.skeleton(it)))
        } ||
            (said.length >= MIN_HEARD && written.length == said.length && said.indices.all { alike(written[it], said[it]) })
    }

    private fun alike(
        a: Char,
        b: Char,
    ): Boolean = a == b || "${minOf(a, b)}${maxOf(a, b)}" in ALIKE

    private fun numberOf(word: String): Int? = word.toIntOrNull() ?: ReferenceParser.hebrewNumeralValue(word)

    private fun plain(word: String): String = ReferenceParser.normalizeName(word)

    private val FIRST = setOf("א", "1", "ראשון")
    private const val MIN_HEARD = 4
    private const val TEN = 10
    private const val HUNDRED = 100
}
