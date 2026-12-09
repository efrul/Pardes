package io.github.kdroidfilter.seforimapp.features.bookcontent.related

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isMetaPressed
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.PopupPositionProvider
import io.github.kdroidfilter.seforim.tabs.TabsDestination
import io.github.kdroidfilter.seforimapp.core.presentation.components.SelectableIconButtonWithToolip
import io.github.kdroidfilter.seforimapp.core.presentation.components.SingleMarkPopupMenu
import io.github.kdroidfilter.seforimapp.features.bookcontent.state.BookContentState
import io.github.kdroidfilter.seforimapp.framework.desktop.LocalOpenWindow
import io.github.kdroidfilter.seforimapp.framework.di.LocalAppGraph
import io.github.kdroidfilter.seforimapp.framework.platform.PlatformInfo
import io.github.kdroidfilter.seforimapp.icons.BookCopy
import io.github.kdroidfilter.seforimlibrary.core.models.Book
import kotlinx.collections.immutable.ImmutableList
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.jewel.foundation.theme.JewelTheme
import org.jetbrains.jewel.ui.component.MenuScope
import org.jetbrains.jewel.ui.component.Text
import org.jetbrains.jewel.ui.component.separator
import org.jetbrains.jewel.ui.theme.menuStyle
import seforimapp.seforimapp.generated.resources.Res
import seforimapp.seforimapp.generated.resources.related_books
import seforimapp.seforimapp.generated.resources.related_books_bases
import seforimapp.seforimapp.generated.resources.related_books_commentators
import seforimapp.seforimapp.generated.resources.related_books_loading
import seforimapp.seforimapp.generated.resources.related_books_none
import seforimapp.seforimapp.generated.resources.related_books_tooltip
import java.util.UUID

// Pardes: the start bar's button of the related books (RelatedBooks.kt) and their menu.

/**
 * The start bar's button of the open book's related books ([RelatedBooks]): their menu beside the bar, read as it
 * opens. A book picked is read in this tab, in the related book's pane (RelatedBookPane), at the place linked to the
 * reader's line ([RelatedBooks.readerLine]); Ctrl (⌘) with the click opens it there in a new tab, as a link of the
 * texts (the user's word of 2026-12-09: "צריך שלחיצה על ספר תפתח באותה לשונית ועם קונטרול לשונית חדשה"). Disabled for a
 * book that no commentary joins to another.
 */
@Composable
fun RelatedBooksButton(uiState: BookContentState) {
    val book = uiState.navigation.selectedBook ?: return
    val related = LocalAppGraph.current.relatedBooks
    val openWindow = LocalOpenWindow.current
    val scope = rememberCoroutineScope()
    val state by rememberUpdatedState(uiState)
    var visible by remember { mutableStateOf(false) }
    val enabled = rememberHasRelatedBooks(book)
    val label = stringResource(Res.string.related_books)
    val key = if (PlatformInfo.isMacOS) "⌘" else "Ctrl"
    val tooltip =
        if (enabled) {
            stringResource(Res.string.related_books_tooltip, key)
        } else {
            stringResource(Res.string.related_books_none)
        }

    // The book picked read in this tab's pane, or opened at its place in a new tab (Ctrl or ⌘ held)
    fun open(
        picked: RelatedBook,
        newTab: Boolean,
    ) {
        visible = false
        if (!newTab) {
            related.readings.show(state.tabId, book.id, picked)
            return
        }
        scope.launch {
            val from = related.readerLine(state.content.primaryLine, state.content.anchorId)
            val lineId = from?.let { related.lineIn(picked, it) }
            openWindow.tabsViewModel.openTab(
                TabsDestination.BookContent(bookId = picked.bookId, tabId = UUID.randomUUID().toString(), lineId = lineId),
            )
        }
    }

    Box {
        SelectableIconButtonWithToolip(
            toolTipText = tooltip,
            onClick = { visible = !visible },
            isSelected = visible,
            icon = BookCopy,
            iconDescription = label,
            label = label,
            enabled = enabled,
        )
        if (visible) {
            val parts = rememberRelatedParts(book)
            // Whether Ctrl (⌘) was held as the row clicked was pressed
            val held = remember { HeldKeys() }
            SingleMarkPopupMenu(
                onDismissRequest = {
                    visible = false
                    true
                },
                popupPositionProvider = BesideStartBar,
            ) {
                relatedItems(parts, held, ::open)
            }
        }
    }
}

// The parts of the menu, or a word while they are read and when there are none
private fun MenuScope.relatedItems(
    parts: ImmutableList<RelatedPart>?,
    held: HeldKeys,
    onOpen: (RelatedBook, Boolean) -> Unit,
) {
    when {
        parts == null -> passiveItem { MenuNote(stringResource(Res.string.related_books_loading)) }
        parts.isEmpty() -> passiveItem { MenuNote(stringResource(Res.string.related_books_none)) }
        else ->
            parts.forEachIndexed { index, part ->
                if (index > 0) separator()
                passiveItem {
                    val of = part.commentatorsOf
                    val heading =
                        if (of == null) {
                            stringResource(Res.string.related_books_bases)
                        } else {
                            stringResource(Res.string.related_books_commentators, of)
                        }
                    MenuHeading(heading, FontWeight.Bold)
                }
                part.groups.forEach { group ->
                    if (group.label.isNotBlank()) passiveItem { MenuHeading(group.label, FontWeight.SemiBold) }
                    group.books.forEach { book ->
                        selectableItem(selected = false, onClick = { onOpen(book, held.take()) }) { RelatedBookRow(book.name, held) }
                    }
                }
            }
    }
}

// The related books of [book], read as the menu opens; null while they are read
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

// Whether a commentary joins [book] to another: its flags, else its links (חברותא and its notes have no flags)
@Composable
private fun rememberHasRelatedBooks(book: Book): Boolean {
    val libraryLinks = LocalAppGraph.current.libraryLinks
    val flagged = book.hasCommentaryConnection || book.hasSourceConnection || book.hasTargumConnection
    val has = remember(book.id) { mutableStateOf(flagged) }
    LaunchedEffect(has) {
        if (!has.value) has.value = libraryLinks.connectionsOf(book.id).let { it.commentedOn || it.comments }
    }
    return has.value
}

// A book's row, which notes in [held] whether Ctrl (⌘) is held as it is pressed
@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun RelatedBookRow(
    name: String,
    held: HeldKeys,
) {
    Text(
        text = name,
        modifier =
            Modifier.fillMaxWidth().onPointerEvent(PointerEventType.Press) { event ->
                held.newTab = event.keyboardModifiers.isCtrlPressed || event.keyboardModifiers.isMetaPressed
            },
    )
}

// A heading of the menu: a part's, or a group's in it
@Composable
private fun MenuHeading(
    text: String,
    weight: FontWeight,
) {
    // A passive item of the menu is given no content color: the menu's own, as its other items
    Text(
        text = text,
        color = JewelTheme.menuStyle.colors.itemColors.content,
        fontWeight = weight,
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
    )
}

// A word of the menu's, dimmed
@Composable
private fun MenuNote(text: String) {
    Text(
        text = text,
        color = JewelTheme.menuStyle.colors.itemColors.contentDisabled,
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
    )
}

// Whether Ctrl (⌘) was held as the row clicked last was pressed, taken once by its click
private class HeldKeys {
    var newTab = false

    fun take(): Boolean = newTab.also { newTab = false }
}

// The menu beside the start bar, its top at the button's, raised as far as the window needs
private object BesideStartBar : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        // The start bar is on the right in a right-to-left layout: the menu on its left
        val x = if (layoutDirection == LayoutDirection.Rtl) anchorBounds.left - popupContentSize.width else anchorBounds.right
        val y = anchorBounds.top.coerceAtMost(windowSize.height - popupContentSize.height).coerceAtLeast(0)
        return IntOffset(x, y)
    }
}
