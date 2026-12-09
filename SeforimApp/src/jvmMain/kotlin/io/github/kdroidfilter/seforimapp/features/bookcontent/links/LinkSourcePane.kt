package io.github.kdroidfilter.seforimapp.features.bookcontent.links

import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kdroidfilter.seforimapp.core.presentation.text.DiacriticsMode
import io.github.kdroidfilter.seforimapp.features.bookcontent.BookContentEvent
import io.github.kdroidfilter.seforimapp.features.bookcontent.ui.components.PaneHeader
import io.github.kdroidfilter.seforimapp.features.home.widgets.HoverBox
import io.github.kdroidfilter.seforimapp.features.sefaria.PeekPassage
import io.github.kdroidfilter.seforimapp.features.sefaria.PeekSource
import io.github.kdroidfilter.seforimapp.features.sefaria.SefariaHint
import io.github.kdroidfilter.seforimapp.features.sefaria.SefariaLine
import io.github.kdroidfilter.seforimapp.framework.di.LocalAppGraph
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.jewel.foundation.theme.JewelTheme
import org.jetbrains.jewel.ui.Orientation
import org.jetbrains.jewel.ui.component.Divider
import org.jetbrains.jewel.ui.component.Text
import seforimapp.seforimapp.generated.resources.Res
import seforimapp.seforimapp.generated.resources.link_source_none
import seforimapp.seforimapp.generated.resources.link_source_pane
import seforimapp.seforimapp.generated.resources.sefaria_peek_open

// Pardes (request 114 of docs/DESKTOP_STAGE3_PLAN.md): the drawing of the tab's link pane, in Jewel, as the search's
// preview draws its selected result and the topics pane a source read in place (SourcePeekView.kt).

/**
 * The tab's link pane: the source a link of its text or of its search's results was followed to ([source], LinkSources),
 * its book and its place over the passage around it, its line marked between the lines around it, faded, as the search's
 * preview marks its result. A click on a line of it, or on the way to open it, opens the book there in a new tab
 * ([onOpenLine]), as the preview's. Before a link is followed, a word of how the pane fills.
 */
@Composable
internal fun LinkSourcePane(
    source: PeekSource?,
    diacritics: DiacriticsMode,
    onHide: () -> Unit,
    onOpenLine: (bookId: Long, lineId: Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val sefariaLines = LocalAppGraph.current.sefariaLines
    val hover = remember { MutableInteractionSource() }
    Column(modifier.fillMaxSize().hoverable(hover)) {
        PaneHeader(label = stringResource(Res.string.link_source_pane), onHide = onHide, interactionSource = hover)
        if (source == null) {
            SefariaHint(stringResource(Res.string.link_source_none))
            return@Column
        }
        // The lines around the source, read off the UI thread; empty while they are
        val lines by produceState(emptyList<SefariaLine>(), source) {
            value = sefariaLines.range(source.bookId, source.lineIndex - LINES_BEFORE, source.lineIndex + LINES_AFTER)
        }
        LinkSourceHeader(source) { onOpenLine(source.bookId, source.lineId) }
        Divider(Orientation.Horizontal, Modifier.fillMaxWidth())
        PeekPassage(source, lines, diacritics) { line -> onOpenLine(line.bookId, line.id) }
    }
}

/**
 * The link pane of the tab [tabId], as the reader's panes draw it (ReaderPanes' BookPaneBody): the tab's source, let go
 * when the pane is closed from its header; a line of it opened in a new tab ([BookContentEvent.OpenCommentaryTarget]).
 */
@Composable
internal fun TabLinkSourcePane(
    tabId: String,
    diacritics: DiacriticsMode,
    onEvent: (BookContentEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val linkSources = LocalAppGraph.current.linkSources
    LinkSourcePane(
        source = linkSources.of(tabId),
        diacritics = diacritics,
        onHide = { linkSources.close(tabId) },
        onOpenLine = { bookId, lineId -> onEvent(BookContentEvent.OpenCommentaryTarget(bookId, lineId)) },
        modifier = modifier,
    )
}

/** The source's book and place over the pane's width, as the search's preview names its result, and the way to open it. */
@Composable
private fun LinkSourceHeader(
    source: PeekSource,
    onOpen: () -> Unit,
) {
    val info = JewelTheme.globalColors.text.info
    Row(
        Modifier.fillMaxWidth().padding(start = 10.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(source.book, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (source.place.isNotEmpty()) {
                Text(source.place, fontSize = 12.sp, color = info, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        HoverBox(onClick = onOpen) {
            Text(
                stringResource(Res.string.sefaria_peek_open),
                fontSize = 12.sp,
                color = JewelTheme.globalColors.outlines.focused,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
    }
}

// The passage around the source, as the topics pane's source read in place
private const val LINES_BEFORE = 4
private const val LINES_AFTER = 8
