package io.github.kdroidfilter.seforimapp.features.biographies

// Pardes: the words of a biography's "mentioned in" as MentionRefs reads them, and the Hebrew numbers its places are
// written in ("קכב:", "פ"ב", "א'").

/**
 * A word of a mention's text, its letters from [start] to [end] (its amud's mark with them): [text] as written, its
 * abbreviation marks kept ("פ"ב"), [mark] the "." or ":" right after it, [quoted] when it is inside a quotation (the
 * words a person is called by, which name no place), and [stop] when a ";" ends its clause.
 */
internal class MentionWord(
    val start: Int,
    val end: Int,
    val text: String,
    val mark: Char?,
    val quoted: Boolean,
    val stop: Boolean,
) {
    /** Its letters alone: "פ"ב" is "פב", "א'" is "א". */
    val bare: String = text.filter { it != '"' && it != '\'' }
}

/** The words of [text], each with its place in it: a mention's spans are the text's own. */
internal fun mentionWords(text: String): List<MentionWord> {
    val found = mutableListOf<RawWord>()
    var at = 0
    while (at < text.length) {
        if (!text[at].isWordLetter()) {
            at++
            continue
        }
        val start = at
        while (at < text.length && text[at].isWordLetter()) at++
        val letters = at
        val mark = text.getOrNull(at)?.takeIf { it == '.' || it == ':' }
        if (mark != null) at++
        var next = at
        while (next < text.length && !text[next].isWordLetter()) next++
        found += RawWord(start, at, text.substring(start, letters).normalized(), mark, ';' in text.substring(at, next))
    }
    val quoted = quotedWords(found)
    return found.mapIndexedNotNull { index, word ->
        word.text
            .trim('"')
            .takeIf { it.isNotEmpty() }
            ?.let { MentionWord(word.start, word.end, it, word.mark, index in quoted, word.stop) }
    }
}

/**
 * The number a word writes in Hebrew letters ("קכב", "טו", "א'"), or null when its letters write none: each letter no
 * larger than the one before it, one of the tens and one of the units at most (but 15 and 16, written טו and טז).
 */
internal fun hebrewNumber(word: String): Int? {
    val letters = word.filter { it != '"' && it != '\'' }
    if (letters.isEmpty() || letters.length > MAX_LETTERS) return null
    val units = if (letters.endsWith("טו") || letters.endsWith("טז")) 2 else 1
    var total = 0
    var previous = Int.MAX_VALUE
    var tensSeen = 0
    var unitsSeen = 0
    for (letter in letters) {
        val value = LETTER_VALUES[letter] ?: return null
        if (value > previous) return null
        if (value < TEN) {
            unitsSeen++
        } else if (value < HUNDRED) {
            tensSeen++
        }
        total += value
        previous = value
    }
    return total.takeIf { tensSeen <= 1 && unitsSeen <= units }
}

/** [number] in Hebrew letters as the library's heRefs write it, without marks: 15 is טו, 122 is קכב. */
internal fun hebrewNumeral(number: Int): String =
    buildString {
        var rest = number
        while (rest >= FOUR_HUNDRED) {
            append('ת')
            rest -= FOUR_HUNDRED
        }
        NUMERALS.forEach { (value, letter) ->
            if (rest == FIFTEEN || rest == SIXTEEN) {
                append(if (rest == FIFTEEN) "טו" else "טז")
                return@buildString
            }
            if (rest >= value) {
                append(letter)
                rest -= value
            }
        }
    }

/**
 * A place written after a work's name: a [DAF] and its [amud], a [CHAPTER] and the halacha or mishnah in it ([part]), or
 * a [SECTION]'s number (a parasha's, a piska's, a number alone); its words end at word [last].
 */
internal class MentionLocation(
    val kind: Kind,
    val number: Int,
    val last: Int,
    val part: Int? = null,
    val amud: Char? = null,
) {
    enum class Kind { DAF, CHAPTER, SECTION }

    /** Its places in a book's heRefs, the most precise first: "ד ו", then "ד". */
    fun places(): List<String> = listOfNotNull(part?.let { "${hebrewNumeral(number)} ${hebrewNumeral(it)}" }, hebrewNumeral(number))

    /** Its number as a daf's place in the Bavli's heRefs, its amud the first when the text writes none: "לד:", "מג.". */
    fun daf(): String = "${hebrewNumeral(number)}${amud ?: '.'}"
}

/** The place written from word [from] of [words], or null when none is. */
internal fun locationAt(
    words: List<MentionWord>,
    from: Int,
): MentionLocation? {
    // Where in the place ("ריש פרק ז", "סוף פרשה לב"), which a link does not tell apart
    val at = if (words.getOrNull(from)?.bare in EDGE_WORDS) from + 1 else from
    val word = words.getOrNull(at)?.takeUnless { it.quoted } ?: return null
    // "פ'" is a chapter's or a parasha's word, whose number is then a section's: "פ' פ"ז" is 87, not chapter 7
    if (word.bare in KEY_WORDS || word.text == "פ'") return keyedAt(words, at)
    val chapter = abbreviated(word, 'פ') ?: edgeChapter(word)
    return when {
        chapter != null -> chapterAt(words, chapter, at)
        word.mark != null -> dafAt(word, at)
        else -> hebrewNumber(word.bare)?.takeIf { it <= MAX_SECTION }?.let { MentionLocation(MentionLocation.Kind.SECTION, it, at) }
    }
}

// The place that word [at] of [words], its own word, leads: "דף מג", "פרק ד", "פ' פ"ז", "פרשה לב"
private fun keyedAt(
    words: List<MentionWord>,
    at: Int,
): MentionLocation? {
    val word = words[at]
    val number = words.getOrNull(at + 1)?.takeUnless { it.quoted } ?: return null
    return when {
        word.bare in DAF_WORDS -> dafAt(number, at + 1)
        word.bare in SECTION_WORDS ->
            hebrewNumber(number.bare)?.takeIf { it <= MAX_KEYED_SECTION }?.let {
                MentionLocation(MentionLocation.Kind.SECTION, it, at + 1)
            }
        else -> hebrewNumber(number.bare)?.takeIf { it <= MAX_CHAPTER }?.let { chapterAt(words, it, at + 1) }
    }
}

/** Whether word [at] of [words] is a place's own word ("דף", "פרק", "ופרשה"), which no other word of a text is. */
internal fun placeWordAt(
    words: List<MentionWord>,
    at: Int,
): Boolean = words.getOrNull(at)?.bare.let { it in KEY_WORDS || it in EDGE_WORDS }

/** The daf [word] writes with its amud ("לד:"), after a "ו" when [conjunction] ("וקכב:"), as a heRef writes it; null when none. */
internal fun dafOf(
    word: MentionWord,
    conjunction: Boolean = false,
): String? {
    val mark = word.mark ?: return null
    val number = hebrewNumber(word.bare) ?: word.bare.takeIf { conjunction && it.startsWith('ו') }?.let { hebrewNumber(it.drop(1)) }
    return number?.takeIf { it in FIRST_DAF..MAX_DAF }?.let { "${hebrewNumeral(it)}$mark" }
}

// A daf, its amud the first when the text writes none ("דף מג")
private fun dafAt(
    word: MentionWord,
    at: Int,
): MentionLocation? =
    hebrewNumber(word.bare)?.takeIf { it in FIRST_DAF..MAX_DAF }?.let {
        MentionLocation(
            MentionLocation.Kind.DAF,
            it,
            at,
            amud =
                word.mark ?: '.',
        )
    }

// A chapter, its number at word [at], and the halacha or mishnah after it: "פרק ד הלכה ז", "פ"ב ה"ח", "פרק ג משנה ו"
private fun chapterAt(
    words: List<MentionWord>,
    chapter: Int,
    at: Int,
): MentionLocation {
    val next = words.getOrNull(at + 1)?.takeUnless { it.quoted }
    val named =
        next?.takeIf { it.bare in PART_WORDS }?.let { words.getOrNull(at + 2) }?.let { hebrewNumber(it.bare) }?.takeIf {
            it <=
                MAX_PART
        }
    val short = next?.let { abbreviated(it, 'ה', 'מ') }
    return when {
        named != null -> MentionLocation(MentionLocation.Kind.CHAPTER, chapter, at + 2, part = named)
        short != null -> MentionLocation(MentionLocation.Kind.CHAPTER, chapter, at + 1, part = short)
        else -> MentionLocation(MentionLocation.Kind.CHAPTER, chapter, at)
    }
}

// "פ"ב" is chapter 2, "ה"ח" halacha 8, "מי"א" mishnah 11: the letter, then the number with its marks
private fun abbreviated(
    word: MentionWord,
    vararg leads: Char,
): Int? =
    word
        .takeIf { '"' in it.text && it.bare.length >= 2 && it.bare.first() in leads }
        ?.let { hebrewNumber(it.bare.drop(1)) }
        ?.takeIf { it <= MAX_PART }

// "רפ"ד" and "ספ"ד" are the start and the end of chapter 4 (ריש פרק, סוף פרק), which a link does not tell apart
private fun edgeChapter(word: MentionWord): Int? =
    word
        .takeIf { '"' in it.text && it.bare.length > EDGE_LETTERS && it.bare.take(EDGE_LETTERS) in EDGE_CHAPTERS }
        ?.let { hebrewNumber(it.bare.drop(EDGE_LETTERS)) }
        ?.takeIf { it <= MAX_PART }

// A word as read from the text, before its quotation is known
private class RawWord(
    val start: Int,
    val end: Int,
    val text: String,
    val mark: Char?,
    val stop: Boolean,
) {
    fun closesQuote(): Boolean = text.length > 1 && text.endsWith('"')
}

// The words of each quotation: from a word opening one to the first that closes it, a few words on at most (a lone
// quotation mark otherwise, which hides nothing)
private fun quotedWords(words: List<RawWord>): Set<Int> =
    buildSet {
        var index = 0
        while (index < words.size) {
            val end =
                when {
                    !words[index].text.startsWith('"') -> null
                    words[index].closesQuote() -> index
                    else -> (index + 1..minOf(index + MAX_QUOTED, words.lastIndex)).firstOrNull { words[it].closesQuote() }
                }
            if (end != null) addAll(index..end)
            index = (end ?: index) + 1
        }
    }

// Hebrew letters and the marks within a word: gershayim, geresh and the vowels a text may carry
private fun Char.isWordLetter(): Boolean = this in 'א'..'ת' || this == '"' || this == '\'' || this == '״' || this == '׳' || isVowel()

// The vowels and cantillation, but the maqaf, paseq, sof pasuq and nun hafukha, which stand between words
private fun Char.isVowel(): Boolean = this in '֑'..'ׇ' && this !in "־׀׃׆"

private fun String.normalized(): String = replace('״', '"').replace('׳', '\'').filterNot { it.isVowel() }

internal val EDGE_WORDS = setOf("ריש", "בריש", "סוף", "בסוף", "תחילת", "בתחילת")
internal val DAF_WORDS = setOf("דף", "בדף", "ודף", "ובדף")
private val CHAPTER_WORDS = setOf("פרק", "בפרק", "ופרק", "ובפרק")
private val SECTION_WORDS = setOf("פרשה", "בפרשה", "ופרשה", "ובפרשה", "פיסקא", "פסקא", "בפיסקא", "ופיסקא", "סימן", "בסימן")

// The words a place's number follows: a daf's, a chapter's and a section's
private val KEY_WORDS = DAF_WORDS + CHAPTER_WORDS + SECTION_WORDS
private val EDGE_CHAPTERS = setOf("רפ", "ספ")
private const val EDGE_LETTERS = 2
private val PART_WORDS = setOf("הלכה", "משנה", "בהלכה", "במשנה")

private const val FIRST_DAF = 2

// The Bavli's longest tractate, Bava Batra, ends on daf 176
private const val MAX_DAF = 180
private const val MAX_CHAPTER = 150
private const val MAX_SECTION = 200

// After its word, a section may number past a bare number's: the Sifrei on Deuteronomy has 357 piskaot
private const val MAX_KEYED_SECTION = 400
private const val MAX_PART = 40
private const val MAX_LETTERS = 5
private const val MAX_QUOTED = 12
private const val TEN = 10
private const val HUNDRED = 100
private const val FIFTEEN = 15
private const val SIXTEEN = 16
private const val FOUR_HUNDRED = 400

private val NUMERALS =
    listOf(
        300 to 'ש',
        200 to 'ר',
        100 to 'ק',
        90 to 'צ',
        80 to 'פ',
        70 to 'ע',
        60 to 'ס',
        50 to 'נ',
        40 to 'מ',
        30 to 'ל',
        20 to 'כ',
        10 to 'י',
        9 to 'ט',
        8 to 'ח',
        7 to 'ז',
        6 to 'ו',
        5 to 'ה',
        4 to 'ד',
        3 to 'ג',
        2 to 'ב',
        1 to 'א',
    )

private val LETTER_VALUES: Map<Char, Int> = NUMERALS.associate { (value, letter) -> letter to value } + ('ת' to FOUR_HUNDRED)
