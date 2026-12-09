package io.github.kdroidfilter.seforimapp.features.bookcontent.related

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import io.github.kdroidfilter.seforimapp.core.presentation.components.SelectableIconButtonWithToolip
import io.github.kdroidfilter.seforimapp.features.bookcontent.state.BookContentState
import io.github.kdroidfilter.seforimapp.framework.di.LocalAppGraph
import io.github.kdroidfilter.seforimapp.framework.platform.PlatformInfo
import io.github.kdroidfilter.seforimapp.icons.BookCopy
import io.github.kdroidfilter.seforimlibrary.core.models.Book
import org.jetbrains.compose.resources.stringResource
import seforimapp.seforimapp.generated.resources.Res
import seforimapp.seforimapp.generated.resources.related_books
import seforimapp.seforimapp.generated.resources.related_books_none
import seforimapp.seforimapp.generated.resources.related_books_tooltip

// Pardes: the start bar's button of the related books (RelatedBooks.kt), which shows and hides their pane.

/**
 * The start bar's button of the open book's related books ([RelatedBooks]): their pane beside the bar
 * (RelatedBooksPane), shown and hidden as the contents' button shows and hides the contents (the user's word of
 * 2026-12-09: "העיצוב של תפריט ספרים קרובים יהיה כשל תפריט צד כמו עץ תוכן עניינים ולא כמו של כלים"). A book clicked
 * there is read in this tab, in the related book's pane (RelatedBookPane), at the place linked to the reader's line;
 * Ctrl (⌘) with the click opens it there in a new tab (the user's word: "צריך שלחיצה על ספר תפתח באותה לשונית ועם
 * קונטרול לשונית חדשה"). Disabled for a book that no commentary joins to another, unless its pane is shown, which it
 * then hides.
 */
@Composable
fun RelatedBooksButton(uiState: BookContentState) {
    val book = uiState.navigation.selectedBook ?: return
    val readings = LocalAppGraph.current.relatedBooks.readings
    val shown = readings.isListShown(uiState.tabId)
    val enabled = rememberHasRelatedBooks(book)
    val label = stringResource(Res.string.related_books)
    val key = if (PlatformInfo.isMacOS) "⌘" else "Ctrl"
    val tooltip =
        if (enabled) {
            stringResource(Res.string.related_books_tooltip, key)
        } else {
            stringResource(Res.string.related_books_none)
        }
    SelectableIconButtonWithToolip(
        toolTipText = tooltip,
        onClick = { readings.toggleList(uiState.tabId) },
        isSelected = shown,
        icon = BookCopy,
        iconDescription = label,
        label = label,
        enabled = enabled || shown,
    )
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
