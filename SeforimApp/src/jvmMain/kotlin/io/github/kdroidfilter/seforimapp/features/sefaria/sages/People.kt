package io.github.kdroidfilter.seforimapp.features.sefaria.sages

import androidx.compose.runtime.Immutable
import io.github.kdroidfilter.seforimapp.features.biographies.Biographies
import io.github.kdroidfilter.seforimapp.features.biographies.Biography
import io.github.kdroidfilter.seforimapp.features.biographies.BiographyEra
import io.github.kdroidfilter.seforimapp.features.sefaria.Sage
import io.github.kdroidfilter.seforimapp.features.sefaria.SefariaSages
import io.github.kdroidfilter.seforimapp.framework.search.titles.BookTitleIndex
import io.github.kdroidfilter.seforimapp.framework.search.titles.TitleAuthor

// Pardes (the user's request of 2026-12-09, "אני רוצה לאחד לגמרי שלא יהיה שתי כרטיסים"): the persons of Sefaria's and
// abaye's biographies as one in the persons' tool (SagesTool), never a person twice. Apart from the tool's drawing:
// Pardes for Android compiles this file as it is.

/**
 * A person of the persons' tool: abaye's card ([card]) and the persons of Sefaria's that are it ([sages], none when
 * Sefaria mentions it nowhere), or a person of Sefaria's that no card is ([card] null, the one of [sages]). [key] names
 * it in the tool's way back: `c:` and the card's id, or `s:` and Sefaria's.
 */
@Immutable
class Person internal constructor(
    val key: String,
    val card: Biography?,
    val sages: List<Sage>,
    /** How many of the library's lines mention it, as Sefaria counts them. */
    val places: Int,
    /** Its era, a key of abaye's eras (for a person of Sefaria's, by its generation's code); null when not known. */
    val era: String?,
) {
    /** Its name: abaye's, or Sefaria's when it has no card. */
    val name: String = card?.let { Biographies.values(it.name).first } ?: sages.first().name
}

/** A person around another, as its card or Sefaria names it, and the person to open; null when it has no page. */
@Immutable
class Neighbour internal constructor(
    val name: String,
    val person: Person?,
)

/** How a person is around another: the tool's sections of the persons around it. */
enum class Around { TEACHERS, STUDENTS, FAMILY, GROUPS }

/**
 * The persons of the tool from what the library's folder has: Sefaria's ([sages], null without its pack) and abaye's
 * cards ([biographies], null without them), a person a card with the persons of Sefaria's the pack says are it
 * (SefariaSages.cards: its review's matching, sefaria-data/sage-cards.tsv), and a card abaye writes twice one person
 * ([FOLDS]). A pack before 3 says none of it: then Sefaria's persons alone, until it is updated ([waitsForPack]), rather
 * than a person twice.
 */
class People(
    val sages: SefariaSages?,
    biographies: Biographies?,
) {
    /** The cards shown: none while Sefaria's pack can't tell which of its persons they are. */
    val biographies: Biographies? = biographies?.takeUnless { sages != null && sages.cards == null }

    /** Whether the cards wait for a newer pack of Sefaria's, which tells which of its persons they are. */
    val waitsForPack: Boolean = biographies != null && this.biographies == null

    /** Every person, the most mentioned first, then in abaye's order (by era, then by their years). */
    val persons: List<Person>

    /** The eras of abaye's cards that have persons, in his order, each with its persons in [persons]' order; none without them. */
    val eras: List<Pair<BiographyEra, List<Person>>>

    private val byCard: Map<String, Person>
    private val bySage: Map<Int, Person>

    init {
        val cards =
            this.biographies
                ?.bundle
                ?.entries
                .orEmpty()
                .filter { it.id !in FOLDS }
        val shown = cards.mapTo(HashSet()) { it.id }
        // Sefaria's persons by the card they are, a card the bundle has not leaving them their own
        val cardOf =
            sages
                ?.cards
                .orEmpty()
                .mapValues { (_, card) -> FOLDS[card] ?: card }
                .filterValues { it in shown }
        val sagesOf = cardOf.entries.groupBy({ it.value }, { it.key }).mapValues { (_, ids) -> ids.mapNotNull { sages?.sages?.get(it) } }
        val placesOf = { of: List<Sage> -> of.sumOf { sages?.placeCount(it.id) ?: 0 } }
        val ofCards = cards.map { card -> sagesOf[card.id].orEmpty().let { Person("c:${card.id}", card, it, placesOf(it), card.era) } }
        val ofSefaria =
            sages
                ?.sages
                ?.values
                .orEmpty()
                .filter { it.id !in cardOf }
                .map { Person("s:${it.id}", null, listOf(it), placesOf(listOf(it)), eraOf(it.generation)) }
        val order = cards.withIndex().associate { (index, card) -> card.id to index }
        persons =
            (ofCards + ofSefaria).sortedWith(
                compareByDescending<Person> { it.places }.thenBy { person -> person.card?.let { order[it.id] } ?: Int.MAX_VALUE },
            )
        val byEra = persons.groupBy { it.era }
        eras =
            this.biographies
                ?.bundle
                ?.eras
                .orEmpty()
                .mapNotNull { era -> byEra[era.key]?.let { era to it } }
        byCard = ofCards.associateBy { it.card?.id.orEmpty() }
        bySage = persons.flatMap { person -> person.sages.map { it.id to person } }.toMap()
    }

    /** The person of Sefaria's person [id], with its card when it has one; null when Sefaria has none of it. */
    fun of(id: Int): Person? = bySage[id]

    /** The person [key] names (a card of abaye's, written twice or not, or a person of Sefaria's, with its card or not). */
    fun find(key: String): Person? =
        when {
            key.startsWith(CARD) -> key.removePrefix(CARD).let { byCard[FOLDS[it] ?: it] }
            key.startsWith(SAGE) -> key.removePrefix(SAGE).toIntOrNull()?.let(bySage::get)
            else -> null
        }

    /**
     * The persons around [person] as [around] says: as its card names them, each with the person of its own card when it
     * has one, or else Sefaria's of that name (any of Sefaria's names of it) among those it relates [person] to (the family
     * with how they are), then the others Sefaria relates it to, its groups among them; no person twice, nor a name twice.
     */
    fun around(
        person: Person,
        around: Around,
    ): List<Neighbour> {
        val sefaria =
            person.sages
                .flatMap { sage ->
                    when (around) {
                        Around.TEACHERS -> sages?.teachers(sage.id)
                        Around.STUDENTS -> sages?.students(sage.id)
                        Around.FAMILY -> sages?.family(sage.id)
                        Around.GROUPS -> sages?.groups(sage.id)
                    }.orEmpty()
                }.mapNotNull { of(it.id) }
                .distinctBy { it.key }
                .filter { it.key != person.key }
        // Sefaria's persons by their names, then by the others Sefaria gives them, a name before another's other name
        val byName =
            sefaria.flatMap { other -> other.sages.flatMap { it.others }.map { it to other } }.toMap() +
                sefaria.flatMap { other -> (listOf(other.name) + other.sages.map { it.name }).map { it to other } }.toMap()
        val relatives =
            when (around) {
                Around.TEACHERS -> person.card?.teachers
                Around.STUDENTS -> person.card?.students
                Around.FAMILY -> person.card?.family
                Around.GROUPS -> null
            }.orEmpty()
        val named =
            relatives.map { relative ->
                val shown = listOfNotNull(relative.relation, relative.name).joinToString(": ")
                Neighbour(shown, relative.ref?.let { find(keyOfCard(it)) } ?: byName[relative.name])
            }
        val names = relatives.mapTo(HashSet()) { it.name }
        val others = sefaria.filter { other -> other.name !in names && named.none { it.person?.key == other.key } }
        return named + others.map { Neighbour(it.name, it) }
    }

    /** The names Sefaria gives [person] that its card does not, the other spellings of its name among them. */
    fun alsoNamed(person: Person): List<String> {
        val card =
            person.card
                ?.let { card -> allValues(card.name) + card.knownAs.flatMap(::allValues) }
                .orEmpty()
                .toSet()
        return person.sages
            .map { it.name }
            .distinct()
            .filter { it != person.name && it !in card }
    }

    // The persons found by name as the bar finds authors (BookTitleIndex): by any of their names, abaye's or Sefaria's, in
    // another spelling, with a typo, the words in another order, a leading רבי not needed; the most mentioned first
    private val names: BookTitleIndex by lazy {
        val named =
            persons
                .flatMap { person -> person.card?.let { it.teachers + it.students + it.family }.orEmpty() }
                .mapNotNull { it.ref?.let { ref -> FOLDS[ref] ?: ref } }
                .groupingBy { it }
                .eachCount()
        BookTitleIndex(
            emptyList(),
            persons.mapIndexed { index, person ->
                val others = person.card?.let { allValues(it.name).drop(1) + it.knownAs.flatMap(::allValues) }.orEmpty()
                val sefaria = person.sages.flatMap { listOf(it.name) + it.others }
                TitleAuthor(index.toLong(), person.name, (others + sefaria).distinct(), maxOf(person.places, named[person.card?.id] ?: 0))
            },
        )
    }

    /** The persons named by [query], the name typed whole first, then the most mentioned; none when it is blank. */
    fun search(
        query: String,
        limit: Int,
    ): List<Person> = names.searchAuthors(query, limit).mapNotNull { persons.getOrNull(it.author.id.toInt()) }

    companion object {
        /**
         * The cards abaye's bundle writes twice for one person, each repeat (a short card of Seder HaDorot's) and the card
         * shown for both, which is the fuller one: checked one by one on his release v0.3.1, 2026-12-09.
         */
        val FOLDS =
            mapOf(
                "sh-286" to "Q1492866", // רבן גמליאל דיבנה
                "sh-304" to "Q305760", // רב
                "sh-270b" to "Q467138", // שמאי
                "sh-350" to "Q31439", // רבי אברהם בר חייא
                "sh-416" to "Q827747", // מהרי"ו
                "sh-383" to "Q355455", // הרמב"ן
                "sh-384" to "Q1371903", // רבינו יונה
                "sh-392" to "Q7167928", // רבנו פרץ
                "sh-519" to "Q7024065", // רבי מאיר מפרמישלאן
                "sh-397" to "Q1405586", // בעל שערי דורא
                "sh-517" to "Q112782315", // בעל פרי הארץ
            )

        private const val CARD = "c:"
        private const val SAGE = "s:"

        /** The key of the person of Sefaria's person [id], found when its page is shown ([find]). */
        fun keyOf(id: Int): String = "$SAGE$id"

        /** The key of the person of abaye's card [id]. */
        fun keyOfCard(id: String): String = "$CARD$id"

        /** The person of Sefaria's that [key] names, a name it could not tell between persons among them; null for a card. */
        fun sageOf(key: String): Int? = key.takeIf { it.startsWith(SAGE) }?.removePrefix(SAGE)?.toIntOrNull()

        // The era of a person of Sefaria's by its generation's code (T3, A5/A6, Z2; TA, of the last Tannaim)
        private fun eraOf(generation: String): String? =
            when (generation.trim().firstOrNull()) {
                'T' -> "tannaim"
                'A' -> "amoraim"
                'Z' -> "zugot"
                else -> null
            }

        // A text's values, its first and the others its sources give
        private fun allValues(text: String): List<String> = Biographies.values(text).let { (first, others) -> listOf(first) + others }
    }
}
