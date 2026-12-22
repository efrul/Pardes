package io.github.kdroidfilter.seforimapp.android.ui.shell

import io.github.kdroidfilter.seforimapp.features.search.domain.reference.ReferenceSource
import io.github.kdroidfilter.seforimapp.framework.search.titles.TitleBook
import io.github.kdroidfilter.seforimapp.framework.search.titles.TitleText
import io.github.kdroidfilter.seforimlibrary.core.models.Book

// Pardes's own, for the links of SourceLink.kt: any book of the library by the words people say ("רמב״ם הלכות שבת פרק ב").
// Desktop's ReferenceResolver serves the search bar, where a name is being typed: it completes the last word, asks for a
// name as the library writes it, and takes a number for any heading that has it ("תניא פרק ב" is a haskama's). Said, the
// words are whole, a comma or "על" is not heard, and "פרק", "שער" and "סימן" tell which heading is meant.

/** The book the words name, at the place they say; at its beginning when [lineId] is null. */
internal class SaidPlace(
    val book: Book,
    val lineId: Long?,
)

/**
 * Finds the source said in words: its book by the library's own names ([library]) and by the title index ([titles], the
 * books its words are found in; none without the index), and its place by the book's headings. [book] is a book by its id.
 */
internal class SaidSource(
    private val library: ReferenceSource,
    private val titles: (String) -> List<TitleBook>,
    private val book: suspend (Long) -> Book?,
) {
    private class Found(
        val book: Long,
        val lineId: Long?,
        val cost: Int = 0,
    )

    private val named = HashMap<List<String>, Map<NameRank, List<Long>>>()
    private val headings = HashMap<Long, List<SaidHeadings>>()

    /**
     * The place [said] names; its book alone when the book has no such place; null when the words are no book's name.
     *
     * The place is followed as far as its words are understood: "סימן א שורה ב" opens at siman א.
     */
    suspend fun find(said: String): SaidPlace? {
        val words = SaidWords.of(said).ifEmpty { return null }
        val found = found(words) ?: return null
        return book(found.book)?.let { SaidPlace(it, found.lineId) }
    }

    private suspend fun found(words: List<String>): Found? {
        for (turned in SaidWords.placeFirst(words)) placed(turned)?.let { return it }
        for (one in SaidWords.inChumashim(words)) placed(one, TITLES)?.let { return it }
        val places = (1 until words.size).filter { SaidWords.isPlace(words, it) }
        for (n in words.size downTo (places.firstOrNull() ?: words.lastIndex) + 1) placed(words.take(n))?.let { return it }
        val ends = places + (1 until words.size).filter { words[it] == "על" }
        for (rank in NameRank.entries) {
            for (n in ends.sortedDescending()) named(words.take(n), rank).firstOrNull()?.let { return Found(it, null) }
        }
        // A title of two words or more is the book, whatever is said after it
        for (n in words.size - 1 downTo 2) {
            for (rank in TITLES) named(words.take(n), rank).firstOrNull()?.let { return Found(it, null) }
        }
        return null
    }

    // The book all of [words] name, or the one the first of them name with a place the others say, the longest name first.
    // Words after a whole title are its place, and never a shorter name's: "דרך ה׳ חלק א" is not in a book called דרך
    private suspend fun placed(
        words: List<String>,
        ranks: List<NameRank> = NameRank.entries,
    ): Found? {
        val title = (words.size downTo 1).firstOrNull { n -> TITLES.any { named(words.take(n), it).isNotEmpty() } } ?: 1
        val names = words.size - 1 downTo title
        for (rank in ranks) {
            named(words, rank).firstOrNull()?.let { return Found(it, null) }
            for (n in names) placedIn(named(words.take(n), rank), SaidWords.steps(words.drop(n)))?.let { return it }
            for (n in names) belowTopic(named(words.take(n), rank), SaidWords.steps(words.drop(n)), rank)?.let { return it }
        }
        return null
    }

    // The first of [books] that has the place; but "סימן א" is rather a siman of one than a perek of another before it
    private suspend fun placedIn(
        books: List<Long>,
        said: List<SaidStep>,
    ): Found? {
        var best: Found? = null
        for (id in books) {
            val found = placeOf(id, said) ?: continue
            if (found.cost < SaidHeadings.OTHER_KIND) return found
            if (best == null || found.cost < best.cost) best = found
        }
        return best
    }

    // "משנה ברורה הלכות שבת סימן שיח": the siman alone, when the book's headings do not have it under these halachos. Of
    // books that share a name, as in "שולחן ערוך הלכות שבת סימן רמב", only the one that has them somewhere
    private suspend fun belowTopic(
        books: List<Long>,
        said: List<SaidStep>,
        rank: NameRank,
    ): Found? {
        val topic = said.takeWhile { it.number == null }
        if (topic.firstOrNull()?.of != "הלכות") return null
        val has = books.filter { id -> rank in TITLES || headings(id).any { it.find(topic)?.steps == topic.size } }
        return placedIn(has, said.drop(topic.size))
    }

    private suspend fun placeOf(
        id: Long,
        said: List<SaidStep>,
    ): Found? {
        val found = headings(id).mapNotNull { it.find(said) }.reduceOrNull(::better) ?: return null
        if (found.steps == said.size) return Found(id, found.node.lineId, found.cost)
        // Numbers below the headings: a pasuk, a halacha, by the line's citation ("בראשית כג, ב")
        val below = said.drop(found.steps)
        if (below.any { it.number == null || it.isParasha } || library.toc(id).none { it.id == found.node.id }) return null
        val numbers = said.mapNotNull { it.number }
        val line =
            library.linesOf(found.node.id).firstOrNull { SaidWords.citation(it.heRef ?: "").take(numbers.size) == numbers }
        return line?.let { Found(id, it.id, found.cost) }
    }

    private suspend fun headings(id: Long): List<SaidHeadings> =
        headings.getOrPut(id) { (listOf(library.toc(id)) + library.altTocs(id)).map(::SaidHeadings) }

    private suspend fun named(
        name: List<String>,
        rank: NameRank,
    ): List<Long> = named.getOrPut(name) { booksNamed(name) }[rank].orEmpty()

    private suspend fun booksNamed(name: List<String>): Map<NameRank, List<Long>> {
        val said = SaidName(name)
        val written = name.joinToString(" ")
        // Without the title index "רש״י בראשית" is still looked for as the library writes it, "רש״י על בראשית"; and an
        // acronym said with the article, "הסמ״ק", is written without it
        val other = if (name.size > 1) "${name[0]} על ${name.drop(1).joinToString(" ")}" else written.removePrefix("ה")
        val known =
            (library.booksNamed(written) + library.booksNamed(other)).associate {
                it.id to TitleBook(it.id, it.title, it.categoryId, it.order, it.isBaseBook, emptyList(), emptyList(), emptyList())
            }
        val books = known + titles(said.words).associateBy { it.id }
        return books.values
            .mapNotNull { said.match(it, it.id in known) }
            .sortedWith(
                compareByDescending<NameMatch> { it.score }
                    .thenByDescending { it.book.isBaseBook }
                    .thenBy { it.book.order }
                    .thenBy { it.book.title.length }
                    .thenBy { it.book.title },
            ).groupBy({ it.rank }, { it.book.id })
            // A name like "רש״י" is of eighty books
            .mapValues { (_, ids) -> ids.take(MAX_BOOKS) }
    }

    private companion object {
        const val MAX_BOOKS = 12
        val TITLES = listOf(NameRank.SAME, NameRank.TITLE)
    }
}

/**
 * How a name names a book, the nearest first: it is the title to the letter, or in another spelling; it begins the title,
 * or is another name the library has for it, of a base book and then of any other; its words are all in the title.
 *
 * A title that is only a part of the words, with the rest of them in its headings, comes before a book that has them all:
 * "טור אורח חיים" is the Tur's.
 */
private enum class NameRank { SAME, TITLE, BASE, OTHER, LOOSE }

private class NameMatch(
    val book: TitleBook,
    val rank: NameRank,
    val score: Double,
)

/** A name said, against the titles of the library. */
private class SaidName(
    private val name: List<String>,
) {
    /** The words of the name that tell one book from another. */
    val words: String = name.filterNot { it in LEFT_OUT }.ifEmpty { name }.joinToString(" ")
    private val said = TitleText.queryTokens(words)

    // "שו״ת הריב״ש" is תשובות הריב״ש, and "שו״ת הרשב״א" none of his commentaries
    private val responsa = name.first() == RESPONSA[0]

    /** How the name names [book], which the library knows by it when [known]; null when it does not. */
    fun match(
        book: TitleBook,
        known: Boolean,
    ): NameMatch? {
        if (TitleText.words(book.title) == TitleText.words(name.joinToString(" "))) return NameMatch(book, NameRank.SAME, BEGUN)
        // After "על" or "מסכת" the rest of the name is to come
        if (name.size > 1 && name.last() in LEFT_OUT - HOLY) return null
        val title = wordsOf(book.title)
        if (title.size in reached(title)) return NameMatch(book, NameRank.TITLE, BEGUN)
        // A number or "פרק" at the end is of the place, unless the book's name has it
        val ofPlace = SaidWords.isOfPlace(name.last())
        val rank = if (book.isBaseBook) NameRank.BASE else NameRank.OTHER
        return when {
            !ofPlace && begins(book.title) -> NameMatch(book, rank, if (responsa && isResponsa(book.title)) SAID else BEGUN)
            known -> NameMatch(book, rank, KNOWN)
            ofPlace -> null
            else -> shared(title, book.acronyms)?.let { NameMatch(book, NameRank.LOOSE, it) }
        }
    }

    // The name begins the title, or a part of it: "הלכות שבת" is משנה תורה, הלכות שבת
    private fun begins(title: String): Boolean =
        (listOf(0) + PARTS.findAll(title).map { it.range.last + 1 }).any { reached(wordsOf(title.substring(it))).isNotEmpty() }

    private fun isResponsa(title: String): Boolean = TitleText.words(title).first() in RESPONSA

    // How much of the [title] and of the name are each other's, up to 1; null when a word of the name is not of the book, or
    // the name is too little of it: "אבן שלמה" is not אזהרות לרבי שלמה אבן גבירול
    private fun shared(
        title: List<String>,
        acronyms: List<String>,
    ): Double? {
        val known by lazy { acronyms.mapNotNullTo(HashSet()) { TitleText.words(it).singleOrNull() } }
        var inTitle = 0
        var all = 0
        var enough = ENOUGH
        for (token in said) {
            // One word in the middle of a title is no name of it: "מרדכי" is not לבוש מרדכי
            val reading =
                readings(token).firstOrNull { r -> said.size > 1 && r.all { word -> title.any { SaidWords.same(it, word) } } }
            if (reading == null) {
                if (token.typed.joinToString("") !in known) return null
                enough = 0.0
            }
            inTitle += reading?.size ?: 0
            all += reading?.size ?: 1
        }
        return (2.0 * inTitle / (title.size + all)).takeIf { it >= enough }
    }

    // How many of the [title]'s words the name may be, from the first one on; none when the title begins otherwise
    private fun reached(title: List<String>): Set<Int> =
        said.fold(setOf(0)) { reached, token ->
            reached.flatMapTo(HashSet()) { at ->
                readings(token)
                    .filter { r -> at + r.size <= title.size && r.indices.all { SaidWords.same(title[at + it], r[it]) } }
                    .map { at + it.size }
            }
        }

    private fun readings(token: TitleText.QueryToken) = (token.readings + listOf(token.typed)).distinct()

    private fun wordsOf(title: String): List<String> {
        val words = TitleText.words(title)
        return words.filterNot { it in LEFT_OUT || (responsa && it in RESPONSA) }.ifEmpty { words }
    }

    private companion object {
        // The volumes of one work are all begun by its name; the library's other name for a book is less than its title
        const val SAID = 2.0
        const val BEGUN = 1.0
        const val KNOWN = 0.75
        const val ENOUGH = 0.6

        // "משנה תורה, הלכות שבת", "תורת משה - אלשיך", "משנה אבות"
        val PARTS = Regex(", | - |^משנה ")

        val RESPONSA = listOf("שות", "תשובות")

        // Said or not, they do not tell one book from another
        const val HOLY = "הקדוש"
        val LEFT_OUT = setOf("על", "ספר", "מסכת", "חלק", "שות", "מדרש", "חידושי", "חדושי", "רבי", "רבינו", "רבנו", HOLY)
    }
}
