// Pardes desktop's features/bookcontent/related/RelatedBooks.kt (request 115 of docs/DESKTOP_STAGE3_PLAN.md), on Android's
// own grouping: the open book's related books and the place each is read at, by desktop's queries (RelatedLinks and
// RelatedRules, compiled as they are with the list's types and the book each tab reads: syncDesktopRelated), on the
// library's connection (LibraryReader), each part grouped as the commentaries pane groups a line's commentators
// (CommentatorGrouping, where desktop's use case is CommentariesUseCase). desktop-mirrors.tsv names it, so that the build
// stops when desktop's file changes.
package io.github.kdroidfilter.seforimapp.android.data

import android.util.Log
import io.github.kdroidfilter.seforimapp.core.coroutines.runSuspendCatching
import io.github.kdroidfilter.seforimapp.features.bookcontent.links.peekSourceAt
import io.github.kdroidfilter.seforimapp.features.bookcontent.related.RelatedBook
import io.github.kdroidfilter.seforimapp.features.bookcontent.related.RelatedGroup
import io.github.kdroidfilter.seforimapp.features.bookcontent.related.RelatedLinks
import io.github.kdroidfilter.seforimapp.features.bookcontent.related.RelatedPart
import io.github.kdroidfilter.seforimapp.features.bookcontent.related.RelatedReadings
import io.github.kdroidfilter.seforimapp.features.sefaria.PeekSource
import io.github.kdroidfilter.seforimapp.framework.database.LibraryReader
import io.github.kdroidfilter.seforimlibrary.core.models.Line
import io.github.kdroidfilter.seforimlibrary.dao.repository.SeforimRepository
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The books related to a book, as desktop lists them: the books it is based on, then the books based on it, then those
 * based on each of its bases, each part grouped and ordered as the commentaries pane groups a line's commentators; a
 * book once, the open one never. Read by [library], through the repository [repository] gives (the library's, asked for
 * at each read so that a library replaced since is the one read), and kept for the last books asked.
 */
class RelatedBooks(
    private val library: LibraryReader,
    private val repository: () -> SeforimRepository,
) {
    /** The related book each tab reads in its pane (RelatedBookPane). */
    val readings = RelatedReadings()

    // The lists of the books asked lately
    private val lists =
        object : LinkedHashMap<Long, ImmutableList<RelatedPart>>(KEPT, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, ImmutableList<RelatedPart>>?): Boolean = size > KEPT
        }

    /** The books related to the book [bookId] titled [title], by parts; empty for none, or when the database can't be read. */
    suspend fun of(
        bookId: Long,
        title: String,
    ): ImmutableList<RelatedPart> {
        synchronized(lists) { lists[bookId] }?.let { return it }
        val tree = read(null) { connection -> RelatedLinks.tree(connection, bookId, title) } ?: return persistentListOf()
        val parts =
            withContext(Dispatchers.IO) {
                val grouping = CommentatorGrouping(repository())
                buildList {
                    if (tree.bases.isNotEmpty()) add(RelatedPart(null, persistentListOf(RelatedGroup("", tree.bases.toImmutableList()))))
                    tree.parts.forEach { (of, books) -> add(RelatedPart(of, grouped(grouping, books))) }
                }.toImmutableList()
            }
        synchronized(lists) { lists[bookId] = parts }
        return parts
    }

    /**
     * The line [lineId] the reader stands at (its placeLineId: the line selected while it is on screen, else where the
     * text was scrolled to, as desktop's readerLine reads it); null when it can't be read.
     */
    suspend fun readerLine(lineId: Long?): Line? =
        lineId?.let { id -> withContext(Dispatchers.IO) { runSuspendCatching { repository().getLine(id) }.getOrNull() } }

    /**
     * The line [book] opens at for the reader's line [from], along its road ([RelatedLinks.lineAlong]); null to open it
     * at its start, when no link leads to it.
     */
    suspend fun lineIn(
        book: RelatedBook,
        from: Line,
    ): Long? = read(null) { connection -> RelatedLinks.lineAlong(connection, from.bookId, from.lineIndex, book.road) }

    /** The line [lineId] as a source read in place, named by its book and its place; null for none, or on a failure. */
    suspend fun sourceAt(lineId: Long): PeekSource? =
        withContext(Dispatchers.IO) { runSuspendCatching { repository().peekSourceAt(lineId) }.getOrNull() }

    /** The title of the book [bookId], null when it can't be read. */
    suspend fun titleOf(bookId: Long): String? =
        withContext(Dispatchers.IO) { runSuspendCatching { repository().getBookCore(bookId)?.title }.getOrNull() }

    // [books] in the commentaries pane's groups and order
    private suspend fun grouped(
        grouping: CommentatorGrouping,
        books: List<RelatedBook>,
    ): ImmutableList<RelatedGroup> {
        val entries = books.map { book -> runSuspendCatching { repository().getBook(book.bookId) }.getOrNull() to book.name }
        return grouping
            .group(entries)
            .map { (label, indices) -> RelatedGroup(label, indices.map { books[it] }.toImmutableList()) }
            .toImmutableList()
    }

    private suspend fun <T> read(
        otherwise: T,
        query: (app.cash.sqldelight.db.SqlDriver) -> T,
    ): T =
        withContext(Dispatchers.IO) {
            runSuspendCatching { library.read(query) }
                .getOrElse {
                    Log.w(TAG, "the library's links could not be read", it)
                    otherwise
                }
        }

    private companion object {
        const val TAG = "RelatedBooks"

        // The lists kept, of the books asked last
        const val KEPT = 8
    }
}
