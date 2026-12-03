package io.github.kdroidfilter.seforimapp.android.search

import android.util.Log
import app.cash.sqldelight.db.QueryResult
import io.github.kdroidfilter.seforimapp.android.data.LibraryCatalog
import io.github.kdroidfilter.seforimapp.android.data.LibraryStore
import io.github.kdroidfilter.seforimapp.features.search.domain.BaseBooks
import io.github.kdroidfilter.seforimapp.features.search.domain.CategoryHit
import io.github.kdroidfilter.seforimapp.features.search.domain.CategorySuggestions
import io.github.kdroidfilter.seforimapp.features.search.domain.CommentaryGroups
import io.github.kdroidfilter.seforimlibrary.core.models.CatalogBook
import io.github.kdroidfilter.seforimlibrary.core.models.CatalogCategory
import io.github.kdroidfilter.seforimlibrary.core.models.PrecomputedCatalog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Port of Pardes desktop's features/search/domain/LibraryCategories.kt: the library's categories, for the search, each
 * with its path (what the bar suggests) and the books it searches, all those under it or its base books alone (the
 * texts without their commentaries: תלמוד's tractates, the מהר״ל's books without the notes on them; desktop's
 * BaseBooks, compiled unchanged, tells them apart).
 *
 * Read once for the app, every tab, from the library's catalog ([LibraryCatalog.readCatalog]: catalog.pb, or the
 * database's tree without it) and its commentary links (one query), and again when the library changes: a category's
 * books cost no query.
 *
 * The commentaries on one book of one time (ראשונים על בבא בתרא, desktop's [CommentaryGroups], af94fd72) are searched as
 * categories are, under ids of their own: [named] offers them, [hit] and [bookIds] know them.
 */
class LibraryCategories private constructor(
    private val entries: Map<Long, Entry>,
    // Each book of the catalog: its title and category (Pardes desktop's books())
    private val books: Map<Long, CatalogBook> = emptyMap(),
    // Each book's commentaries (the books linked to it as such), read with the categories (Pardes desktop 24f7c58e)
    private val commentaries: Map<Long, LongArray> = emptyMap(),
    // The commentaries on a book by their time (CommentaryGroups), read with the categories
    private val groups: Map<Long, Entry> = emptyMap(),
    /** The catalog's top categories, each with all it holds: Pardes desktop's search's tree of books (SearchTree.kt). */
    val roots: List<CatalogCategory> = emptyList(),
) {
    // One category: as the bar shows it, and the books under it (its subcategories' too)
    private class Entry(val hit: CategoryHit, val bookIds: LongArray, val baseBookIds: LongArray)

    /** Every category, in the library's order (a parent before its subcategories), with its path. */
    fun categories(): List<CategoryHit> = entries.values.map { it.hit }

    /**
     * What [query] names to search in, as typed in the bar: the commentaries on a book by their time
     * ([CommentaryGroups.match]: `ראשונים על בבא בתרא`), then the categories ([CategorySuggestions.match]), [limit] of
     * these at most.
     */
    fun named(query: String, limit: Int): List<CategoryHit> =
        CommentaryGroups.match(query, groups.values.map { it.hit }, MAX_GROUPS) + CategorySuggestions.match(query, categories(), limit)

    /** [categoryId] as the bar shows it, whole or [baseBooksOnly]; null for a category the library doesn't have. */
    fun hit(categoryId: Long, baseBooksOnly: Boolean = false): CategoryHit? = entry(categoryId)?.hit?.copy(baseBooksOnly = baseBooksOnly)

    /** Whether [categoryId] holds base books and others: in its base books alone it is another search. */
    fun hasBaseBooksAndOthers(categoryId: Long): Boolean = entry(categoryId)?.hit?.hasBaseBooksAndOthers == true

    // A category of the library, or a group of commentaries searched as one
    private fun entry(categoryId: Long): Entry? = entries[categoryId] ?: groups[categoryId]

    /**
     * The books a search in [categoryId] runs in: all those under it (its subcategories' too), or [baseBooksOnly] its
     * base books alone. Empty for a category the library doesn't have.
     */
    fun bookIds(categoryId: Long, baseBooksOnly: Boolean = false): List<Long> =
        entry(categoryId)?.let { (if (baseBooksOnly) it.baseBookIds else it.bookIds).asList() }.orEmpty()

    /**
     * [bookId]'s title and the titles of its categories, the root first: where the book stands, whatever ids a library
     * gives it. Null for a book the catalog doesn't have.
     */
    fun bookPlace(bookId: Long): Pair<String, List<String>>? {
        val book = books[bookId] ?: return null
        val path = entries[book.categoryId]?.hit?.path ?: return null
        return book.title to path
    }

    // Every book's place in the library's order, worked out once
    @Volatile
    private var order: Map<Long, Int>? = null

    /**
     * Every book's place in the library's order (a category's own books, then its subcategories'), for a list of results
     * in that order (Pardes desktop ce4b774d); empty when the library has no categories.
     */
    fun bookOrder(): Map<Long, Int> =
        order ?: run {
            val placed = HashMap<Long, Int>()
            // A top category holds every book under it, in order
            entries.values.filter { it.hit.path.size == 1 }.forEach { top -> top.bookIds.forEach { book -> placed.getOrPut(book) { placed.size } } }
            placed.also { if (it.isNotEmpty()) order = it }
        }

    /** Every book of the catalog, by id, with its title and category (Pardes desktop's books()). */
    fun books(): Map<Long, CatalogBook> = books

    /** The commentaries on [bookId] (the books the library links to it as such), by id, with their titles. */
    fun commentariesOn(bookId: Long): Map<Long, String> {
        val ids = commentaries[bookId] ?: return emptyMap()
        val titles = LinkedHashMap<Long, String>()
        for (id in ids) books[id]?.let { titles[id] = it.title }
        return titles
    }

    companion object {
        private val mutex = Mutex()

        @Volatile
        private var cached: Pair<String, LibraryCategories>? = null

        /** The installed library's categories, read once: off the main thread. */
        suspend fun load(store: LibraryStore): LibraryCategories = mutex.withLock {
            val stamp = LibraryCatalog.catalogStamp(store)
            cached?.takeIf { it.first == stamp }?.let { return@withLock it.second }
            val catalog = LibraryCatalog.readCatalog(store)
            val links = withContext(Dispatchers.IO) { commentaries(store) }
            val built = withContext(Dispatchers.Default) { of(catalog, links.mapValues { (_, commented) -> commented.keys.toLongArray() }, links) }
            if (built.entries.isNotEmpty()) cached = stamp to built
            built
        }

        /**
         * The categories of [catalog]; [commented] gives each commentary the books it comments on (desktop's
         * BaseBooks.COMMENTARY_PAIRS_SQL), which tells a category's base books apart where none is curated ([BaseBooks]).
         */
        fun of(
            catalog: PrecomputedCatalog,
            commented: Map<Long, LongArray> = emptyMap(),
            // [commented] with each pair's links: what the commentaries on a book by their time need (CommentaryGroups)
            counted: Map<Long, Map<Long, Int>> = emptyMap(),
        ): LibraryCategories {
            val books = BaseBooks.of(catalog.rootCategories, commented)
            val result = LinkedHashMap<Long, Entry>()
            val byId = HashMap<Long, CatalogBook>()

            // Lists [category] before its subcategories
            fun walk(category: CatalogCategory, parentPath: List<String>) {
                val path = parentPath + category.title
                val its = books[category.id]
                result[category.id] = Entry(
                    CategoryHit(category.id, path, hasBaseBooksAndOthers = its?.hasBaseBooksAndOthers == true),
                    its?.all ?: LongArray(0),
                    its?.base ?: LongArray(0),
                )
                category.books.forEach { byId[it.id] = it }
                category.subcategories.forEach { walk(it, path) }
            }
            catalog.rootCategories.forEach { walk(it, emptyList()) }
            // The other way round from [commented]: each book with the commentaries on it
            val on = HashMap<Long, MutableList<Long>>()
            commented.forEach { (commentary, commentedBooks) -> commentedBooks.forEach { on.getOrPut(it) { ArrayList(4) } += commentary } }
            val groups = CommentaryGroups.of(catalog.rootCategories, counted).associate { it.hit.id to Entry(it.hit, it.bookIds, it.bookIds) }
            return LibraryCategories(result, byId, on.mapValues { it.value.toLongArray() }, groups, catalog.rootCategories)
        }

        /**
         * The library's commentaries, the books they comment on and their links to each (desktop CommentaryLinks.counted,
         * BaseBooks.COMMENTARY_PAIRS_SQL's pairs counted), in one query; empty when it can't be read.
         */
        private fun commentaries(store: LibraryStore): Map<Long, Map<Long, Int>> = runCatching {
            val counts = HashMap<Long, MutableMap<Long, Int>>()
            store.driver().executeQuery(
                identifier = null,
                sql = COUNTED_PAIRS_SQL,
                mapper = { cursor ->
                    while (cursor.next().value) counts.getOrPut(cursor.getLong(0)!!) { HashMap(2) }[cursor.getLong(1)!!] = cursor.getLong(2)!!.toInt()
                    QueryResult.Unit
                },
                parameters = 0,
            )
            counts
        }.onFailure { Log.w("LibraryCategories", "commentaries", it) }.getOrDefault(emptyMap())

        // Desktop CommentaryLinks.COUNTED_PAIRS_SQL: BaseBooks.COMMENTARY_PAIRS_SQL's pairs, each with its links
        private const val COUNTED_PAIRS_SQL =
            "SELECT l.targetBookId, l.sourceBookId, COUNT(*) FROM link l " +
                "JOIN connection_type ct ON ct.id = l.connectionTypeId " +
                "WHERE ct.name IN ('COMMENTARY', 'SUPER_COMMENTARY', 'TARGUM', 'PARSHANUT', 'DIBUR_HAMATCHIL') " +
                "AND l.sourceBookId != l.targetBookId GROUP BY l.targetBookId, l.sourceBookId"

        // The groups a text names are few: the book's commentaries of each time it names
        private const val MAX_GROUPS = 3
    }
}
