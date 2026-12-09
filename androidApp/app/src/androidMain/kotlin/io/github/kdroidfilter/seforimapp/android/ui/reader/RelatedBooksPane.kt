// Pardes desktop's features/bookcontent/related/RelatedBooksPane.kt and RelatedBooksButton.kt (request 115 of
// docs/DESKTOP_STAGE3_PLAN.md), drawn for touch with the app's colours (desktop's are Jewel's): the open book's related
// books (Android's RelatedBooks, by desktop's queries) as the book tree's rows (LibraryTree's TreeRow), their parts and
// groups its folders (desktop's relatedRows). On a tablet they are a column beside the start rail, as the book tree and
// the contents are, shown and hidden by the rail's button under the contents' as on desktop's start bar; on a phone the
// drawer's third tab, beside the contents and the book list, opened by the toolbar's button (the user's word of
// 2026-12-09: "העיצוב של תפריט ספרים קרובים יהיה כשל תפריט צד כמו עץ תוכן עניינים ולא כמו של כלים"). A book tapped is
// read in the tab, in the related book's pane (RelatedBookPane), at the place parallel to the reader's line; a long
// press, desktop's Ctrl with a click, opens it there in a new tab. desktop-mirrors.tsv names it, so that the build stops
// when desktop's files change.
package io.github.kdroidfilter.seforimapp.android.ui.reader

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kdroidfilter.seforimapp.android.ZayitApplication
import io.github.kdroidfilter.seforimapp.android.ui.library.TreeRow
import io.github.kdroidfilter.seforimapp.android.ui.onboarding.DesktopStrings
import io.github.kdroidfilter.seforimapp.android.ui.theme.Zayit
import io.github.kdroidfilter.seforimapp.features.bookcontent.related.RelatedBook
import io.github.kdroidfilter.seforimapp.features.bookcontent.related.RelatedPart
import io.github.kdroidfilter.seforimapp.features.bookcontent.related.RelatedRow
import io.github.kdroidfilter.seforimapp.features.bookcontent.related.relatedRows
import io.github.kdroidfilter.seforimapp.features.bookcontent.ui.components.TreeKeyRow
import io.github.kdroidfilter.seforimapp.features.bookcontent.ui.components.rememberTreeKeys
import io.github.kdroidfilter.seforimapp.features.bookcontent.ui.components.treeKeys
import io.github.kdroidfilter.seforimlibrary.core.models.Book
import kotlinx.collections.immutable.ImmutableList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import io.github.kdroidfilter.seforimapp.features.bookcontent.ui.components.TreeNode as TreeKeyNode

/**
 * The related books of [book] (desktop's RelatedBooksPane), read as the list is shown, as the book tree's rows: each part
 * a folder ("ספרי יסוד", "מפרשי …"), each labelled group a folder in it, each book a book's row, selected while the tab
 * [tabId] reads it in its pane; a word while they are read and when there are none. A folder tapped closes or opens; a
 * book tapped is read in the tab's pane ([onRead]), held it opens in a new tab ([onOpenInNewTab]). A keyboard moves in
 * it as in the book tree (desktop's TreeKeys).
 */
@Composable
internal fun RelatedBooksList(
    tabId: String,
    book: Book,
    onRead: (RelatedBook) -> Unit,
    onOpenInNewTab: (RelatedBook) -> Unit,
    modifier: Modifier = Modifier,
) {
    val app = LocalContext.current.applicationContext as ZayitApplication
    // Each book its own list, the one before not shown for it while it is read (desktop's rememberRelatedParts)
    var parts by remember(book.id) { mutableStateOf<ImmutableList<RelatedPart>?>(null) }
    LaunchedEffect(book.id) {
        if (parts == null) parts = app.relatedBooks.of(book.id, book.title)
    }
    val listed = parts
    when {
        listed == null -> ListNote(RELATED_BOOKS_LOADING, modifier)
        listed.isEmpty() -> ListNote(RELATED_BOOKS_NONE, modifier)
        else -> RelatedTree(tabId, book.id, listed, onRead, onOpenInNewTab, modifier)
    }
}

// The tree of the related books of the book [bookId], read in the tab [tabId]'s pane or opened in a new tab (desktop's
// RelatedTree)
@Composable
private fun RelatedTree(
    tabId: String,
    bookId: Long,
    parts: ImmutableList<RelatedPart>,
    onRead: (RelatedBook) -> Unit,
    onOpenInNewTab: (RelatedBook) -> Unit,
    modifier: Modifier,
) {
    val app = LocalContext.current.applicationContext as ZayitApplication
    // The folders closed, each book its own: all open as the list is read
    var closed by remember(bookId) { mutableStateOf(emptySet<String>()) }
    val rows = remember(parts, closed) { relatedRows(parts, closed) }
    val read = app.relatedBooks.readings.of(tabId)?.takeIf { it.fromBookId == bookId }?.book
    val readKey = rows.firstOrNull { it is RelatedRow.Book && it.book == read }?.key
    val list = rememberLazyListState()

    fun click(row: RelatedRow) {
        when (row) {
            is RelatedRow.Folder -> closed = if (row.key in closed) closed - row.key else closed + row.key
            is RelatedRow.Book -> onRead(row.book)
        }
    }

    // The book read brought into view as the list is shown, as the book tree brings the open book (desktop's revealItem)
    LaunchedEffect(readKey) {
        val index = rows.indexOfFirst { it.key == readKey }
        if (index < 0) return@LaunchedEffect
        val visible = list.layoutInfo.visibleItemsInfo
        val inView = visible.any { it.index == index } && visible.first().index != index && visible.last().index != index
        if (!inView) list.scrollToItem((index - 3).coerceAtLeast(0))
    }
    // Pardes desktop's keys of the trees (TreeKeys): a keyboard's arrows, Enter, Home and End, as in the book tree, their
    // row shown in place of the selection while the list has the keyboard's focus
    val keys = rememberTreeKeys(readKey)
    val keyRows = rows.map { row -> TreeKeyRow(row.key, TreeKeyNode(row.level, row is RelatedRow.Folder, (row as? RelatedRow.Folder)?.open == true)) { click(row) } }
    val shown = keys.shown
    // The padding outside the list, not in its content, as the book tree's: the keys find the row pressed from the items'
    // offsets
    LazyColumn(modifier.fillMaxWidth().padding(vertical = 4.dp).treeKeys(keys, list, keyRows), state = list) {
        items(rows, key = { it.key }) { row ->
            when (row) {
                is RelatedRow.Folder ->
                    TreeRow(row.level, folderTitle(row), folder = true, expanded = row.open, selected = shown == row.key, onClick = { click(row) }, onLongClick = { click(row) })
                is RelatedRow.Book ->
                    TreeRow(
                        row.level, row.book.name, folder = false, expanded = false, selected = (shown ?: readKey) == row.key,
                        onClick = { click(row) }, onLongClick = { onOpenInNewTab(row.book) },
                    )
            }
        }
    }
}

// A folder's title: a part's, the open book's bases or the commentaries on a book, or a group's label
private fun folderTitle(row: RelatedRow.Folder): String =
    when (row) {
        is RelatedRow.Part -> row.commentatorsOf?.let { RELATED_BOOKS_COMMENTATORS.format(it) } ?: RELATED_BOOKS_BASES
        is RelatedRow.Group -> row.label
    }

// A word of the list's while it is read or when there is none, as desktop's
@Composable
private fun ListNote(text: String, modifier: Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(text, color = Zayit.colors.textSecondary, fontSize = 14.sp)
    }
}

/** Whether a commentary joins this book to another: its flags, its links' included (ReaderViewModel's withLinkedPanes). */
internal val Book.hasRelatedBooks: Boolean
    get() = hasCommentaryConnection || hasSourceConnection || hasTargumConnection

/**
 * [picked], of the list of the book [fromBookId], read in the related book's pane of the tab [tabId], which opens (on a
 * phone, its tab under the text) in place of any book before (desktop's RelatedReadings.show).
 */
internal fun readRelatedBook(
    app: ZayitApplication,
    vm: ReaderViewModel,
    tabId: String,
    fromBookId: Long,
    picked: RelatedBook,
) {
    app.relatedBooks.readings.show(tabId, fromBookId, picked)
    vm.showPane(ReaderPane.Related)
}

/** [picked] opened in a new tab ([openBookAt]) at the place parallel to the reader's line [lineId], at its start for none. */
internal fun CoroutineScope.openRelatedBook(
    app: ZayitApplication,
    picked: RelatedBook,
    lineId: Long?,
    openBookAt: (bookId: Long, lineId: Long?) -> Unit,
) {
    launch {
        val from = app.relatedBooks.readerLine(lineId)
        openBookAt(picked.bookId, from?.let { app.relatedBooks.lineIn(picked, it) })
    }
}

// Desktop's strings (related_books, related_books_none, related_books_loading, related_books_bases,
// related_books_commentators)
internal const val RELATED_BOOKS = DesktopStrings.relatedBooks
internal const val RELATED_BOOKS_NONE = DesktopStrings.relatedBooksNone
private const val RELATED_BOOKS_LOADING = DesktopStrings.relatedBooksLoading
private const val RELATED_BOOKS_BASES = DesktopStrings.relatedBooksBases
private const val RELATED_BOOKS_COMMENTATORS = DesktopStrings.relatedBooksCommentators
