package io.github.kdroidfilter.seforimapp.features.bookcontent.related

import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kdroidfilter.seforimapp.core.presentation.text.DiacriticsMode
import io.github.kdroidfilter.seforimapp.features.bookcontent.BookContentEvent
import io.github.kdroidfilter.seforimapp.features.bookcontent.state.BookContentState
import io.github.kdroidfilter.seforimapp.features.bookcontent.ui.components.PaneHeader
import io.github.kdroidfilter.seforimapp.features.sefaria.PeekPassage
import io.github.kdroidfilter.seforimapp.features.sefaria.PeekSource
import io.github.kdroidfilter.seforimapp.features.sefaria.SefariaHint
import io.github.kdroidfilter.seforimapp.features.sefaria.SefariaLine
import io.github.kdroidfilter.seforimapp.framework.di.LocalAppGraph
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.jewel.foundation.theme.JewelTheme
import org.jetbrains.jewel.ui.component.Text
import seforimapp.seforimapp.generated.resources.Res
import seforimapp.seforimapp.generated.resources.related_book_no_place

// Pardes (the user's word of 2026-12-09 on the related books, RelatedReadings.kt): the pane a related book is read in,
// a pane of the reader's that moves as the commentaries do, at the place parallel to the tab's selected line, following
// it as the commentaries follow it.

/**
 * The pane of the related book the tab [tabId] reads (RelatedReadings): its title over the passage at the place parallel
 * to the tab's line, that place's line marked between the lines around it, faded (PeekPassage, as the link pane draws
 * its source). The place is read again each time the tab selects another line (RelatedBooks.readerLine, lineIn); the
 * passage before it stays until it is read. The title opens the book at the place in a new tab, as a split-off
 * commentator's title opens its book, and Ctrl (⌘) with a click on a line opens it there; hiding the pane lets the book go.
 */
@Composable
internal fun RelatedBookPane(
    tabId: String,
    uiState: BookContentState,
    diacritics: DiacriticsMode,
    onEvent: (BookContentEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val related = LocalAppGraph.current.relatedBooks
    val reading = related.readings.of(tabId) ?: return
    val book = reading.book
    val title by produceState("", book.bookId) { value = related.titleOf(book.bookId) ?: book.name }
    val place = rememberRelatedPlace(reading, uiState)
    val hover = remember { MutableInteractionSource() }
    Column(modifier.fillMaxSize().hoverable(hover)) {
        PaneHeader(
            label = title,
            onHide = { related.readings.close(tabId) },
            interactionSource = hover,
            onLabelClick = {
                val lineId = place?.source?.lineId
                onEvent(
                    if (lineId != null) {
                        BookContentEvent.OpenCommentaryTarget(book.bookId, lineId)
                    } else {
                        BookContentEvent.OpenBookByIdInNewTab(book.bookId)
                    },
                )
            },
        )
        val source = place?.source
        when {
            place == null -> Unit
            source == null -> SefariaHint(stringResource(Res.string.related_book_no_place))
            else -> {
                if (source.place.isNotEmpty()) {
                    Text(
                        source.place,
                        fontSize = 12.sp,
                        color = JewelTheme.globalColors.text.info,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 6.dp),
                    )
                }
                PeekPassage(source, place.lines, diacritics, byKeyOnly = true) { line ->
                    onEvent(BookContentEvent.OpenCommentaryTarget(line.bookId, line.id))
                }
            }
        }
    }
}

/** The place a related book is read at for the tab's line: [source] and the [lines] around it, or none (null). */
@Immutable
private data class RelatedPlace(
    val source: PeekSource?,
    val lines: List<SefariaLine>,
)

// The place of [reading] parallel to the tab's line, read again as the tab selects another line; null until first read.
// The top line is the reader's when the line selected is out of view (RelatedBooks.readerLine), as it was at the click.
@Composable
private fun rememberRelatedPlace(
    reading: RelatedReading,
    uiState: BookContentState,
): RelatedPlace? {
    val related = LocalAppGraph.current.relatedBooks
    val sefariaLines = LocalAppGraph.current.sefariaLines
    val selected = uiState.content.primaryLine
    val topLineId by rememberUpdatedState(uiState.content.anchorId)
    // One state per book read, so the passage before stays while the next is read
    val place = remember(reading) { mutableStateOf<RelatedPlace?>(null) }
    LaunchedEffect(reading, selected?.id) {
        val from = related.readerLine(selected, topLineId)
        val source = from?.let { related.lineIn(reading.book, it) }?.let { related.sourceAt(it) }
        val lines = source?.let { sefariaLines.range(it.bookId, it.lineIndex - LINES_BEFORE, it.lineIndex + LINES_AFTER) }
        place.value = RelatedPlace(source, lines.orEmpty())
    }
    return place.value
}

// The passage around the place, as the link pane's around its source
private const val LINES_BEFORE = 4
private const val LINES_AFTER = 8
