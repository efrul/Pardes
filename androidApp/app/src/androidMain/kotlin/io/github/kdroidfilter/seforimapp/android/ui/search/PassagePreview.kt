package io.github.kdroidfilter.seforimapp.android.ui.search

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kdroidfilter.seforim.htmlparser.buildAnnotatedFromHtml
import io.github.kdroidfilter.seforimapp.android.ui.reader.ListSelection
import io.github.kdroidfilter.seforimapp.android.ui.reader.SelectableArea
import io.github.kdroidfilter.seforimapp.android.ui.reader.rememberSelectableText
import io.github.kdroidfilter.seforimapp.android.ui.theme.Zayit
import io.github.kdroidfilter.seforimapp.core.presentation.text.withBackground
import io.github.kdroidfilter.seforimapp.features.search.domain.SearchEntity
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** How far above the found line the preview scrolls to (desktop FOUND_LINE_MARGIN, px). */
private const val FOUND_LINE_MARGIN = 40

/**
 * The selected result in its book, to read without opening it: its place as a title, then the found line marked by a
 * bar, between the lines around it, faded; in the books' font and size, over the whole width as the book's text; the
 * search's words highlighted. A tap on the found line opens the result (as the list), on another line the book there.
 * Port of desktop 0.6.10 SearchResultScreen.kt PassagePreview (two-pane layout only): 0.6.1's with the 0.6.4 fix 25dde83d
 * (the found line's bar drawn, not measured) and the 0.6.5 fixes 46a1ecb8 (links in the accent) and e3051846 (pinch
 * zoom, given by the caller's modifier). Read as a book is, as Pardes desktop's (a5d9d1ec, PassageReading.kt): a drag
 * past its first or last line reads more of the book ([readLines]), and its text is selected as the reader's, under
 * what a passage not opened can do ([rememberPassageMenu], with [book] for the copy with its source).
 */
@Composable
internal fun PassagePreviewPane(
    preview: PassagePreview,
    pieces: List<String>?,
    textSize: Float,
    book: SearchEntity.BookEntity?,
    readLines: suspend (from: Int, to: Int) -> List<PreviewLine>,
    onOpen: () -> Unit,
    onOpenLine: (lineId: Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = Zayit.colors
    val hit = preview.hit
    val accent = c.accent
    val ink = c.text
    val (categories, place) = remember(pieces, hit.bookTitle) { categoriesAndPlace(pieces, hit.bookTitle) }
    val highlight = accent.copy(alpha = 0.22f)
    val bookFont = Zayit.fonts.book
    val passage = rememberPassageReading(preview, readLines)
    val selection = remember(preview) { ListSelection() }
    val menu = rememberPassageMenu(passage, preview, selection, book, onOpenLine)
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val doubleTapMillis = LocalViewConfiguration.current.doubleTapTimeoutMillis
    // The found line in view, a little below the top, once the list has room for it: the pane's first layout, at no
    // size, would lose the place
    LaunchedEffect(hit.lineId) {
        val found = passage.lines.indexOfFirst { it.line.id == hit.lineId }
        if (found <= 0) return@LaunchedEffect
        snapshotFlow { list.layoutInfo.viewportSize.height }.first { it > 0 }
        list.scrollToItem(found)
        list.scrollBy(-FOUND_LINE_MARGIN.toFloat())
    }

    Column(modifier.fillMaxWidth().card()) {
        Column(Modifier.padding(start = 28.dp, end = 28.dp, top = 18.dp, bottom = 14.dp)) {
            if (categories.isNotEmpty()) Text(categories, fontSize = 12.sp, color = readingSecondary(), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(hit.bookTitle, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (place != null) Text(place, fontSize = 14.sp, color = readingSecondary(), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(c.divider))
        SelectableArea(
            spec = menu,
            selection = selection,
            list = list,
            // The text of a line scrolled away, as its row lays it out
            textOf = { unit -> passage.lines.firstOrNull { PassageReading.unitOf(it.line) == unit }?.line?.let { buildAnnotatedFromHtml(it.content, textSize).text } },
            resetKey = hit.lineId,
            modifier = Modifier.weight(1f).fillMaxWidth(),
        ) {
            LazyColumn(
                Modifier.fillMaxSize().nestedScroll(passage.pastEnds),
                state = list,
                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                items(passage.lines, key = { it.line.id }) { previewLine ->
                    val line = previewLine.line
                    val found = line.id == hit.lineId
                    // Links and footnote markers in the books' color (the accent), not the parser's default blue (desktop
                    // 0.6.5 46a1ecb8)
                    val annotated = remember(line.id, textSize, accent) { buildAnnotatedFromHtml(line.content, textSize, footnoteMarkerColor = accent) }
                    val text = remember(annotated, previewLine.ranges, highlight) { annotated.withBackground(previewLine.ranges, highlight) }
                    val selectable = rememberSelectableText(selection, PassageReading.unitOf(line))
                    // The found line: a bar on its side, the text at full strength. Drawn, not measured (desktop 0.6.4
                    // 25dde83d): an intrinsic height at a collapsed pane's 0 width overflows Constraints
                    Text(
                        text = text,
                        fontFamily = bookFont,
                        fontSize = textSize.sp,
                        lineHeight = (textSize * 1.8f).sp,
                        color = if (found) ink else ink.copy(alpha = 0.45f),
                        textAlign = TextAlign.Justify,
                        onTextLayout = { selectable?.onLayout(it) },
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(6.dp))
                                .drawBehind {
                                    if (found) {
                                        val bar = 3.dp.toPx()
                                        val x = if (layoutDirection == LayoutDirection.Rtl) size.width - bar else 0f
                                        drawRect(accent, Offset(x, 0f), Size(bar, size.height))
                                    }
                                }.pointerInput(selection, line.id) {
                                    // A press released unconsumed is a click, as the reader's lines: a long press goes to
                                    // the selection, a drag to the list and a link's tap to its link, which consume it
                                    awaitEachGesture {
                                        awaitFirstDown(requireUnconsumed = false)
                                        val up = waitForUpOrCancellation()
                                        // A tap that let a selection go opens nothing; a second tap selects the word: the
                                        // book opens when none follows (Pardes desktop's passageLine)
                                        if (up == null || up.isConsumed || !selection.plainTap) return@awaitEachGesture
                                        val presses = selection.presses
                                        scope.launch {
                                            delay(doubleTapMillis)
                                            if (selection.presses == presses) if (found) onOpen() else onOpenLine(line.id)
                                        }
                                    }
                                }.padding(start = 17.dp)
                                .then(selectable?.modifier ?: Modifier),
                    )
                }
            }
        }
    }
}
