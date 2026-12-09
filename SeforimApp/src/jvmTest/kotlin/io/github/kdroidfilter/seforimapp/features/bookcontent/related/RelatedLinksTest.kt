package io.github.kdroidfilter.seforimapp.features.bookcontent.related

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import io.github.kdroidfilter.seforimlibrary.core.models.ConnectionType
import kotlinx.collections.immutable.persistentListOf
import java.nio.file.Files
import java.sql.Connection
import java.sql.DriverManager
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class RelatedLinksTest {
    private val file = Files.createTempFile("related-links", ".db")
    private val connection: Connection = DriverManager.getConnection("jdbc:sqlite:$file")

    // What RelatedLinks reads through, a connection of its own as LibraryReader's
    private val driver = JdbcSqliteDriver("jdbc:sqlite:$file")

    init {
        connection.createStatement().use { statement ->
            // The library's tables, with the columns the related books are read by
            statement.executeUpdate("CREATE TABLE connection_type (id INTEGER PRIMARY KEY, name TEXT NOT NULL UNIQUE)")
            statement.executeUpdate(
                "CREATE TABLE book (id INTEGER PRIMARY KEY, title TEXT, categoryId INTEGER, orderIndex INTEGER, isBaseBook INTEGER)",
            )
            statement.executeUpdate("CREATE TABLE line (id INTEGER PRIMARY KEY, bookId INTEGER, lineIndex INTEGER)")
            statement.executeUpdate(
                "CREATE TABLE link (id INTEGER PRIMARY KEY, sourceBookId INTEGER, targetBookId INTEGER, sourceLineId INTEGER, " +
                    "targetLineId INTEGER, targetLineIndex INTEGER, connectionTypeId INTEGER, isDeclaredBase INTEGER)",
            )
            ConnectionType.entries.forEach {
                statement.executeUpdate("INSERT INTO connection_type VALUES (${it.ordinal + 1}, '${it.name}')")
            }
            statement.executeUpdate(
                "INSERT INTO book VALUES (1, 'ברכות', 1, 1, 1), (2, 'רשב״א על ברכות', 2, 3, 0), (3, 'רש״י על ברכות', 2, 2, 0), " +
                    "(4, 'רי״ף על ברכות', 3, 4, 0), (5, 'רבינו יונה', 3, 5, 0), (6, 'רי״ף על שבת', 3, 6, 0), (7, 'שבת', 1, 0, 1), " +
                    "(8, 'הגהות על רשב״א', 4, 7, 0), (9, 'ספר אחר', 5, 8, 0)",
            )
            // A book's lines are its id's hundreds, at their index
            val lines = (1..9).flatMap { book -> (0..9).map { index -> "(${book * 100 + index}, $book, $index)" } }
            statement.executeUpdate("INSERT INTO line VALUES ${lines.joinToString()}")
        }
        // Berakhot's commentaries, the Rif's, the Rashba's, and two that only cite Berakhot
        link(100, 200, declared = true)
        link(103, 203, declared = true)
        link(106, 206, declared = true)
        link(101, 301, declared = true)
        link(104, 304, declared = true)
        link(102, 402)
        link(105, 405)
        link(402, 502, declared = true)
        link(405, 505, declared = true)
        link(108, 508)
        link(700, 600, declared = true)
        link(107, 607)
        link(203, 803, declared = true)
        link(109, 909, type = ConnectionType.QUOTATION)
    }

    @AfterTest
    fun close() {
        driver.close()
        connection.close()
        Files.deleteIfExists(file)
    }

    private fun link(
        from: Long,
        to: Long,
        declared: Boolean = false,
        type: ConnectionType = ConnectionType.COMMENTARY,
    ) = connection.createStatement().use {
        // A line's book is its id's hundreds, its index the rest
        val values = "${from / 100}, ${to / 100}, $from, $to, ${to % 100}, ${type.ordinal + 1}, ${if (declared) 1 else 0}"
        it.executeUpdate(
            "INSERT INTO link (sourceBookId, targetBookId, sourceLineId, targetLineId, targetLineIndex, connectionTypeId, " +
                "isDeclaredBase) VALUES ($values)",
        )
    }

    @Test
    fun `a Rishon's related books are its tractate, its own commentaries and every commentary on its tractate`() {
        val tree = RelatedLinks.tree(driver, 2, "רשב״א על ברכות")
        assertEquals(listOf(book(1, "ברכות", up(1))), tree.bases)
        assertEquals(listOf("רשב״א על ברכות", "ברכות"), tree.parts.map { it.first })
        assertEquals(listOf(book(8, "הגהות על רשב״א", down(8))), tree.parts[0].second)
        // Named for Berakhot; רבינו יונה through the Rif; neither the Rashba itself, nor the Rif of Shabbat, nor a quote
        assertEquals(
            listOf(
                book(3, "רש״י", up(1), down(3)),
                book(4, "רי״ף", up(1), down(4)),
                book(5, "רבינו יונה", up(1), down(4), down(5)),
            ),
            tree.parts[1].second,
        )
    }

    @Test
    fun `a book that nothing is based on and that is based on nothing has no related books`() {
        val tree = RelatedLinks.tree(driver, 9, "ספר אחר")
        assertEquals(emptyList(), tree.bases)
        assertEquals(emptyList(), tree.parts)
    }

    @Test
    fun `a book opens at the line linked to the line read, else at the nearest in the whole book`() {
        // The Rashba's line 3 up to Berakhot
        assertEquals(LinkedLine(3, 103, 3), RelatedLinks.placeOf(driver, 2, 3, up(1)))
        // Berakhot's line 5 down to Rashi: the comment on the line before covers it
        assertEquals(LinkedLine(4, 304, 4), RelatedLinks.placeOf(driver, 1, 5, down(3)))
        // Far from every link: the nearest in the whole book, each way
        assertEquals(LinkedLine(6, 106, 6), RelatedLinks.placeOf(driver, 2, 90, up(1)))
        assertEquals(LinkedLine(4, 304, 4), RelatedLinks.placeOf(driver, 1, 80, down(3)))
        // No link joins the two books
        assertNull(RelatedLinks.placeOf(driver, 1, 0, down(8)))
    }

    @Test
    fun `a book's road leads from the line read through each book on it`() {
        // From the Rashba's line 6, up to Berakhot's line 6, down to the Rif's line 5, down to רבינו יונה's line 5
        assertEquals(505L, RelatedLinks.lineAlong(driver, 2, 6, listOf(up(1), down(4), down(5))))
        assertEquals(106L, RelatedLinks.lineAlong(driver, 2, 6, listOf(up(1))))
        // A step no link leads on
        assertNull(RelatedLinks.lineAlong(driver, 2, 6, listOf(up(1), down(8))))
    }

    private fun up(bookId: Long) = RelatedStep(bookId, up = true)

    private fun down(bookId: Long) = RelatedStep(bookId, up = false)

    private fun book(
        bookId: Long,
        name: String,
        vararg road: RelatedStep,
    ) = RelatedBook(bookId, name, persistentListOf(*road))
}
