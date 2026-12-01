// Android variant of Pardes desktop's SeforimApp/src/jvmMain/.../features/bookcontent/references/LibraryLinks.kt, same
// package and names, so that desktop's VerseLinks and NoteLinks (the verses the Talmud quotes, the marks of the notes)
// compile here unchanged. A diff against it stays small; each change is marked "Android:": the library is read through
// the app's own SqlDriver (LibraryStore's, as every other read of seforim.db here) instead of a read-only JDBC
// connection of its own, which Android has no driver for; the same queries, the rows read through its cursor.
package io.github.kdroidfilter.seforimapp.features.bookcontent.references

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlCursor
import app.cash.sqldelight.db.SqlDriver
import io.github.kdroidfilter.seforimapp.logger.warnln
import io.github.kdroidfilter.seforimlibrary.core.models.ConnectionType
import io.github.kdroidfilter.seforimlibrary.core.models.Line
import io.github.kdroidfilter.seforimlibrary.dao.repository.LineReference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/**
 * The library's links of the kinds no pane lists ([KINDS]): a quotation, a Mishnah in the Talmud, a related passage and
 * the links of no kind, some 1.7 million of them. Read from the database through [driver] (Android: the app's own
 * connection): the repository has no query for them. Such a link is stored once, with no direction of its own, so that
 * a line's links are those that start from it and those that reach it.
 */
class LibraryLinks(
    // Android: the app's connection to seforim.db, asked for each read so that a library replaced since is the one read
    private val driver: () -> SqlDriver,
) {
    // What the links say of the books asked so far
    private val connections = ConcurrentHashMap<Long, BookConnections>()

    /**
     * The lines the links of [lineIds] reach, as the repository's getReferencesForLines returns its own: a line once,
     * however many links reach it, the lines of [lineIds] left out. Empty when the database can't be read.
     */
    suspend fun of(lineIds: Collection<Long>): List<LineReference> = read(emptyList()) { connection -> linked(connection, lineIds) }

    /** Whether a line of [lineIds] has such a link: the links' indexes alone are read, no line. */
    suspend fun any(lineIds: Collection<Long>): Boolean = read(false) { connection -> anyLinked(connection, lineIds) }

    /**
     * The lines of the books right under [categories] that each of [lineIds] is linked to, by such a link or a
     * reference: {line: the lines it is linked to}, a line once. The verses a line of the Talmud quotes are read so.
     */
    suspend fun linesIn(
        categories: Collection<Long>,
        lineIds: Collection<Long>,
    ): Map<Long, List<Line>> = read(emptyMap()) { connection -> linkedIn(connection, categories, lineIds) }

    /** The [count] lines that come before [line] in its book, in its order (fewer at the book's start). */
    suspend fun lineIdsBefore(
        line: Line,
        count: Int,
    ): List<Long> = read(emptyList()) { connection -> idsBefore(connection, line, count) }

    /**
     * What the links of the book [bookId] say of it: whether it is commented on, and whether it comments on another.
     * For a book whose own flags say neither: the library's חברותא and its notes have links both ways and no flag, so
     * that their commentaries and their sources could not be opened. Asked once a book.
     */
    suspend fun connectionsOf(bookId: Long): BookConnections =
        connections[bookId] ?: read(BookConnections.NONE) { connection -> bookConnections(connection, bookId) }
            .also { if (it !== BookConnections.NONE) connections[bookId] = it }

    /**
     * The lines of the book [bookId] that each of [lineIds] is linked to, each with the [chars] letters it starts with:
     * {line: (linked line, its start)}. A book's notes are told so, by the number each starts with.
     */
    suspend fun startsIn(
        bookId: Long,
        lineIds: Collection<Long>,
        chars: Int,
    ): Map<Long, List<Pair<Long, String>>> = read(emptyMap()) { connection -> linkedStarts(connection, bookId, lineIds, chars) }

    /**
     * The books that have a book of notes on them, each with it: {book: its notes}, the notes' book named for it
     * ([NOTES_ON]). A few rows, read where it is called; empty when the database can't be read.
     */
    fun notedBooks(): Map<Long, Long> =
        runCatching { booksWithNotes(driver()) }
            .getOrElse {
                warnln { "[LibraryLinks] the library's books of notes could not be read: $it" }
                emptyMap()
            }

    /** The books right under [categories]; a few rows, read where it is called. Empty when the database can't be read. */
    fun booksOf(categories: Collection<Long>): Set<Long> =
        runCatching { booksIn(driver(), categories) }
            .getOrElse {
                warnln { "[LibraryLinks] the library's books could not be read: $it" }
                emptySet()
            }

    private suspend fun <T> read(
        otherwise: T,
        query: (SqlDriver) -> T,
    ): T =
        withContext(Dispatchers.IO) {
            runCatching { query(driver()) }
                .getOrElse {
                    warnln { "[LibraryLinks] the library's links could not be read: $it" }
                    otherwise
                }
        }

    companion object {
        /** The kinds read here: the ones neither the repository's cross-references nor its SOURCE view hold. */
        val KINDS =
            setOf(ConnectionType.QUOTATION, ConnectionType.MISHNAH_IN_TALMUD, ConnectionType.RELATED, ConnectionType.OTHER)

        private val KIND_IDS = "SELECT id FROM connection_type WHERE name IN (${KINDS.joinToString { "'${it.name}'" }})"

        // The kinds a book comments by, as the repository's SOURCE view reads them (LinkQueries.sq, selectSourcesByLineIds)
        private val SOURCE_KINDS =
            listOf(
                ConnectionType.COMMENTARY,
                ConnectionType.SUPER_COMMENTARY,
                ConnectionType.TARGUM,
                ConnectionType.MIDRASH,
                ConnectionType.PARSHANUT,
                ConnectionType.DIBUR_HAMATCHIL,
                ConnectionType.EIN_MISHPAT,
            )

        /** What the library names a book's notes by: הערות על חברותא על ברכות, the notes on חברותא על ברכות. */
        const val NOTES_ON = "הערות על "

        // Android: each row of [sql], through the driver's cursor (columns from 0, where JDBC's are from 1)
        private fun SqlDriver.forEachRow(
            sql: String,
            row: (SqlCursor) -> Unit,
        ) {
            executeQuery(
                null,
                sql,
                { cursor ->
                    while (cursor.next().value) row(cursor)
                    QueryResult.Unit
                },
                0,
            )
        }

        /** [LibraryLinks.of] on [connection]. */
        internal fun linked(
            connection: SqlDriver,
            lineIds: Collection<Long>,
        ): List<LineReference> {
            if (lineIds.isEmpty()) return emptyList()
            val ids = lineIds.joinToString(",")
            val asked = lineIds.toSet()
            val seen = HashSet<Long>()
            val found = ArrayList<LineReference>()
            // The kind first, by the indexes on it: a line's commentaries, far more than these, are never read
            val sql =
                """
                SELECT ct.name, k.sourceLineId, ol.id, ol.bookId, ol.lineIndex, ol.heRef, ol.content, b.title, b.categoryId, b.orderIndex
                FROM link k
                JOIN connection_type ct ON ct.id = k.connectionTypeId
                JOIN line ol ON ol.id = k.targetLineId
                JOIN book b ON b.id = ol.bookId
                WHERE k.sourceLineId IN ($ids) AND k.connectionTypeId IN ($KIND_IDS)
                UNION ALL
                SELECT ct.name, k.targetLineId, ol.id, ol.bookId, ol.lineIndex, ol.heRef, ol.content, b.title, b.categoryId, b.orderIndex
                FROM link k
                JOIN connection_type ct ON ct.id = k.connectionTypeId
                JOIN line ol ON ol.id = k.sourceLineId
                JOIN book b ON b.id = ol.bookId
                WHERE k.targetLineId IN ($ids) AND k.connectionTypeId IN ($KIND_IDS)
                """.trimIndent()
            connection.forEachRow(sql) { rows ->
                val lineId = rows.getLong(2)!!
                if (lineId in asked || !seen.add(lineId)) return@forEachRow
                found +=
                    LineReference(
                        connectionType = ConnectionType.fromString(rows.getString(0)!!),
                        fromLineId = rows.getLong(1)!!,
                        line =
                            Line(
                                id = lineId,
                                bookId = rows.getLong(3)!!,
                                lineIndex = rows.getLong(4)!!.toInt(),
                                content = rows.getString(6).orEmpty(),
                                heRef = rows.getString(5),
                            ),
                        bookTitle = rows.getString(7).orEmpty(),
                        categoryId = rows.getLong(8)!!,
                        bookOrderIndex = rows.getLong(9)?.toInt() ?: 0,
                    )
            }
            return found
        }

        /** [LibraryLinks.linesIn] on [connection]. */
        internal fun linkedIn(
            connection: SqlDriver,
            categories: Collection<Long>,
            lineIds: Collection<Long>,
        ): Map<Long, List<Line>> {
            if (lineIds.isEmpty() || categories.isEmpty()) return emptyMap()
            val ids = lineIds.joinToString(",")
            val names = (KINDS + ConnectionType.REFERENCE).joinToString { "'${it.name}'" }
            val kinds = "SELECT id FROM connection_type WHERE name IN ($names)"
            val books = "SELECT id FROM book WHERE categoryId IN (${categories.joinToString(",")})"
            // The other line's book is told from the link itself, before its line is read, and by no index of its own
            val sql =
                """
                SELECT k.sourceLineId, ol.id, ol.bookId, ol.lineIndex, ol.heRef, ol.content
                FROM link k
                JOIN line ol ON ol.id = k.targetLineId
                WHERE k.sourceLineId IN ($ids) AND k.connectionTypeId IN ($kinds) AND +k.targetBookId IN ($books)
                UNION ALL
                SELECT k.targetLineId, ol.id, ol.bookId, ol.lineIndex, ol.heRef, ol.content
                FROM link k
                JOIN line ol ON ol.id = k.sourceLineId
                WHERE k.targetLineId IN ($ids) AND k.connectionTypeId IN ($kinds) AND +k.sourceBookId IN ($books)
                """.trimIndent()
            val found = LinkedHashMap<Long, MutableList<Line>>()
            connection.forEachRow(sql) { rows ->
                val lines = found.getOrPut(rows.getLong(0)!!) { ArrayList(2) }
                val lineId = rows.getLong(1)!!
                if (lines.any { it.id == lineId }) return@forEachRow
                lines +=
                    Line(
                        id = lineId,
                        bookId = rows.getLong(2)!!,
                        lineIndex = rows.getLong(3)!!.toInt(),
                        content = rows.getString(5).orEmpty(),
                        heRef = rows.getString(4),
                    )
            }
            return found
        }

        /** [LibraryLinks.lineIdsBefore] on [connection]. */
        internal fun idsBefore(
            connection: SqlDriver,
            line: Line,
            count: Int,
        ): List<Long> {
            if (line.lineIndex <= 0 || count <= 0) return emptyList()
            val sql = "SELECT id FROM line WHERE bookId = ? AND lineIndex >= ? AND lineIndex < ? ORDER BY lineIndex"
            // Android: bound through the driver's statement
            return connection.executeQuery(
                null,
                sql,
                { rows -> QueryResult.Value(buildList { while (rows.next().value) add(rows.getLong(0)!!) }) },
                3,
            ) {
                bindLong(0, line.bookId)
                bindLong(1, (line.lineIndex - count).toLong())
                bindLong(2, line.lineIndex.toLong())
            }.value
        }

        /** [LibraryLinks.connectionsOf] on [connection]. */
        internal fun bookConnections(
            connection: SqlDriver,
            bookId: Long,
        ): BookConnections {
            // The commentaries pane lists COMMENTARY links; a book comments by any link the SOURCE view reads backward
            val commented = "SELECT id FROM connection_type WHERE name = '${ConnectionType.COMMENTARY.name}'"
            val comments = "SELECT id FROM connection_type WHERE name IN (${SOURCE_KINDS.joinToString { "'${it.name}'" }})"
            val sql =
                """
                SELECT
                    EXISTS (SELECT 1 FROM link k WHERE k.sourceBookId = $bookId AND k.targetBookId != $bookId AND k.connectionTypeId IN ($commented)),
                    EXISTS (SELECT 1 FROM link k WHERE k.targetBookId = $bookId AND k.sourceBookId != $bookId AND k.connectionTypeId IN ($comments))
                """.trimIndent()
            var found = BookConnections.NONE
            connection.forEachRow(sql) { rows -> found = BookConnections(rows.getBoolean(0) == true, rows.getBoolean(1) == true) }
            return found
        }

        /** [LibraryLinks.startsIn] on [connection]. */
        internal fun linkedStarts(
            connection: SqlDriver,
            bookId: Long,
            lineIds: Collection<Long>,
            chars: Int,
        ): Map<Long, List<Pair<Long, String>>> {
            if (lineIds.isEmpty()) return emptyMap()
            val sql =
                """
                SELECT k.sourceLineId, ol.id, substr(ol.content, 1, $chars)
                FROM link k
                JOIN line ol ON ol.id = k.targetLineId
                WHERE k.sourceLineId IN (${lineIds.joinToString(",")}) AND +k.targetBookId = $bookId
                """.trimIndent()
            val found = HashMap<Long, MutableList<Pair<Long, String>>>()
            connection.forEachRow(sql) { rows -> found.getOrPut(rows.getLong(0)!!) { ArrayList(2) } += rows.getLong(1)!! to rows.getString(2).orEmpty() }
            return found
        }

        /** [LibraryLinks.notedBooks] on [connection]. */
        internal fun booksWithNotes(connection: SqlDriver): Map<Long, Long> {
            val books = HashMap<Long, Long>()
            connection.forEachRow("SELECT b.id, n.id FROM book b JOIN book n ON n.title = '$NOTES_ON' || b.title") { rows ->
                books[rows.getLong(0)!!] = rows.getLong(1)!!
            }
            return books
        }

        /** [LibraryLinks.booksOf] on [connection]. */
        internal fun booksIn(
            connection: SqlDriver,
            categories: Collection<Long>,
        ): Set<Long> {
            if (categories.isEmpty()) return emptySet()
            val books = HashSet<Long>()
            connection.forEachRow("SELECT id FROM book WHERE categoryId IN (${categories.joinToString(",")})") { rows -> books += rows.getLong(0)!! }
            return books
        }

        /** [LibraryLinks.any] on [connection]. */
        internal fun anyLinked(
            connection: SqlDriver,
            lineIds: Collection<Long>,
        ): Boolean {
            if (lineIds.isEmpty()) return false
            val ids = lineIds.joinToString(",")
            // A link of a line to itself or to another of the lines is no place to list
            val sql =
                """
                SELECT EXISTS (
                    SELECT 1 FROM link k
                    WHERE k.sourceLineId IN ($ids) AND k.connectionTypeId IN ($KIND_IDS) AND k.targetLineId NOT IN ($ids)
                ) OR EXISTS (
                    SELECT 1 FROM link k
                    WHERE k.targetLineId IN ($ids) AND k.connectionTypeId IN ($KIND_IDS) AND k.sourceLineId NOT IN ($ids)
                )
                """.trimIndent()
            var linked = false
            connection.forEachRow(sql) { rows -> linked = rows.getBoolean(0) == true }
            return linked
        }
    }
}

/** What a book's links say of it: [commentedOn] by another book's commentary, and whether it [comments] on another. */
data class BookConnections(
    val commentedOn: Boolean,
    val comments: Boolean,
) {
    companion object {
        val NONE = BookConnections(commentedOn = false, comments = false)
    }
}
