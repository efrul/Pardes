// Pardes desktop's features/bookcontent/related/RelatedBooksButton.kt (request 115 of docs/DESKTOP_STAGE3_PLAN.md), drawn
// for touch with the app's colours (desktop's is Jewel's): the open book's related books (Android's RelatedBooks, by
// desktop's queries), in a sheet from below where desktop has a menu beside its start bar, opened by the phone's toolbar
// and by the tablet's start rail, under the contents' button as desktop's. A book tapped is read in the tab, in the
// related book's pane (RelatedBookPane), at the place parallel to the reader's line; a long press, desktop's Ctrl with
// a click, opens it there in a new tab (the user's word of 2026-12-09: "צריך שלחיצה על ספר תפתח באותה לשונית ועם קונטרול
// לשונית חדשה"). desktop-mirrors.tsv names it, so that the build stops when desktop's file changes.
package io.github.kdroidfilter.seforimapp.android.ui.reader

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kdroidfilter.seforimapp.android.ZayitApplication
import io.github.kdroidfilter.seforimapp.android.ui.onboarding.DesktopStrings
import io.github.kdroidfilter.seforimapp.android.ui.shell.WindowBackScope
import io.github.kdroidfilter.seforimapp.android.ui.theme.Zayit
import io.github.kdroidfilter.seforimapp.features.bookcontent.related.RelatedBook
import io.github.kdroidfilter.seforimapp.features.bookcontent.related.RelatedPart
import io.github.kdroidfilter.seforimlibrary.core.models.Book
import kotlinx.collections.immutable.ImmutableList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * The related books of [book], read as the sheet opens: each part, its heading bold ("ספרי יסוד", "מפרשי …"), its
 * groups' labels semi-bold, its books as rows; "טוען…" while they are read. A row tapped reads its book in the tab's
 * pane ([onRead]); held, it opens the book in a new tab ([onOpenInNewTab]). The sheet closes either way.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RelatedBooksSheet(
    book: Book,
    onDismiss: () -> Unit,
    onRead: (RelatedBook) -> Unit,
    onOpenInNewTab: (RelatedBook) -> Unit,
) {
    val app = LocalContext.current.applicationContext as ZayitApplication
    val c = Zayit.colors
    // The list, null while it is read; the sheet laid out at its full height from its first frame all the same
    val parts by produceState<ImmutableList<RelatedPart>?>(null, book.id) { value = app.relatedBooks.of(book.id, book.title) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = c.panel) {
        WindowBackScope {
            Text(RELATED_BOOKS, color = c.text, fontWeight = FontWeight.Bold, fontSize = 17.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
            Text(RELATED_BOOKS_HINT, color = c.textSecondary, fontSize = 13.sp, modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp))
            LazyColumn(Modifier.fillMaxWidth().fillMaxHeight(0.75f)) {
                relatedRows(
                    parts,
                    onRead = { picked ->
                        onDismiss()
                        onRead(picked)
                    },
                    onOpenInNewTab = { picked ->
                        onDismiss()
                        onOpenInNewTab(picked)
                    },
                )
            }
        }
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

// The rows of the list, or a word while it is read and when there are none (desktop's relatedItems)
private fun LazyListScope.relatedRows(
    parts: ImmutableList<RelatedPart>?,
    onRead: (RelatedBook) -> Unit,
    onOpenInNewTab: (RelatedBook) -> Unit,
) {
    when {
        parts == null -> item { ListNote(RELATED_BOOKS_LOADING) }
        parts.isEmpty() -> item { ListNote(RELATED_BOOKS_NONE) }
        else ->
            parts.forEachIndexed { index, part ->
                if (index > 0) item { HorizontalDivider(color = Zayit.colors.divider, modifier = Modifier.padding(vertical = 4.dp)) }
                val of = part.commentatorsOf
                item { ListHeading(if (of == null) RELATED_BOOKS_BASES else RELATED_BOOKS_COMMENTATORS.format(of), FontWeight.Bold) }
                part.groups.forEach { group ->
                    if (group.label.isNotBlank()) item { ListHeading(group.label, FontWeight.SemiBold) }
                    items(group.books) { book -> RelatedBookRow(book.name, { onRead(book) }, { onOpenInNewTab(book) }) }
                }
            }
    }
}

// A book's row: a tap reads it in the pane, a long press opens it in a new tab
@Composable
private fun RelatedBookRow(
    name: String,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
) {
    Text(
        name,
        color = Zayit.colors.text,
        fontSize = 15.sp,
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 44.dp)
                .combinedClickable(role = Role.Button, onLongClickLabel = RELATED_OPEN_IN_TAB, onLongClick = onLongPress, onClick = onTap)
                .wrapContentHeight()
                .padding(horizontal = 24.dp, vertical = 8.dp),
    )
}

// A heading of the list: a part's, or a group's in it
@Composable
private fun ListHeading(
    text: String,
    weight: FontWeight,
) {
    Text(text, color = Zayit.colors.text, fontWeight = weight, fontSize = 15.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
}

// A word of the list's, dimmed
@Composable
private fun ListNote(text: String) {
    Text(text, color = Zayit.colors.textSecondary, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
}

// Desktop's strings (related_books, related_books_none, related_books_loading, related_books_bases,
// related_books_commentators)
internal const val RELATED_BOOKS = DesktopStrings.relatedBooks
internal const val RELATED_BOOKS_NONE = DesktopStrings.relatedBooksNone
private const val RELATED_BOOKS_LOADING = DesktopStrings.relatedBooksLoading
private const val RELATED_BOOKS_BASES = DesktopStrings.relatedBooksBases
private const val RELATED_BOOKS_COMMENTATORS = DesktopStrings.relatedBooksCommentators

// Desktop's tooltip says what a click does and what Ctrl with a click does; a touch has no tooltip, nor Ctrl
private const val RELATED_BOOKS_HINT = "ספר נפתח בחלונית, במקום המקביל לשורה. לחיצה ארוכה פותחת אותו בלשונית חדשה."
private const val RELATED_OPEN_IN_TAB = "פתח בלשונית חדשה"
