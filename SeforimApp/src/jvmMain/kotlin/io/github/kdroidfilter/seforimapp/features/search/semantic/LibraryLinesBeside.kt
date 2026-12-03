package io.github.kdroidfilter.seforimapp.features.search.semantic

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import java.nio.file.Path

/**
 * The library beside the text index [indexDir] ([LibraryLines.databaseBeside]), read on a read-only connection of its
 * own, as VectorIndexBuilder reads it: the app's own connection is the one that writes (the delta updates). Null when
 * it isn't there.
 */
internal fun LibraryLines.Companion.beside(indexDir: Path): LibraryLines? {
    val db = databaseBeside(indexDir) ?: return null
    // SQLDelight's driver opens a connection for each read and closes it after: none stays open between searches
    val driver = JdbcSqliteDriver("jdbc:sqlite:file:$db?mode=ro")
    return LibraryLines({ driver }, driver::close)
}
