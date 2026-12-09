package io.github.kdroidfilter.seforimapp.features.biographies

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import java.nio.file.Files
import java.sql.Connection
import java.sql.DriverManager
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class BiographyPlacesTest {
    private val file = Files.createTempFile("biography-places", ".db")
    private val connection: Connection = DriverManager.getConnection("jdbc:sqlite:$file")

    // What BiographyPlaces reads through, a connection of its own as LibraryReader's
    private val driver = JdbcSqliteDriver("jdbc:sqlite:$file")

    init {
        connection.createStatement().use { statement ->
            // The library's tables, with the columns the places are read by
            statement.executeUpdate("CREATE TABLE book (id INTEGER PRIMARY KEY, title TEXT)")
            statement.executeUpdate("CREATE TABLE line (id INTEGER PRIMARY KEY, bookId INTEGER, lineIndex INTEGER, heRef TEXT)")
            statement.executeUpdate("CREATE TABLE author (id INTEGER PRIMARY KEY, name TEXT)")
            statement.executeUpdate("CREATE TABLE book_author (bookId INTEGER, authorId INTEGER)")
            statement.executeUpdate(
                "INSERT INTO book VALUES (1, 'ברכות'), (2, 'משנה חולין'), (3, 'איכה רבה'), (4, 'משנה תורה'), (5, 'משנה תורה'), " +
                    "(6, 'פירוש המשנה לרמב״ם')",
            )
            // A daf's heading has no heRef of its own
            statement.executeUpdate(
                "INSERT INTO line VALUES (100, 1, 0, NULL), (101, 1, 1, 'ברכות ב., א'), (102, 1, 2, 'ברכות ב., ב'), (103, 1, 3, ''), " +
                    "(104, 1, 4, 'ברכות ב:, א'), (105, 1, 5, 'ברכות בב., א'), (200, 2, 0, 'משנה חולין א, א'), " +
                    "(300, 3, 0, 'איכה רבה,  א, ו'), (301, 3, 1, 'איכה רבה,  א, ז'), (302, 3, 2, 'איכה רבה,  ב, א')",
            )
            statement.executeUpdate("INSERT INTO author VALUES (1, 'רמב״ם'), (2, 'יוסף קארו')")
            statement.executeUpdate("INSERT INTO book_author VALUES (4, 2), (5, 1), (6, 1)")
        }
    }

    @AfterTest
    fun close() {
        driver.close()
        connection.close()
        Files.deleteIfExists(file)
    }

    private fun place(
        books: List<String>,
        places: List<String> = emptyList(),
    ) = BiographyPlaces.placeOf(driver, MentionTarget(books, places))

    @Test
    fun `a place opens its first line, on the heading just before it`() {
        assertEquals(MentionPlace(1, 103), place(listOf("ברכות"), listOf("ב:")))
        assertEquals(MentionPlace(1, 100), place(listOf("ברכות"), listOf("ב.")))
        assertEquals(MentionPlace(1, 105), place(listOf("ברכות"), listOf("בב.")))
    }

    @Test
    fun `a heRef is compared without its commas and with its spaces single, the most precise place first`() {
        assertEquals(MentionPlace(3, 301), place(listOf("איכה רבה"), listOf("א ז", "א")))
        assertEquals(MentionPlace(3, 300), place(listOf("איכה רבה"), listOf("א ט", "א")))
    }

    @Test
    fun `a book without the place opens at its start, and the next book is tried before it`() {
        assertEquals(MentionPlace(2, 200), place(listOf("חולין", "משנה חולין"), listOf("א")))
        assertEquals(MentionPlace(2, null), place(listOf("חולין", "משנה חולין"), listOf("פ.")))
        assertNull(place(listOf("חולין"), listOf("פ.")))
    }

    @Test
    fun `a work is the person's book when its author shares a word of theirs that tells them apart`() {
        val books =
            BiographyPlaces.worksIn(
                driver,
                listOf("משנה תורה", "פירוש המשנה לרמב\"ם (בערבית)", "מורה נבוכים"),
                listOf("רבי משה בן מימון", "הרמב\"ם"),
            )
        assertEquals(mapOf("משנה תורה" to 5L, "פירוש המשנה לרמב\"ם (בערבית)" to 6L), books)
        assertEquals(emptyMap(), BiographyPlaces.worksIn(driver, listOf("משנה תורה"), listOf("רבי משה")))
    }
}
