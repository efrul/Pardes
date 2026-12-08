// Android's side of desktop's branding/pardes/kotlin/.../branding/BrandLibraries.kt (another app's library and data on
// the computer), for Pardes desktop's files that Android compiles as they are (OtherAppSearches): the same object, in
// the same package, with nothing of another app, whose files Android keeps from this one.
package io.github.kdroidfilter.seforimapp.branding

import java.io.File

/** Another app's data that Pardes may read: none on Android. */
object BrandLibraries {
    /** Where desktop Zayit keeps its user database (ZayitSearches): nowhere a phone's app can read. */
    fun otherAppUserDatabases(): List<File> = emptyList()
}
