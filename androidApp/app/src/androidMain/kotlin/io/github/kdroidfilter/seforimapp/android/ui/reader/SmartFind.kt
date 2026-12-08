package io.github.kdroidfilter.seforimapp.android.ui.reader

import io.github.kdroidfilter.seforim.htmlparser.plainTextFromHtml
import io.github.kdroidfilter.seforimapp.features.bookcontent.usecases.BookFindMatches
import io.github.kdroidfilter.seforimapp.features.bookcontent.usecases.findInBook
import io.github.kdroidfilter.seforimlibrary.core.models.Line
import io.github.kdroidfilter.seforimlibrary.search.SearchEngine
import io.github.kdroidfilter.seforimlibrary.search.SearchFacets
import io.github.kdroidfilter.seforimlibrary.search.SearchSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

// The reader's find beside Zayit's (features/bookcontent/usecases/BookFindMatches.kt, which the build compiles as it
// is): desktop BookContentView's smart find, the lines it lights, and the find in a library without a full-text index.

/** Whether the line [lineId] at [lineIndex] holds matches: the first line from [lineIndex] on that does is this one. */
fun BookFindMatches.hasLine(lineIndex: Int, lineId: Long): Boolean =
    nextAfterLine(lineIndex - 1, forward = true)?.let { it.lineIndex == lineIndex && it.lineId == lineId } == true

/**
 * The search of a library copied without its full-text index (seforim.db.lucene; SearchService.engine is null): it
 * finds nothing, so [findInBook] scans the book, as desktop's does when the index can't answer.
 */
object NoTextIndex : SearchEngine {
    override fun openSession(
        query: String,
        near: Int,
        bookFilter: Long?,
        categoryFilter: Long?,
        bookIds: Collection<Long>?,
        lineIds: Collection<Long>?,
        baseBookOnly: Boolean,
    ): SearchSession? = null

    override fun searchBooksByTitlePrefix(query: String, limit: Int) = emptyList<Long>()

    override fun buildSnippet(rawText: String, query: String, near: Int) = rawText

    override fun computeFacets(
        query: String,
        near: Int,
        bookFilter: Long?,
        categoryFilter: Long?,
        bookIds: Collection<Long>?,
        lineIds: Collection<Long>?,
        baseBookOnly: Boolean,
    ): SearchFacets? = null

    override fun close() = Unit
}

/**
 * Desktop's smart find (BookContentView semanticFind + [BookFindMatches.ofLines]): where the search finds by meaning
 * (Pardes's semantic pack installed, [SearchEngine.highlightsByMeaning]), the [SMART_FIND_LIMIT] lines of [bookId] it
 * ranks first, the query's words fused with the lines closest in meaning, one match each, as Pardes desktop's; each
 * is lit with [SearchEngine.highlights]. Elsewhere the lines the search finds by its words ([findSearchMatchesInBook]).
 */
suspend fun findSmartMatchesInBook(
    searchEngine: SearchEngine,
    loadLines: suspend (List<Long>) -> List<Line>,
    bookId: Long,
    query: String,
): BookFindMatches {
    if (!searchEngine.highlightsByMeaning(query)) return findSearchMatchesInBook(searchEngine, loadLines, bookId, query)
    val ids = withContext(Dispatchers.Default) { searchEngine.semanticFind(query, bookId, SMART_FIND_LIMIT) }
    return BookFindMatches.ofLines(loadLines(ids))
}

/**
 * Desktop's smart find on a search result (BookContentView semanticFind + [BookFindMatches.ofLines]) with the
 * lexical engine alone, as desktop's community build has no meaning search: the lines of [bookId] the search for
 * [query] finds, one match each, lit with the search's own highlighting ([SearchEngine.highlightRanges]), all their
 * spans at once. A literal find would miss what the search highlights: the words apart ("תהו ... ובהו"), other
 * spellings ("תוהו ובוהו") and inflections. Only the lines that highlighting lights count, so the counter and ▲ ▼ go
 * over exactly what is lit.
 */
suspend fun findSearchMatchesInBook(
    searchEngine: SearchEngine,
    loadLines: suspend (List<Long>) -> List<Line>,
    bookId: Long,
    query: String,
): BookFindMatches = withContext(Dispatchers.Default) {
    val ids = LinkedHashSet<Long>()
    withContext(Dispatchers.IO) {
        // Paged without snippets (ids only). Cancelled between pages, never interrupted (see SearchService.countFacets)
        searchEngine.openSession(query, SEARCH_NEAR, bookFilter = bookId)?.use { session ->
            while (true) {
                ensureActive()
                val page = session.nextPage(FIND_CHUNK, snippets = false) ?: break
                page.hits.forEach { if (it.bookId == bookId) ids += it.lineId }
                if (page.isLastPage) break
            }
        }
    }
    val lit = ArrayList<Line>()
    for (chunk in ids.toList().chunked(FIND_CHUNK)) {
        for (line in loadLines(chunk)) {
            ensureActive()
            if (searchEngine.highlightRanges(plainTextFromHtml(line.content), query).isNotEmpty()) lit += line
        }
    }
    BookFindMatches.ofLines(lit)
}

// Lines read per DB query: bounds memory, and stays under SQLite's bound-parameter limit
private const val FIND_CHUNK = 500

// The search screen's proximity (desktop ExecuteSearchUseCase.DEFAULT_NEAR): the lines it listed for this book
private const val SEARCH_NEAR = 5

// Desktop BookContentView's: the lines closest in meaning fetched for a query in the book
private const val SMART_FIND_LIMIT = 60
