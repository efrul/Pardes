// Pardes desktop's features/bookcontent/related/RelatedBookPane.kt (request 115 of docs/DESKTOP_STAGE3_PLAN.md), drawn
// for touch with the app's colours (desktop's is Jewel's): the pane of the related book the tab reads, which desktop's
// RelatedReadings keeps by tab (compiled as it is: syncDesktopRelated), at the place parallel to the tab's line,
// following it as the commentaries follow it. On a phone, one of the tabs of the pane under the text, which rises from
// below as the commentaries do; on a tablet, a pane left of the text that moves as the commentaries' does, by its header
// (the user's word of 2026-12-09: "את הלשונית של המפרש הקרוב יהיה ניתן להזיז להזיז למקום כמו המפרשים"). Its book and
// place are named as the link pane names its source, a tap on them opening the book there in a new tab, as desktop's
// title; a long press on a line, desktop's Ctrl with a click, opens that line. desktop-mirrors.tsv names it, so that the
// build stops when desktop's file changes.
package io.github.kdroidfilter.seforimapp.android.ui.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.kdroidfilter.seforimapp.android.ZayitApplication
import io.github.kdroidfilter.seforimapp.android.ui.onboarding.DesktopStrings
import io.github.kdroidfilter.seforimapp.android.ui.theme.Zayit
import io.github.kdroidfilter.seforimapp.core.presentation.text.DiacriticsMode
import io.github.kdroidfilter.seforimapp.features.bookcontent.related.RelatedReading
import io.github.kdroidfilter.seforimapp.features.sefaria.PeekPassage
import io.github.kdroidfilter.seforimapp.features.sefaria.PeekSource
import io.github.kdroidfilter.seforimapp.features.sefaria.SefariaHint
import io.github.kdroidfilter.seforimapp.features.sefaria.SefariaLine

/**
 * The pane of the related book the tab [tabId] reads (RelatedReadings): [header] (its title, or a phone's tabs), the
 * book and the place parallel to the reader's line [lineId] (its placeLineId: the line selected while it is on screen,
 * else where the text was scrolled to), then the passage there, that place's line marked between the lines around it,
 * faded (PeekPassage, as the link pane draws its source). The place is read again each time the reader's line changes;
 * the passage before it stays until it is read. A tap on the book opens it at the place in a new tab ([onOpenLine],
 * at its start when no place is parallel), a long press on a line opens that line there.
 */
@Composable
internal fun RelatedBookPane(
    tabId: String,
    lineId: Long?,
    diacritics: DiacriticsMode,
    onOpenLine: (bookId: Long, lineId: Long?) -> Unit,
    modifier: Modifier = Modifier,
    header: @Composable () -> Unit,
) {
    val app = LocalContext.current.applicationContext as ZayitApplication
    val related = app.relatedBooks
    Column(modifier.fillMaxSize()) {
        header()
        val reading = related.readings.of(tabId) ?: return@Column
        val book = reading.book
        val title by produceState(book.name, book.bookId) { value = related.titleOf(book.bookId) ?: book.name }
        val place = rememberRelatedPlace(reading, lineId)
        val source = place?.source
        LinkSourceHeader(title, source?.place.orEmpty(), openLabel = false) { onOpenLine(book.bookId, source?.lineId) }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Zayit.colors.divider))
        when {
            place == null -> Unit
            source == null -> SefariaHint(RELATED_BOOK_NO_PLACE)
            else -> PeekPassage(source, place.lines, diacritics, byKeyOnly = true) { line -> onOpenLine(line.bookId, line.id) }
        }
    }
}

/** The place a related book is read at for the reader's line: [source] and the [lines] around it, or none (null). */
@Immutable
private data class RelatedPlace(
    val source: PeekSource?,
    val lines: List<SefariaLine>,
)

// The place of [reading] parallel to the reader's line [lineId], read again as it changes; null until first read
@Composable
private fun rememberRelatedPlace(
    reading: RelatedReading,
    lineId: Long?,
): RelatedPlace? {
    val app = LocalContext.current.applicationContext as ZayitApplication
    val related = app.relatedBooks
    // One state per book read, so the passage before stays while the next is read
    val place = remember(reading) { mutableStateOf<RelatedPlace?>(null) }
    LaunchedEffect(reading, lineId) {
        val from = related.readerLine(lineId)
        val source = from?.let { related.lineIn(reading.book, it) }?.let { related.sourceAt(it) }
        val lines = source?.let { app.sefariaLines.range(it.bookId, it.lineIndex - LINES_BEFORE, it.lineIndex + LINES_AFTER) }
        place.value = RelatedPlace(source, lines.orEmpty())
    }
    return place.value
}

// The passage around the place, as the link pane's around its source
private const val LINES_BEFORE = 4
private const val LINES_AFTER = 8

// Desktop's strings (related_book_pane, related_book_no_place)
internal const val RELATED_BOOK_PANE = DesktopStrings.relatedBookPane
private const val RELATED_BOOK_NO_PLACE = DesktopStrings.relatedBookNoPlace
