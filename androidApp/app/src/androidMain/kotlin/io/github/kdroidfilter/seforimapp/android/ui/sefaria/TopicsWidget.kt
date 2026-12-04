package io.github.kdroidfilter.seforimapp.android.ui.sefaria

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kdroidfilter.seforimapp.android.ZayitApplication
import io.github.kdroidfilter.seforimapp.android.ui.ToolKind
import io.github.kdroidfilter.seforimapp.android.ui.home.widgets.HomeWidget
import io.github.kdroidfilter.seforimapp.android.ui.home.widgets.HomeWidgetsState
import io.github.kdroidfilter.seforimapp.android.ui.home.widgets.PanelCard
import io.github.kdroidfilter.seforimapp.android.ui.home.widgets.rememberToolsState
import io.github.kdroidfilter.seforimapp.android.ui.onboarding.DesktopStrings
import io.github.kdroidfilter.seforimapp.android.ui.settings.SefariaPackHint
import io.github.kdroidfilter.seforimapp.android.ui.theme.Zayit
import io.github.kdroidfilter.seforimapp.android.ui.tools.ToolPage
import io.github.kdroidfilter.seforimapp.android.ui.tools.inToolPanel
import io.github.kdroidfilter.seforimapp.features.bookcontent.ui.components.revealItem
import io.github.kdroidfilter.seforimapp.features.home.widgets.CellSpan
import io.github.kdroidfilter.seforimapp.features.sefaria.BackTitle
import io.github.kdroidfilter.seforimapp.features.sefaria.ChipFlow
import io.github.kdroidfilter.seforimapp.features.sefaria.ChipSection
import io.github.kdroidfilter.seforimapp.features.sefaria.PeekSource
import io.github.kdroidfilter.seforimapp.features.sefaria.SEFARIA_LOADING
import io.github.kdroidfilter.seforimapp.features.sefaria.SEFARIA_TOPICS_CREDIT
import io.github.kdroidfilter.seforimapp.features.sefaria.SefariaChip
import io.github.kdroidfilter.seforimapp.features.sefaria.SefariaHint
import io.github.kdroidfilter.seforimapp.features.sefaria.SefariaLine
import io.github.kdroidfilter.seforimapp.features.sefaria.SefariaTopics
import io.github.kdroidfilter.seforimapp.features.sefaria.SefariaWindows
import io.github.kdroidfilter.seforimapp.features.sefaria.SourcePeek
import io.github.kdroidfilter.seforimapp.features.sefaria.SourcePeekArea
import io.github.kdroidfilter.seforimapp.features.sefaria.SourceRow
import io.github.kdroidfilter.seforimapp.features.sefaria.Topic
import io.github.kdroidfilter.seforimapp.features.sefaria.peekSource
import io.github.kdroidfilter.seforimapp.features.sefaria.rememberPeekTap
import io.github.kdroidfilter.seforimapp.features.sefaria.rememberSefaria
import io.github.kdroidfilter.seforimapp.features.sefaria.rememberSourcePeek
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// Port of Pardes desktop's features/sefaria/topics/TopicsTool.kt (f80c87c3, 14d7ed23, 1992779e): Sefaria's topics, browsed
// in the tree Sefaria shows them in or by their first letter, or searched by name; a topic opened shows its sources by
// book (one tapped read below them, a second tap opening it in the reader: SourcePeek) and the topics around it, not its
// description (Pardes shows none of Sefaria's words).
// A Home card and a tool page, as the dictionary's, the page opened on a topic from the reader's pane, or on a book's
// sources from the search ([SefariaWindows]).
// Drawn for touch (desktop's rows are lit under the pointer); the rows and the page are desktop's.

/** Sefaria's topics: a Home card, and the tool page that shows it alone. */
internal object TopicsTool : HomeWidget {
    override val id = "sefaria_topics"
    override val title = TOPICS
    override val defaultSpan = CellSpan(6, 5)
    override val minSpan = CellSpan(4, 4)

    // Taller, the tree's fourteen roots leave the card's foot empty
    override val maxSpan = CellSpan(10, 6)
    override val tool = ToolKind.Topics

    @Composable
    override fun Content(
        state: HomeWidgetsState,
        modifier: Modifier,
    ) = TopicsCard(state, modifier, asked = false)
}

/** The topics' tool page: the card alone, opened on the topic asked for, if any ([SefariaWindows.topic]). */
@Composable
internal fun TopicsToolPage(onBack: () -> Unit) {
    val state = rememberToolsState()
    ToolPage(ToolKind.Topics.title, onBack) {
        if (inToolPanel()) {
            TopicsCard(state, Modifier.fillMaxSize(), asked = true)
            return@ToolPage
        }
        Box(Modifier.fillMaxSize().padding(10.dp), contentAlignment = Alignment.TopCenter) {
            TopicsCard(state, Modifier.widthIn(max = 760.dp).fillMaxWidth().fillMaxSize(), asked = true)
        }
    }
}

/** The card: the topics browsed, or a topic's page; [asked] takes the topic the reader's pane asked for. */
@Composable
private fun TopicsCard(
    state: HomeWidgetsState,
    modifier: Modifier,
    asked: Boolean,
) {
    val app = state.app
    val scope = rememberCoroutineScope()
    // Pardes: Sefaria's data from its file beside the library (SefariaPack), its download offered while it is missing
    val read = rememberSefaria { it.topics }
    // The topics opened one from another, the last shown: back goes to the one before
    var trail by remember { mutableStateOf(emptyList<Int>()) }
    // The book the page asked for from outside opens on (the search's area), for that page alone
    var askedBook by remember { mutableStateOf<Pair<Int, String>?>(null) }
    if (asked) {
        val wanted by SefariaWindows.topic.collectAsState()
        LaunchedEffect(wanted) {
            val ask = wanted ?: return@LaunchedEffect
            trail = listOf(ask.id)
            askedBook = ask.book?.let { ask.id to it }
            SefariaWindows.topic.value = null
        }
    }
    val accent = Zayit.colors.accent
    PanelCard(modifier) {
        if (read == null) return@PanelCard CircularProgressIndicator(Modifier.align(Alignment.Center), color = accent)
        val loaded = read.value ?: return@PanelCard SefariaPackHint(Modifier.align(Alignment.Center))
        Column(Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val page = trail.lastOrNull()
            when {
                page != null ->
                    TopicPage(
                        loaded,
                        page,
                        accent,
                        book = askedBook?.takeIf { it.first == page && trail.size == 1 }?.second,
                        onBack = { trail = trail.dropLast(1) },
                        onTopic = { trail = trail + it },
                    ) { source ->
                        scope.launch {
                            runCatching { app.libraryStore.repository().getBookCore(source.bookId) }
                                .getOrNull()
                                ?.let { state.openBook(it, source.lineId) }
                        }
                    }
                else -> TopicsBrowser(loaded, accent) { trail = listOf(it) }
            }
        }
    }
}

/** The topics browsed: by name typed, else in the tree or by their first letter. */
@Composable
private fun ColumnScope.TopicsBrowser(
    topics: SefariaTopics,
    accent: Color,
    onTopic: (Int) -> Unit,
) {
    val c = Zayit.colors
    var query by remember { mutableStateOf("") }
    var byLetter by remember { mutableStateOf(false) }
    var letter by remember { mutableStateOf('א') }
    // The branches opened, kept while the index or a search is shown
    val expanded = remember { mutableStateListOf<Int>() }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(TOPICS, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = c.text, modifier = Modifier.weight(1f))
        Text(SEFARIA_TOPICS_CREDIT, fontSize = 11.sp, color = c.textSecondary)
    }
    SearchField(query, TOPICS_SEARCH_HINT) { query = it }
    if (query.isNotBlank()) {
        val found = remember(topics, query) { topics.search(query, MAX_FOUND) }
        if (found.isEmpty()) {
            SefariaHint(TOPICS_NONE_FOUND)
        } else {
            LazyColumn(Modifier.fillMaxSize()) {
                items(found, key = { it.id }) { topic ->
                    TopicRow(topic, topics.sourceCount(topic.id), 0, null, accent) { onTopic(topic.id) }
                }
            }
        }
        return
    }
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        SefariaChip(TOPICS_TREE, null, !byLetter, accent) { byLetter = false }
        SefariaChip(TOPICS_INDEX, null, byLetter, accent) { byLetter = true }
    }
    if (byLetter) {
        ChipFlow { LETTERS.forEach { l -> SefariaChip(l.toString(), null, l == letter, accent) { letter = l } } }
        val shown = remember(topics, letter) { topics.startingWith(letter) }
        Text(TOPICS_INDEX_COUNT.format(shown.size, letter.toString()), fontSize = 12.sp, color = c.textSecondary)
        LazyColumn(Modifier.fillMaxSize()) {
            items(shown, key = { it.id }) { topic -> TopicRow(topic, topics.sourceCount(topic.id), 0, null, accent) { onTopic(topic.id) } }
        }
    } else {
        TopicTree(topics, expanded, accent, onTopic)
    }
}

/** The search's field: a box of the panel's colour, its hint while it is empty. */
@Composable
internal fun SearchField(
    text: String,
    hint: String,
    onChange: (String) -> Unit,
) {
    val c = Zayit.colors
    val shape = RoundedCornerShape(8.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .clip(shape)
            .background(c.ground)
            .border(1.dp, c.panelBorder, shape)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(Icons.Outlined.Search, null, tint = c.textSecondary, modifier = Modifier.size(18.dp))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (text.isEmpty()) Text(hint, color = c.textDisabled, fontSize = 14.sp)
            BasicTextField(
                text,
                onChange,
                singleLine = true,
                textStyle = TextStyle(color = c.text, fontSize = 15.sp),
                cursorBrush = SolidColor(c.accent),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** The topics' tree as rows: a branch opened shows what is under it, indented; one with no sources of its own opens. */
@Composable
private fun TopicTree(
    topics: SefariaTopics,
    expanded: SnapshotStateList<Int>,
    accent: Color,
    onTopic: (Int) -> Unit,
) {
    val rows =
        remember(topics, expanded.toList()) {
            buildList {
                fun addBranch(
                    topic: Topic,
                    depth: Int,
                ) {
                    add(topic to depth)
                    if (topic.id in expanded && depth < MAX_DEPTH) topics.children(topic.id).forEach { addBranch(it, depth + 1) }
                }
                topics.roots.mapNotNull(topics.topics::get).forEach { addBranch(it, 0) }
            }
        }
    LazyColumn(Modifier.fillMaxSize()) {
        items(rows, key = { (topic, depth) -> "${topic.id}-$depth" }) { (topic, depth) ->
            val branch = topics.children(topic.id).isNotEmpty()
            val open = topic.id in expanded
            val toggle = { if (open) expanded.remove(topic.id) else expanded.add(topic.id) }
            TopicRow(topic, topics.sourceCount(topic.id), depth, if (branch) open else null, accent, onToggle = { toggle() }) {
                if (branch && topics.sourceCount(topic.id) == 0) toggle() else onTopic(topic.id)
            }
        }
    }
}

/** A topic in a list: its name and its count of sources, indented [depth]; [open] is a branch's, null for a leaf. */
@Composable
private fun TopicRow(
    topic: Topic,
    sources: Int,
    depth: Int,
    open: Boolean?,
    accent: Color,
    onToggle: () -> Unit = {},
    onClick: () -> Unit,
) {
    val c = Zayit.colors
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(start = (4 + depth * INDENT).dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (open != null) {
            Box(
                Modifier.size(36.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onToggle),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (open) Icons.Outlined.KeyboardArrowDown else Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
                    null,
                    tint = c.textSecondary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        Text(
            topic.name,
            fontSize = 15.sp,
            fontWeight = if (depth == 0 && open != null) FontWeight.SemiBold else FontWeight.Normal,
            color = if (sources > 0) accent else c.text,
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
        if (sources > 0) Text(sources.toString(), fontSize = 11.sp, color = c.textSecondary)
    }
}

/**
 * A topic's page: its sources by book, one tapped read below them (SourcePeek), and the topics around it; on
 * [book]'s sources, all, if given.
 */
@Composable
private fun TopicPage(
    topics: SefariaTopics,
    id: Int,
    accent: Color,
    book: String?,
    onBack: () -> Unit,
    onTopic: (Int) -> Unit,
    onOpen: (PeekSource) -> Unit,
) {
    val topic = topics.topics[id] ?: return BackTitle("", accent, onBack)
    val app = LocalContext.current.applicationContext as ZayitApplication
    val c = Zayit.colors
    // Its sources read from the file, off the UI thread, then their lines in the library; null while they are read
    val sources by produceState<Pair<List<String>, Map<String, SefariaLine>>?>(null, topics, id) {
        value = null
        val heRefs = withContext(Dispatchers.IO) { topics.sourcesOf(id) }
        value = heRefs to app.sefariaLines.linesOf(heRefs)
    }
    val opened = remember(id, book) { mutableStateListOf<String>().apply { book?.let(::add) } }
    // Each page from its top, or from the book it was asked for
    val list = remember(id, book) { LazyListState() }
    // Its sources by book, the books in the order of their first source
    val books = remember(sources) { sources?.let { (heRefs, found) -> heRefs.mapNotNull(found::get).groupBy { it.bookTitle } } }
    // The book asked for at the page's top once its sources are read: after the count
    LaunchedEffect(books, book) {
        val at = books?.keys?.indexOf(book) ?: -1
        if (at >= 0) list.scrollToItem(at + 1)
    }
    val peek = rememberSourcePeek(id, onOpen)
    // The sources listed are those the arrows go through; the book of the one read kept in view, after the count
    val listed =
        remember(books, opened.toList()) {
            books.orEmpty().flatMap { (title, lines) -> if (title in opened) lines else lines.take(PER_BOOK) }
        }
    LaunchedEffect(peek, listed) { peek.list(listed.map { it.peekSource() }) }
    LaunchedEffect(peek.shown) {
        val at = books.orEmpty().keys.indexOf(peek.shown?.book)
        if (at >= 0) list.revealItem(at + 1)
    }
    BackTitle(topic.name, accent, onBack)
    SourcePeekArea(peek, Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), state = list, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val read = sources
            if (read == null || books == null) {
                item { Text(SEFARIA_LOADING, fontSize = 12.sp, color = c.textSecondary) }
            } else {
                item { Text(TOPIC_SOURCES_IN_BOOKS.format(read.first.size, books.size), fontSize = 12.sp, color = c.textSecondary) }
                books.forEach { (book, bookLines) ->
                    item(key = "book-$book") {
                        BookSources(book, bookLines, all = book in opened, accent, onMore = { opened.add(book) }, peek)
                    }
                }
            }
            item { TopicNeighbours(topics, id, accent, onTopic) }
        }
    }
}

/** A book's sources of a topic: its first [PER_BOOK], or [all] of them once its "more" is tapped; one tapped read by [peek]. */
@Composable
private fun BookSources(
    book: String,
    lines: List<SefariaLine>,
    all: Boolean,
    accent: Color,
    onMore: () -> Unit,
    peek: SourcePeek,
) {
    val c = Zayit.colors
    val tap = rememberPeekTap(peek)
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                book,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = c.text,
                maxLines = 1,
                modifier = Modifier.weight(1f, fill = false),
            )
            Text("(${lines.size})", fontSize = 11.sp, color = c.textSecondary)
        }
        (if (all) lines else lines.take(PER_BOOK)).forEach { line ->
            SourceRow(line, accent, showBook = false, selected = line.id == peek.shown?.lineId) { tap(line.peekSource()) }
        }
        if (!all && lines.size > PER_BOOK) {
            Text(
                TOPIC_MORE.format(lines.size - PER_BOOK),
                fontSize = 13.sp,
                color = accent,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onMore).padding(horizontal = 8.dp, vertical = 8.dp),
            )
        }
    }
}

/** The topics around topic [id], each kind of neighbour in its section, and the credit to Sefaria. */
@Composable
private fun TopicNeighbours(
    topics: SefariaTopics,
    id: Int,
    accent: Color,
    onTopic: (Int) -> Unit,
) {
    val neighbours = remember(topics, id) { topics.neighbours(id) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 6.dp)) {
        NeighbourChips(TOPIC_SHOWN_UNDER, neighbours.shownUnder, topics, accent, onTopic)
        NeighbourChips(TOPIC_BROADER, neighbours.broader, topics, accent, onTopic)
        NeighbourChips(TOPIC_NARROWER, neighbours.narrower, topics, accent, onTopic)
        NeighbourChips(TOPIC_TIME, neighbours.contains + neighbours.around, topics, accent, onTopic)
        NeighbourChips(TOPIC_DEPENDENTS, neighbours.dependents, topics, accent, onTopic)
        NeighbourChips(TOPIC_RELATED, neighbours.related, topics, accent, onTopic)
        Text(SEFARIA_TOPICS_CREDIT, fontSize = 11.sp, color = Zayit.colors.textSecondary)
    }
}

@Composable
private fun NeighbourChips(
    title: String,
    shown: List<Topic>,
    topics: SefariaTopics,
    accent: Color,
    onTopic: (Int) -> Unit,
) = ChipSection(title, shown.size) {
    shown.distinctBy { it.id }.forEach { topic ->
        SefariaChip(topic.name, topics.sourceCount(topic.id).takeIf { it > 0 }, false, accent) { onTopic(topic.id) }
    }
}

// The index's letters, finals aside
private const val LETTERS = "אבגדהוזחטיכלמנסעפצקרשת"
private const val MAX_FOUND = 80
private const val MAX_DEPTH = 4
private const val PER_BOOK = 3
private const val INDENT = 16

// Desktop's strings (home_widget_name_topics, sefaria_topics_*, sefaria_topic_*)
internal const val TOPICS = DesktopStrings.homeWidgetNameTopics
private const val TOPICS_SEARCH_HINT = DesktopStrings.sefariaTopicsSearchHint
private const val TOPICS_NONE_FOUND = DesktopStrings.sefariaTopicsNoneFound
private const val TOPICS_TREE = DesktopStrings.sefariaTopicsTree
private const val TOPICS_INDEX = DesktopStrings.sefariaTopicsIndex
private const val TOPICS_INDEX_COUNT = DesktopStrings.sefariaTopicsIndexCount
private const val TOPIC_SOURCES_IN_BOOKS = DesktopStrings.sefariaTopicSourcesInBooks
private const val TOPIC_MORE = DesktopStrings.sefariaTopicMore
private const val TOPIC_SHOWN_UNDER = DesktopStrings.sefariaTopicShownUnder
private const val TOPIC_BROADER = DesktopStrings.sefariaTopicBroader
private const val TOPIC_NARROWER = DesktopStrings.sefariaTopicNarrower
private const val TOPIC_TIME = DesktopStrings.sefariaTopicTime
private const val TOPIC_DEPENDENTS = DesktopStrings.sefariaTopicDependents
private const val TOPIC_RELATED = DesktopStrings.sefariaTopicRelated
