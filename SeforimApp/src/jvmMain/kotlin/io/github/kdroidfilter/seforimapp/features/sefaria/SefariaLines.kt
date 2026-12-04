package io.github.kdroidfilter.seforimapp.features.sefaria

import androidx.compose.runtime.Immutable
import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlCursor
import app.cash.sqldelight.db.SqlDriver
import dev.zacsweers.metro.Inject
import io.github.kdroidfilter.seforimapp.framework.database.LibraryReader
import io.github.kdroidfilter.seforimapp.logger.warnln
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A line of the library a Sefaria ref names: where it is, its HTML [content] and its book's [bookTitle]. */
@Immutable
data class SefariaLine(
    val id: Long,
    val bookId: Long,
    val lineIndex: Int,
    val heRef: String,
    val content: String,
    val bookTitle: String,
)

/**
 * The library's lines by their heRef, as Sefaria's data names them (SefariaData.kt), read by [library] as LibraryLinks
 * reads it: the repository has no query by heRef.
 */
@Inject
class SefariaLines(
    private val library: LibraryReader,
) {
    /** The lines of [heRefs] the library has, by heRef; empty when the library can't be read. */
    suspend fun linesOf(heRefs: Collection<String>): Map<String, SefariaLine> =
        read(emptyMap()) { connection -> byHeRef(connection, heRefs.distinct()) }

    /** The heRefs of book [bookId]'s lines that have one: whether any has a topic (BookTopics); empty when unread. */
    suspend fun heRefsOf(bookId: Long): List<String> = read(emptyList()) { connection -> heRefs(connection, bookId) }

    /** The lines of book [bookId] from [first] to [last] (line indexes), in their order: a passage, to copy. */
    suspend fun range(
        bookId: Long,
        first: Int,
        last: Int,
    ): List<SefariaLine> = read(emptyList()) { connection -> between(connection, bookId, first, last) }

    private suspend fun <T> read(
        otherwise: T,
        query: (SqlDriver) -> T,
    ): T =
        withContext(Dispatchers.IO) {
            runCatching { library.read(query) }
                .getOrElse {
                    warnln { "[SefariaLines] the library's lines could not be read: $it" }
                    otherwise
                }
        }

    internal companion object {
        // SQLite's limit of a statement's variables is 999 in older builds
        private const val CHUNK = 500

        private const val COLUMNS =
            "SELECT l.id, l.bookId, l.lineIndex, l.heRef, l.content, b.title FROM line l JOIN book b ON b.id = l.bookId"
        private const val RANGE = "$COLUMNS WHERE l.bookId = ? AND l.lineIndex BETWEEN ? AND ? ORDER BY l.lineIndex"
        private const val HEREFS = "SELECT heRef FROM line WHERE bookId = ? AND heRef IS NOT NULL AND heRef <> ''"

        /** [SefariaLines.linesOf] on [connection]: a heRef the library has twice gives its first line. */
        fun byHeRef(
            connection: SqlDriver,
            heRefs: List<String>,
        ): Map<String, SefariaLine> {
            val found = HashMap<String, SefariaLine>()
            heRefs.chunked(CHUNK).forEach { chunk ->
                val marks = chunk.joinToString(",") { "?" }
                connection.executeQuery(
                    null,
                    "$COLUMNS WHERE l.heRef IN ($marks) ORDER BY l.id",
                    { rows ->
                        while (rows.next().value) rows.line().let { found.putIfAbsent(it.heRef, it) }
                        QueryResult.Unit
                    },
                    chunk.size,
                ) { chunk.forEachIndexed { i, heRef -> bindString(i, heRef) } }
            }
            return found
        }

        /** [SefariaLines.heRefsOf] on [connection]. */
        fun heRefs(
            connection: SqlDriver,
            bookId: Long,
        ): List<String> =
            connection
                .executeQuery(
                    null,
                    HEREFS,
                    { rows -> QueryResult.Value(buildList { while (rows.next().value) rows.getString(0)?.let(::add) }) },
                    1,
                ) { bindLong(0, bookId) }
                .value

        /** [SefariaLines.range] on [connection]. */
        fun between(
            connection: SqlDriver,
            bookId: Long,
            first: Int,
            last: Int,
        ): List<SefariaLine> =
            connection
                .executeQuery(
                    null,
                    RANGE,
                    { rows -> QueryResult.Value(buildList { while (rows.next().value) add(rows.line()) }) },
                    3,
                ) {
                    bindLong(0, bookId)
                    bindLong(1, first.toLong())
                    bindLong(2, last.toLong())
                }.value

        private fun SqlCursor.line() =
            SefariaLine(
                getLong(0) ?: 0L,
                getLong(1) ?: 0L,
                (getLong(2) ?: 0L).toInt(),
                getString(3).orEmpty(),
                getString(4).orEmpty(),
                getString(5).orEmpty(),
            )
    }
}
