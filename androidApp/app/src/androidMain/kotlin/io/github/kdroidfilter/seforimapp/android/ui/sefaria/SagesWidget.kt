package io.github.kdroidfilter.seforimapp.android.ui.sefaria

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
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
import io.github.kdroidfilter.seforimapp.features.sefaria.AmbiguousSage
import io.github.kdroidfilter.seforimapp.features.sefaria.BackTitle
import io.github.kdroidfilter.seforimapp.features.sefaria.ChipFlow
import io.github.kdroidfilter.seforimapp.features.sefaria.ChipSection
import io.github.kdroidfilter.seforimapp.features.sefaria.PeekSource
import io.github.kdroidfilter.seforimapp.features.sefaria.SEFARIA_LOADING
import io.github.kdroidfilter.seforimapp.features.sefaria.Sage
import io.github.kdroidfilter.seforimapp.features.sefaria.SefariaChip
import io.github.kdroidfilter.seforimapp.features.sefaria.SefariaHint
import io.github.kdroidfilter.seforimapp.features.sefaria.SefariaLine
import io.github.kdroidfilter.seforimapp.features.sefaria.SefariaSages
import io.github.kdroidfilter.seforimapp.features.sefaria.SefariaWindows
import io.github.kdroidfilter.seforimapp.features.sefaria.SourcePeekArea
import io.github.kdroidfilter.seforimapp.features.sefaria.SourceRow
import io.github.kdroidfilter.seforimapp.features.sefaria.generationLabel
import io.github.kdroidfilter.seforimapp.features.sefaria.peekSource
import io.github.kdroidfilter.seforimapp.features.sefaria.rememberPeekTap
import io.github.kdroidfilter.seforimapp.features.sefaria.rememberSefaria
import io.github.kdroidfilter.seforimapp.features.sefaria.rememberSourcePeek
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// Port of Pardes desktop's features/sefaria/sages/SagesTool.kt (f80c87c3, fce2c7d4): the persons the Mishnah and the
// Talmud mention, from Sefaria's data, the most mentioned first, and a person's page (its generation, the persons around
// it) with every line that mentions it, by tractate, one tapped read below them, a second tap opening it in the reader
// (SourcePeek). A Home card and a tool page, as the dictionary's, the page opened on a person by a name's link in the
// Talmud ([SefariaWindows.openSage]). Drawn for touch (desktop's rows are lit under the pointer); the rows and the page
// are desktop's: the names as the text is, not in the accent, and neither Sefaria's description of a person nor its
// Wikipedia page (desktop's request 104 of its stage 3, and the user's decision of 2026-12-04 that Pardes shows none of
// Sefaria's own words).

/** The persons of the Mishnah and the Talmud: a Home card, and the tool page that shows it alone. */
internal object SagesTool : HomeWidget {
    override val id = "sefaria_sages"
    override val title = SAGES
    override val defaultSpan = CellSpan(6, 5)
    override val minSpan = CellSpan(4, 4)
    override val maxSpan = CellSpan(10, 10)
    override val tool = ToolKind.Sages

    @Composable
    override fun Content(
        state: HomeWidgetsState,
        modifier: Modifier,
    ) = SagesCard(state, modifier, asked = false)
}

/** The persons' tool page: the card alone, opened on the person asked for, if any ([SefariaWindows.sage]). */
@Composable
internal fun SagesToolPage(onBack: () -> Unit) {
    val state = rememberToolsState()
    ToolPage(ToolKind.Sages.title, onBack) {
        if (inToolPanel()) {
            SagesCard(state, Modifier.fillMaxSize(), asked = true)
            return@ToolPage
        }
        Box(Modifier.fillMaxSize().padding(10.dp), contentAlignment = Alignment.TopCenter) {
            SagesCard(state, Modifier.widthIn(max = 760.dp).fillMaxWidth().fillMaxSize(), asked = true)
        }
    }
}

/** The card: the persons' index, or a person's page; [asked] takes the person a name's link asked for. */
@Composable
private fun SagesCard(
    state: HomeWidgetsState,
    modifier: Modifier,
    asked: Boolean,
) {
    val app = state.app
    val scope = rememberCoroutineScope()
    // Pardes: Sefaria's data from its file beside the library (SefariaPack), its download offered while it is missing
    val read = rememberSefaria { it.sages }
    var trail by remember { mutableStateOf(emptyList<Int>()) }
    if (asked) {
        val wanted by SefariaWindows.sage.collectAsState()
        LaunchedEffect(wanted) {
            trail = listOf(wanted ?: return@LaunchedEffect)
            SefariaWindows.sage.value = null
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
                    SagePage(loaded, page, accent, onBack = { trail = trail.dropLast(1) }, onSage = { trail = trail + it }) { source ->
                        scope.launch {
                            runCatching { app.libraryStore.repository().getBookCore(source.bookId) }
                                .getOrNull()
                                ?.let { state.openBook(it, source.lineId) }
                        }
                    }
                else -> SagesIndex(loaded) { trail = listOf(it) }
            }
        }
    }
}

/** The persons, the most mentioned first, or those whose name holds what is typed. */
@Composable
private fun ColumnScope.SagesIndex(
    sages: SefariaSages,
    onSage: (Int) -> Unit,
) {
    val c = Zayit.colors
    var query by remember { mutableStateOf("") }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(SAGES, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = c.text, modifier = Modifier.weight(1f))
        Text(SAGES_CREDIT, fontSize = 11.sp, color = c.textSecondary)
    }
    SearchField(query, SAGES_SEARCH_HINT) { query = it }
    val found = remember(sages, query) { sages.search(query, MAX_LISTED) }
    if (found.isEmpty()) return SefariaHint(SAGES_NONE_FOUND)
    LazyColumn(Modifier.fillMaxSize()) {
        items(found, key = { it.id }) { sage -> SageRow(sage, sages.placeCount(sage.id)) { onSage(sage.id) } }
    }
}

// A person of the index: its name, as the text is, its generation and count
@Composable
private fun SageRow(
    sage: Sage,
    places: Int,
    onClick: () -> Unit,
) {
    val c = Zayit.colors
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(sage.name, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = c.text, maxLines = 1)
        generationLabel(sage.generation)?.let { Text(it, fontSize = 11.sp, color = c.textSecondary, maxLines = 1) }
        Text(places.toString(), fontSize = 11.sp, color = c.textSecondary, modifier = Modifier.weight(1f))
    }
}

/**
 * A person's page: its generation, the persons around it, and the lines that mention it, a tractate's at a time once
 * picked, a line tapped read below them (SourcePeek). For a name Sefaria could not tell between persons, those persons.
 */
@Composable
private fun ColumnScope.SagePage(
    sages: SefariaSages,
    id: Int,
    accent: Color,
    onBack: () -> Unit,
    onSage: (Int) -> Unit,
    onOpen: (PeekSource) -> Unit,
) {
    sages.ambiguous[id]?.let { name -> return AmbiguousPage(name, sages, accent, onBack, onSage) }
    val sage = sages.sages[id] ?: return BackTitle("", accent, onBack)
    val app = LocalContext.current.applicationContext as ZayitApplication
    val c = Zayit.colors
    // Its lines read from the file, off the UI thread, then in the library; null while they are read
    val lines by produceState<List<SefariaLine>?>(null, sages, id) {
        value = null
        val found = app.sefariaLines.linesOf(withContext(Dispatchers.IO) { sages.placesOf(id) })
        value = found.values.sortedWith(compareBy({ it.bookId }, { it.lineIndex }))
    }
    var tractate by remember(id) { mutableStateOf<String?>(null) }
    val byBook = remember(lines) { lines.orEmpty().groupBy { it.bookTitle } }
    val shown = remember(lines, tractate) { (tractate?.let(byBook::get) ?: lines.orEmpty()).take(MAX_PLACES) }
    val peek = rememberSourcePeek(id, onOpen)
    val tap = rememberPeekTap(peek)
    val list = remember(id) { LazyListState() }
    // The lines listed are those the arrows go through; the one read kept in view, after the person's and the chips' items
    LaunchedEffect(peek, shown) { peek.list(shown.map { it.peekSource() }) }
    LaunchedEffect(peek.shown) {
        val at = shown.indexOfFirst { it.id == peek.shown?.lineId }
        if (at >= 0) list.revealItem(at + 2)
    }
    BackTitle(sage.name, c.text, onBack)
    SourcePeekArea(peek, Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), state = list, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item { SageAbout(sage, sages, sages.placeCount(id), accent, onSage) }
            val found = lines
            if (found == null) {
                item { Text(SEFARIA_LOADING, fontSize = 12.sp, color = c.textSecondary) }
            } else {
                item {
                    ChipFlow {
                        SefariaChip(SAGE_ALL, found.size, tractate == null, accent) { tractate = null }
                        byBook.entries.sortedByDescending { it.value.size }.take(TRACTATES).forEach { (book, bookLines) ->
                            SefariaChip(book, bookLines.size, tractate == book, accent) { tractate = book }
                        }
                    }
                }
                items(shown, key = { it.id }) { line ->
                    // The name as the line writes it, read from the file off the UI thread
                    val name by produceState(sage.name, line.heRef) {
                        val mentions = withContext(Dispatchers.IO) { sages.at(line.heRef) }
                        value = mentions.firstOrNull { it.sageId == id && it.text.isNotEmpty() }?.text ?: sage.name
                    }
                    SourceRow(line, accent, around = name, selected = line.id == peek.shown?.lineId) { tap(line.peekSource()) }
                }
                item { Text(SAGES_CREDIT, fontSize = 11.sp, color = c.textSecondary) }
            }
        }
    }
}

/** A name Sefaria could not tell between persons: those persons, to pick one. */
@Composable
private fun ColumnScope.AmbiguousPage(
    name: AmbiguousSage,
    sages: SefariaSages,
    accent: Color,
    onBack: () -> Unit,
    onSage: (Int) -> Unit,
) {
    BackTitle(name.name, Zayit.colors.text, onBack)
    Text(SAGE_AMBIGUOUS.format(name.options.size), fontSize = 15.sp, color = Zayit.colors.text)
    ChipFlow {
        name.options.mapNotNull(sages.sages::get).forEach { sage ->
            SefariaChip(sage.name, sages.placeCount(sage.id), false, accent) { onSage(sage.id) }
        }
    }
}

/** What a person's page says of it above its places: its generation and the persons around it. */
@Composable
private fun SageAbout(
    sage: Sage,
    sages: SefariaSages,
    places: Int,
    accent: Color,
    onSage: (Int) -> Unit,
) {
    val c = Zayit.colors
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        generationLabel(sage.generation)?.let { Text(it, fontSize = 13.sp, color = c.textSecondary) }
        PeopleChips(SAGE_TEACHERS, sages.teachers(sage.id), sages, accent, onSage)
        PeopleChips(SAGE_STUDENTS, sages.students(sage.id), sages, accent, onSage)
        PeopleChips(SAGE_FAMILY, sages.family(sage.id), sages, accent, onSage)
        PeopleChips(SAGE_GROUPS, sages.groups(sage.id), sages, accent, onSage)
        Text(SAGE_MENTIONED.format(places), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = c.text)
    }
}

@Composable
private fun PeopleChips(
    title: String,
    people: List<Sage>,
    sages: SefariaSages,
    accent: Color,
    onSage: (Int) -> Unit,
) = ChipSection(title, people.size) {
    people.distinctBy { it.id }.forEach { sage -> SefariaChip(sage.name, sages.placeCount(sage.id), false, accent) { onSage(sage.id) } }
}

private const val MAX_LISTED = 300
private const val MAX_PLACES = 400
private const val TRACTATES = 12

// Desktop's strings (home_widget_name_sages, sefaria_sages_*, sefaria_sage_*)
internal const val SAGES = DesktopStrings.homeWidgetNameSages
private const val SAGES_CREDIT = DesktopStrings.sefariaSagesCredit
private const val SAGES_SEARCH_HINT = DesktopStrings.sefariaSagesSearchHint
private const val SAGES_NONE_FOUND = DesktopStrings.sefariaSagesNoneFound
private const val SAGE_TEACHERS = DesktopStrings.sefariaSageTeachers
private const val SAGE_STUDENTS = DesktopStrings.sefariaSageStudents
private const val SAGE_FAMILY = DesktopStrings.sefariaSageFamily
private const val SAGE_GROUPS = DesktopStrings.sefariaSageGroups
private const val SAGE_MENTIONED = DesktopStrings.sefariaSageMentioned
private const val SAGE_ALL = DesktopStrings.sefariaSageAll
private const val SAGE_AMBIGUOUS = DesktopStrings.sefariaSageAmbiguous
