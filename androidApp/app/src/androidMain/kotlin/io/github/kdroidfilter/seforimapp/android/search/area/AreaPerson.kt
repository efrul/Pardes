// Android variant of Pardes desktop's SeforimApp/src/jvmMain/.../features/search/area/AreaPerson.kt (239180bc), same
// package and names, with the topic's card of desktop's features/sefaria/topics/SearchTopicCard.kt (TopicDetails,
// TopicBooks), which the area alone shows. Android: drawn with the app's colours for touch, links as text that a tap
// opens; the sages' and topics' pages are tool pages here (SefariaWindows asks the app's AppViewModel for them).
package io.github.kdroidfilter.seforimapp.features.search.area

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kdroidfilter.seforimapp.android.ZayitApplication
import io.github.kdroidfilter.seforimapp.android.ui.components.AccentButton
import io.github.kdroidfilter.seforimapp.android.ui.onboarding.DesktopStrings
import io.github.kdroidfilter.seforimapp.android.ui.search.readingSecondary
import io.github.kdroidfilter.seforimapp.android.ui.shell.LocalAppViewModel
import io.github.kdroidfilter.seforimapp.android.ui.theme.Zayit
import io.github.kdroidfilter.seforimapp.features.sefaria.Sage
import io.github.kdroidfilter.seforimapp.features.sefaria.SefariaSages
import io.github.kdroidfilter.seforimapp.features.sefaria.SefariaTopics
import io.github.kdroidfilter.seforimapp.features.sefaria.SefariaWindows
import io.github.kdroidfilter.seforimapp.features.sefaria.Topic
import io.github.kdroidfilter.seforimapp.features.sefaria.generationLabel
import io.github.kdroidfilter.seforimapp.icons.BootstrapPersonLines
import io.github.kdroidfilter.seforimapp.icons.Contextual_token
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.NumberFormat

/**
 * A person of Sefaria's shown in full in the area beside a search's results (the design's ד): its generation and
 * description, its teachers and students, how many lines of the library mention it and in which books most, its
 * [topic] when it has one (the same id), and the way to its page in the persons' tool.
 */
@Composable
internal fun ColumnScope.SageDetails(
    sage: Sage,
    topic: Topic?,
    sages: SefariaSages,
    topics: SefariaTopics,
) {
    val appVm = LocalAppViewModel.current
    val grey = readingSecondary()
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(BootstrapPersonLines, contentDescription = null, tint = grey, modifier = Modifier.size(20.dp))
        Text(sage.name, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = Zayit.colors.text)
        val kinds = listOfNotNull(SEARCH_AREA_KIND_SAGE, topic?.let { SEARCH_AREA_KIND_TOPIC })
        Text("· " + kinds.joinToString(" · "), fontSize = 12.sp, color = grey)
    }
    generationLabel(sage.generation)?.let { Text(it, fontSize = 12.sp, color = grey) }
    if (sage.description.isNotEmpty()) {
        Text(
            sage.description,
            fontSize = 14.sp,
            lineHeight = 21.sp,
            color = grey,
            maxLines = DESCRIPTION_LINES,
            overflow = TextOverflow.Ellipsis,
        )
    }
    val teachers = remember(sages, sage.id) { sages.teachers(sage.id).distinctBy { it.id }.take(PEOPLE) }
    val students = remember(sages, sage.id) { sages.students(sage.id).distinctBy { it.id }.take(PEOPLE) }
    val openSage: (Int) -> Unit = { id -> appVm?.let { SefariaWindows.openSage(it, id) } }
    People(SEFARIA_SAGE_TEACHERS, teachers, openSage)
    People(SEFARIA_SAGE_STUDENTS, students, openSage)
    Mentions(sage, sages)
    if (topic != null) TopicLine(topic, topics)
    AccentButton(SEARCH_AREA_SAGE_PAGE, { openSage(sage.id) })
    Text(SEARCH_AREA_SEFARIA_CREDIT, fontSize = 11.sp, color = grey)
}

// Persons around it, each a link to its page; nothing when there are none
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun People(
    title: String,
    people: List<Sage>,
    onOpen: (Int) -> Unit,
) {
    if (people.isEmpty()) return
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text("$title:", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = readingSecondary())
        people.forEach { person -> ResultLink(person.name, Zayit.colors.accent, 14.sp) { onOpen(person.id) } }
    }
}

// How many lines of the library mention it, and the books most of them are in, read off the UI thread
@Composable
private fun ColumnScope.Mentions(
    sage: Sage,
    sages: SefariaSages,
) {
    val app = LocalContext.current.applicationContext as ZayitApplication
    val mentions = sages.placeCount(sage.id)
    if (mentions == 0) return
    val books by produceState(emptyList<Pair<String, Int>>(), sages, sage.id) {
        value =
            app.sefariaLines
                .linesOf(withContext(Dispatchers.IO) { sages.placesOf(sage.id) })
                .values
                .groupingBy { it.bookTitle }
                .eachCount()
                .entries
                .sortedByDescending { it.value }
                .take(BARS)
                .map { it.key to it.value }
    }
    val count = remember(mentions) { NumberFormat.getIntegerInstance().format(mentions) }
    Text(SEARCH_AREA_SAGE_MENTIONS.format(count), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = readingSecondary())
    if (books.isNotEmpty()) Bars(books)
}

/** Books and their counts as thin bars, the longest the most: one series, so no legend, the values written beside. */
@Composable
private fun Bars(rows: List<Pair<String, Int>>) {
    val top = rows.maxOf { it.second }.toFloat()
    val grey = readingSecondary()
    val fill = Zayit.colors.accent
    Column(Modifier.widthIn(max = BARS_WIDTH), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        rows.forEach { (book, count) ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    book,
                    fontSize = 13.sp,
                    color = Zayit.colors.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.width(BAR_LABEL),
                )
                // The bar grows from the reading start, its data end rounded
                Box(Modifier.weight(1f).height(8.dp)) {
                    Box(
                        Modifier
                            .fillMaxWidth(count / top)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp))
                            .background(fill),
                    )
                }
                Text(count.toString(), fontSize = 12.sp, color = grey, maxLines = 1, modifier = Modifier.width(BAR_VALUE))
            }
        }
    }
}

/** The person of Sefaria's an author is, under the panel of the author: its generation and the way to its page. */
@Composable
internal fun SageLine(sage: Sage) {
    val appVm = LocalAppViewModel.current
    val grey = readingSecondary()
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(BootstrapPersonLines, contentDescription = null, tint = grey, modifier = Modifier.size(16.dp))
        Text(SEARCH_AREA_SAGE_LINE.format(generationLabel(sage.generation) ?: sage.name), fontSize = 13.sp, color = grey)
        ResultLink(SEARCH_AREA_SAGE_PAGE, Zayit.colors.accent, 13.sp) { appVm?.let { SefariaWindows.openSage(it, sage.id) } }
    }
}

/** The topic of Sefaria's a person is, under its details: its count of sources and the way to its page. */
@Composable
internal fun TopicLine(
    topic: Topic,
    topics: SefariaTopics,
) {
    val appVm = LocalAppViewModel.current
    val grey = readingSecondary()
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(Contextual_token, contentDescription = null, tint = grey, modifier = Modifier.size(16.dp))
        Text(SEARCH_AREA_TOPIC_LINE.format(topics.sourceCount(topic.id)), fontSize = 13.sp, color = grey)
        ResultLink(SEFARIA_TOPIC_OPEN_PAGE, Zayit.colors.accent, 13.sp) { appVm?.let { SefariaWindows.openTopic(it, topic.id) } }
    }
}

/**
 * The topic of Sefaria's a search's query names, as the area beside its results shows it (SearchArea): its
 * description, its count of sources, the books most of them are in, the topics around it and the way to its page.
 * Desktop's SearchTopicCard.kt.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ColumnScope.TopicDetails(
    topic: Topic,
    topics: SefariaTopics,
) {
    val app = LocalContext.current.applicationContext as ZayitApplication
    val appVm = LocalAppViewModel.current
    // Its sources read from the file, off the UI thread, then their books in the library
    val books by produceState(emptyList<Pair<String, Int>>(), topics, topic.id) {
        val lines = app.sefariaLines.linesOf(withContext(Dispatchers.IO) { topics.sourcesOf(topic.id) })
        value =
            lines.values
                .groupingBy { it.bookTitle }
                .eachCount()
                .entries
                .sortedByDescending { it.value }
                .map { it.key to it.value }
    }
    val related =
        remember(topics, topic.id) {
            topics
                .neighbours(topic.id)
                .let { it.broader + it.related }
                .distinctBy { it.id }
                .take(RELATED)
        }
    val grey = readingSecondary()
    val accent = Zayit.colors.accent
    val openTopic: (Int, String?) -> Unit = { id, book -> appVm?.let { SefariaWindows.openTopic(it, id, book) } }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(Contextual_token, contentDescription = null, tint = grey, modifier = Modifier.size(20.dp))
        Text(topic.name, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = Zayit.colors.text)
        Text(SEFARIA_TOPIC_CARD_KIND, fontSize = 12.sp, color = grey)
    }
    if (topic.description.isNotEmpty()) {
        Text(
            topic.description,
            fontSize = 14.sp,
            lineHeight = 21.sp,
            color = grey,
            maxLines = DESCRIPTION_LINES,
            overflow = TextOverflow.Ellipsis,
        )
    }
    if (books.isNotEmpty()) TopicBooks(topics.sourceCount(topic.id), books) { book -> openTopic(topic.id, book) }
    // Each topic around it a link to its own page
    if (related.isNotEmpty()) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Text("$SEFARIA_TOPIC_RELATED:", fontSize = 12.sp, color = grey)
            related.forEach { ResultLink(it.name, accent, 13.sp) { openTopic(it.id, null) } }
        }
    }
    // The way to its page, as the panel has it to an author's and the sage's card
    AccentButton(SEFARIA_TOPIC_OPEN_PAGE, { openTopic(topic.id, null) })
    Text(SEFARIA_TOPICS_CREDIT, fontSize = 11.sp, color = grey)
}

/**
 * A topic's count of [sources] and the [books] most of them are in, each a link to the topic's page on its sources, as
 * the parts of a book's details are ([onOpen] with the book).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColumnScope.TopicBooks(
    sources: Int,
    books: List<Pair<String, Int>>,
    onOpen: (book: String?) -> Unit,
) {
    Text(SEFARIA_TOPIC_SOURCES_IN_BOOKS.format(sources, books.size), fontSize = 13.sp, color = readingSecondary())
    FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        books.take(TOP_BOOKS).forEach { (book, count) -> ResultLink("$book $count", Zayit.colors.accent, 13.sp) { onOpen(book) } }
    }
}

/** A link as text in [color], which a tap opens (desktop's ResultLink, underlined under the pointer). */
@Composable
internal fun ResultLink(
    text: String,
    color: Color,
    size: TextUnit,
    onClick: () -> Unit,
) {
    Text(
        text,
        fontSize = size,
        color = color,
        maxLines = 1,
        modifier =
            Modifier
                .clip(RoundedCornerShape(6.dp))
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = 2.dp, vertical = 6.dp),
    )
}

private const val DESCRIPTION_LINES = 3
private const val PEOPLE = 6
private const val BARS = 4
private const val RELATED = 6
private const val TOP_BOOKS = 4
private val BARS_WIDTH = 360.dp
private val BAR_LABEL = 84.dp
private val BAR_VALUE = 32.dp

// Desktop's strings (search_area_*, sefaria_sage_*, sefaria_topic_*)
internal const val SEARCH_AREA_KIND_SAGE = DesktopStrings.searchAreaKindSage
internal const val SEARCH_AREA_KIND_TOPIC = DesktopStrings.searchAreaKindTopic
private const val SEARCH_AREA_SAGE_LINE = DesktopStrings.searchAreaSageLine
private const val SEARCH_AREA_SAGE_MENTIONS = DesktopStrings.searchAreaSageMentions
private const val SEARCH_AREA_SAGE_PAGE = DesktopStrings.searchAreaSagePage
private const val SEARCH_AREA_TOPIC_LINE = DesktopStrings.searchAreaTopicLine
internal const val SEARCH_AREA_SEFARIA_CREDIT = DesktopStrings.searchAreaSefariaCredit
private const val SEFARIA_SAGE_TEACHERS = DesktopStrings.sefariaSageTeachers
private const val SEFARIA_SAGE_STUDENTS = DesktopStrings.sefariaSageStudents
private const val SEFARIA_TOPIC_CARD_KIND = DesktopStrings.sefariaTopicCardKind
private const val SEFARIA_TOPIC_OPEN_PAGE = DesktopStrings.sefariaTopicOpenPage
private const val SEFARIA_TOPIC_RELATED = DesktopStrings.sefariaTopicRelated
private const val SEFARIA_TOPIC_SOURCES_IN_BOOKS = DesktopStrings.sefariaTopicSourcesInBooks
private const val SEFARIA_TOPICS_CREDIT = DesktopStrings.sefariaTopicsCredit
