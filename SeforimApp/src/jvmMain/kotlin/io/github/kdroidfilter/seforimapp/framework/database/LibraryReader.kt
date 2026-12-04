package io.github.kdroidfilter.seforimapp.framework.database

import app.cash.sqldelight.db.SqlDriver
import dev.zacsweers.metro.Inject
import java.util.Properties

/**
 * The library read on a read-only connection of its own, for what the repository has no query for (Sefaria's heRefs, the
 * links of a page): the app's own connection is the one that writes (the delta updates). The connection is opened for a
 * read and closed after it, so that a library replaced since is the one read.
 */
@Inject
class LibraryReader(
    private val databasePathProvider: DatabasePathProvider,
) {
    /** [query] run on the library. */
    fun <T> read(query: (SqlDriver) -> T): T =
        // The library read only, by a property and not a file: URI, which a '#' or a '%' in the folder's name would break
        PersistentSqliteDriver("jdbc:sqlite:${databasePathProvider.get()}", Properties().apply { setProperty("open_mode", "1") })
            .use(query)
}
