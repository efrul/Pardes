package io.github.kdroidfilter.seforimapp.features.pdf

import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.nucleusframework.pdfium.PageTextLayout
import dev.nucleusframework.pdfium.PdfReaderState
import io.github.kdroidfilter.seforimapp.core.coroutines.runSuspendCatching
import io.github.kdroidfilter.seforimapp.core.presentation.components.FindInPageBar
import io.github.kdroidfilter.seforimapp.features.bookcontent.find.FindResultsSettings
import io.github.kdroidfilter.seforimapp.framework.di.LocalAppGraph
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.jewel.foundation.theme.JewelTheme
import org.jetbrains.jewel.ui.component.Text
import seforimapp.seforimapp.generated.resources.Res
import seforimapp.seforimapp.generated.resources.pdf_find_no_text

// Pardes (request 48 of docs/DESKTOP_STAGE3_PLAN.md): the find bar of a PDF book's reader, and its pages' characters
// read for the find (PdfFind.kt), kept apart from that file, which Pardes for Android compiles as it is.

/** The characters of this page's text layout. */
internal fun PageTextLayout.chars(): PageChars =
    object : PageChars {
        override val count = charCount
        override val width = pageSize.widthPoints
        override val height = pageSize.heightPoints

        override fun codepoint(i: Int) = this@chars.codepoint(i)

        override fun left(i: Int) = charLeft(i)

        override fun bottom(i: Int) = charBottom(i)

        override fun right(i: Int) = charRight(i)

        override fun top(i: Int) = charTop(i)
    }

// The page [page]'s characters, from its text layout; null when it cannot be read
private suspend fun PdfReaderState.pageChars(page: Int): PageChars? = runSuspendCatching { pageTextLayout(page) }.getOrNull()?.chars()

/**
 * A PDF book's find, while its tab's find bar is open (Ctrl/Cmd+F, as a book's): Zayit's [FindInPageBar] over the
 * pages, top end, its text the tab's find query, its counter the matches of [find], Enter and Shift+Enter (and the
 * window's Ctrl/Cmd+G and F3) going from match to match: its page's row in [listState] ([spreads]), the match a third
 * of the view down. A book with no text says so under the bar.
 */
@Composable
internal fun PdfFindBar(
    find: PdfFind,
    reader: PdfReaderState,
    tabId: String,
    listState: LazyListState,
    spreads: Boolean,
    modifier: Modifier = Modifier,
) {
    val appSettings = LocalAppGraph.current.appSettings
    val open by appSettings.findBarOpenFlow(tabId).collectAsState()
    val query by appSettings.findQueryFlow(tabId).collectAsState()
    val focusRequest by appSettings.findFocusRequestFlow(tabId).collectAsState()
    val listShown by appSettings.flow(FindResultsSettings.shown).collectAsState()
    val scope = rememberCoroutineScope()
    val list by rememberUpdatedState(listState)
    val twoPages by rememberUpdatedState(spreads)
    LaunchedEffect(reader, query, open) { if (open) find.run(reader.pageCount, query) { reader.pageChars(it) } }

    suspend fun reveal(match: PdfMatch) {
        val row = rowOf(match.page, twoPages)
        list.scrollToItem(row)
        val item = list.layoutInfo.visibleItemsInfo.firstOrNull { it.index == row } ?: return
        val down = item.size * (match.boxes.firstOrNull()?.top ?: 0f)
        list.scrollBy(down - list.layoutInfo.viewportSize.height / REVEAL_THIRD)
    }

    fun step(forward: Boolean) {
        scope.launch { find.step(forward)?.let { reveal(it) } }
    }
    LaunchedEffect(tabId) { appSettings.findStepRequests(tabId).collect { forward -> step(forward) } }
    // The find told to the results pane while the bar is open, and the match the pane asks for gone to (request 55)
    val hub = LocalAppGraph.current.bookFindHub
    val listing = find.listing(query).takeIf { open }
    LaunchedEffect(listing) { hub.publishPdf(tabId, listing) }
    DisposableEffect(tabId) { onDispose { hub.publishPdf(tabId, null) } }
    LaunchedEffect(tabId) {
        hub.pdfGoTo.filter { it.first == tabId }.collect { (_, index) -> find.select(index)?.let { reveal(it) } }
    }
    if (!open) return
    val field = remember(tabId) { TextFieldState(query) }
    LaunchedEffect(field) {
        snapshotFlow { field.text.toString() }.collect { typed ->
            appSettings.setFindQuery(tabId, typed.takeIf { it.length >= MIN_QUERY }.orEmpty())
        }
    }
    Column(modifier.padding(12.dp), horizontalAlignment = Alignment.End) {
        FindInPageBar(
            state = field,
            onEnterNext = { step(true) },
            onEnterPrev = { step(false) },
            onClose = { appSettings.closeFindBar(tabId) },
            focusRequest = focusRequest,
            matchCount = find.matches.size.takeIf { find.query == query && (find.done || it > 0) },
            matchPosition = (find.current + 1).takeIf { it > 0 },
            showCounter = true,
            // The results pane's button and Alt+Enter, as a book's bar has them (request 55)
            listShown = listShown,
            onToggleList = { appSettings[FindResultsSettings.shown] = !listShown },
        )
        if (find.done && find.noText) {
            Text(
                stringResource(Res.string.pdf_find_no_text),
                Modifier.padding(top = 6.dp),
                color = JewelTheme.globalColors.text.info,
                fontSize = 12.sp,
            )
        }
    }
}

// A match revealed a third of the view down, as a book's find puts its match in sight
private const val REVEAL_THIRD = 3
