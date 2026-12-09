package io.github.kdroidfilter.seforimapp.features.sefaria

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isMetaPressed
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kdroidfilter.seforim.htmlparser.buildAnnotatedFromHtml
import io.github.kdroidfilter.seforimapp.core.presentation.text.DiacriticsMode
import io.github.kdroidfilter.seforimapp.core.presentation.typography.FontCatalog
import io.github.kdroidfilter.seforimapp.features.home.widgets.HoverBox
import io.github.kdroidfilter.seforimapp.framework.di.LocalAppGraph
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.jewel.foundation.theme.JewelTheme
import org.jetbrains.jewel.ui.Orientation
import org.jetbrains.jewel.ui.component.Divider
import org.jetbrains.jewel.ui.component.IconActionButton
import org.jetbrains.jewel.ui.component.Text
import org.jetbrains.jewel.ui.component.VerticallyScrollableContainer
import org.jetbrains.jewel.ui.icons.AllIconsKeys
import seforimapp.seforimapp.generated.resources.Res
import seforimapp.seforimapp.generated.resources.sefaria_peek_close
import seforimapp.seforimapp.generated.resources.sefaria_peek_count
import seforimapp.seforimapp.generated.resources.sefaria_peek_next
import seforimapp.seforimapp.generated.resources.sefaria_peek_open
import seforimapp.seforimapp.generated.resources.sefaria_peek_previous

// Pardes (the user's approval of 2026-12-04, docs/DESKTOP_STAGE3_PLAN.md › 103–110): the drawing of a source read in place
// (SourcePeek.kt) below its list, in Jewel, as the search's preview draws its selected result.

/**
 * A list of sources ([content]), and below it the source [peek] reads in place while one is: its book and place, its
 * count in the list with the arrows' buttons, the way to open it in a new tab and to close it, then its passage, the
 * line marked by a bar between the lines around it, faded, in the books' font, as the search's preview. A click on a
 * line of it opens the book there, in a new tab, as the preview's. The area takes the keys ([SourcePeek.onKey]), and a
 * double click's second press though the row clicked moved ([peekPresses]).
 */
@Composable
internal fun SourcePeekArea(
    peek: SourcePeek,
    modifier: Modifier = Modifier,
    diacritics: DiacriticsMode = DiacriticsMode.All,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .focusRequester(peek.focus)
            .onPreviewKeyEvent(peek::onKey)
            .focusable()
            .peekPresses(peek),
    ) {
        Column(Modifier.weight(1f).fillMaxWidth(), content = content)
        peek.shown?.let { source ->
            Divider(Orientation.Horizontal, Modifier.fillMaxWidth())
            PeekView(peek, source, diacritics, Modifier.weight(PEEK_WEIGHT).fillMaxWidth())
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
    val sefariaLines = LocalAppGraph.current.sefariaLines
    // The lines around the source, read off the UI thread; empty while they are
    val lines by produceState(emptyList<SefariaLine>(), source) {
        value = sefariaLines.range(source.bookId, source.lineIndex - LINES_BEFORE, source.lineIndex + LINES_AFTER)
    }
    Column(modifier) {
        PeekHeader(peek, source)
        PeekPassage(source, lines, diacritics) { line -> if (line.id == source.lineId) peek.openShown() else peek.open(line.peekSource()) }
    }
}

/**
 * The source's book and place over the pane's width, as the search's preview names its result, with the way to close
 * it; below them its count in the list between the arrows' buttons, and the way to open it in a new tab.
 */
@Composable
private fun PeekHeader(
    peek: SourcePeek,
    source: PeekSource,
) {
    val accent = JewelTheme.globalColors.outlines.focused
    val info = JewelTheme.globalColors.text.info
    Column(Modifier.fillMaxWidth().padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(source.book, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (source.place.isNotEmpty()) {
                    Text(source.place, fontSize = 12.sp, color = info, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            IconActionButton(
                key = AllIconsKeys.Actions.Close,
                contentDescription = stringResource(Res.string.sefaria_peek_close),
                onClick = peek::close,
                focusable = false,
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            val at = peek.order.indexOf(source)
            IconActionButton(
                key = AllIconsKeys.Actions.PreviousOccurence,
                contentDescription = stringResource(Res.string.sefaria_peek_previous),
                onClick = { peek.step(forward = false) },
                enabled = at > 0,
                focusable = false,
            )
            IconActionButton(
                key = AllIconsKeys.Actions.NextOccurence,
                contentDescription = stringResource(Res.string.sefaria_peek_next),
                onClick = { peek.step(forward = true) },
                enabled = at < peek.order.lastIndex,
                focusable = false,
            )
            if (at >= 0) Text(stringResource(Res.string.sefaria_peek_count, at + 1, peek.order.size), fontSize = 11.sp, color = info)
            Spacer(Modifier.weight(1f))
            HoverBox(onClick = peek::openShown) {
                Text(
                    stringResource(Res.string.sefaria_peek_open),
                    fontSize = 12.sp,
                    color = accent,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
        }
    }
}

/**
 * The passage around [source]: its line at full strength with a bar on its side, the others faded; a click opens one.
 * The tab's link pane draws its source so too (LinkSourcePane, request 114 of stage 3), and the pane of a related book
 * its place ([byKeyOnly], RelatedBookPane): there a line opens only with Ctrl (⌘) held, as a comment of the
 * commentaries pane, the pane following the reader's clicks.
 */
@Composable
internal fun ColumnScope.PeekPassage(
    source: PeekSource,
    lines: List<SefariaLine>,
    diacritics: DiacriticsMode,
    byKeyOnly: Boolean = false,
    onOpenLine: (SefariaLine) -> Unit,
) {
    val settings = LocalAppGraph.current.appSettings
    val windowInfo = LocalWindowInfo.current
    // Whether a click opens a line now: always, or while Ctrl (⌘) is held
    val opening = !byKeyOnly || windowInfo.ctrlHeld()
    val textSize by settings.textSizeFlow.collectAsState()
    val fontCode by settings.bookFontCodeFlow.collectAsState()
    val fontFamily = FontCatalog.familyFor(fontCode)
    val accent = JewelTheme.globalColors.outlines.focused
    val ink = JewelTheme.globalColors.text.normal
    val lineSize = textSize * PEEK_TEXT_SCALE
    val scroll = rememberScrollState()
    // The source's line in view once laid out, as the search's preview scrolls to its found line
    var sourceTop by remember(source) { mutableStateOf<Int?>(null) }
    LaunchedEffect(sourceTop) { sourceTop?.let { scroll.animateScrollTo((it - SOURCE_LINE_MARGIN).coerceAtLeast(0)) } }
    VerticallyScrollableContainer(scrollState = scroll, modifier = Modifier.weight(1f).fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            lines.forEach { line ->
                val isSource = line.id == source.lineId
                val text =
                    remember(line.id, lineSize, accent, diacritics) {
                        buildAnnotatedFromHtml(diacritics.apply(line.content), lineSize, footnoteMarkerColor = accent)
                    }
                val hover = remember { MutableInteractionSource() }
                val hovered by hover.collectIsHoveredAsState()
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
                            .background(if (hovered && opening) accent.copy(alpha = 0.06f) else Color.Transparent)
                            .drawBehind {
                                if (isSource) {
                                    val bar = 3.dp.toPx()
                                    val x = if (layoutDirection == LayoutDirection.Rtl) size.width - bar else 0f
                                    drawRect(accent, Offset(x, 0f), Size(bar, size.height))
                                }
                            }.hoverable(hover)
                            .pointerHoverIcon(if (opening) PointerIcon.Hand else PointerIcon.Default)
                            .opensOnClick(byKeyOnly, windowInfo) { onOpenLine(line) }
                            .onGloballyPositioned { if (isSource) sourceTop = it.positionInParent().y.toInt() }
                            .padding(start = 11.dp, end = 4.dp),
                )
            }
        }
    }
}

// A line's click, which opens it; with [byKeyOnly] only while Ctrl (⌘) is held as it is clicked, and no press shown
private fun Modifier.opensOnClick(
    byKeyOnly: Boolean,
    window: WindowInfo,
    onOpen: () -> Unit,
): Modifier =
    if (byKeyOnly) {
        clickable(interactionSource = null, indication = null) { if (window.ctrlHeld()) onOpen() }
    } else {
        clickable(onClick = onOpen)
    }

// Whether Ctrl (⌘ on macOS) is held in the window
private fun WindowInfo.ctrlHeld(): Boolean = keyboardModifiers.isCtrlPressed || keyboardModifiers.isMetaPressed

private const val PEEK_WEIGHT = 1.2f
private const val PEEK_TEXT_SCALE = 0.9f
private const val LINES_BEFORE = 4
private const val LINES_AFTER = 8
private const val SOURCE_LINE_MARGIN = 24
