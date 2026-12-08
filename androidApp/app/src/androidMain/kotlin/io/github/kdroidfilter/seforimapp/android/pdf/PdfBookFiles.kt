// Android variant of Pardes desktop's SeforimApp/src/jvmMain/.../features/pdf/PdfBookFiles.kt (requests 28 and 44 of
// its stage 2), same package and names, word for word but for what Android has: a folder the user picked is a document
// tree of the system's (Storage Access Framework), its files and folders read through their provider (DocumentsContract)
// where desktop lists a File's; a document named by its provider's id where desktop's is a path; no links back up to
// follow.
package io.github.kdroidfilter.seforimapp.features.pdf

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract

/**
 * A folder of the user's, as a document of the folder [tree] they picked: its provider's [docId] and its [name]. [key]
 * names it among every provider's.
 */
class PdfDir(
    val tree: Uri,
    val docId: String,
    val name: String,
) {
    val key: String get() = "${tree.authority}:$docId"
}

/** A PDF file of the user's folders: its [uri] (a document of its folder's tree) and its [name]. */
class PdfFile(
    val uri: Uri,
    val name: String,
)

/**
 * A folder of the user's as the book tree shows it: its [dir], the PDF files right in it ([books], by name) and its
 * subfolders that hold some ([folders], by name), each a category.
 */
class PdfFolderTree(
    val dir: PdfDir,
    val books: List<PdfFile>,
    val folders: List<PdfFolderTree>,
)

/** The user's folders of PDF books, read as their provider has them. */
object PdfBookFiles {
    /** The title a book gets from its file's [name]: the name without the extension. */
    fun titleOf(name: String): String = name.substringBeforeLast('.', name).ifBlank { name }

    /** The folder the user picked as [tree], or null when it cannot be read. */
    fun dirOf(
        context: Context,
        tree: Uri,
    ): PdfDir? {
        val docId = runCatching { DocumentsContract.getTreeDocumentId(tree) }.getOrNull() ?: return null
        val name =
            runCatching {
                val uri = DocumentsContract.buildDocumentUriUsingTree(tree, docId)
                context.contentResolver.query(uri, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use {
                    if (it.moveToFirst()) it.getString(0) else null
                }
            }.getOrNull() ?: return null
        return PdfDir(tree, docId, name)
    }

    /**
     * [dir] as the book tree shows it, or null when it holds no PDF file, in it or below it: hidden files and folders
     * (their names starting with a dot) are left out.
     */
    fun treeOf(
        context: Context,
        dir: PdfDir,
    ): PdfFolderTree? {
        val entries =
            children(context, dir)
                .filterNot { it.name.startsWith(".") }
                .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
        val books =
            entries
                .filter { !it.folder && (it.name.endsWith(".$PDF", ignoreCase = true) || it.mime == PDF_MIME) }
                .map { PdfFile(DocumentsContract.buildDocumentUriUsingTree(dir.tree, it.docId), it.name) }
        val folders = entries.filter { it.folder }.mapNotNull { treeOf(context, PdfDir(dir.tree, it.docId, it.name)) }
        return if (books.isEmpty() && folders.isEmpty()) null else PdfFolderTree(dir, books, folders)
    }

    /** Whether the folder the user picked as [tree] can be read still (its permission kept, its folder there). */
    fun isThere(
        context: Context,
        tree: Uri,
    ): Boolean = dirOf(context, tree) != null

    /**
     * Whether the document [file] (a book's, a folder's tree) is in the folder the user picked as [folder], right in it
     * or below it: a document of its tree, or of a tree its provider names below it (as the phone's own storage does).
     */
    fun isIn(
        file: Uri,
        folder: Uri,
    ): Boolean {
        if (file.authority != folder.authority) return false
        val root = runCatching { DocumentsContract.getTreeDocumentId(folder) }.getOrNull() ?: return false
        val tree = runCatching { DocumentsContract.getTreeDocumentId(file) }.getOrNull()
        val doc = runCatching { DocumentsContract.getDocumentId(file) }.getOrNull()
        return (tree == root && doc != root) || listOfNotNull(tree, doc).any { it.startsWith(root.trimEnd('/') + "/") }
    }

    // The documents right in [dir]
    private fun children(
        context: Context,
        dir: PdfDir,
    ): List<Entry> {
        val uri = DocumentsContract.buildChildDocumentsUriUsingTree(dir.tree, dir.docId)
        val columns =
            arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
            )
        return runCatching {
            context.contentResolver.query(uri, columns, null, null, null)?.use { cursor ->
                buildList {
                    while (cursor.moveToNext()) {
                        val mime = cursor.getString(2).orEmpty()
                        val dir = mime == DocumentsContract.Document.MIME_TYPE_DIR
                        add(Entry(cursor.getString(0), cursor.getString(1).orEmpty(), mime, dir))
                    }
                }
            }
        }.getOrNull().orEmpty()
    }

    private class Entry(
        val docId: String,
        val name: String,
        val mime: String,
        val folder: Boolean,
    )

    private const val PDF = "pdf"
    private const val PDF_MIME = "application/pdf"
}
