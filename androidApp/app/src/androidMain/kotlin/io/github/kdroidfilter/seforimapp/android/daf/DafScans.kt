// Android variant of Pardes desktop's SeforimApp/src/jvmMain/.../features/bookcontent/daf/DafScans.kt (requests 41, 43,
// 48, 52 and 65 of its stages 2 and 3), same package and names for what it ports: the scans of the folder of scanned
// tractates the user picks (Settings › צורת הדף), a tractate's file found by its name (ScanNames) and its daf ב. set
// by the user or guessed, by its bookmarks or by the tractates before it in the file's name, word for word. The folder
// is a document tree (the system's picker), its read permission kept while it is the folder, its PDFs listed once for a
// few seconds, where desktop's is a path it lists each time; no Otzaria's scans (on a phone Otzaria keeps them in its
// own app's folders), nor scans cut into images (PdfiumReader draws a page from the file).
package io.github.kdroidfilter.seforimapp.features.bookcontent.daf

import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import android.provider.DocumentsContract
import io.github.kdroidfilter.seforimapp.android.ZayitApplication
import io.github.kdroidfilter.seforimapp.android.ui.onboarding.releaseReadGrants
import io.github.kdroidfilter.seforimapp.catalog.CatalogPresets
import io.github.kdroidfilter.seforimapp.features.pdf.PdfiumReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

// Pardes (requests 41 and 48 of docs/DESKTOP_STAGE2.md): the scan of a tractate's pages, beside the text and the daf
// Pardes draws, "גם כי יש כאלה שמעדיפים מקור וגם להשוואה בקלות". Its source on a phone: a folder of scanned tractates
// the user chooses in the settings (nothing of them is shipped by Pardes).

/**
 * The tractates' scans: in the folder the user chose ([folder]); in a file of it, the tractate's place
 * ([ScanSource.first]), set by the user or guessed, by the library's tractates.
 */
class DafScans(
    private val app: ZayitApplication,
) {
    /** The folder of scans the user chose, its document tree's address, or null. */
    val folder: StateFlow<String?> get() = app.prefs.dafScansFolder

    /** Chooses [tree] as the folder of scans, or none: its read permission kept, the previous folder's given back. */
    fun setFolder(tree: Uri?) {
        val old = folder.value
        if (tree != null) runCatching { app.contentResolver.takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        app.prefs.setDafScansFolder(tree?.toString())
        listed = null
        if (old != null && old != tree?.toString()) app.releaseReadGrants(listOf(Uri.parse(old)))
    }

    /** The first pages the user set, by `file|tractate` ([firstPageKey]). */
    val firstPages: StateFlow<Map<String, Int>> get() = app.prefs.dafScanFirstPages

    /**
     * Sets the page (from 0) where daf ב. is in the file and of the tractate of [key] ([firstPageKey]), or lets it be
     * guessed again ([page] null).
     */
    fun setFirstPage(
        key: String,
        page: Int?,
    ) {
        val pages = firstPages.value
        app.prefs.setDafScanFirstPages(if (page == null) pages - key else pages + (key to page))
    }

    /**
     * The scan of [tractate] (its book's title), or null when the folder chosen has none: in a file of the folder, at
     * the page the user set, else at the one the tractates named before it in the file's name give (their tables of
     * contents, from the first page set for one of them), and in a file of several its pages only.
     */
    suspend fun of(tractate: String): ScanSource? =
        withContext(Dispatchers.IO) {
            val tree = folder.value?.let(Uri::parse) ?: return@withContext null
            val tractates = tractates()
            val found = findIn(tractate, tree, tractates.keys) ?: return@withContext null
            val setFirst = { title: String -> firstPages.value[firstPageKey(found.file, title)] }
            val set = setFirst(tractate)
            if (found.fit != ScanFit.JOINED) return@withContext found.copy(first = set ?: 0, firstSet = set != null)
            val inName = ScanNames.tractatesIn(found.file.name, tractates.keys)
            val amuds = inName.associateWith { title -> tractates[title]?.let { amudsOf(it) } }
            found.copy(
                first = set ?: firstByName(tractate, inName, amuds::get, setFirst) ?: 0,
                count = amuds[tractate],
                firstSet = set != null,
            )
        }

    /**
     * Every tractate the folder chosen holds, each in the file its scan is drawn from ([of]) at the page of its daf ב.
     * there, set or guessed (by its file's bookmarks too when [bookmarks]: [byBookmarks]), by file and in their order in
     * its name: the rows of Settings › צורת הדף where the user sets them. None without a folder.
     */
    suspend fun inFolder(bookmarks: Boolean = false): List<Pair<String, ScanSource>> {
        if (folder.value == null) return emptyList()
        val titles = tractates().keys
        return titles
            .mapNotNull { title -> of(title)?.let { title to if (bookmarks) byBookmarks(it, title) else it } }
            .sortedWith(compareBy({ it.second.file.name }, { ScanNames.tractatesIn(it.second.file.name, titles).indexOf(it.first) }))
    }

    /** [source] of [tractate] at the page its file's bookmarks give, when the user set none ([firstByBookmarks]). */
    suspend fun byBookmarks(
        source: ScanSource,
        tractate: String,
    ): ScanSource {
        if (!source.personal || source.firstSet) return source
        // Read once a file, not each time its scan is shown again; a failed read is not kept
        val key = "${source.file.uri}|$tractate|${source.fit}"
        val first =
            bookmarked[key] ?: run {
                val outline =
                    runCatching {
                        val reader = PdfiumReader.open(app, source.file.uri)
                        try {
                            reader.outline()
                        } finally {
                            reader.close()
                        }
                    }.getOrNull() ?: return source
                (firstByBookmarks(tractate, outline, alone = source.fit != ScanFit.JOINED) ?: NO_BOOKMARK).also { bookmarked[key] = it }
            }
        return if (first == NO_BOOKMARK) source else source.copy(first = first)
    }

    // The page each file's bookmarks give a tractate, by the file and the tractate; NO_BOOKMARK for none
    private val bookmarked = ConcurrentHashMap<String, Int>()

    // The Talmud's tractates, the books of its orders by title, read once they are found
    @Volatile
    private var bavliBooks: Map<String, Long>? = null

    private suspend fun tractates(): Map<String, Long> =
        bavliBooks ?: runCatching {
            val repository = app.libraryStore.repository()
            (CatalogPresets.Ids.Categories.BAVLI_ZERAIM..CatalogPresets.Ids.Categories.BAVLI_TAHAROT)
                .flatMap { repository.getBooksByCategory(it) }
                .associate { it.title to it.id }
        }.getOrDefault(emptyMap()).also { if (it.isNotEmpty()) bavliBooks = it }

    // A tractate's amudim from ב., by its table of contents
    private suspend fun amudsOf(bookId: Long): Int? =
        runCatching { amudCount(app.libraryStore.repository().getTocEntriesForBook(bookId)) }.getOrNull()

    /**
     * Desktop's OtzariaScans.findIn: the scan of [tractate] in the folder [tree], a PDF right in it, or in a folder in
     * it, [FOLDER_DEPTH] folders down at most, whose name holds the tractate's ([ScanNames]), the other tractates being
     * [tractates]. The file named the tractate first, then a file of the tractate alone, then one of several; among
     * those, the tractate's name nearest the start of the file's, the nearest folder, the name.
     */
    private fun findIn(
        tractate: String,
        tree: Uri,
        tractates: Collection<String>,
    ): ScanSource? =
        pdfsIn(tree)
            .mapNotNull { (file, down) ->
                val fit = ScanNames.fit(file.name, tractate, tractates) ?: return@mapNotNull null
                Found(file, fit, ScanNames.indexIn(ScanNames.words(file.name), tractate), down)
            }.minWithOrNull(compareBy({ it.fit }, { it.index }, { it.down }, { it.file.name }))
            ?.let { ScanSource(it.file, it.fit, personal = true) }

    // A file whose name holds the tractate: how it fits, where the tractate's name is in it, how many folders down
    private class Found(
        val file: ScanFile,
        val fit: ScanFit,
        val index: Int,
        val down: Int,
    )

    // The folder's PDFs as last listed, and when
    private class Listed(
        val tree: Uri,
        val at: Long,
        val files: List<Pair<ScanFile, Int>>,
    )

    @Volatile
    private var listed: Listed? = null

    // The PDFs of the folder [tree] and of its folders, [FOLDER_DEPTH] down at most, each with how many folders down it
    // is: listed once for a few seconds, as a scan's tractates are looked for in it together
    private fun pdfsIn(tree: Uri): List<Pair<ScanFile, Int>> {
        listed?.takeIf { it.tree == tree && SystemClock.elapsedRealtime() - it.at < LISTED_FOR_MS }?.let { return it.files }
        val files = ArrayList<Pair<ScanFile, Int>>()
        var level = listOfNotNull(runCatching { DocumentsContract.getTreeDocumentId(tree) }.getOrNull())
        for (down in 0..FOLDER_DEPTH) {
            val children = level.map { children(tree, it) }
            children.flatten().filter { !it.isDirectory && it.isPdf }.forEach { files += ScanFile(it.uri(tree), it.name) to down }
            level = children.flatMap { docs -> docs.filter { it.isDirectory }.sortedBy { it.name }.map { it.id } }
        }
        listed = Listed(tree, SystemClock.elapsedRealtime(), files)
        return files
    }

    // A document of the folder: its id, its name, a folder or not
    private class Doc(
        val id: String,
        val name: String,
        val isDirectory: Boolean,
    ) {
        val isPdf: Boolean get() = !name.startsWith('.') && name.endsWith(".pdf", ignoreCase = true)

        fun uri(tree: Uri): Uri = DocumentsContract.buildDocumentUriUsingTree(tree, id)
    }

    // What is directly in the folder [parentId] of [tree]; nothing for a folder that cannot be read
    private fun children(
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
                )
            app.contentResolver.query(uri, columns, null, null, null)?.use { cursor ->
                buildList {
                    while (cursor.moveToNext()) {
                        val id = cursor.getString(0) ?: continue
                        val name = cursor.getString(1) ?: continue
                        add(Doc(id, name, cursor.getString(2) == DocumentsContract.Document.MIME_TYPE_DIR))
                    }
                }
            }.orEmpty()
        }.getOrDefault(emptyList())

    private companion object {
        const val FOLDER_DEPTH = 3

        // How long the folder's PDFs are taken as listed
        const val LISTED_FOR_MS = 10_000L
    }
}

// A file whose bookmarks give the tractate no page, as DafScans.byBookmarks keeps it
private const val NO_BOOKMARK = -1
