// Android variant of Pardes desktop's SeforimApp/src/jvmMain/.../features/sefaria/SourcePeekView.kt, same package and
// names: the drawing of a source read in place below its list, as the search's preview draws its selected result
// (PassagePreview.kt). What is shown and the keys are desktop's SourcePeek.kt, which the build compiles as it is
// (syncDesktopSefaria). Drawn for touch, with the app's colours and buttons (desktop's are Jewel's): a tap where desktop
// clicks, a second tap on the source shown opening it as on the search's results ([rememberPeekTap]), Back closing it
// as Escape does at its first press, and in a pane too low for both (a phone's, under the text) the source over its list
// and what is above it. desktop-mirrors.tsv names it, so that the build stops when desktop's file changes.
package io.github.kdroidfilter.seforimapp.features.sefaria

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isMetaPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kdroidfilter.seforim.htmlparser.buildAnnotatedFromHtml
import io.github.kdroidfilter.seforimapp.android.ZayitApplication
import io.github.kdroidfilter.seforimapp.android.ui.components.ZIconButton
import io.github.kdroidfilter.seforimapp.android.ui.onboarding.DesktopStrings
import io.github.kdroidfilter.seforimapp.android.ui.theme.Zayit
import io.github.kdroidfilter.seforimapp.core.presentation.text.DiacriticsMode

/**
 * A list of sources ([content]), and below it the source [peek] reads in place while one is: its book and place, its
 * count in the list with the arrows' buttons, the way to open it in a new tab and to close it, then its passage, the
 * line marked by a bar between the lines around it, faded, in the books' font, as the search's preview. A tap on a line
 * of it opens the book there, in a new tab, as the preview's. In a pane too low for both, the source takes the whole
 * pane, over its list and over [top], what is above the list (a topic's name and pills); the list keeps its place for
 * when it closes. Back closes it ([onBack]); the area takes a keyboard's keys ([SourcePeek.onKey]), and a double tap's
 * second press though the row tapped moved ([peekPresses]).
 */
@Composable
internal fun SourcePeekArea(
    peek: SourcePeek,
    modifier: Modifier = Modifier,
    diacritics: DiacriticsMode = DiacriticsMode.All,
    top: @Composable ColumnScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = Zayit.colors
    BackHandler(enabled = peek.shown != null) { peek.close() }
    // Closed, it gives the focus up: the next Back, taken as leaving the focused area, would not close the pane
    val focusManager = LocalFocusManager.current
    var focused by remember { mutableStateOf(false) }
    LaunchedEffect(peek.shown == null) { if (peek.shown == null && focused) focusManager.clearFocus() }
    var topHeight by remember { mutableIntStateOf(0) }
    BoxWithConstraints(
        modifier
            .focusRequester(peek.focus)
            .onFocusChanged { focused = it.hasFocus }
            .onPreviewKeyEvent { peek.onKey(it) || peek.onBack(it) }
            .focusable()
            .peekPresses(peek),
    ) {
        // Below the list when the list's own room is high enough for both
        val below = maxHeight - with(LocalDensity.current) { topHeight.toDp() } >= BELOW_MIN_HEIGHT
        Column(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxWidth().onSizeChanged { topHeight = it.height }, content = top)
            Column(Modifier.weight(1f).fillMaxWidth(), content = content)
            val shown = peek.shown
            if (below && shown != null) {
                Box(Modifier.fillMaxWidth().height(1.dp).background(c.divider))
                PeekView(peek, shown, diacritics, Modifier.weight(PEEK_WEIGHT).fillMaxWidth())
            }
        }
        val shown = peek.shown
        // Over the list and what is above it, whose taps it keeps
        if (!below && shown != null) PeekView(peek, shown, diacritics, Modifier.fillMaxSize().background(c.panel).pointerInput(Unit) {})
    }
}

/**
 * Back, as a key, closes the source shown as Escape does ([SourcePeek.onKey]): while the area has the focus, Compose
 * takes a Back no one handles as leaving it, and the first press would only take the focus away. Without the focus,
 * Back reaches [BackHandler].
 */
private fun SourcePeek.onBack(event: KeyEvent): Boolean =
    event.type == KeyEventType.KeyDown && event.key == Key.Back && (shown != null).also { close() }

/**
 * What a tap on a source of [peek]'s list does, as on the search's results beside their passage: the first shows it, a
 * second on the one shown opens it in a new tab, however long after (desktop's [rememberPeekClick] opens it on a double
 * click only). The keys then go to the area, and Ctrl held opens the source at once.
 */
@Composable
internal fun rememberPeekTap(peek: SourcePeek): (PeekSource) -> Unit {
    val window = LocalWindowInfo.current
    return remember(peek, window) {
        { source ->
            val keys = window.keyboardModifiers
            peek.focus.requestFocus()
            peek.click(source, keys.isCtrlPressed || keys.isMetaPressed, System.currentTimeMillis(), doubleClick = Long.MAX_VALUE)
        }
    }
}

@Composable
private fun PeekView(
    peek: SourcePeek,
    source: PeekSource,
    diacritics: DiacriticsMode,
    modifier: Modifier = Modifier,
) {
    val app = LocalContext.current.applicationContext as ZayitApplication
    // The lines around the source, read off the UI thread; empty while they are
    val lines by produceState(emptyList<SefariaLine>(), source) {
        value = app.sefariaLines.range(source.bookId, source.lineIndex - LINES_BEFORE, source.lineIndex + LINES_AFTER)
    }
    Column(modifier) {
        PeekHeader(peek, source)
        PeekPassage(source, lines, diacritics) { line -> if (line.id == source.lineId) peek.openShown() else peek.open(line.peekSource()) }
    }
}

/**
 * The source's book and place over the pane's width, as the search's preview names its result, with the way to close
 * it; below them its count in the list after the arrows' buttons, and the way to open it in a new tab.
 */
@Composable
private fun PeekHeader(
    peek: SourcePeek,
    source: PeekSource,
) {
    val c = Zayit.colors
    val button = Modifier.size(40.dp)
    Column(Modifier.fillMaxWidth().padding(start = 12.dp, end = 2.dp, top = 2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    source.book,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = c.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (source.place.isNotEmpty()) {
                    Text(source.place, fontSize = 13.sp, color = c.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            ZIconButton(Icons.Outlined.Close, PEEK_CLOSE, peek::close, button, tint = c.textSecondary)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            val at = peek.order.indexOf(source)
            // At the list's ends a button does nothing, greyed as the find bar's
            val previous = if (at > 0) c.text else c.textDisabled
            val next = if (at < peek.order.lastIndex) c.text else c.textDisabled
            ZIconButton(Icons.Outlined.KeyboardArrowUp, PEEK_PREVIOUS, { peek.step(forward = false) }, button, tint = previous)
            ZIconButton(Icons.Outlined.KeyboardArrowDown, PEEK_NEXT, { peek.step(forward = true) }, button, tint = next)
            if (at >= 0) Text(PEEK_COUNT.format(at + 1, peek.order.size), fontSize = 12.sp, color = c.textSecondary)
            Spacer(Modifier.weight(1f))
            Text(
                PEEK_OPEN,
                fontSize = 13.sp,
                color = c.accent,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = peek::openShown).padding(8.dp),
            )
        }
    }
}

/**
 * The passage around [source]: its line at full strength with a bar on its side, the others faded; a tap opens one, or
 * with [byKeyOnly] only a long press (desktop's Ctrl with a click), a tap doing nothing. The tab's link pane draws its
 * source so too (LinkSourcePane, request 114 of stage 3), and the related book's pane its place, by a long press
 * (RelatedBookPane, request 115).
 */
@Composable
internal fun ColumnScope.PeekPassage(
    source: PeekSource,
    lines: List<SefariaLine>,
    diacritics: DiacriticsMode,
    byKeyOnly: Boolean = false,
    onOpenLine: (SefariaLine) -> Unit,
) {
    val app = LocalContext.current.applicationContext as ZayitApplication
    val textSize by app.prefs.textSize.collectAsState()
    val fontFamily = Zayit.fonts.book
    val accent = Zayit.colors.accent
    val ink = Zayit.colors.text
    val lineSize = textSize * PEEK_TEXT_SCALE
    val scroll = rememberScrollState()
    val margin = with(LocalDensity.current) { SOURCE_LINE_MARGIN.roundToPx() }
    // The source's line in view once laid out, as the search's preview scrolls to its found line
    var sourceTop by remember(source) { mutableStateOf<Int?>(null) }
    LaunchedEffect(sourceTop) { sourceTop?.let { scroll.animateScrollTo((it - margin).coerceAtLeast(0)) } }
    Column(
        Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        lines.forEach { line ->
            val isSource = line.id == source.lineId
            val text =
                remember(line.id, lineSize, accent, diacritics) {
                    buildAnnotatedFromHtml(diacritics.apply(line.content), lineSize, footnoteMarkerColor = accent)
                }
            Text(
                text = text,
                fontFamily = fontFamily,
                fontSize = lineSize.sp,
                lineHeight = (lineSize * 1.7f).sp,
                color = if (isSource) ink else ink.copy(alpha = 0.45f),
                textAlign = TextAlign.Justify,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .drawBehind {
                            if (isSource) {
                                val bar = 3.dp.toPx()
                                val x = if (layoutDirection == LayoutDirection.Rtl) size.width - bar else 0f
                                drawRect(accent, Offset(x, 0f), Size(bar, size.height))
                            }
                        }.opensOnTap(byKeyOnly) { onOpenLine(line) }
                        .onGloballyPositioned { if (isSource) sourceTop = it.positionInParent().y.toInt() }
                        .padding(start = 11.dp, end = 4.dp),
            )
        }
    }
}

// A line of the passage opened by a tap, or with [byKeyOnly] by a long press alone, with no ripple at a tap
private fun Modifier.opensOnTap(
    byKeyOnly: Boolean,
    onOpen: () -> Unit,
): Modifier =
    if (byKeyOnly) {
        combinedClickable(interactionSource = null, indication = null, onLongClickLabel = PEEK_OPEN, onClick = {}, onLongClick = onOpen)
    } else {
        clickable(onClick = onOpen)
    }

private const val PEEK_WEIGHT = 1.2f
private const val PEEK_TEXT_SCALE = 0.9f
private const val LINES_BEFORE = 4
private const val LINES_AFTER = 8

// Above the source's line scrolled to, the end of the line before it: desktop's 24 at a desktop's density, where a
// phone's px left only its vowels' dots
private val SOURCE_LINE_MARGIN = 24.dp

// Under this height the source is read over its list rather than below it
private val BELOW_MIN_HEIGHT = 420.dp

// Desktop's strings (sefaria_peek_close, sefaria_peek_previous, sefaria_peek_next, sefaria_peek_count, sefaria_peek_open)
private const val PEEK_CLOSE = DesktopStrings.sefariaPeekClose
private const val PEEK_PREVIOUS = DesktopStrings.sefariaPeekPrevious
private const val PEEK_NEXT = DesktopStrings.sefariaPeekNext
private const val PEEK_COUNT = DesktopStrings.sefariaPeekCount
private const val PEEK_OPEN = DesktopStrings.sefariaPeekOpen
