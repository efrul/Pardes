package io.github.kdroidfilter.seforimapp.features.search

import androidx.compose.runtime.mutableStateMapOf
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import io.github.kdroidfilter.seforim.tabs.SearchScope
import io.github.kdroidfilter.seforimapp.framework.di.AppScope
import io.github.kdroidfilter.seforimlibrary.core.models.CatalogCategory

// A search's tree of books apart from its drawing (SearchTree.kt): which tabs show it, what a search has marked in it
// and in the tabs above its results, and the library's shape the marks follow. Kept apart for Pardes for Android, which
// compiles this file as it is and draws the tree its own way.

/**
 * Which search tabs show their tree of books, by the tab's id: a tab's own, closed until the reader opens it there,
 * whatever another tab has (the user's word on the testers' build, where one setting showed it in every tab: "עץ
 * הספרים יהיה סגור ברירת מחדל גם אם לשונית קודמת הוא פתוח"). Kept while the app runs.
 */
@Inject
@SingleIn(AppScope::class)
class SearchTrees {
    private val shown = mutableStateMapOf<String, Boolean>()

    /** Whether the search tab [tabId] shows its tree. */
    fun isShown(tabId: String): Boolean = shown[tabId] == true

    /** The tree of the search tab [tabId] shown, or hidden when it was. */
    fun toggle(tabId: String) {
        shown[tabId] = !isShown(tabId)
    }
}

/**
 * What a search has marked, to show alone and to be searched again in: its [categories], a category marked with all
 * those under it, and its [books]. The tabs picked above the results and the checks of the tree of books are both
 * these, and go one way (the user's word on the testers' build: "סימון לבד יהיה כמו בסימון טאב של קטגוריה - רק יסנן
 * ויאפשר מיד חיפוש מחדש - קוד משותף").
 */
internal data class SearchMarks(
    val categories: Set<Long> = emptySet(),
    val books: Set<Long> = emptySet(),
) {
    /** These with the category [id] marked or no longer, as the library's [shape] has it; alone, where it is not known. */
    fun category(
        id: Long,
        marked: Boolean,
        shape: LibraryShape?,
    ): SearchMarks =
        when {
            shape == null -> copy(categories = if (marked) categories + id else categories - id)
            marked -> shape.with(this, id)
            else -> shape.without(this, id)
        }

    /** These with the book [id] marked or no longer. */
    fun book(
        id: Long,
        marked: Boolean,
        shape: LibraryShape?,
    ): SearchMarks =
        when {
            shape == null -> copy(books = if (marked) books + id else books - id)
            marked -> shape.withBook(this, id)
            else -> shape.withoutBook(this, id)
        }

    /** Where these search, with nothing known of the library: every category and book marked. */
    fun scope(): SearchScope? = scopeOf(categories.toList(), books.toList())
}

/**
 * The categories a search of [this] scope runs in when they are all it runs in: none for the whole library, one, or
 * several together; null for any other scope (a book, an author's books, books among the categories). There the marks
 * and the bar are one: what is marked is where the bar searches.
 */
internal fun SearchScope.categoriesAlone(): List<Long>? =
    when (this) {
        SearchScope.Global -> emptyList()
        is SearchScope.Category -> listOf(categoryId)
        is SearchScope.Multi -> categoryIds.takeIf { bookIds.isEmpty() }
        else -> null
    }

/**
 * Whether the bar of a search of [this] scope shows the search's marks: the whole library's, categories', or several
 * books and categories'. Inside one book, or an author's books, the bar stays the reader's own choice.
 */
internal fun SearchScope.barFollowsMarks(): Boolean =
    this == SearchScope.Global || this is SearchScope.Category || this is SearchScope.Multi

/**
 * [this], where a search's marks search, with each of its categories that [wide], the search's own scope, has in its
 * base books alone searched so again: the status line's choice stays with a category as long as it is marked.
 */
internal fun SearchScope.baseOnlyAs(wide: SearchScope): SearchScope {
    val baseOnly =
        when (wide) {
            is SearchScope.Category -> listOfNotNull(wide.categoryId.takeIf { wide.baseBooksOnly })
            is SearchScope.Multi -> wide.baseOnlyCategoryIds
            else -> emptyList()
        }
    return when (this) {
        is SearchScope.Category -> copy(baseBooksOnly = categoryId in baseOnly)
        is SearchScope.Multi -> copy(baseOnlyCategoryIds = categoryIds.filter { it in baseOnly })
        else -> this
    }
}

/** Where [categories] and [books] search: a category, a book, several together; null with none. */
internal fun scopeOf(
    categories: List<Long>,
    books: List<Long>,
): SearchScope? =
    when {
        categories.isEmpty() && books.isEmpty() -> null
        books.isEmpty() && categories.size == 1 -> SearchScope.Category(categories.single())
        categories.isEmpty() && books.size == 1 -> SearchScope.Book(books.single())
        else -> SearchScope.Multi(bookIds = books, categoryIds = categories)
    }

/**
 * The library's shape, for a search's marks and its tree of books: its catalog's top categories ([roots], each with
 * all it holds), each category's parent, the categories right under it and its own books, and each book's category, in
 * the library's order.
 */
internal class LibraryShape(
    val roots: List<CatalogCategory>,
) {
    private val parents = HashMap<Long, Long?>()
    private val children = HashMap<Long, List<Long>>()
    private val ownBooks = HashMap<Long, List<Long>>()
    private val categoryOf = HashMap<Long, Long>()
    private val places = HashMap<Long, Int>()

    init {
        fun walk(category: CatalogCategory) {
            places[category.id] = places.size
            parents[category.id] = category.parentId
            children[category.id] = category.subcategories.map { it.id }
            ownBooks[category.id] = category.books.map { it.id }
            category.books.forEach { book ->
                categoryOf[book.id] = category.id
                places[-book.id] = places.size
            }
            category.subcategories.forEach(::walk)
        }
        roots.forEach(::walk)
    }

    // The category [id] and all those under it
    private fun under(id: Long): List<Long> = listOf(id) + children[id].orEmpty().flatMap(::under)

    // The categories above [id], the nearest first
    private fun above(id: Long): List<Long> = generateSequence(parents[id]) { parents[it] }.toList()

    /** [marks] with the category [id], and so every category under it; the books marked under it are its own already. */
    fun with(
        marks: SearchMarks,
        id: Long,
    ): SearchMarks {
        val all = under(id)
        return SearchMarks(marks.categories + all, marks.books - all.flatMapTo(HashSet()) { ownBooks[it].orEmpty() })
    }

    /**
     * [marks] without the category [id] and what is under it. Under a marked category, that one is marked no longer
     * either: its other categories stay marked, and its own books are marked one by one.
     */
    fun without(
        marks: SearchMarks,
        id: Long,
    ): SearchMarks {
        val gone = under(id)
        val opened = above(id).filter { it in marks.categories }
        return SearchMarks(
            categories = marks.categories - gone.toSet() - opened.toSet(),
            books = marks.books - gone.flatMapTo(HashSet()) { ownBooks[it].orEmpty() } + opened.flatMap { ownBooks[it].orEmpty() },
        )
    }

    /** [marks] with the book [id], unless a category it is under is marked. */
    fun withBook(
        marks: SearchMarks,
        id: Long,
    ): SearchMarks = if (categoryOf[id] in marks.categories) marks else marks.copy(books = marks.books + id)

    /** [marks] without the book [id]: marked with its category, that one's other books are marked one by one. */
    fun withoutBook(
        marks: SearchMarks,
        id: Long,
    ): SearchMarks {
        val category = categoryOf[id]
        val opened = (listOfNotNull(category) + category?.let(::above).orEmpty()).filter { it in marks.categories }
        return SearchMarks(marks.categories - opened.toSet(), marks.books + opened.flatMap { ownBooks[it].orEmpty() } - id)
    }

    /**
     * Where [marks] search: their categories that are under none of them, and their books under none, each in the
     * library's order; null with nothing marked.
     */
    fun scopeOf(marks: SearchMarks): SearchScope? =
        scopeOf(
            categories = marks.categories.filter { parents[it] !in marks.categories }.sortedBy { places[it] ?: Int.MAX_VALUE },
            books = marks.books.filter { categoryOf[it] !in marks.categories }.sortedBy { places[-it] ?: Int.MAX_VALUE },
        )
}
