// Android's side of Pardes desktop's framework/database/LibraryReader.kt, which Android compiles SefariaLines.kt beside:
// the same class, in the same package.
package io.github.kdroidfilter.seforimapp.framework.database

import app.cash.sqldelight.db.SqlDriver

/**
 * The library read for what the repository has no query for (Sefaria's heRefs, the links of a page): through the app's
 * own connection ([driver], LibraryStore's, which also opens a library split on a memory card), asked for at each read so
 * that a library replaced since is the one read.
 */
class LibraryReader(
    private val driver: () -> SqlDriver,
) {
    /** [query] run on the library. */
    fun <T> read(query: (SqlDriver) -> T): T = query(driver())
}
