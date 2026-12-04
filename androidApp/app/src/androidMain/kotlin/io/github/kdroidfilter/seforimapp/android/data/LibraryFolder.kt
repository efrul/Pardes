package io.github.kdroidfilter.seforimapp.android.data

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract

/**
 * A library unpacked in a folder the user picks with the system's picker (copied from a computer, on a memory card or a
 * USB drive), Android's counterpart of desktop's ForeignLibraries.inFolder (6ce50305). Desktop uses that library where
 * it is; on Android an app opens a library only in its own folders (SQLite and Lucene read files, and a picked folder is
 * a document tree), so [LibraryInstaller.importFolder] copies it into the library's folder, and the picked folder is
 * never written to. A folder whose library cannot be used is refused for desktop's reasons, but for a database in
 * chunks, which Android reads ([SplitDatabase]), and for the app's own folder, whose library the copy would replace.
 */
object LibraryFolder {
    /** Where desktop installs in a folder the user chose (its LibraryLocation.destination, BrandInfo.LIBRARY_FOLDER_NAME). */
    private const val DESKTOP_FOLDER_NAME = "Pardes library"

    /** How deep the files of an index are looked for (Lucene keeps its files in the index's folder itself). */
    private const val MAX_DEPTH = 4

    /** The most of release_info.txt that is read: a version is 14 digits. */
    private const val RELEASE_INFO_MAX_BYTES = 256

    /** A file of the library: its [path] in the library's folder (`seforim.db.lucene/_0.cfs`), its document and size. */
    class LibraryFile(
        val path: String,
        val uri: Uri,
        val size: Long,
    )

    /** What a picked folder holds: a library to copy in, or why it is not one. */
    sealed interface InFolder {
        /**
         * A library of release [version]: its [database] (seforim.db, then its overflow chunks when it is in chunks, in
         * their order) and its other [files] (the indexes' files, lexical.db, catalog.pb), [bytes] in all.
         */
        class Library(
            val version: String,
            val database: List<LibraryFile>,
            val files: List<LibraryFile>,
        ) : InFolder {
            val bytes: Long get() = (database + files).sumOf { it.size.coerceAtLeast(0L) }
        }

        /** No seforim.db there, nor in desktop's library folder inside it. */
        data object NoLibrary : InFolder

        /** seforim.db without its search index: a copy of the one file, not of the library. */
        data object NoSearchIndex : InFolder

        /** No release_info.txt, or one that names no release. */
        data object UnknownRelease : InFolder

        /** A release ([version], yyyyMMddHHmmss) older than this app's minimum. */
        data class TooOld(
            val version: String,
        ) : InFolder

        /** The app's own folder (an older Android's picker shows Android/data), where the library is copied to. */
        data object OwnFolder : InFolder
    }

    /**
     * The library of the folder [tree] picked by the user: in the folder itself, else in desktop's library folder inside
     * it (where an install to a chosen folder puts it). A library to copy in, or why it cannot be. Blocking.
     */
    fun inFolder(
        context: Context,
        tree: Uri,
    ): InFolder {
        val rootId = runCatching { DocumentsContract.getTreeDocumentId(tree) }.getOrNull() ?: return InFolder.NoLibrary
        if (isOwnFolder(context, rootId)) return InFolder.OwnFolder
        val root = children(context, tree, rootId)
        val inner = root.firstOrNull { it.isDirectory && it.name.equals(DESKTOP_FOLDER_NAME, ignoreCase = true) }
        val docs =
            when {
                root.any(::isDatabase) -> root
                inner != null -> children(context, tree, inner.id).takeIf { it.any(::isDatabase) }
                else -> null
            } ?: return InFolder.NoLibrary
        val byName = docs.associateBy { it.name }
        if (byName[LibraryStore.TEXT_INDEX_NAME]?.isDirectory != true) return InFolder.NoSearchIndex
        val version = byName[LibraryStore.RELEASE_INFO_NAME]?.takeIf { !it.isDirectory }?.let { readText(context, tree, it) }?.trim()
        val minimum = DatabaseVersion.MINIMUM_REQUIRED_VERSION
        return when {
            version == null || version.length != minimum.length || !version.all(Char::isDigit) -> InFolder.UnknownRelease
            version < minimum -> InFolder.TooOld(version)
            else -> InFolder.Library(version, databaseOf(tree, byName), filesOf(context, tree, byName))
        }
    }

    // seforim.db and its overflow chunks (seforim.db001…), as long as they follow one another
    private fun databaseOf(
        tree: Uri,
        byName: Map<String, Doc>,
    ): List<LibraryFile> =
        generateSequence(0) { it + 1 }
            .map { byName[SplitDatabase.chunkName(LibraryStore.DB_NAME, it)] }
            .takeWhile { it != null && !it.isDirectory }
            .map { doc -> checkNotNull(doc).let { LibraryFile(it.name, it.uri(tree), it.size) } }
            .toList()

    // The library's other items that are there: its two indexes, file by file, lexical.db, catalog.pb, and the version a
    // delta from files reached. release_info.txt is the version itself, which the install writes
    private fun filesOf(
        context: Context,
        tree: Uri,
        byName: Map<String, Doc>,
    ): List<LibraryFile> =
        LibraryStore.LIBRARY_ITEMS
            .filter { it != LibraryStore.DB_NAME && it != LibraryStore.RELEASE_INFO_NAME }
            .mapNotNull(byName::get)
            .flatMap { doc ->
                if (doc.isDirectory) filesUnder(context, tree, doc, doc.name, 0) else listOf(LibraryFile(doc.name, doc.uri(tree), doc.size))
            }

    // The files under [dir], with their paths from the library's folder
    private fun filesUnder(
        context: Context,
        tree: Uri,
        dir: Doc,
        path: String,
        depth: Int,
    ): List<LibraryFile> =
        children(context, tree, dir.id).flatMap { doc ->
            val inside = "$path/${doc.name}"
            when {
                !doc.isDirectory -> listOf(LibraryFile(inside, doc.uri(tree), doc.size))
                depth < MAX_DEPTH -> filesUnder(context, tree, doc, inside, depth + 1)
                else -> emptyList()
            }
        }

    // An older Android's picker shows Android/data, and the app's own folders in it (`primary:Android/data/<package>/…`)
    private fun isOwnFolder(
        context: Context,
        documentId: String,
    ): Boolean {
        val path = documentId.substringAfter(':').trimEnd('/')
        val own = "Android/data/${context.packageName}"
        return path.equals(own, ignoreCase = true) || path.startsWith("$own/", ignoreCase = true)
    }

    private fun isDatabase(doc: Doc): Boolean = !doc.isDirectory && doc.name == LibraryStore.DB_NAME

    // A document of the picked tree: its id, its name, its size (-1 when its provider does not say), a folder or not
    private class Doc(
        val id: String,
        val name: String,
        val size: Long,
        val isDirectory: Boolean,
    ) {
        fun uri(tree: Uri): Uri = DocumentsContract.buildDocumentUriUsingTree(tree, id)
    }

    // What is directly in the folder [parentId] of [tree]; nothing for a folder that cannot be read
    private fun children(
        context: Context,
        tree: Uri,
        parentId: String,
    ): List<Doc> =
        runCatching {
            val uri = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parentId)
            val columns =
                arrayOf(
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                    DocumentsContract.Document.COLUMN_MIME_TYPE,
                    DocumentsContract.Document.COLUMN_SIZE,
                )
            context.contentResolver.query(uri, columns, null, null, null)?.use { cursor ->
                buildList {
                    while (cursor.moveToNext()) {
                        val id = cursor.getString(0) ?: continue
                        val name = cursor.getString(1) ?: continue
                        val size = if (cursor.isNull(3)) -1L else cursor.getLong(3)
                        add(Doc(id, name, size, cursor.getString(2) == DocumentsContract.Document.MIME_TYPE_DIR))
                    }
                }
            }.orEmpty()
        }.getOrDefault(emptyList())

    // The start of a small text file (release_info.txt), or null
    private fun readText(
        context: Context,
        tree: Uri,
        doc: Doc,
    ): String? =
        runCatching {
            context.contentResolver.openInputStream(doc.uri(tree))?.use { input ->
                val bytes = ByteArray(RELEASE_INFO_MAX_BYTES)
                var read = 0
                while (read < bytes.size) {
                    val n = input.read(bytes, read, bytes.size - read)
                    if (n < 0) break
                    read += n
                }
                String(bytes, 0, read, Charsets.UTF_8)
            }
        }.getOrNull()
}
