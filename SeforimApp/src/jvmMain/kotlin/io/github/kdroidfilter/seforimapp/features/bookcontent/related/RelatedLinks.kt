package io.github.kdroidfilter.seforimapp.features.bookcontent.related

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlCursor
import app.cash.sqldelight.db.SqlDriver
import io.github.kdroidfilter.seforimapp.features.bookcontent.usecases.sanitizeCommentatorName
import io.github.kdroidfilter.seforimlibrary.core.models.ConnectionType
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList

// Pardes: the queries of the related books (RelatedBooks.kt), on a connection to the library; the rules that judge
// what they read are RelatedRules.kt.

/**
 * What the links say of a book's related books, before each part is grouped: its bases, and the books based on each
 * book, by its title.
 */
internal class RelatedTree(
    val bases: List<RelatedBook>,
    val parts: List<Pair<String, List<RelatedBook>>>,
)

/**
 * The related books' queries: a book based on another, as Klei Kodesh reads it, is linked from it by one of [KINDS],
 * the link stored from the line commented on to its comment.
 */
internal object RelatedLinks {
    /** The kinds a book is based on another by: not a quotation, an ein mishpat or a reference, which only cite it. */
    val KINDS =
        listOf(
            ConnectionType.COMMENTARY,
            ConnectionType.SUPER_COMMENTARY,
            ConnectionType.TARGUM,
            ConnectionType.MIDRASH,
            ConnectionType.PARSHANUT,
            ConnectionType.DIBUR_HAMATCHIL,
        )

    private val KIND_IDS = "SELECT id FROM connection_type WHERE name IN (${KINDS.joinToString { "'${it.name}'" }})"

    /** How far from the line read, in lines each way, a link is looked for before the nearest in the whole book. */
    const val NEAR = 30

    // The links read in the whole book when none is near: the nearest
    private const val NEAREST = 20

    /**
     * The related books of the book [bookId] titled [title]: the books it is based on, then the books based on it, then
     * those based on each of its bases; a book once, the open one never. Each named for the book it is based on
     * ("רש״י" for "רש״י על ברכות"), and reached from the open book by its road.
     */
    fun tree(
        connection: SqlDriver,
        bookId: Long,
        title: String,
    ): RelatedTree {
        val sources = connection.titledSourcesOf(bookId)
        val baseIds = RelatedRules.basesAmong(sources.map { it.first }).toSet()
        val bases = sources.filter { it.first.bookId in baseIds }.map { (source, name) -> source.bookId to name }
        val listed = mutableSetOf(bookId).apply { addAll(baseIds) }
        val parts = ArrayList<Pair<String, List<RelatedBook>>>()
        parts += title to connection.booksBasedOn(bookId, title, emptyList(), listed)
        bases.forEach { (baseId, baseTitle) ->
            parts += baseTitle to connection.booksBasedOn(baseId, baseTitle, listOf(RelatedStep(baseId, up = true)), listed)
        }
        return RelatedTree(
            bases = bases.map { (id, name) -> RelatedBook(id, name, persistentListOf(RelatedStep(id, up = true))) },
            parts = parts.filter { it.second.isNotEmpty() },
        )
    }

    /**
     * The line of [step]'s book that the line at [index] of the book [bookId] leads to: one of the links near it ([NEAR]
     * lines each way), else of the nearest in the whole book ([RelatedRules.placeAmong]); null when no link joins the
     * two books.
     */
    fun placeOf(
        connection: SqlDriver,
        bookId: Long,
        index: Int,
        step: RelatedStep,
    ): LinkedLine? =
        RelatedRules.placeAmong(connection.linesNear(bookId, index, step), index, step.up)
            ?: RelatedRules.placeAmong(connection.linesNearest(bookId, index, step), index, step.up)

    /**
     * The line of the last book of [road] that the line at [index] of the book [bookId] leads to: its books one after
     * the other, each at the line the one before leads to ([placeOf]); null when no link leads on, at any of them.
     */
    fun lineAlong(
        connection: SqlDriver,
        bookId: Long,
        index: Int,
        road: List<RelatedStep>,
    ): Long? {
        var from = bookId
        var at = index
        var lineId: Long? = null
        for (step in road) {
            val line = placeOf(connection, from, at, step) ?: return null
            from = step.bookId
            at = line.index
            lineId = line.lineId
        }
        return lineId
    }

    // The books based on [baseId] titled [baseTitle] and not [listed] yet, named for it, each reached by [road] and on
    private fun SqlDriver.booksBasedOn(
        baseId: Long,
        baseTitle: String,
        road: List<RelatedStep>,
        listed: MutableSet<Long>,
    ): List<RelatedBook> {
        val candidates = linkedFrom(baseId)
        return RelatedRules.basedOn(baseId, baseTitle, candidates, sourcesOf(candidates.keys)).mapNotNull { (id, via) ->
            if (!listed.add(id)) return@mapNotNull null
            val through = if (via == baseId) emptyList() else listOf(RelatedStep(via, up = false))
            val steps = road + through + RelatedStep(id, up = false)
            RelatedBook(id, sanitizeCommentatorName(candidates.getValue(id), baseTitle), steps.toImmutableList())
        }
    }

    // The sources of the book [bookId], each with its title, as the repository orders a book's (LinkQueries.sq,
    // selectSourcesByBook): those it declares first
    private fun SqlDriver.titledSourcesOf(bookId: Long): List<Pair<LinkedSource, String>> {
        val sql =
            """
            SELECT l.sourceBookId, b.title, MAX(l.isDeclaredBase), COUNT(*)
            FROM link l
            JOIN book b ON b.id = l.sourceBookId
            WHERE l.targetBookId = $bookId AND l.sourceBookId <> $bookId AND +l.connectionTypeId IN ($KIND_IDS)
            GROUP BY l.sourceBookId
            ORDER BY MAX(l.isDeclaredBase) DESC, b.isBaseBook DESC, b.orderIndex, b.title
            """.trimIndent()
        val found = ArrayList<Pair<LinkedSource, String>>()
        forEachRow(sql) { row -> found += LinkedSource(row.long(0), row.long(2) > 0, row.long(3).toInt()) to row.getString(1).orEmpty() }
        return found
    }

    // The books linked from the book [bookId] by the kinds, each with its title
    private fun SqlDriver.linkedFrom(bookId: Long): Map<Long, String> {
        val sql =
            """
            SELECT b.id, b.title
            FROM book b
            WHERE b.id IN (SELECT l.targetBookId FROM link l WHERE l.sourceBookId = $bookId AND +l.connectionTypeId IN ($KIND_IDS))
            AND b.id <> $bookId
            ORDER BY b.orderIndex, b.title
            """.trimIndent()
        val found = LinkedHashMap<Long, String>()
        forEachRow(sql) { row -> found[row.long(0)] = row.getString(1).orEmpty() }
        return found
    }

    // The sources of each of [bookIds] by the kinds, those it has the most links from first
    private fun SqlDriver.sourcesOf(bookIds: Collection<Long>): Map<Long, List<LinkedSource>> {
        if (bookIds.isEmpty()) return emptyMap()
        val sql =
            """
            SELECT l.targetBookId, l.sourceBookId, MAX(l.isDeclaredBase), COUNT(*)
            FROM link l
            WHERE l.targetBookId IN (${bookIds.joinToString(",")}) AND l.sourceBookId <> l.targetBookId
            AND +l.connectionTypeId IN ($KIND_IDS)
            GROUP BY l.targetBookId, l.sourceBookId
            ORDER BY l.targetBookId, COUNT(*) DESC
            """.trimIndent()
        val found = LinkedHashMap<Long, MutableList<LinkedSource>>()
        forEachRow(sql) { row ->
            found.getOrPut(row.long(0)) { mutableListOf() } += LinkedSource(row.long(1), row.long(2) > 0, row.long(3).toInt())
        }
        return found
    }

    // The links between the book [bookId] and [step]'s from the lines near the line at [index], by their lines' index
    private fun SqlDriver.linesNear(
        bookId: Long,
        index: Int,
        step: RelatedStep,
    ): List<LinkedLine> {
        val near = "ln.bookId = $bookId AND ln.lineIndex BETWEEN ${index - NEAR} AND ${index + NEAR}"
        val sql =
            if (step.up) {
                """
                SELECT ln.lineIndex, src.id, src.lineIndex
                FROM line ln
                JOIN link l ON l.targetLineId = ln.id
                JOIN line src ON src.id = l.sourceLineId
                WHERE $near AND +l.sourceBookId = ${step.bookId} AND +l.connectionTypeId IN ($KIND_IDS)
                """.trimIndent()
            } else {
                """
                SELECT ln.lineIndex, l.targetLineId, l.targetLineIndex
                FROM line ln
                JOIN link l ON l.sourceLineId = ln.id
                WHERE $near AND +l.targetBookId = ${step.bookId} AND +l.connectionTypeId IN ($KIND_IDS)
                """.trimIndent()
            }
        return linkedLines(sql)
    }

    // The [NEAREST] links between the book [bookId] and [step]'s nearest to the line at [index] in the whole book; read
    // from the commentary's side, whose links are fewer
    private fun SqlDriver.linesNearest(
        bookId: Long,
        index: Int,
        step: RelatedStep,
    ): List<LinkedLine> {
        val sql =
            if (step.up) {
                // The book read is the commentary: its line's index is the link's own, and only the nearest join their base's
                """
                SELECT x.at, x.sourceLineId, src.lineIndex
                FROM (
                    SELECT l.targetLineIndex AS at, l.sourceLineId
                    FROM link l
                    WHERE l.targetBookId = $bookId AND +l.sourceBookId = ${step.bookId} AND +l.connectionTypeId IN ($KIND_IDS)
                    ORDER BY ABS(l.targetLineIndex - $index)
                    LIMIT $NEAREST
                ) x
                JOIN line src ON src.id = x.sourceLineId
                """.trimIndent()
            } else {
                """
                SELECT ln.lineIndex, l.targetLineId, l.targetLineIndex
                FROM link l
                JOIN line ln ON ln.id = l.sourceLineId
                WHERE l.targetBookId = ${step.bookId} AND +l.sourceBookId = $bookId AND +l.connectionTypeId IN ($KIND_IDS)
                ORDER BY ABS(ln.lineIndex - $index)
                LIMIT $NEAREST
                """.trimIndent()
            }
        return linkedLines(sql)
    }

    private fun SqlDriver.linkedLines(sql: String): List<LinkedLine> {
        val found = ArrayList<LinkedLine>()
        forEachRow(sql) { row -> found += LinkedLine(row.long(0).toInt(), row.long(1), row.long(2).toInt()) }
        return found
    }

    // Each row of [sql], through the driver's cursor (columns from 0)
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

    private fun SqlCursor.long(index: Int): Long = getLong(index) ?: 0L
}
