package io.github.kdroidfilter.seforimapp.features.bookcontent.daf

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.kdroidfilter.seforimapp.core.presentation.components.HorizontalDivider
import io.github.kdroidfilter.seforimapp.core.presentation.components.SelectableIconButtonWithToolip
import io.github.kdroidfilter.seforimapp.features.bookcontent.BookContentEvent
import io.github.kdroidfilter.seforimapp.features.bookcontent.state.BookContentState
import io.github.kdroidfilter.seforimapp.features.bookcontent.state.ContentState
import io.github.kdroidfilter.seforimapp.framework.platform.PlatformInfo
import io.github.kdroidfilter.seforimapp.icons.Article
import io.github.kdroidfilter.seforimapp.icons.GemaraPage
import io.github.kdroidfilter.seforimlibrary.core.models.Book
import org.jetbrains.compose.resources.stringResource
import seforimapp.seforimapp.generated.resources.Res
import seforimapp.seforimapp.generated.resources.book_daf_tooltip
import seforimapp.seforimapp.generated.resources.daf_text
import seforimapp.seforimapp.generated.resources.daf_text_tooltip
import seforimapp.seforimapp.generated.resources.daf_view
import seforimapp.seforimapp.generated.resources.daf_view_tooltip

/**
 * Pardes (request 106 of docs/DESKTOP_STAGE3_PLAN.md: "המעבר בגמרא בין 3 המצבים לא נוח כל כך כל פעם יש כפתורים אחרים
 * במקומות אחרים"): the end bar's buttons of the views of the book of [uiState], under the zoom's and above the tools of
 * the view shown, so that they stay in the same place whichever is shown. A Talmud tractate has three, its text, its
 * daf (צורת הדף) and its scan, the one shown selected, between two dividers; a commentary printed on its daf has the
 * button of the tractate's daf at its comment (requests 82 and 83), and another book of pages of its own the button of
 * its pages (BookDafView).
 */
@Composable
internal fun BookViewButtons(
    uiState: BookContentState,
    onEvent: (BookContentEvent) -> Unit,
) {
    val book = uiState.navigation.selectedBook ?: return
    // The tractate whose daf the book shows, itself or the one a commentary of it is printed on (82), whose daf a
    // commentary's button opens at its comment, every option of the daf at hand (86)
    val dafTractate = rememberDafTractate(book)
    val openTractateDaf =
        rememberOpenTractateDaf(uiState.tabId) { bookId, lineId ->
            if (!uiState.content.dafView) onEvent(BookContentEvent.ToggleDafView)
            onEvent(lineId?.let { BookContentEvent.OpenBookAtLine(bookId, it) } ?: BookContentEvent.OpenBookById(bookId))
        }
    if (book.isBavli) {
        ViewsDivider()
        TextViewButton(uiState.content, onEvent)
    }
    // The daf (צורת הדף), in place of the text: a Talmud tractate as printed in the Vilna Shas, and from a commentary
    // printed on it, Rashi's, Tosafot's, the Rashbam's, the tractate's at its comment (requests 82 and 83), not its scan;
    // another book as pages of its own with its commentators (BookDafView)
    if (dafTractate != null || hasBookDaf(book)) {
        DafViewButton(
            uiState = uiState,
            onEvent = onEvent,
            commentaryOf = dafTractate?.takeUnless { book.isBavli },
            ofTractate = dafTractate != null,
            openTractateDaf = openTractateDaf,
        )
    }
    if (book.isBavli) {
        // The tractate's scan in place of its text or its daf (requests 41 and 46), its page ready (56)
        DafScanButton(
            selected = uiState.content.scanView,
            onClick = { onEvent(BookContentEvent.ToggleScanView) },
            book = book,
            lineId = uiState.content.primarySelectedLineId ?: uiState.content.anchorId,
        )
        ViewsDivider()
    }
}

// The tractate's text, which the daf and the scan are shown in place of: selected while neither is
@Composable
private fun TextViewButton(
    content: ContentState,
    onEvent: (BookContentEvent) -> Unit,
) {
    SelectableIconButtonWithToolip(
        toolTipText = stringResource(Res.string.daf_text_tooltip),
        onClick = {
            when {
                content.dafView -> onEvent(BookContentEvent.ToggleDafView)
                content.scanView -> onEvent(BookContentEvent.ToggleScanView)
            }
        },
        isSelected = !content.dafView && !content.scanView,
        icon = Article,
        iconDescription = stringResource(Res.string.daf_text),
        label = stringResource(Res.string.daf_text),
    )
}

// The daf's button: the book's daf, a tractate's when [ofTractate], else the book's own pages; for [commentaryOf], a
// commentary printed on that tractate's daf, the tractate's at the comment selected ([openTractateDaf])
@Composable
private fun DafViewButton(
    uiState: BookContentState,
    onEvent: (BookContentEvent) -> Unit,
    commentaryOf: Book?,
    ofTractate: Boolean,
    openTractateDaf: (tractate: Book, commentId: Long?) -> Unit,
) {
    val toggleDaf = {
        if (commentaryOf == null) {
            onEvent(BookContentEvent.ToggleDafView)
        } else {
            openTractateDaf(
                commentaryOf,
                uiState.content.primarySelectedLineId ?: uiState.content.anchorId.takeIf { it > 0 },
            )
        }
    }
    // The button's click is its key's too (request 94 of stage 3)
    DafKey(uiState.tabId, toggleDaf)
    SelectableIconButtonWithToolip(
        toolTipText = stringResource(if (ofTractate) Res.string.daf_view_tooltip else Res.string.book_daf_tooltip),
        onClick = toggleDaf,
        isSelected = uiState.content.dafView && commentaryOf == null,
        icon = GemaraPage,
        iconDescription = stringResource(Res.string.daf_view),
        label = stringResource(Res.string.daf_view),
        shortcutHint = if (PlatformInfo.isMacOS) "D+⌘" else "D+Ctrl",
    )
}

// As the end bar's own divider under its buttons (VerticalLateralBar)
@Composable
private fun ViewsDivider() {
    HorizontalDivider(Modifier.fillMaxWidth(0.5f).padding(top = 4.dp))
}
