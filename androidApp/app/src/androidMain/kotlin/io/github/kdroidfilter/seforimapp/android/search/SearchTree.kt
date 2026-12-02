// Android variant of Pardes desktop's SeforimApp/src/jvmMain/.../features/search/SearchTree.kt (9c56b4ac, 7fd52aa2,
// 3d9693cb), same package and names. Android: the marks name Android's own SearchScope (the same shapes as desktop's),
// [SearchTrees] is an object where desktop's is in its Metro graph, and the tree's nodes are the search's own
// (SearchTreeCategory with its books). Desktop's toggle through the book tree's event (SearchTreeToggle) is the search's
// rail button here. The marks' rules, the library's shape and the whole tree with what was found are desktop's.
package io.github.kdroidfilter.seforimapp.features.search

import androidx.compose.runtime.mutableStateMapOf
import io.github.kdroidfilter.seforimapp.android.data.SearchScope
import io.github.kdroidfilter.seforimapp.android.ui.search.SearchTreeBook
import io.github.kdroidfilter.seforimapp.android.ui.search.SearchTreeCategory
import io.github.kdroidfilter.seforimlibrary.core.models.CatalogCategory
import io.github.kdroidfilter.seforimlibrary.core.models.toBook
import io.github.kdroidfilter.seforimlibrary.core.models.toCategory

/**
 * Which search tabs show their tree of books, by the tab's id: a tab's own, closed until the reader opens it there,
 * whatever another tab has. Kept while the app runs.
 */
object SearchTrees {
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
 * these, and go one way.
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
}

/**
 * Whether the bar of a search of [this] scope shows the search's marks: the whole library's, categories', or several
 * books and categories'. Inside one book, or an author's books, the bar stays the reader's own choice.
 */
internal fun SearchScope.barFollowsMarks(): Boolean =
    this == SearchScope.Global || this is SearchScope.Category || this is SearchScope.Multi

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
     * [marks] without the category [id] and those under it; a category above it that was marked is no longer, its
     * other categories and books staying marked one by one.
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

    /** The book [id]'s category, or null for a book the library's catalog does not have. */
    fun categoryOf(id: Long): Long? = categoryOf[id]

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

/**
 * The library's whole tree as a search's tree of books shows it ([roots], its catalog's): every category and every
 * book, in the library's order, each with what the search found in it ([found], the results' own tree, and the counts
 * of its books, [bookCounts]) and none where it found nothing. So that what was not found in can be checked too, and
 * searched again in.
 */
internal fun libraryTree(
    roots: List<CatalogCategory>,
    found: List<SearchTreeCategory>,
    bookCounts: Map<Long, Int>,
): List<SearchTreeCategory> {
    val inCategory = HashMap<Long, Int>()

    fun count(node: SearchTreeCategory) {
        inCategory[node.category.id] = node.count
        node.children.forEach(::count)
    }
    found.forEach(::count)

    fun node(category: CatalogCategory): SearchTreeCategory =
        SearchTreeCategory(
            category = category.toCategory(),
            count = inCategory[category.id] ?: 0,
            children = category.subcategories.map(::node),
            books = category.books.map { SearchTreeBook(it.toBook(), bookCounts[it.id] ?: 0) },
        )
    return roots.map(::node)
}
