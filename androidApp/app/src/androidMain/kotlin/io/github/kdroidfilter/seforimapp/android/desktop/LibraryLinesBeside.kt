// Android's side of Pardes desktop's features/search/semantic/LibraryLinesBeside.kt, which Android compiles
// BookLevels.kt and HybridSearchEngine.kt beside: the same function, in the same package.
package io.github.kdroidfilter.seforimapp.features.search.semantic

import io.github.kdroidfilter.seforimapp.android.ZayitApplication
import java.nio.file.Path

/**
 * The library beside the text index [indexDir] ([LibraryLines.databaseBeside]): the app's own, read through its
 * connection (LibraryStore's, which also opens a library split on a memory card), which closing it leaves open. Null
 * for any other database: Android opens none but the library's.
 */
internal fun LibraryLines.Companion.beside(indexDir: Path): LibraryLines? {
    val db = databaseBeside(indexDir) ?: return null
    val store = ZayitApplication.instance.libraryStore
    return if (db.toFile() == store.databaseFile) LibraryLines({ store.driver() }) else null
}
