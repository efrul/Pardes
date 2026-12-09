package io.github.kdroidfilter.seforimapp.features.sefaria

import io.github.kdroidfilter.seforimapp.features.biographies.Biography
import java.io.File
import java.net.URLDecoder
import kotlin.math.abs

/**
 * Which of abaye's cards (Biographies.kt) each person of Sefaria's (sages.tsv.gz) is, the user's request of 2026-12-09
 * ("אני רוצה לאחד לגמרי שלא יהיה שתי כרטיסים"): sage-cards.tsv ([FILE]), which the pack carries (its sage_card table,
 * SefariaPackBuilder), and by which the persons' tool shows a person and its card as one. Of the cards of the Talmud's
 * eras, the one whose era and generation fit the person's (Sefaria's code: T3, A5/A6, Z2; a generation off allowed),
 * and that, in this order:
 * - wiki: has the person's Hebrew Wikipedia page;
 * - page: is named as the page's title;
 * - name: is named as the person, or as one of its other names no shorter (a spelling of it, not a part of it); of
 *   several, the one of its very generation, or of the next;
 * - spelling: so, the patronymic's title dropped and a doubled letter single (רב שמואל בר רב יצחק, רב שמואל בר יצחק);
 * - mikra: for a person of the Tanakh named by one word, its Wikipedia page that word, the one card of the Tanakh's era
 *   that begins with it (יוסף, יוסף בן יעקב);
 * - relation: a person around it (a teacher, a student, a relative) already matched names it, with a card of its own.
 * Then the review's decisions ([DECISIONS_FILE]): a card, or none, for a person by its name and generation. A card may
 * be several persons' (Sefaria writes some twice, under two spellings). The app guesses none of it: a name alone is not
 * enough (one of Moses's other names in Sefaria's export is ירד, which a card is named).
 */
internal object SageCards {
    const val FILE = "sage-cards.tsv"
    const val DECISIONS_FILE = "sage-cards-decisions.tsv"

    /** The card of a person the review decided has none. */
    const val NONE = "-"

    /** A person of sages.tsv.gz, as the matching reads its row. */
    data class Person(
        val id: Int,
        val name: String,
        val others: List<String>,
        val generation: String,
        val wiki: String,
    )

    /** A row of sage-cards.tsv: the persons of a name and generation, their card (null for none) and the rule that found it. */
    data class Row(
        val name: String,
        val generation: String,
        val card: Biography?,
        val how: String,
    )

    /** The persons of sages.tsv.gz's [rows], in their order. */
    fun persons(rows: Sequence<String>): List<Person> =
        rows
            .map { it.split('\t') }
            .filter { it[0] == "P" }
            .map { f ->
                Person(
                    id = f[1].toInt(),
                    name = f[2],
                    others = f.getOrElse(3) { "" }.split('|').filter { it.isNotEmpty() },
                    generation = f.getOrElse(5) { "" },
                    wiki = f.getOrElse(6) { "" },
                )
            }.toList()

    /** Each person's teachers, students, relatives and groups in sages.tsv.gz's [rows], and the persons it is theirs. */
    fun around(rows: Sequence<String>): Map<Int, List<Int>> {
        val around = HashMap<Int, MutableList<Int>>()
        for (f in rows.map { it.split('\t') }.filter { it[0] == "R" }) {
            around.getOrPut(f[1].toInt()) { mutableListOf() } += f[3].toInt()
            around.getOrPut(f[3].toInt()) { mutableListOf() } += f[1].toInt()
        }
        return around
    }

    /**
     * The rows of sage-cards.tsv: [persons] matched to [cards] by the rules, [around] each person the persons of its
     * relations, then the [decisions] by name and generation. Persons of one name and generation are one row: when the
     * rules find them different cards, a decision says which.
     */
    fun match(
        persons: List<Person>,
        around: Map<Int, List<Int>>,
        cards: List<Biography>,
        decisions: Map<Pair<String, String>, String>,
    ): List<Row> {
        val matcher = Matcher(persons, around, cards)
        val found = matcher.run()
        return persons
            .groupBy { it.name to it.generation }
            .mapNotNull { (key, alike) ->
                val (name, generation) = key
                when (val decided = decisions[key]) {
                    NONE -> Row(name, generation, null, DECIDED)
                    null -> {
                        val cards = alike.map { found[it.id] }.distinctBy { it?.first?.id }
                        check(cards.size == 1) { "$name ($generation): persons of one name and generation, different cards" }
                        cards.single()?.let { (card, how) -> Row(name, generation, card, how) }
                    }
                    else -> Row(name, generation, checkNotNull(matcher.byId[decided]) { "$DECISIONS_FILE: no card $decided" }, DECIDED)
                }
            }.sortedWith(compareBy({ it.name }, { it.generation }))
    }

    /** sage-cards.tsv: its [header], then a line for each of [rows], its card's id and name ([NONE] for none). */
    fun write(
        rows: List<Row>,
        header: String,
    ): String =
        header +
            rows.joinToString("") { row ->
                listOf(row.name, row.generation, row.card?.id ?: NONE, row.card?.name.orEmpty(), row.how).joinToString("\t", postfix = "\n")
            }

    /** The cards sage-cards.tsv's [file] gives the persons by their name and generation, those it gives none left out. */
    fun read(file: File): Map<Pair<String, String>, String> = lines(file).filter { it[2] != NONE }.associate { (it[0] to it[1]) to it[2] }

    /** The review's decisions in [file]: a card's id, or [NONE], by a person's name and generation. */
    fun decisions(file: File): Map<Pair<String, String>, String> = lines(file).associate { (it[0] to it[1]) to it[2] }

    // A file's rows, its fields split, without its blank lines and its comments ("# ")
    private fun lines(file: File): List<List<String>> =
        file
            .readLines()
            .filter { it.isNotBlank() && it != "#" && !it.startsWith("# ") }
            .map { it.split('\t') }

    /** A name as both sides write it alike: no vowels, ר' as רבי, בן as בר, בריה ד־ as בר, ברבי as בר רבי. */
    fun norm(name: String): String =
        NIQQUD
            .replace(MARKS.replace(name.replace(MAQAF, ' '), ""), "")
            .replace(GERSHAYIM, "")
            .replace("\"", "")
            .replace(GERESH, '\'')
            .replace('-', ' ')
            .replace(OTHER_VALUE, "")
            .split(SPACES)
            .filter { it.isNotEmpty() }
            .joinToString(" ") { WORDS[it] ?: it }
            .replace(SON_OF_TITLED, "$1בר $2 ")
            .replace(SON_OF, "$1בר ")

    /** Looser: the patronymic's title dropped, a doubled yod or vav single, a final יהו as יה. */
    fun spelled(name: String): String =
        norm(name)
            .replace(PATRONYMIC_TITLE, "$1בר ")
            .replace("יי", "י")
            .replace("וו", "ו")
            .replace(FINAL_YAHU, "יה")

    /** The generations a card's text gives after the word דור ("בדור השני והשלישי"), not those of "הבית השני". */
    fun generations(card: Biography): Set<Int> {
        val tokens = card.generation.orEmpty().split(GENERATION_SPLIT)
        return tokens.indices
            .filter { GENERATION_WORD.matches(tokens[it]) }
            .flatMap { at ->
                tokens
                    .drop(at + 1)
                    .take(GENERATION_WORDS)
                    .filter { it.isNotEmpty() && it != "או" }
                    .map { ORDINALS[it.replace(ORDINAL_PREFIX, "")] }
                    .takeWhile { it != null }
                    .filterNotNull()
            }.toSet()
    }

    // A card's name, the others its sources give it ("(או: ...)") and those it is known by
    private fun names(
        card: Biography,
        key: (String) -> String,
    ): List<String> =
        (listOf(card.name) + card.knownAs + OTHER_VALUES.findAll(card.name).map { it.groupValues[1] })
            .map(key)
            .distinct()

    // A name's words, its title not counted
    private fun words(name: String): Int {
        val words = name.split(' ').filter { it.isNotEmpty() }
        return words.size - if (words.firstOrNull() in TITLES) 1 else 0
    }

    // The Hebrew Wikipedia page a link names, its title as written
    private fun page(url: String?): String? {
        val path = url?.let(WIKIPEDIA::matchEntire)?.groupValues?.get(1) ?: return null
        val title = runCatching { URLDecoder.decode(path.replace("+", "%2B"), Charsets.UTF_8) }.getOrDefault(path)
        return title.replace('_', ' ').trim().takeIf { it.isNotEmpty() }
    }

    // A page's title without what tells it from others of its name; none for a page that only lists them
    private fun title(page: String?): String? =
        page?.takeUnless { "פירושונים" in it }?.replace(PAGE_PARENTHESIS, "")?.takeIf { it.isNotEmpty() }

    // The rules, each over the persons the rules before it found no card
    private class Matcher(
        private val persons: List<Person>,
        private val around: Map<Int, List<Int>>,
        cards: List<Biography>,
    ) {
        private val talmud = cards.filter { it.era in TALMUD_ERAS }
        private val mikra = talmud.filter { it.era == MIKRA }
        val byId = talmud.associateBy { it.id }
        private val byPage = index { card -> card.sources.filter { it.credit == WIKIPEDIA_CREDIT }.mapNotNull { page(it.url) } }
        private val byName = index { names(it, ::norm) }
        private val bySpelling = index { names(it, ::spelled) }
        private val found = HashMap<Int, Pair<Biography, String>>()

        // Each person's card and the rule that found it
        fun run(): Map<Int, Pair<Biography, String>> {
            rule { person -> page(person.wiki)?.let { fitting(person, byPage[it]).singleOrNull() }?.to("wiki") }
            rule { person -> title(page(person.wiki))?.let { fitting(person, byName[norm(it)]).singleOrNull() }?.to("page") }
            rule { person -> byNames(person, "name", ::norm, byName) }
            rule { person -> byNames(person, "spelling", ::spelled, bySpelling) }
            rule { person -> mikra(person)?.to("mikra") }
            repeat(RELATION_PASSES) { rule { person -> relation(person)?.to("relation") } }
            return found
        }

        // The card [find] finds each person still without one, in their order: one found counts for the next
        private fun rule(find: (Person) -> Pair<Biography, String>?) {
            for (person in persons) {
                if (person.id !in found) find(person)?.let { found[person.id] = it }
            }
        }

        // Of the cards [ids], those that fit the person's era and generation
        private fun fitting(
            person: Person,
            ids: List<String>?,
        ): List<Biography> = ids.orEmpty().mapNotNull(byId::get).filter { fits(person, it) }

        // The first of the person's names that finds one card, or of several the one of its very generation or of the
        // next ("name, generation")
        private fun byNames(
            person: Person,
            how: String,
            key: (String) -> String,
            index: Map<String, List<String>>,
        ): Pair<Biography, String>? {
            for (name in names(person, key)) {
                val found = fitting(person, index[name])
                found.singleOrNull()?.let { return it to how }
                val near = (0..1).firstNotNullOfOrNull { allowed -> found.singleOrNull { (off(person, it) ?: allowed + 1) <= allowed } }
                near?.let { return it to "$how, generation" }
            }
            return null
        }

        // A person of the Tanakh named by one word, its Wikipedia page that word: the one card of the Tanakh's era that
        // begins with it
        private fun mikra(person: Person): Biography? {
            val word = norm(person.name)
            val one = person.generation.isEmpty() && words(word) == 1 && norm(title(page(person.wiki)).orEmpty()) == word
            if (!one) return null
            return mikra.singleOrNull { card -> names(card, ::spelled).any { it == word || it.startsWith("$word ") } }
        }

        // The one card that the cards of the persons around it name it by, among their teachers, students and family
        private fun relation(person: Person): Biography? {
            val name = norm(person.name)
            return around[person.id]
                .orEmpty()
                .mapNotNull { found[it]?.first }
                .flatMap { it.teachers + it.students + it.family }
                .filter { norm(it.name) == name }
                .mapNotNull { it.ref?.let(byId::get) }
                .filter { fits(person, it) }
                .distinctBy { it.id }
                .singleOrNull()
        }

        // The person's name, then those of its other names that are no shorter: a spelling of it, not a part of it
        private fun names(
            person: Person,
            key: (String) -> String,
        ): List<String> {
            val first = key(person.name)
            return listOf(first) +
                person.others
                    .map(key)
                    .distinct()
                    .filter { it != first && words(it) >= words(first) }
        }

        private fun fits(
            person: Person,
            card: Biography,
        ): Boolean {
            val (eras, generations) = eras(person) ?: return true
            if (card.era !in eras) return false
            val cards = generations(card)
            return generations.isEmpty() || cards.isEmpty() || generations.any { a -> cards.any { abs(a - it) <= 1 } }
        }

        // How far the card's generation is from the person's, when both give one
        private fun off(
            person: Person,
            card: Biography,
        ): Int? {
            val cards = generations(card)
            return eras(person)
                ?.second
                .orEmpty()
                .flatMap { a -> cards.map { abs(a - it) } }
                .minOrNull()
        }

        // The eras and generations Sefaria's code gives a person ("A3/A4", "TA": the last Tannaim's and the first
        // Amoraim's); null when it gives none
        private fun eras(person: Person): Pair<Set<String>, Set<Int>>? {
            if (person.generation.isEmpty()) return null
            val eras = mutableSetOf<String>()
            val generations = mutableSetOf<Int>()
            for (part in person.generation.split('/')) {
                val code = GENERATION_CODE.matchEntire(part)
                when {
                    part == "TA" -> {
                        eras += listOf("tannaim", "amoraim")
                        generations += listOf(LAST_TANNAIM, 1)
                    }
                    code != null -> {
                        eras += ERA_OF.getValue(code.groupValues[1])
                        code.groupValues[2].toIntOrNull()?.let(generations::add)
                    }
                }
            }
            return eras to generations
        }

        // The cards by each of the keys [keys] gives them
        private fun index(keys: (Biography) -> List<String>): Map<String, List<String>> {
            val index = HashMap<String, MutableList<String>>()
            talmud.forEach { card -> keys(card).distinct().forEach { index.getOrPut(it) { mutableListOf() } += card.id } }
            return index
        }
    }

    private const val DECIDED = "decided"
    private const val MIKRA = "mikra"
    private const val WIKIPEDIA_CREDIT = "wikipedia"
    private const val RELATION_PASSES = 3
    private const val LAST_TANNAIM = 6
    private const val GENERATION_WORDS = 4
    private const val MAQAF = '־'
    private const val GERESH = '׳'
    private const val GERSHAYIM = "״"
    private val TALMUD_ERAS = setOf(MIKRA, "zugot", "tannaim", "amoraim", "savoraim")
    private val ERA_OF = mapOf("T" to "tannaim", "A" to "amoraim", "Z" to "zugot")
    private val TITLES = setOf("רבי", "רב", "רבן", "מר")
    private val WORDS = mapOf("ר'" to "רבי", "ר" to "רבי", "ברבי" to "בר רבי", "בירבי" to "בר רבי", "בן" to "בר", "הייא" to "חייא")
    private val ORDINALS =
        mapOf("ראשון" to 1, "שני" to 2, "שלישי" to 3, "רביעי" to 4, "חמישי" to 5, "שישי" to 6, "שביעי" to 7, "שמיני" to 8)

    // The vowels and the cantillation, and the marks of direction and joining that some names carry unseen
    private val NIQQUD = Regex("[֑-ׇ̇]")
    private val MARKS = Regex("[​-‏‪-‮⁦-⁩]")
    private val SPACES = Regex("(?U)\\s+")
    private val OTHER_VALUE = Regex(" \\(או: .*$")
    private val OTHER_VALUES = Regex("""\(או: (.*?)\)""")
    private val SON_OF_TITLED = Regex("(^| )בריה ד(רבי|רב) ")
    private val SON_OF = Regex("(^| )בריה ד(?=\\S)")
    private val PATRONYMIC_TITLE = Regex("(^| )בר (רבי|רב) ")
    private val FINAL_YAHU = Regex("יהו(?= |$)")
    private val GENERATION_SPLIT = Regex("(?U)[\\s,\\-()]+")
    private val GENERATION_WORD = Regex("(ב|ה|מה|מ)?דור(ות)?")
    private val ORDINAL_PREFIX = Regex("^(וה|ו|ה)")
    private val GENERATION_CODE = Regex("([TAZ])(\\d*)")
    private val WIKIPEDIA = Regex("https?://he\\.wikipedia\\.org/wiki/(.+)")
    private val PAGE_PARENTHESIS = Regex(" \\(.*?\\)$")
}
