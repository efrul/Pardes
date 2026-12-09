package io.github.kdroidfilter.seforimapp.features.sefaria.topics

import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kdroidfilter.seforimapp.core.coroutines.runSuspendCatching
import io.github.kdroidfilter.seforimapp.core.presentation.text.DiacriticsMode
import io.github.kdroidfilter.seforimapp.core.settings.AppSettings
import io.github.kdroidfilter.seforimapp.features.bookcontent.references.LineReferences
import io.github.kdroidfilter.seforimapp.features.bookcontent.references.ReferencePlace
import io.github.kdroidfilter.seforimapp.features.bookcontent.ui.components.PaneHeader
import io.github.kdroidfilter.seforimapp.features.bookcontent.ui.panels.bookcontent.views.ReferencesList
import io.github.kdroidfilter.seforimapp.features.home.widgets.HoverBox
import io.github.kdroidfilter.seforimapp.features.home.widgets.rememberAccentColor
import io.github.kdroidfilter.seforimapp.features.search.LocalResultTextScale
import io.github.kdroidfilter.seforimapp.features.sefaria.ChipFlow
import io.github.kdroidfilter.seforimapp.features.sefaria.PeekSource
import io.github.kdroidfilter.seforimapp.features.sefaria.SefariaChip
import io.github.kdroidfilter.seforimapp.features.sefaria.SefariaHint
import io.github.kdroidfilter.seforimapp.features.sefaria.SefariaTopics
import io.github.kdroidfilter.seforimapp.features.sefaria.SourcePeekArea
import io.github.kdroidfilter.seforimapp.features.sefaria.Topic
import io.github.kdroidfilter.seforimapp.features.sefaria.pack.SefariaPackHint
import io.github.kdroidfilter.seforimapp.features.sefaria.rememberPeekClick
import io.github.kdroidfilter.seforimapp.features.sefaria.rememberSefaria
import io.github.kdroidfilter.seforimapp.features.sefaria.rememberSourcePeek
import io.github.kdroidfilter.seforimapp.framework.di.LocalAppGraph
import io.github.kdroidfilter.seforimlibrary.core.models.Line
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.jewel.foundation.theme.JewelTheme
import org.jetbrains.jewel.ui.component.CircularProgressIndicator
import org.jetbrains.jewel.ui.component.Text
import seforimapp.seforimapp.generated.resources.Res
import seforimapp.seforimapp.generated.resources.sefaria_loading
import seforimapp.seforimapp.generated.resources.sefaria_topic_no_other_sources
import seforimapp.seforimapp.generated.resources.sefaria_topic_open
import seforimapp.seforimapp.generated.resources.sefaria_topics_credit
import seforimapp.seforimapp.generated.resources.sefaria_topics_empty_line
import seforimapp.seforimapp.generated.resources.sefaria_topics_line_count
import seforimapp.seforimapp.generated.resources.sefaria_topics_pane
import seforimapp.seforimapp.generated.resources.sefaria_topics_select_line

/**
 * The reader's pane of the topics its [line] is about, from Sefaria's topics: each as a pill with its count of sources,
 * the one picked (the first at first) read below, with the way to its page in the topics' window and all its sources,
 * listed as the references pane lists a line's places, tabs by category (request 105 of docs/DESKTOP_STAGE3_PLAN.md).
 * Beside the text as the references pane, and as it each tab's own (ContentState.showTopics, request 113).
 */
@Composable
fun LineTopicsPane(
    line: Line?,
    diacritics: DiacriticsMode,
    onHide: () -> Unit,
    onOpenLine: (Line) -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = rememberAccentColor(JewelTheme.isDark)
    // Pardes: Sefaria's data from its file beside the library (SefariaPack), its download offered while it is missing
    val read = rememberSefaria { it.topics }
    val hover = remember { MutableInteractionSource() }
    Column(modifier.fillMaxSize().hoverable(hover)) {
        PaneHeader(label = stringResource(Res.string.sefaria_topics_pane), onHide = onHide, interactionSource = hover)
        val loaded = read?.value
        val heRef = line?.heRef?.takeIf { it.isNotBlank() }
        // A line's topics are read from the file: off the UI thread
        val shown by produceState<List<Topic>?>(null, loaded, heRef) {
            value = if (loaded == null || heRef == null) emptyList() else withContext(Dispatchers.IO) { loaded.of(heRef) }
        }
        val topics = shown
        // The data's download first while it is missing: no line has topics without it
        when {
            read == null -> SefariaHint(stringResource(Res.string.sefaria_loading))
            loaded == null -> SefariaPackHint(Modifier.fillMaxWidth())
            line == null -> SefariaHint(stringResource(Res.string.sefaria_topics_select_line))
            topics == null -> SefariaHint(stringResource(Res.string.sefaria_loading))
            topics.isEmpty() -> SefariaHint(stringResource(Res.string.sefaria_topics_empty_line))
            else -> LineTopics(heRef.orEmpty(), topics, loaded, accent, diacritics, onOpenLine, Modifier.weight(1f))
        }
    }
}

/**
 * The topics of the line [heRef] as pills, the one picked (the first at first) read below: its name, then its other
 * sources, as the references pane lists a line's places ([TopicSources]); a click on one reads it below them.
 */
@Composable
private fun LineTopics(
    heRef: String,
    shown: List<Topic>,
    topics: SefariaTopics,
    accent: Color,
    diacritics: DiacriticsMode,
    onOpenLine: (Line) -> Unit,
    modifier: Modifier = Modifier,
) {
    val graph = LocalAppGraph.current
    val textSize by graph.appSettings.textSizeFlow
        .collectAsState()
    var picked by remember(heRef) { mutableStateOf(shown.first().id) }
    val topic = shown.firstOrNull { it.id == picked } ?: shown.first()
    // Read off the UI thread; null while they are
    val places by produceState<LineReferences?>(null, topic.id, heRef) {
        value = null
        value =
            runSuspendCatching { loadTopicPlaces(topic, heRef, topics, graph.sefariaLines, graph.repository) }
                .getOrDefault(LineReferences.Empty)
    }
    Column(modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                stringResource(Res.string.sefaria_topics_line_count, heRef, shown.size),
                fontSize = 12.sp,
                color = JewelTheme.globalColors.text.info,
            )
            ChipFlow {
                shown.forEach { t -> SefariaChip(t.name, topics.sourceCount(t.id), t.id == topic.id, accent) { picked = t.id } }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(topic.name, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.weight(1f))
                HoverBox(onClick = { graph.sefariaWindows.openTopic(topic.id) }) {
                    Text(
                        stringResource(Res.string.sefaria_topic_open, topics.sourceCount(topic.id)),
                        fontSize = 13.sp,
                        color = accent,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }
            Text(stringResource(Res.string.sefaria_topics_credit), fontSize = 11.sp, color = JewelTheme.globalColors.text.info)
        }
        val listed = places
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            when {
                listed == null -> CircularProgressIndicator()
                listed.books.isEmpty() -> SefariaHint(stringResource(Res.string.sefaria_topic_no_other_sources))
                // The text follows the zoom, as the references pane's
                else ->
                    CompositionLocalProvider(LocalResultTextScale provides textSize / AppSettings.DEFAULT_TEXT_SIZE) {
                        TopicSources(listed, diacritics, onOpenLine)
                    }
            }
        }
    }
}

/**
 * A topic's other sources [listed] as the references pane lists a line's places ([ReferencesList]), the one clicked
 * read below them (SourcePeek), the arrows going through those listed; Enter, a second click or Ctrl+click opens it.
 */
@Composable
private fun TopicSources(
    listed: LineReferences,
    diacritics: DiacriticsMode,
    onOpenLine: (Line) -> Unit,
) {
    // Anew for each topic and line, whose sources are listed anew
    val peek = rememberSourcePeek(listed) { onOpenLine(Line(id = it.lineId, bookId = it.bookId, lineIndex = it.lineIndex, content = "")) }
    val click = rememberPeekClick(peek)
    // Each place with its book's title, which the peek shows above its passage
    val titles = remember(listed) { listed.books.flatMap { book -> book.places.map { it to book.title } }.toMap() }
    SourcePeekArea(peek, Modifier.fillMaxSize(), diacritics) {
        ReferencesList(
            listed,
            TABS_MIN_BOOKS,
            diacritics,
            onOpen = { click(it.peekSource(titles[it].orEmpty())) },
            marked = titles.keys.firstOrNull { it.line.id == peek.shown?.lineId },
            onShownChange = { shown -> peek.list(shown.map { it.peekSource(titles[it].orEmpty()) }) },
        )
    }
}

// A place listed as the peek reads it, under its book's [title]
private fun ReferencePlace.peekSource(title: String) = PeekSource(line.bookId, line.id, line.lineIndex, title, place.orEmpty())

// Under this many books no tabs, as the references pane's
private const val TABS_MIN_BOOKS = 6
