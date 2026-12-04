// Android's side of Pardes desktop's framework/database/LibraryLocation.kt (the library's folder chosen in the settings,
// its move, and other apps' libraries used in place), for its files that Android compiles as they are (StartOffers,
// SemanticPackPrompt): the same object, in the same package, with the library's folder Android's own (LibraryStore).
package io.github.kdroidfilter.seforimapp.framework.database

import io.github.kdroidfilter.seforimapp.android.ZayitApplication
import io.github.kdroidfilter.seforimapp.android.data.LibraryStore
import io.github.kdroidfilter.seforimapp.core.settings.AppSettings
import java.io.File

/** Where the library is. */
object LibraryLocation {
    /** The library's folder: the one Android's library store chose (a memory card's, or the app's own), not a setting's. */
    @Suppress("UNUSED_PARAMETER")
    fun currentDir(appSettings: AppSettings): File = ZayitApplication.instance.libraryStore.libraryDir

    /** Whether [dir] holds a library: its database, whole or split on a memory card (SplitDatabase). */
    fun exists(dir: File): Boolean = LibraryStore.hasDatabase(dir)

    /** The library's release in [dir], as its release_info.txt says; null when it says none. */
    fun version(dir: File): String? = LibraryStore.version(dir)
}
