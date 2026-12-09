package io.github.kdroidfilter.seforimapp.features.bookcontent.related

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isMetaPressed
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.kdroidfilter.seforimapp.core.presentation.components.ChevronIcon
import io.github.kdroidfilter.seforimapp.core.presentation.components.SelectableRow
import io.github.kdroidfilter.seforimapp.core.presentation.components.SharedIcon
import io.github.kdroidfilter.seforimapp.features.bookcontent.BookContentEvent
import io.github.kdroidfilter.seforimapp.features.bookcontent.state.BookContentState
import io.github.kdroidfilter.seforimapp.features.bookcontent.ui.components.PaneHeader
import io.github.kdroidfilter.seforimapp.features.bookcontent.ui.components.TreeKeyRow
import io.github.kdroidfilter.seforimapp.features.bookcontent.ui.components.TreeNode
import io.github.kdroidfilter.seforimapp.features.bookcontent.ui.components.WideTreeRows
import io.github.kdroidfilter.seforimapp.features.bookcontent.ui.components.rememberTreeKeys
import io.github.kdroidfilter.seforimapp.features.bookcontent.ui.components.revealItem
import io.github.kdroidfilter.seforimapp.features.bookcontent.ui.components.treeKeys
import io.github.kdroidfilter.seforimapp.framework.di.LocalAppGraph
import io.github.kdroidfilter.seforimapp.icons.Book_2
import io.github.kdroidfilter.seforimlibrary.core.models.Book
import io.github.kdroidfilter.seforimlibrary.core.models.Line
import kotlinx.collections.immutable.ImmutableList
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.jewel.foundation.theme.JewelTheme
import org.jetbrains.jewel.ui.component.Icon
import org.jetbrains.jewel.ui.component.Text
import org.jetbrains.jewel.ui.component.VerticallyScrollableContainer
import org.jetbrains.jewel.ui.icons.AllIconsKeys
import org.jetbrains.jewel.ui.theme.iconButtonStyle
import seforimapp.seforimapp.generated.resources.Res
import seforimapp.seforimapp.generated.resources.related_books
import seforimapp.seforimapp.generated.resources.related_books_bases
import seforimapp.seforimapp.generated.resources.related_books_commentators
import seforimapp.seforimapp.generated.resources.related_books_loading
import seforimapp.seforimapp.generated.resources.related_books_none

// Pardes (the user's word of 2026-12-09 on the related books' menu: "העיצוב של תפריט ספרים קרובים יהיה כשל תפריט צד כמו
// עץ תוכן עניינים ולא כמו של כלים"): the related books listed in a pane beside the start bar, as the book tree and the
// contents are, where they were the start bar's menu.

/**
 * The pane of the related books of the book the tab [tabId] reads ([RelatedBooks.of]), beside the start bar as the book
 * tree and the contents are: their parts and groups as the book tree's folders, each book as its books ([relatedRows]).
 * A book clicked is read in the tab's related book's pane (RelatedBookPane), its row then selected; with Ctrl (⌘), or
 * Ctrl (⌘) and Enter, it opens at its place in a new tab, as a book of the book tree does. Its keys are the trees'
 * (TreeKeys). Hiding it, as its button does, hides the list, not the book read.
 */
@Composable
internal fun RelatedBooksPane(
    tabId: String,
    uiState: BookContentState,
    onEvent: (BookContentEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val related = LocalAppGraph.current.relatedBooks
    val book = uiState.navigation.selectedBook
    val hover = remember { MutableInteractionSource() }
    Column(modifier.fillMaxHeight().hoverable(hover)) {
        PaneHeader(
            label = stringResource(Res.string.related_books),
            interactionSource = hover,
            onHide = { related.readings.toggleList(tabId) },
        )
        Column(modifier = Modifier.padding(horizontal = 8.dp)) {
            val parts = book?.let { rememberRelatedParts(it) }
            when {
                book == null -> Unit
                parts == null -> PaneNote(stringResource(Res.string.related_books_loading))
                parts.isEmpty() -> PaneNote(stringResource(Res.string.related_books_none))
                else -> RelatedTree(tabId, book.id, parts, uiState, onEvent)
            }
        }
    }
}

// The tree of the related books of the book [bookId], read in the tab [tabId]'s pane or opened in a new tab
@Composable
private fun RelatedTree(
    tabId: String,
    bookId: Long,
    parts: ImmutableList<RelatedPart>,
    uiState: BookContentState,
    onEvent: (BookContentEvent) -> Unit,
) {
    val related = LocalAppGraph.current.relatedBooks
    val windowInfo = LocalWindowInfo.current
    val scope = rememberCoroutineScope()
    val state by rememberUpdatedState(uiState)
    // The folders closed, each book its own: all open as the list is read
    var closed by remember(bookId) { mutableStateOf(emptySet<String>()) }
    val rows = remember(parts, closed) { relatedRows(parts, closed) }
    val reading = related.readings.of(tabId)
    val read = reading?.takeIf { it.fromBookId == bookId }?.book
    val readRow = rows.indexOfFirst { it is RelatedRow.Book && it.book == read }
    val keys = rememberTreeKeys(rows.getOrNull(readRow)?.key)
    val listState = rememberLazyListState()

    // A book read in the tab's pane, or opened at its place in a new tab with Ctrl (⌘) held, as the book tree's books
    fun open(picked: RelatedBook) {
        val held = windowInfo.keyboardModifiers
        if (held.isCtrlPressed || held.isMetaPressed) {
            scope.launch { onEvent(related.newTabEvent(picked, state.content.primaryLine, state.content.anchorId)) }
        } else {
            related.readings.show(tabId, bookId, picked)
        }
    }

    fun click(row: RelatedRow) {
        when (row) {
            is RelatedRow.Folder -> closed = if (row.key in closed) closed - row.key else closed + row.key
            is RelatedRow.Book -> open(row.book)
        }
    }

    // The book read brought into view, as the book tree brings the open book
    LaunchedEffect(readRow >= 0, read) {
        if (readRow >= 0) listState.revealItem(readRow)
    }
    val keyRows =
        remember(rows) {
            rows.map { row ->
                TreeKeyRow(row.key, TreeNode(row.level, row is RelatedRow.Folder, (row as? RelatedRow.Folder)?.open == true)) { click(row) }
            }
        }
    val shown = keys.shown ?: rows.getOrNull(readRow)?.key
    Box(Modifier.fillMaxSize().padding(bottom = 8.dp).treeKeys(keys, listState, keyRows) { onEvent(BookContentEvent.FocusText) }) {
        VerticallyScrollableContainer(scrollState = listState as ScrollableState) {
            WideTreeRows(listState, rows, { it.key }, { (it.level * 16).dp }, keys.shown, Modifier.padding(end = 16.dp)) { row ->
                when (row) {
                    is RelatedRow.Part -> FolderRow(partTitle(row), row.open, keys.shown == row.key) { click(row) }
                    is RelatedRow.Group -> FolderRow(row.label, row.open, keys.shown == row.key) { click(row) }
                    is RelatedRow.Book -> BookRow(row.book.name, shown == row.key) { click(row) }
                }
            }
        }
    }
}

// The event that opens [picked] in a new tab at the place parallel to the reader's line ([RelatedBooks.readerLine], of
// its selected line [selected] or its top line [topLineId]), at its start when no link leads there
private suspend fun RelatedBooks.newTabEvent(
    picked: RelatedBook,
    selected: Line?,
    topLineId: Long,
): BookContentEvent {
    val lineId = readerLine(selected, topLineId)?.let { lineIn(picked, it) }
    return if (lineId != null) {
        BookContentEvent.OpenCommentaryTarget(picked.bookId, lineId)
    } else {
        BookContentEvent.OpenBookByIdInNewTab(picked.bookId)
    }
}

// A part's heading: the open book's bases, or the commentaries on a book
@Composable
private fun partTitle(row: RelatedRow.Part): String =
    row.commentatorsOf?.let { stringResource(Res.string.related_books_commentators, it) }
        ?: stringResource(Res.string.related_books_bases)

// A folder's row, drawn as a category of the book tree (CategoryBookTreeView's CategoryItem)
@Composable
private fun FolderRow(
    title: String,
    open: Boolean,
    focused: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(4.dp))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
                .background(if (focused) JewelTheme.iconButtonStyle.colors.backgroundFocused else Color.Transparent)
                .padding(vertical = 4.dp)
                .pointerHoverIcon(PointerIcon.Hand),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        ChevronIcon(expanded = open, tint = JewelTheme.globalColors.text.normal, contentDescription = "")
        SharedIcon(key = AllIconsKeys.Nodes.Folder, contentDescription = null)
        Text(text = title)
    }
}

// A book's row, drawn as a book of the book tree (CategoryBookTreeView's BookItem)
@Composable
private fun BookRow(
    name: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    SelectableRow(isSelected = selected, onClick = onClick) {
        Icon(
            imageVector = Book_2,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
            tint =
                if (selected) {
                    JewelTheme.globalColors.text.selected
                } else {
                    JewelTheme.globalColors.text.normal
                        .copy(alpha = 0.7f)
                },
        )
        Text(text = name, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
    }
}

// A word of the pane's while the list is read or when there is none, as the contents' before a book
@Composable
private fun PaneNote(text: String) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(text)
    }
}

// The related books of [book], read as the pane shows it; null while they are read
@Composable
private fun rememberRelatedParts(book: Book): ImmutableList<RelatedPart>? {
    val related = LocalAppGraph.current.relatedBooks
    // Each book its own state, the one before not shown for it while it is read
    val parts = remember(book.id) { mutableStateOf<ImmutableList<RelatedPart>?>(null) }
    LaunchedEffect(parts) {
        if (parts.value == null) parts.value = related.of(book.id, book.title)
    }
    return parts.value
}
