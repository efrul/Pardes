package io.github.kdroidfilter.seforimapp.features.bookcontent.related

import androidx.compose.runtime.Immutable
import app.cash.sqldelight.db.SqlDriver
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import io.github.kdroidfilter.seforimapp.core.coroutines.runSuspendCatching
import io.github.kdroidfilter.seforimapp.features.bookcontent.links.peekSourceAt
import io.github.kdroidfilter.seforimapp.features.bookcontent.state.BookContentStateManager
import io.github.kdroidfilter.seforimapp.features.bookcontent.usecases.CommentariesUseCase
import io.github.kdroidfilter.seforimapp.features.sefaria.PeekSource
import io.github.kdroidfilter.seforimapp.framework.database.LibraryReader
import io.github.kdroidfilter.seforimapp.framework.di.AppScope
import io.github.kdroidfilter.seforimapp.framework.session.TabPersistedStateStore
import io.github.kdroidfilter.seforimapp.logger.warnln
import io.github.kdroidfilter.seforimlibrary.core.models.Line
import io.github.kdroidfilter.seforimlibrary.dao.repository.SeforimRepository
import io.github.santimattius.structured.annotations.StructuredScope
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.withContext

// Pardes (the user's request of 2026-12-09, "תתחיל מספרים קרובים", Klei Kodesh's related books,
// docs/KLEI_KODESH_LESSONS.md › ספרים קרובים): the books related to the open one, up from it to the books it is based on
// and down from each to all that are based on it, so that a Rishon on the Gemara lists every Rishon on its tractate;
// each read at the place linked to the reader's. The list and its places, apart from the start bar's button that
// shows them (RelatedBooksButton.kt) and the pane a book of it is read in (RelatedBookPane.kt).

/** A step of the road from the open book to a related one: [up] to a book it is based on, or down to one based on it. */
@Immutable
data class RelatedStep(
    val bookId: Long,
    val up: Boolean,
)

/** A related book, named as its part of the list names it, and its road from the open book ([RelatedBooks.lineIn]). */
@Immutable
data class RelatedBook(
    val bookId: Long,
    val name: String,
    val road: ImmutableList<RelatedStep>,
)

/** A group of a part of the list, labelled as the commentaries pane labels a line's ("ראשונים על התלמוד"), or not at all. */
@Immutable
data class RelatedGroup(
    val label: String,
    val books: ImmutableList<RelatedBook>,
)

/** A part of the list: the books based on [commentatorsOf] (the open book, or one of its bases), or its bases (null). */
@Immutable
data class RelatedPart(
    val commentatorsOf: String?,
    val groups: ImmutableList<RelatedGroup>,
)

/**
 * The books related to a book, as Klei Kodesh lists them: the books it is based on, then the books based on it, then
 * those based on each of its bases, each part grouped and ordered as the commentaries pane groups a line's
 * commentators; a book once, the open one never. Read from the database by [library], on a connection of its own (as
 * LibraryLinks reads it), and kept for the last books asked.
 */
@Inject
@SingleIn(AppScope::class)
class RelatedBooks(
    private val library: LibraryReader,
    private val repository: SeforimRepository,
    persistedStore: TabPersistedStateStore,
) {
    @StructuredScope
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // The commentaries pane's grouping of a line's commentators, for the books of each part: a use case of no tab's
    private val grouping = CommentariesUseCase(repository, BookContentStateManager(NO_TAB, persistedStore), scope)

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
                buildList {
                    if (tree.bases.isNotEmpty()) add(RelatedPart(null, persistentListOf(RelatedGroup("", tree.bases.toImmutableList()))))
                    tree.parts.forEach { (of, books) -> add(RelatedPart(of, grouped(books))) }
                }.toImmutableList()
            }
        synchronized(lists) { lists[bookId] = parts }
        return parts
    }

    /**
     * The line the reader opens related books for: the line [selected] while it is in view (at most [IN_VIEW] lines below
     * the top line, [topLineId]); else the top line, where the reader scrolled to.
     */
    suspend fun readerLine(
        selected: Line?,
        topLineId: Long,
    ): Line? {
        val top = if (topLineId > 0) runSuspendCatching { repository.getLine(topLineId) }.getOrNull() else null
        return when {
            selected == null -> top
            top == null || top.bookId != selected.bookId -> selected
            selected.lineIndex - top.lineIndex in 0..IN_VIEW -> selected
            else -> top
        }
    }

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
        withContext(Dispatchers.IO) { runSuspendCatching { repository.peekSourceAt(lineId) }.getOrNull() }

    /** The title of the book [bookId], null when it can't be read. */
    suspend fun titleOf(bookId: Long): String? =
        withContext(Dispatchers.IO) { runSuspendCatching { repository.getBookCore(bookId)?.title }.getOrNull() }

    // [books] in the commentaries pane's groups and order
    private suspend fun grouped(books: List<RelatedBook>): ImmutableList<RelatedGroup> {
        val byId = books.associateBy { it.bookId }
        return grouping
            .groupCommentators(books.associate { it.bookId to it.name })
            .map { group -> RelatedGroup(group.label, group.commentators.mapNotNull { byId[it.bookId] }.toImmutableList()) }
            .toImmutableList()
    }

    private suspend fun <T> read(
        otherwise: T,
        query: (SqlDriver) -> T,
    ): T =
        withContext(Dispatchers.IO) {
            runSuspendCatching { library.read(query) }
                .getOrElse {
                    warnln { "[RelatedBooks] the library's links could not be read: $it" }
                    otherwise
                }
        }

    private companion object {
        // The use case's state is no tab's: it reads none and writes none
        const val NO_TAB = ""

        // The lists kept, of the books asked last
        const val KEPT = 8

        // How far below the top line the line selected may be and still be in view
        const val IN_VIEW = 30
    }
}
