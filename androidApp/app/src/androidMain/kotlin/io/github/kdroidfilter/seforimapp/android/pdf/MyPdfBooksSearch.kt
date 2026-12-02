// Android variant of Pardes desktop's SeforimApp/src/jvmMain/.../features/pdf/MyPdfBooksSearch.kt (requests 51 and 54
// of its stage 2), same package and names, word for word but for what Android has: the book tree's search result its
// BookTreeFilter (the books by category) where desktop's is its BookFilterResult; the search bar's suggestions Android's
// own rows (PdfBookSuggestion); the library read by the callers.
package io.github.kdroidfilter.seforimapp.features.pdf

import io.github.kdroidfilter.seforimapp.android.ui.library.BookTreeFilter
import io.github.kdroidfilter.seforimlibrary.core.models.Book

/** A PDF book the search bar suggests: the [book], and its path as the bar shows a book's ("הספרים שלי", its folders). */
internal class PdfBookSuggestion(
    val book: Book,
    val path: List<String>,
)

/**
 * The books of [library] whose titles hold every word of [query] ([pdfBooksNamed]), [MOST_SUGGESTED] at most, each with
 * its path as the search bar shows a book's: "הספרים שלי", its folders, its title. Nothing for a query shorter than
 * [minLength], the bar's books' shortest.
 */
internal fun pdfBookSuggestions(
    query: String,
    library: PdfLibrary,
    minLength: Int,
): List<PdfBookSuggestion> {
    if (query.trim().length < minLength) return emptyList()
    val byId = library.categoriesById()
    return pdfBooksNamed(query, library).take(MOST_SUGGESTED).map { book ->
        val folders = generateSequence(byId[book.categoryId]) { it.parentId?.let(byId::get) }.map { it.title }.toList().asReversed()
        PdfBookSuggestion(book, listOf(MY_PDF_BOOKS) + folders + book.title)
    }
}

/**
 * [result] with the books of [library] whose titles hold every word of [query] (their points, quotes and case left
 * aside) shown before the library's: under "הספרים שלי" and their folders' categories, all open, and first among the
 * matches the arrows and Enter go through. The first of them is the best match, unless the library's is named exactly
 * as typed: a long list of the library's books, found by acronyms and beginnings of words, hid them.
 */
internal fun withMyPdfBooks(
    result: BookTreeFilter,
    query: String,
    library: PdfLibrary,
): BookTreeFilter {
    val found = pdfBooksNamed(query, library)
    if (found.isEmpty()) return result
    // Each book's categories up to "הספרים שלי", in the order the tree has them
    val byId = library.categoriesById()
    val shown = HashSet<Long>()
    for (book in found) {
        var id: Long? = book.categoryId
        while (id != null && id != MY_BOOKS_CATEGORY && shown.add(id)) id = byId[id]?.parentId
    }
    val children = result.children.toMutableMap()
    for ((parent, kids) in library.children) {
        kids.filter { it.id in shown }.takeIf { it.isNotEmpty() }?.let { children[parent] = it }
    }
    val books = result.books.toMutableMap()
    for ((category, list) in found.groupBy { it.categoryId }) books[category] = books[category].orEmpty() + list
    val libraryBest =
        result.bestMatchId?.let { id -> result.books.values.firstNotNullOfOrNull { list -> list.firstOrNull { it.id == id } } }
    return result.copy(
        roots = listOf(myBooksCategory(MY_PDF_BOOKS)) + result.roots,
        children = children,
        books = books,
        matchIds = found.map { it.id } + result.matchIds,
        bestMatchId = libraryBest?.takeIf { plain(it.title) == plain(query) }?.id ?: found.first().id,
    )
}

/** The books of [library] whose titles hold every word of [query], their points, quotes and case left aside. */
internal fun pdfBooksNamed(
    query: String,
    library: PdfLibrary,
): List<Book> {
    val words = plain(query).split(' ').filter { it.isNotEmpty() }
    return if (words.isEmpty()) emptyList() else library.books.filter { book -> plain(book.title).let { t -> words.all(t::contains) } }
}

// The folders' categories by their id, "הספרים שלי" itself not among them
private fun PdfLibrary.categoriesById() =
    children.values
        .flatten()
        .associateBy { it.id }

// A title or a query as compared: no points or cantillation, no quotes, one case, single spaces
private fun plain(text: String): String =
    text
        .filterNot { it in '֑'..'ׇ' || it in QUOTES }
        .lowercase()
        .replace(SPACES, " ")
        .trim()

private const val QUOTES = "\"'״׳`"

// As many of the user's books as the search bar suggests after the library's
private const val MOST_SUGGESTED = 8
private val SPACES = Regex("\\s+")
