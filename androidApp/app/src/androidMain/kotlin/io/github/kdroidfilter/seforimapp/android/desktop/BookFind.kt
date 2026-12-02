// Android's side of desktop's features/bookcontent/usecases/BookFindMatches.kt, for Pardes desktop's files that Android
// compiles as they are: desktop's names, given the reader's own find (ui/reader/BookFindMatches.kt, a port of desktop's).
package io.github.kdroidfilter.seforimapp.features.bookcontent.usecases

import io.github.kdroidfilter.seforimlibrary.core.models.Line
import io.github.kdroidfilter.seforimlibrary.search.SearchEngine
import io.github.kdroidfilter.seforimapp.android.ui.reader.findInBook as readerFind

/** The matches of a find in a whole book: the reader's own. */
typealias BookFindMatches = io.github.kdroidfilter.seforimapp.android.ui.reader.BookFindMatches

/** Finds [query] in the whole book [bookId], loaded lines or not: the reader's own. */
suspend fun findInBook(
    searchEngine: SearchEngine,
    loadLines: suspend (List<Long>) -> List<Line>,
    loadRange: suspend (start: Int, endInclusive: Int) -> List<Line>,
    bookId: Long,
    query: String,
    narrowing: BookFindMatches? = null,
): BookFindMatches = readerFind(searchEngine, loadLines, loadRange, bookId, query, narrowing)
