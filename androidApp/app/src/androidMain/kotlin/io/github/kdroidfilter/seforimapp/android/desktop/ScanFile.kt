// Android's side of Pardes desktop's features/bookcontent/daf/ScanFile.kt, which Android compiles ScanSource.kt beside:
// the same name, in the same package.
package io.github.kdroidfilter.seforimapp.features.bookcontent.daf

import android.net.Uri

/** A scan's file: a PDF of the folder the user picked, its document's address and its name (desktop's is a path). */
data class ScanFile(
    val uri: Uri,
    val name: String,
)
