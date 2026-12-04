package io.github.kdroidfilter.seforimapp.android.ui.sefaria

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kdroidfilter.seforimapp.android.ZayitApplication
import io.github.kdroidfilter.seforimapp.android.data.AppPrefs
import io.github.kdroidfilter.seforimapp.android.ui.components.LoadingBox
import io.github.kdroidfilter.seforimapp.android.ui.onboarding.DesktopStrings
import io.github.kdroidfilter.seforimapp.android.ui.reader.LineReferences
import io.github.kdroidfilter.seforimapp.android.ui.reader.ReferencePlace
import io.github.kdroidfilter.seforimapp.android.ui.reader.ReferencesList
import io.github.kdroidfilter.seforimapp.android.ui.search.LocalResultTextScale
import io.github.kdroidfilter.seforimapp.android.ui.settings.SefariaPackHint
import io.github.kdroidfilter.seforimapp.android.ui.shell.LocalAppViewModel
import io.github.kdroidfilter.seforimapp.android.ui.theme.Zayit
import io.github.kdroidfilter.seforimapp.core.coroutines.runSuspendCatching
import io.github.kdroidfilter.seforimapp.core.presentation.text.DiacriticsMode
import io.github.kdroidfilter.seforimapp.features.sefaria.ChipFlow
import io.github.kdroidfilter.seforimapp.features.sefaria.PeekSource
import io.github.kdroidfilter.seforimapp.features.sefaria.SEFARIA_LOADING
import io.github.kdroidfilter.seforimapp.features.sefaria.SEFARIA_TOPICS_CREDIT
import io.github.kdroidfilter.seforimapp.features.sefaria.SefariaChip
import io.github.kdroidfilter.seforimapp.features.sefaria.SefariaHint
import io.github.kdroidfilter.seforimapp.features.sefaria.SefariaTopics
import io.github.kdroidfilter.seforimapp.features.sefaria.SefariaWindows
import io.github.kdroidfilter.seforimapp.features.sefaria.SourcePeekArea
import io.github.kdroidfilter.seforimapp.features.sefaria.Topic
import io.github.kdroidfilter.seforimapp.features.sefaria.rememberPeekTap
import io.github.kdroidfilter.seforimapp.features.sefaria.rememberSefaria
import io.github.kdroidfilter.seforimapp.features.sefaria.rememberSourcePeek
import io.github.kdroidfilter.seforimapp.features.sefaria.topics.loadTopicPlaces
import io.github.kdroidfilter.seforimlibrary.core.models.Line
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// Port of Pardes desktop's features/sefaria/topics/LineTopicsPane.kt (f80c87c3, fce2c7d4, request 105 of stage 3): the
// reader's pane of the topics its line is about. On a tablet beside the text, next to the references, one setting for
// every tab (AppPrefs.topicsPaneShown, desktop's SefariaSettings.topicsPane); on a phone one of the pane's tabs under the
// text. [header] is the pane's title (tablet) or the phone's tabs, as the reader's other panes take it. A source tapped
// is read below the list (SourcePeek, the user's approval of 2026-12-04), over it in a phone's low pane, a second tap
// opening it in a new tab.

/**
 * The reader's pane of the topics its [line] is about, from Sefaria's topics: each as a pill with its count of sources,
 * the one picked (the first at first) read below, with the way to its page in the topics' tool and all its sources,
 * listed as the references pane lists a line's places, tabs by category, in the reader's zoom ([textSize]) and
 * [diacritics] (request 105 of docs/DESKTOP_STAGE3_PLAN.md).
 */
@Composable
internal fun LineTopicsPane(
    line: Line?,
    diacritics: DiacriticsMode,
    textSize: Float,
    wide: Boolean,
    onOpenLine: (Line) -> Unit,
    modifier: Modifier = Modifier,
    header: @Composable () -> Unit,
) {
    // Pardes: Sefaria's data from its file beside the library (SefariaPack), its download offered while it is missing
    val read = rememberSefaria { it.topics }
    Column(modifier.fillMaxSize()) {
        header()
        val loaded = read?.value
        val heRef = line?.heRef?.takeIf { it.isNotBlank() }
        // A line's topics are read from the file: off the UI thread
        val shown by produceState<List<Topic>?>(null, loaded, heRef) {
            value = if (loaded == null || heRef == null) emptyList() else withContext(Dispatchers.IO) { loaded.of(heRef) }
        }
        val topics = shown
        // The data's download first while it is missing: no line has topics without it
        when {
            read == null -> SefariaHint(SEFARIA_LOADING)
            loaded == null -> SefariaPackHint(Modifier.fillMaxWidth())
            line == null -> SefariaHint(TOPICS_SELECT_LINE)
            topics == null -> SefariaHint(SEFARIA_LOADING)
            topics.isEmpty() -> SefariaHint(TOPICS_EMPTY_LINE)
            // The sources follow the reading text's zoom, as the references pane's
            else ->
                CompositionLocalProvider(LocalResultTextScale provides textSize / AppPrefs.DEFAULT_TEXT_SIZE) {
                    LineTopics(heRef.orEmpty(), topics, loaded, diacritics, wide, onOpenLine, Modifier.weight(1f))
                }
        }
    }
}

/**
 * The topics of the line [heRef] as pills, the one picked (the first at first) read below: its name, then its other
 * sources, as the references pane lists a line's places ([TopicSources]); a tap on one reads it below them.
 */
@Composable
private fun LineTopics(
    heRef: String,
    shown: List<Topic>,
    topics: SefariaTopics,
    diacritics: DiacriticsMode,
    wide: Boolean,
    onOpenLine: (Line) -> Unit,
    modifier: Modifier = Modifier,
) {
    val app = LocalContext.current.applicationContext as ZayitApplication
    val appVm = LocalAppViewModel.current
    val c = Zayit.colors
    var picked by remember(heRef) { mutableStateOf(shown.first().id) }
    val topic = shown.firstOrNull { it.id == picked } ?: shown.first()
    // Read off the UI thread; null while they are
    val places by produceState<LineReferences?>(null, topic.id, heRef) {
        value = null
        value =
            runSuspendCatching { loadTopicPlaces(topic, heRef, topics, app.sefariaLines, app.libraryStore.repository()) }
                .getOrDefault(LineReferences.Empty)
    }
    // The topic's pills and name above its sources
    val head: @Composable ColumnScope.() -> Unit = {
        Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(TOPICS_LINE_COUNT.format(heRef, shown.size), fontSize = 12.sp, color = c.textSecondary)
            ChipFlow {
                shown.forEach { t -> SefariaChip(t.name, topics.sourceCount(t.id), t.id == topic.id, c.accent) { picked = t.id } }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    topic.name, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = c.text, maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
                if (appVm != null) {
                    Text(
                        TOPIC_OPEN.format(topics.sourceCount(topic.id)),
                        fontSize = 13.sp,
                        color = c.accent,
                        modifier =
                            Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { SefariaWindows.openTopic(appVm, topic.id) }
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                    )
                }
            }
            Text(SEFARIA_TOPICS_CREDIT, fontSize = 11.sp, color = c.textSecondary)
        }
    }
    val listed = places
    if (listed != null && listed.books.isNotEmpty()) {
        // A source read in a low pane covers the pills too: a phone's pane leaves its list little room under them
        TopicSources(listed, diacritics, wide, onOpenLine, modifier.fillMaxWidth(), top = head)
    } else {
        Column(modifier.fillMaxWidth()) {
            head()
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                if (listed == null) LoadingBox(Modifier.fillMaxSize()) else SefariaHint(TOPIC_NO_OTHER_SOURCES)
            }
        }
    }
}

/**
 * A topic's other sources [listed] as the references pane lists a line's places ([ReferencesList]), under [top], the
 * one tapped read below them (SourcePeek), the arrows going through those listed; a second tap on it opens it.
 */
@Composable
private fun TopicSources(
    listed: LineReferences,
    diacritics: DiacriticsMode,
    wide: Boolean,
    onOpenLine: (Line) -> Unit,
    modifier: Modifier = Modifier,
    top: @Composable ColumnScope.() -> Unit = {},
) {
    // Anew for each topic and line, whose sources are listed anew
    val peek = rememberSourcePeek(listed) { onOpenLine(Line(id = it.lineId, bookId = it.bookId, lineIndex = it.lineIndex, content = "")) }
    val tap = rememberPeekTap(peek)
    // Each place with its book's title, which the peek shows above its passage
    val titles = remember(listed) { listed.books.flatMap { book -> book.places.map { it to book.title } }.toMap() }
    SourcePeekArea(peek, modifier, diacritics, top) {
        ReferencesList(
            listed,
            TABS_MIN_BOOKS,
            diacritics,
            wide,
            onOpen = { tap(it.peekSource(titles[it].orEmpty())) },
            marked = titles.keys.firstOrNull { it.line.id == peek.shown?.lineId },
            onShownChange = { shown -> peek.list(shown.map { it.peekSource(titles[it].orEmpty()) }) },
        )
    }
}

// A place listed as the peek reads it, under its book's [title]
private fun ReferencePlace.peekSource(title: String) = PeekSource(line.bookId, line.id, line.lineIndex, title, place.orEmpty())

// Under this many books no tabs, as the references pane's
private const val TABS_MIN_BOOKS = 6

// Desktop's strings (sefaria_topics_pane, sefaria_topics_tooltip, sefaria_topics_none_in_book, sefaria_topics_select_line,
// sefaria_topics_empty_line, sefaria_topics_line_count, sefaria_topic_open, sefaria_topic_no_other_sources)
internal const val TOPICS_PANE = DesktopStrings.sefariaTopicsPane
internal const val TOPICS_TOOLTIP = DesktopStrings.sefariaTopicsTooltip
internal const val TOPICS_NONE_IN_BOOK = DesktopStrings.sefariaTopicsNoneInBook
private const val TOPICS_SELECT_LINE = DesktopStrings.sefariaTopicsSelectLine
private const val TOPICS_EMPTY_LINE = DesktopStrings.sefariaTopicsEmptyLine
private const val TOPICS_LINE_COUNT = DesktopStrings.sefariaTopicsLineCount
private const val TOPIC_OPEN = DesktopStrings.sefariaTopicOpen
private const val TOPIC_NO_OTHER_SOURCES = DesktopStrings.sefariaTopicNoOtherSources
