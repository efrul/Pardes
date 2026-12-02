// Android variant of Pardes desktop's SeforimApp/src/jvmMain/.../framework/search/CommonSourcesQueries.kt (239180bc,
// f5f06ac0), same package and names. Android: the library is read through the app's own SqlDriver (LibraryStore's, as
// LibraryLinks reads it here) instead of a read-only JDBC connection of its own, which Android has no driver for; the
// same queries, the rows read through its cursor (columns from 0). The pick is desktop's CommonSources, built unchanged.
package io.github.kdroidfilter.seforimapp.framework.search

import androidx.compose.runtime.Immutable
import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import io.github.kdroidfilter.seforimapp.features.search.domain.CommonSourcePick
import io.github.kdroidfilter.seforimapp.features.search.domain.CommonSources
import io.github.kdroidfilter.seforimapp.features.search.domain.LinkEnd
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup

/**
 * A source the first results link to, as the area beside them shows it: its place, its [books] and its [text], where it
 * is to show it in the preview ([bookTitle], [lineIndex]), and the results that link to it ([from], in their order).
 */
@Immutable
data class CommonSource(
    val lineId: Long,
    val bookId: Long,
    val label: String,
    val books: Int,
    val text: String = "",
    val bookTitle: String = "",
    val lineIndex: Int = 0,
    val from: List<Long> = emptyList(),
)

/**
 * Pardes: the sources the first results link to, read from the library for the area beside them (docs/COMMON_SOURCES_PLAN.md):
 * the page's links from the `link` table alone, both directions, through [driver] (Android: the app's own connection).
 * Not through SeforimRepository: its queries keep a part of the links only.
 */
class CommonSourcesQueries(
    private val driver: () -> SqlDriver,
    private val catalogBaseBooks: () -> Set<Long>?,
) {
    @Volatile
    private var baseBooks: Set<Long>? = null

    /** The line of [page] ((lineId, bookId), the engine's order); none for an empty page. */
    suspend fun line(page: List<Pair<Long, Long>>): List<CommonSource> =
        withContext(Dispatchers.IO) {
            if (page.isEmpty()) return@withContext emptyList()
            val connection = driver()
            val picks = CommonSources.pick(page, links(connection, page.map { it.first }), baseBooks(connection))
            labels(connection, picks)
        }

    private fun links(
        connection: SqlDriver,
        lines: List<Long>,
    ): List<LinkEnd> {
        val marks = lines.joinToString(",") { "?" }
        val ends = ArrayList<LinkEnd>()
        for (sql in listOf(FROM_SOURCE_SQL, FROM_TARGET_SQL)) {
            connection.executeQuery(
                null,
                sql.replace("?", marks),
                { rows ->
                    while (rows.next().value) ends += LinkEnd(rows.getLong(0) ?: 0L, rows.getLong(1) ?: 0L, rows.getLong(2) ?: 0L)
                    QueryResult.Unit
                },
                lines.size,
            ) { lines.forEachIndexed { i, id -> bindLong(i, id) } }
        }
        return ends
    }

    private fun baseBooks(connection: SqlDriver): Set<Long> =
        baseBooks ?: (
            catalogBaseBooks() ?: connection
                .executeQuery(
                    null,
                    BASE_BOOKS_SQL,
                    { rows -> QueryResult.Value(buildSet { while (rows.next().value) rows.getLong(0)?.let(::add) }) },
                    0,
                ).value
        ).also { baseBooks = it }

    // Each pick with its place as the library names it (heRef, the book's title when it has none), its text and where it
    // is, in the picks' order
    private fun labels(
        connection: SqlDriver,
        picks: List<CommonSourcePick>,
    ): List<CommonSource> {
        if (picks.isEmpty()) return emptyList()
        val found = HashMap<Long, CommonSource>()
        connection.executeQuery(
            null,
            LABELS_SQL.replace("?", picks.joinToString(",") { "?" }),
            { rows ->
                while (rows.next().value) {
                    val id = rows.getLong(0) ?: continue
                    val heRef = rows.getString(1)
                    val title = rows.getString(2).orEmpty()
                    val label = if (heRef.isNullOrBlank()) title else heRef.replace(SPACES, " ").trim()
                    found[id] = CommonSource(id, 0, label, 0, plain(rows.getString(3).orEmpty()), title, (rows.getLong(4) ?: 0L).toInt())
                }
                QueryResult.Unit
            },
            picks.size,
        ) { picks.forEachIndexed { i, pick -> bindLong(i, pick.lineId) } }
        return picks.mapNotNull { pick -> found[pick.lineId]?.copy(bookId = pick.bookId, books = pick.books, from = pick.from) }
    }

    // A line's text on one row: no tags, no cantillation, no section marks, no verse number before it
    private fun plain(html: String): String =
        Jsoup
            .parse(html)
            .text()
            .replace(MARKS, "")
            .replace(VERSE_NUMBER, "")
            .replace(SPACES, " ")
            .trim()

    private companion object {
        const val FROM_SOURCE_SQL = "SELECT sourceLineId, targetLineId, targetBookId FROM link WHERE sourceLineId IN (?)"
        const val FROM_TARGET_SQL = "SELECT targetLineId, sourceLineId, sourceBookId FROM link WHERE targetLineId IN (?)"
        const val BASE_BOOKS_SQL = "SELECT id FROM book WHERE isBaseBook = 1"
        const val LABELS_SQL =
            "SELECT l.id, l.heRef, b.title, l.content, l.lineIndex FROM line l JOIN book b ON b.id = l.bookId WHERE l.id IN (?)"
        val SPACES = Regex("\\s+")
        val MARKS = Regex("[\\u0591-\\u05AF\\u05C0]|\\{[ספ]\\}")
        val VERSE_NUMBER = Regex("^\\s*\\([^)]{1,4}\\)\\s*")
    }
}
