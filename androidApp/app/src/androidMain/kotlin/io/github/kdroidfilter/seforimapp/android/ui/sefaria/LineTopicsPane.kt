package io.github.kdroidfilter.seforimapp.android.ui.sefaria

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kdroidfilter.seforimapp.android.ZayitApplication
import io.github.kdroidfilter.seforimapp.android.ui.onboarding.DesktopStrings
import io.github.kdroidfilter.seforimapp.android.ui.settings.SefariaPackHint
import io.github.kdroidfilter.seforimapp.android.ui.shell.LocalAppViewModel
import io.github.kdroidfilter.seforimapp.android.ui.theme.Zayit
import io.github.kdroidfilter.seforimapp.features.sefaria.ChipFlow
import io.github.kdroidfilter.seforimapp.features.sefaria.SEFARIA_LOADING
import io.github.kdroidfilter.seforimapp.features.sefaria.SEFARIA_TOPICS_CREDIT
import io.github.kdroidfilter.seforimapp.features.sefaria.SefariaChip
import io.github.kdroidfilter.seforimapp.features.sefaria.SefariaHint
import io.github.kdroidfilter.seforimapp.features.sefaria.SefariaLine
import io.github.kdroidfilter.seforimapp.features.sefaria.SefariaTopics
import io.github.kdroidfilter.seforimapp.features.sefaria.SefariaWindows
import io.github.kdroidfilter.seforimapp.features.sefaria.SourceRow
import io.github.kdroidfilter.seforimapp.features.sefaria.Topic
import io.github.kdroidfilter.seforimapp.features.sefaria.rememberSefaria
import io.github.kdroidfilter.seforimlibrary.core.models.Line
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// Port of Pardes desktop's features/sefaria/topics/LineTopicsPane.kt (f80c87c3, fce2c7d4): the reader's pane of the topics
// its line is about. On a tablet beside the text, next to the references, one setting for every tab
// (AppPrefs.topicsPaneShown, desktop's SefariaSettings.topicsPane); on a phone one of the pane's tabs under the text.
// [header] is the pane's title (tablet) or the phone's tabs, as the reader's other panes take it.

/**
 * The reader's pane of the topics its [line] is about, from Sefaria's topics: each as a pill with its count of sources,
 * the one picked (the first at first) read below, with two of its sources and the way to its page in the topics' tool.
 */
@Composable
internal fun LineTopicsPane(
    line: Line?,
    onOpenLine: (SefariaLine) -> Unit,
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
            else -> LineTopics(heRef.orEmpty(), topics, loaded, Zayit.colors.accent, onOpenLine, Modifier.weight(1f))
        }
    }
}

/** The topics of the line [heRef] as pills, the one picked (the first at first) read below with two of its sources. */
@Composable
private fun LineTopics(
    heRef: String,
    shown: List<Topic>,
    topics: SefariaTopics,
    accent: Color,
    onOpenLine: (SefariaLine) -> Unit,
    modifier: Modifier = Modifier,
) {
    val app = LocalContext.current.applicationContext as ZayitApplication
    val appVm = LocalAppViewModel.current
    val c = Zayit.colors
    var picked by remember(heRef) { mutableStateOf(shown.first().id) }
    val topic = shown.firstOrNull { it.id == picked } ?: shown.first()
    val sources by produceState(emptyList<SefariaLine>(), topic.id) {
        val heRefs = withContext(Dispatchers.IO) { topics.sourcesOf(topic.id) }.take(PREVIEW_SOURCES + 1)
        val found = app.sefariaLines.linesOf(heRefs)
        value = heRefs.mapNotNull(found::get).filter { it.heRef != heRef }.take(PREVIEW_SOURCES)
    }
    Column(
        modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(TOPICS_LINE_COUNT.format(heRef, shown.size), fontSize = 12.sp, color = c.textSecondary)
        ChipFlow {
            shown.forEach { t -> SefariaChip(t.name, topics.sourceCount(t.id), t.id == topic.id, accent) { picked = t.id } }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(topic.name, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = c.text, maxLines = 1, modifier = Modifier.weight(1f))
            if (appVm != null) {
                Text(
                    TOPIC_OPEN.format(topics.sourceCount(topic.id)),
                    fontSize = 13.sp,
                    color = accent,
                    modifier =
                        Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { SefariaWindows.openTopic(appVm, topic.id) }
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                )
            }
        }
        if (topic.description.isNotEmpty()) {
            Text(
                topic.description,
                fontSize = 14.sp,
                lineHeight = 21.sp,
                color = c.textSecondary,
                maxLines = DESCRIPTION_LINES,
                overflow = TextOverflow.Ellipsis,
            )
        }
        sources.forEach { source -> SourceRow(source, accent, around = topic.name) { onOpenLine(source) } }
        Text(SEFARIA_TOPICS_CREDIT, fontSize = 11.sp, color = c.textSecondary)
    }
}

private const val PREVIEW_SOURCES = 2
private const val DESCRIPTION_LINES = 4

// Desktop's strings (sefaria_topics_pane, sefaria_topics_tooltip, sefaria_topics_select_line, sefaria_topics_empty_line,
// sefaria_topics_line_count, sefaria_topic_open)
internal const val TOPICS_PANE = DesktopStrings.sefariaTopicsPane
internal const val TOPICS_TOOLTIP = DesktopStrings.sefariaTopicsTooltip
private const val TOPICS_SELECT_LINE = DesktopStrings.sefariaTopicsSelectLine
private const val TOPICS_EMPTY_LINE = DesktopStrings.sefariaTopicsEmptyLine
private const val TOPICS_LINE_COUNT = DesktopStrings.sefariaTopicsLineCount
private const val TOPIC_OPEN = DesktopStrings.sefariaTopicOpen
