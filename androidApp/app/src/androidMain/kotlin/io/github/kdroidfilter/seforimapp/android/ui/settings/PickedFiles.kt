package io.github.kdroidfilter.seforimapp.android.ui.settings

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import io.github.kdroidfilter.seforimapp.android.ZayitApplication
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

// Android: the imports of desktop's packs from files (Sefaria's data with abaye's biographies, the daf's layouts), whose
// code reads files, from the system's picker, which gives the files' content and not their paths.

/**
 * A picker of files ([multiple], or one) for an import that reads files: the files picked are copied into the cache
 * under their own names and given to [import], in the app's scope (the import goes on when the settings close), and
 * the copies deleted once [importing] says it has ended. Desktop's pickers filter on the files' extensions; providers
 * label them inconsistently, so every file is offered and the import says what it is not.
 */
@Composable
internal fun rememberFilesImport(
    multiple: Boolean,
    importing: Flow<Boolean>,
    import: (List<File>) -> Unit,
): () -> Unit {
    val app = LocalContext.current.applicationContext as ZayitApplication
    val take: (List<Uri>) -> Unit = { uris ->
        if (uris.isNotEmpty()) {
            app.appScope.launch {
                withPickedFiles(app, uris) { files ->
                    import(files)
                    importing.first { !it }
                }
            }
        }
    }
    val one = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> take(listOfNotNull(uri)) }
    val several = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris -> take(uris) }
    return { if (multiple) several.launch(arrayOf("*/*")) else one.launch(arrayOf("*/*")) }
}

/**
 * [uris] copied into the cache, each under the name the picker shows, given to [use], and deleted once it returns. A
 * file that could not be read is not there: the import says it cannot read it.
 */
private suspend fun withPickedFiles(
    context: Context,
    uris: List<Uri>,
    use: suspend (List<File>) -> Unit,
) {
    val dir = File(context.cacheDir, "pardes-import-${System.nanoTime()}")
    try {
        val files =
            withContext(Dispatchers.IO) {
                uris.mapIndexed { index, uri ->
                    // Each in a folder of its own: two files picked may have one name
                    val file = File(File(dir, "$index").apply { mkdirs() }, pickedName(context, uri) ?: "file-$index")
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.use { input -> file.outputStream().use { input.copyTo(it) } }
                    }
                    file
                }
            }
        use(files)
    } finally {
        withContext(NonCancellable + Dispatchers.IO) { dir.deleteRecursively() }
    }
}

// The name the picker shows for [uri], never a path
private fun pickedName(
    context: Context,
    uri: Uri,
): String? =
    runCatching {
        context.contentResolver
            .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
    }.getOrNull()
        ?.substringAfterLast('/')
        ?.substringAfterLast('\\')
        ?.takeIf { it.isNotBlank() && it != "." && it != ".." }

/** A file's name or address as one piece in a Hebrew line: left to right, never cut at a hyphen (desktop's isolatedName). */
internal fun isolatedFile(name: String): String = "⁦${name.replace("-", "-⁠")}⁩"
