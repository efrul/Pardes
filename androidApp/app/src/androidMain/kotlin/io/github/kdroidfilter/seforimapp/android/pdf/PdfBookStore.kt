// Android variant of Pardes desktop's SeforimApp/src/jvmMain/.../features/pdf/PdfBookStore.kt (requests 28, 44 and 45
// of its stage 2), same package and names, word for word but for what Android has: desktop's tables (PdfBooks.sq and
// PdfFolders.sq, built unchanged), a folder's path the tree the user picked (its document's address, its permission
// taken when added and given back when removed) and a book's its document's address; the store made by the application
// where desktop's graph makes it; no pages told between a tab's reader and its contents pane, which are one screen here
// (PdfBookScreen); a row whose path no provider of this device can read (a desktop's, from a backup) left in the table
// and out of the tree, as Android adds no book alone.
package io.github.kdroidfilter.seforimapp.features.pdf

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Immutable
import io.github.kdroidfilter.seforimapp.android.ZayitApplication
import io.github.kdroidfilter.seforimapp.db.Pdf_book
import io.github.kdroidfilter.seforimapp.db.UserSettingsDb
import io.github.kdroidfilter.seforimlibrary.core.models.Book
import io.github.kdroidfilter.seforimlibrary.core.models.Category
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Where a PDF book is read: the page at the view's top, its pixels above the view, and the zoom (1: the view's width). */
@Immutable
data class PdfPlace(
    val page: Int = 0,
    val offset: Int = 0,
    val zoom: Float = 1f,
)

/** A PDF book of the user's, its file's [uri], [title], and where it was last read. */
@Immutable
data class PdfBook(
    val id: Long,
    val uri: Uri,
    val title: String,
    val place: PdfPlace = PdfPlace(),
)

/** A folder of the user's PDF books, the [tree] they picked, read where it is. */
@Immutable
data class PdfFolder(
    val id: Long,
    val tree: Uri,
)

/**
 * A folder of the user's as the settings show it: its [name], its [books] (in it and below it), and whether its folder
 * was [found].
 */
@Immutable
data class PdfFolderShown(
    val folder: PdfFolder,
    val name: String,
    val books: Int,
    val found: Boolean,
)

/**
 * The user's PDF books as the book tree shows them under "הספרים שלי" ([MY_BOOKS_CATEGORY]): the categories by their
 * parent ([children]: the user's folders under "הספרים שלי", each folder's subfolders under it), the [books] (each in
 * its folder's category), and the [folders] as the settings show them.
 */
@Immutable
data class PdfLibrary(
    val children: Map<Long, List<Category>> = emptyMap(),
    val books: List<Book> = emptyList(),
    val folders: List<PdfFolderShown> = emptyList(),
)

/** The book of the library's kind this PDF book is, in the category [categoryId] of the book tree, and in the reading screen. */
fun PdfBook.asTreeBook(categoryId: Long = MY_BOOKS_CATEGORY): Book =
    Book(id = myBookId(id), categoryId = categoryId, sourceId = 0, title = title)

/**
 * The user's PDF books, in the user DB, so the backup carries the lists (not the files): the folders they added
 * (table pdf_folder), and each book found in them (table pdf_book, by its document's address), with where it was last
 * read. The book tree's "הספרים שלי" shows them ([library]), the PDF book's screen reads them, and the settings list the
 * folders ([PdfBooksCard]). [revision] goes up when a folder is added or removed, or the folders read again
 * ([rescan]), not when a book is read further.
 */
class PdfBookStore(
    private val context: Context,
    database: UserSettingsDb,
) {
    private val queries = database.pdfBooksQueries
    private val folderQueries = database.pdfFoldersQueries

    // Where a book was read is kept off the screen's scope: a tab closed right after a scroll still keeps it
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _revision = MutableStateFlow(0L)
    val revision: StateFlow<Long> = _revision.asStateFlow()

    // The folders as last read, and the revision they were read at: every tree asks for them
    private val reading = Mutex()
    private var read: Pair<Long, PdfLibrary>? = null

    /** The book [id], or null once it was removed. */
    suspend fun book(id: Long): PdfBook? = withContext(Dispatchers.IO) { queries.selectById(id).executeAsOneOrNull()?.toBook() }

    /** The trees of the user's folders, whose read grants the app keeps (releaseReadGrants leaves them). Blocking. */
    fun trees(): Set<Uri> =
        runCatching { folderQueries.selectAll().executeAsList().mapTo(HashSet()) { Uri.parse(it.path) } }.getOrDefault(emptySet())

    /** The user's folders, by path. */
    suspend fun folders(): List<PdfFolder> =
        withContext(Dispatchers.IO) { folderQueries.selectAll().executeAsList().map { PdfFolder(it.id, Uri.parse(it.path)) } }

    /**
     * Adds the folder the user picked as [tree], read where it is, its permission kept: nothing when one of the user's
     * folders holds it already (the same folder is read again), and the user's folders it holds become its subfolders.
     */
    suspend fun addFolder(tree: Uri) {
        val changed =
            withContext(Dispatchers.IO) {
                runCatching { context.contentResolver.takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                val folders = folders()
                // Already in the list (each in the other: one tree): read again, its permission given back if it had lost it.
                // Inside one of its folders: the permission taken now goes back
                if (folders.any { it.tree == tree || (PdfBookFiles.isIn(tree, it.tree) && PdfBookFiles.isIn(it.tree, tree)) }) {
                    return@withContext true
                }
                if (folders.any { PdfBookFiles.isIn(tree, it.tree) }) {
                    release(tree)
                    return@withContext false
                }
                folderQueries.transaction {
                    folders.filter { PdfBookFiles.isIn(it.tree, tree) }.forEach {
                        folderQueries.delete(it.id)
                        release(it.tree)
                    }
                    folderQueries.insert(path = tree.toString(), addedAt = System.currentTimeMillis())
                }
                true
            }
        if (changed) _revision.update { it + 1 }
    }

    /** Takes the folder [id] out of the list, and its books with it; the files stay where they are. */
    suspend fun removeFolder(id: Long) {
        withContext(Dispatchers.IO) {
            val folders = folders()
            val folder = folders.firstOrNull { it.id == id } ?: return@withContext
            val others = folders - folder
            queries.transaction {
                queries
                    .selectAll()
                    .executeAsList()
                    .filter { row ->
                        Uri.parse(row.path).let {
                            PdfBookFiles.isIn(it, folder.tree) &&
                                others.none { o -> PdfBookFiles.isIn(it, o.tree) }
                        }
                    }.forEach { queries.delete(it.id) }
                folderQueries.delete(id)
            }
            release(folder.tree)
        }
        _revision.update { it + 1 }
    }

    /** Reads the folders again, for books added to them or taken out since. */
    fun rescan() {
        _revision.update { it + 1 }
    }

    /** The books as the book tree shows them, the folders read once a revision. */
    suspend fun library(): PdfLibrary =
        reading.withLock {
            val at = _revision.value
            read?.takeIf { it.first == at }?.second ?: withContext(Dispatchers.IO) { scan() }.also { read = at to it }
        }

    /** Keeps [place] as where the book [id] was last read, in the background ([setPlace]). */
    fun keepPlace(
        id: Long,
        place: PdfPlace,
    ) {
        scope.launch { setPlace(id, place) }
    }

    /** Sets [place] as where the book [id] was last read. */
    suspend fun setPlace(
        id: Long,
        place: PdfPlace,
    ) {
        withContext(Dispatchers.IO) { queries.updatePlace(place.page.toLong(), place.offset.toLong(), place.zoom.toDouble(), id) }
    }

    // A folder's permission given back; no two folders of the list are one tree (addFolder adds none twice), but the folder
    // of the tractates' scans may be this one too, whose permission it keeps
    private fun release(tree: Uri) {
        if ((context.applicationContext as? ZayitApplication)?.dafScans?.folder?.value == tree.toString()) return
        runCatching { context.contentResolver.releasePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
    }

    // The folders read: each PDF file a book (a row added for a file found the first time), each folder that holds some
    // a category
    private fun scan(): PdfLibrary {
        val folders = folderQueries.selectAll().executeAsList().map { PdfFolder(it.id, Uri.parse(it.path)) }
        val rows = queries.selectAll().executeAsList().associateByTo(HashMap()) { it.path }
        val children = HashMap<Long, MutableList<Category>>()
        val books = ArrayList<Book>()
        val shown = ArrayList<PdfFolderShown>()

        fun add(
            tree: PdfFolderTree,
            parent: Long,
            level: Int,
        ): Int {
            val category = Category(id = folderCategoryId(tree.dir), parentId = parent, title = tree.dir.name, level = level)
            children.getOrPut(parent) { ArrayList() } += category
            for (file in tree.books) {
                val path = file.uri.toString()
                val row =
                    rows[path] ?: run {
                        queries.insert(path = path, title = PdfBookFiles.titleOf(file.name), addedAt = System.currentTimeMillis())
                        queries.selectByPath(path).executeAsOne().also { rows[path] = it }
                    }
                books += row.toBook().asTreeBook(category.id)
            }
            return tree.books.size + tree.folders.sumOf { add(it, category.id, level + 1) }
        }
        queries.transaction {
            for (folder in folders) {
                val dir = PdfBookFiles.dirOf(context, folder.tree)
                val tree = dir?.let { PdfBookFiles.treeOf(context, it) }
                val books = tree?.let { add(it, MY_BOOKS_CATEGORY, level = 1) } ?: 0
                shown += PdfFolderShown(folder, dir?.name ?: folder.tree.lastPathSegment.orEmpty(), books, found = dir != null)
            }
        }
        children[MY_BOOKS_CATEGORY]?.sortWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title })
        return PdfLibrary(children, books, shown)
    }

    private fun Pdf_book.toBook(): PdfBook = PdfBook(id, Uri.parse(path), title, PdfPlace(page.toInt(), pageOffset.toInt(), zoom.toFloat()))
}
