package io.github.kdroidfilter.seforimapp.android.ui.sefaria

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kdroidfilter.seforimapp.android.ZayitApplication
import io.github.kdroidfilter.seforimapp.android.ui.ToolKind
import io.github.kdroidfilter.seforimapp.android.ui.biographies.NameChip
import io.github.kdroidfilter.seforimapp.android.ui.biographies.cardHead
import io.github.kdroidfilter.seforimapp.android.ui.biographies.cardHeadItems
import io.github.kdroidfilter.seforimapp.android.ui.biographies.cardSources
import io.github.kdroidfilter.seforimapp.android.ui.biographies.cardTail
import io.github.kdroidfilter.seforimapp.android.ui.biographies.cardTailItems
import io.github.kdroidfilter.seforimapp.android.ui.biographies.rememberBiographyCard
import io.github.kdroidfilter.seforimapp.android.ui.home.widgets.HomeWidget
import io.github.kdroidfilter.seforimapp.android.ui.home.widgets.HomeWidgetsState
import io.github.kdroidfilter.seforimapp.android.ui.home.widgets.PanelCard
import io.github.kdroidfilter.seforimapp.android.ui.home.widgets.rememberToolsState
import io.github.kdroidfilter.seforimapp.android.ui.onboarding.DesktopStrings
import io.github.kdroidfilter.seforimapp.android.ui.settings.BiographiesPackHint
import io.github.kdroidfilter.seforimapp.android.ui.settings.SefariaPackHint
import io.github.kdroidfilter.seforimapp.android.ui.theme.Zayit
import io.github.kdroidfilter.seforimapp.android.ui.tools.ToolPage
import io.github.kdroidfilter.seforimapp.android.ui.tools.inToolPanel
import io.github.kdroidfilter.seforimapp.features.biographies.rememberBiographies
import io.github.kdroidfilter.seforimapp.features.bookcontent.ui.components.revealItem
import io.github.kdroidfilter.seforimapp.features.home.widgets.CellSpan
import io.github.kdroidfilter.seforimapp.features.sefaria.AmbiguousSage
import io.github.kdroidfilter.seforimapp.features.sefaria.BackTitle
import io.github.kdroidfilter.seforimapp.features.sefaria.ChipFlow
import io.github.kdroidfilter.seforimapp.features.sefaria.ChipSection
import io.github.kdroidfilter.seforimapp.features.sefaria.PeekSource
import io.github.kdroidfilter.seforimapp.features.sefaria.SEFARIA_LOADING
import io.github.kdroidfilter.seforimapp.features.sefaria.SefariaChip
import io.github.kdroidfilter.seforimapp.features.sefaria.SefariaLine
import io.github.kdroidfilter.seforimapp.features.sefaria.SefariaSages
import io.github.kdroidfilter.seforimapp.features.sefaria.SefariaWindows
import io.github.kdroidfilter.seforimapp.features.sefaria.SourcePeek
import io.github.kdroidfilter.seforimapp.features.sefaria.SourcePeekArea
import io.github.kdroidfilter.seforimapp.features.sefaria.SourceRow
import io.github.kdroidfilter.seforimapp.features.sefaria.generationLabel
import io.github.kdroidfilter.seforimapp.features.sefaria.peekSource
import io.github.kdroidfilter.seforimapp.features.sefaria.rememberPeekTap
import io.github.kdroidfilter.seforimapp.features.sefaria.rememberSefaria
import io.github.kdroidfilter.seforimapp.features.sefaria.rememberSourcePeek
import io.github.kdroidfilter.seforimapp.features.sefaria.sages.Around
import io.github.kdroidfilter.seforimapp.features.sefaria.sages.Neighbour
import io.github.kdroidfilter.seforimapp.features.sefaria.sages.People
import io.github.kdroidfilter.seforimapp.features.sefaria.sages.Person
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// Port of Pardes desktop's features/sefaria/sages/SagesTool.kt (ea683fbc): the persons of the library, each once
// (desktop's People.kt, which Android compiles as it is; the user's request of 2026-12-09, "אני רוצה לאחד לגמרי שלא יהיה
// שתי כרטיסים"): those the Mishnah and the Talmud mention, from Sefaria's data, and the sages of abaye's biographies, from
// the Tanakh's to our time's. An index of them, the most mentioned first, by era, or found by name, and a person's page:
// its card of abaye's (BiographyCard.kt), the persons around it, its card's and Sefaria's as one, and every line that
// mentions it, by tractate, one tapped read below them, a second tap opening it in the reader (SourcePeek). A Home card
// and a tool page, as the dictionary's, the page opened on a person by a name's link in the Talmud
// ([SefariaWindows.openSage]). Drawn for touch (desktop's rows are lit under the pointer); the rows and the page are
// desktop's: the names as the text is, not in the accent, and neither Sefaria's description of a person nor its
// Wikipedia page (desktop's request 104 of its stage 3, and the user's decision of 2026-12-04 that Pardes shows none of
// Sefaria's own words); abaye's credit wherever his cards are, as his licence asks.

/** The persons of the library: a Home card, and the tool page that shows it alone. */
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

/** The card: the persons' index, or a person's page on a trail the way back goes down; [asked] takes the person asked for. */
@Composable
private fun SagesCard(
    state: HomeWidgetsState,
    modifier: Modifier,
    asked: Boolean,
) {
    val app = state.app
    val scope = rememberCoroutineScope()
    // Pardes: Sefaria's data from its file beside the library (SefariaPack) and abaye's cards from theirs
    // (BiographiesPack), the download of each offered while it is missing
    val read = rememberSefaria { it.sages }
    val cards = rememberBiographies()
    var trail by remember { mutableStateOf(emptyList<String>()) }
    if (asked) {
        val wanted by SefariaWindows.sage.collectAsState()
        LaunchedEffect(wanted) {
            trail = listOf(People.keyOf(wanted ?: return@LaunchedEffect))
            SefariaWindows.sage.value = null
        }
    }
    val accent = Zayit.colors.accent
    PanelCard(modifier) {
        if (read == null || cards == null) return@PanelCard CircularProgressIndicator(Modifier.align(Alignment.Center), color = accent)
        val people = remember(read, cards) { People(read.value, cards.value) }
        if (people.sages == null && cards.value == null) return@PanelCard Missing(Modifier.align(Alignment.Center))
        // A line or a book opens in a new tab
        val open: (Long, Long?) -> Unit = { bookId, lineId ->
            scope.launch {
                runCatching { app.libraryStore.repository().getBookCore(bookId) }
                    .getOrNull()
                    ?.let { state.openBook(it, lineId) }
            }
        }
        Column(Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            when (val page = trail.lastOrNull()) {
                null -> PeopleIndex(people, accent) { trail = listOf(it) }
                else -> Page(people, page, accent, onBack = { trail = trail.dropLast(1) }, onPerson = { trail = trail + it }, open)
            }
        }
    }
}

// Neither Sefaria's data nor abaye's cards: the download of each
@Composable
private fun Missing(modifier: Modifier = Modifier) {
    Column(modifier.verticalScroll(rememberScrollState())) {
        SefariaPackHint()
        BiographiesPackHint()
    }
}

/** The persons, the most mentioned first, those of an era picked, or those whose name holds what is typed. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColumnScope.PeopleIndex(
    people: People,
    accent: Color,
    onPerson: (String) -> Unit,
) {
    val c = Zayit.colors
    var query by remember { mutableStateOf("") }
    var era by remember(people) { mutableStateOf<String?>(null) }
    // The title and the credits at its end, on a line of their own when they don't fit
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(SAGES, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = c.text, maxLines = 1)
        Text(credits(people), fontSize = 11.sp, color = c.textSecondary)
    }
    SearchField(query, SAGES_SEARCH_HINT) { query = it }
    if (query.isBlank() && people.eras.isNotEmpty()) {
        ChipFlow {
            SefariaChip(SAGE_ALL, people.persons.size, era == null, accent) { era = null }
            people.eras.forEach { (shown, persons) -> SefariaChip(shown.label, persons.size, era == shown.key, accent) { era = shown.key } }
        }
    }
    val found =
        remember(people, query, era) {
            when {
                query.isNotBlank() -> people.search(query, MAX_LISTED)
                era != null ->
                    people.eras
                        .firstOrNull { it.first.key == era }
                        ?.second
                        .orEmpty()
                else -> people.persons
            }
        }
    LazyColumn(Modifier.fillMaxSize()) {
        missing(people)
        if (found.isEmpty()) {
            item(key = NONE_FOUND) {
                Text(
                    SAGES_NONE_FOUND,
                    fontSize = 13.sp,
                    color = c.textSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillParentMaxWidth().padding(vertical = 24.dp),
                )
            }
        }
        items(found, key = { it.key }) { person -> PersonRow(person, people) { onPerson(person.key) } }
    }
}

// What is missing, at the list's head with its download in place: the pack of Sefaria's that tells which of its persons
// abaye's cards are, the cards, or Sefaria's data
private fun LazyListScope.missing(people: People) {
    when {
        people.waitsForPack -> item(key = MISSING) { SefariaPackHint(text = SAGES_CARDS_WAIT) }
        people.biographies == null -> item(key = MISSING) { BiographiesPackHint() }
        people.sages == null -> item(key = MISSING) { SefariaPackHint(text = SAGES_SEFARIA_NEEDED) }
    }
}

// The credits of what the tool shows: Sefaria's, and abaye's while his cards are shown, as his licence asks
private fun credits(people: People): String =
    listOfNotNull(
        SAGES_CREDIT.takeIf { people.sages != null },
        BIOGRAPHIES_CREDIT.takeIf { people.biographies != null },
    ).joinToString(" · ")

// A person of the index: its name, as the text is, what it is (by its card, its era and generation and its years; by
// Sefaria's, its generation) and how many lines mention it
@Composable
private fun PersonRow(
    person: Person,
    people: People,
    onClick: () -> Unit,
) {
    val c = Zayit.colors
    val card = person.card
    val biographies = people.biographies
    val about =
        if (card != null && biographies != null) {
            listOfNotNull(biographies.eraLabel(card.era), card.generation, card.died?.hebrew ?: card.born?.hebrew).joinToString(" · ")
        } else {
            person.sages.firstNotNullOfOrNull { generationLabel(it.generation) }.orEmpty()
        }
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
        Text(person.name, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = c.text, maxLines = 1)
        Text(
            about,
            fontSize = 11.sp,
            color = c.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (person.places > 0) Text(person.places.toString(), fontSize = 11.sp, color = c.textSecondary, maxLines = 1)
    }
}

/** The page [key] names: a person's, or that of a name Sefaria could not tell between persons. */
@Composable
private fun ColumnScope.Page(
    people: People,
    key: String,
    accent: Color,
    onBack: () -> Unit,
    onPerson: (String) -> Unit,
    onOpen: (bookId: Long, lineId: Long?) -> Unit,
) {
    val ambiguous = People.sageOf(key)?.let { people.sages?.ambiguous?.get(it) }
    val person = people.find(key)
    when {
        ambiguous != null -> AmbiguousPage(ambiguous, people, accent, onBack, onPerson)
        person != null -> PersonPage(people, person, accent, onBack, onPerson, onOpen)
        else -> BackTitle("", accent, onBack)
    }
}

/**
 * A person's page: its card of abaye's (its era, names, dates and roles, its summary and the places it is mentioned in;
 * its generation without one), the persons around it, its card's and Sefaria's as one, its card's works and what to
 * remember of it, the lines Sefaria finds it in, a tractate's at a time once picked, a line tapped read below them
 * (SourcePeek), and its card's sources and credits.
 */
@Composable
private fun ColumnScope.PersonPage(
    people: People,
    person: Person,
    accent: Color,
    onBack: () -> Unit,
    onPerson: (String) -> Unit,
    onOpen: (bookId: Long, lineId: Long?) -> Unit,
) {
    val c = Zayit.colors
    val card = person.card
    val biographies = people.biographies
    val shown = if (card != null && biographies != null) rememberBiographyCard(biographies, card, accent) else null
    val generation = person.sages.firstNotNullOfOrNull { generationLabel(it.generation) }.takeIf { shown == null }
    val around = remember(people, person) { Around.entries.associateWith { people.around(person, it) }.filterValues { it.isNotEmpty() } }
    val places = rememberPlaces(people.sages, person)
    val peek = rememberSourcePeek(person) { onOpen(it.bookId, it.lineId) }
    val tap = rememberPeekTap(peek)
    // The items above the lines: the card's (or the generation), the persons around, then the count and the tractates
    val aboveCard = shown?.let { cardHeadItems(it.card) + cardTailItems(it.card) } ?: listOfNotNull(generation).size
    val above = aboveCard + around.size.coerceAtMost(1) + 2
    // The lines listed are those the arrows go through; the one read kept in view
    LaunchedEffect(peek, places.shown) { peek.list(places.shown.map { it.peekSource() }) }
    LaunchedEffect(peek.shown) {
        val at = places.shown.indexOfFirst { it.id == peek.shown?.lineId }
        if (at >= 0) places.list.revealItem(at + above)
    }
    BackTitle(listOfNotNull(person.name, card?.honorific).joinToString(" "), c.text, onBack)
    SourcePeekArea(peek, Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), state = places.list, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (shown != null) {
                cardHead(shown, people.alsoNamed(person), onOpen)
            } else if (generation != null) {
                item(key = "generation") { Text(generation, fontSize = 13.sp, color = c.textSecondary) }
            }
            if (around.isNotEmpty()) item(key = "around") { PeopleAround(around, accent, onPerson) }
            shown?.let { cardTail(it, accent, onOpen) }
            if (person.sages.isNotEmpty()) places(person, places, accent, peek, tap)
            shown?.let { cardSources(it) }
        }
    }
}

/**
 * The lines Sefaria finds a person in ([lines], null while they are read in the library), the tractate picked of them
 * and those shown, and the page's list.
 */
@Stable
private class Places(
    val sages: SefariaSages?,
) {
    var lines by mutableStateOf<List<SefariaLine>?>(null)
    var tractate by mutableStateOf<String?>(null)
    val list = LazyListState()
    val byBook by derivedStateOf { lines.orEmpty().groupBy { it.bookTitle } }
    val shown by derivedStateOf { (tractate?.let(byBook::get) ?: lines.orEmpty()).take(MAX_PLACES) }
}

// [person]'s lines, read from the file off the UI thread, then in the library: those of each of Sefaria's persons it is
@Composable
private fun rememberPlaces(
    sages: SefariaSages?,
    person: Person,
): Places {
    val app = LocalContext.current.applicationContext as ZayitApplication
    val places = remember(sages, person) { Places(sages) }
    LaunchedEffect(places) {
        val refs = withContext(Dispatchers.IO) { person.sages.flatMap { sages?.placesOf(it.id).orEmpty() } }
        places.lines =
            app.sefariaLines
                .linesOf(refs)
                .values
                .sortedWith(compareBy({ it.bookId }, { it.lineIndex }))
    }
    return places
}

// How many lines mention [person], then once they are read, its tractates, the lines of the one picked (all at first), the
// one read below the list marked, and Sefaria's credit
private fun LazyListScope.places(
    person: Person,
    places: Places,
    accent: Color,
    peek: SourcePeek,
    tap: (PeekSource) -> Unit,
) {
    item(key = "mentioned") {
        Text(SAGE_MENTIONED.format(person.places), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Zayit.colors.text)
    }
    val found = places.lines
    if (found == null) {
        item(key = "loading") { Text(SEFARIA_LOADING, fontSize = 12.sp, color = Zayit.colors.textSecondary) }
        return
    }
    item(key = "tractates") {
        ChipFlow {
            SefariaChip(SAGE_ALL, found.size, places.tractate == null, accent) { places.tractate = null }
            places.byBook.entries.sortedByDescending { it.value.size }.take(TRACTATES).forEach { (book, bookLines) ->
                SefariaChip(book, bookLines.size, places.tractate == book, accent) { places.tractate = book }
            }
        }
    }
    items(places.shown, key = { it.id }) { line ->
        PlaceRow(line, places.sages, person, accent, selected = line.id == peek.shown?.lineId) { tap(line.peekSource()) }
    }
    item(key = "sefaria-credit") { Text(SAGES_CREDIT, fontSize = 11.sp, color = Zayit.colors.textSecondary) }
}

// A line that mentions [person], with its name as the line writes it bold, read from the file off the UI thread
@Composable
private fun PlaceRow(
    line: SefariaLine,
    sages: SefariaSages?,
    person: Person,
    accent: Color,
    selected: Boolean,
    onTap: () -> Unit,
) {
    val name by produceState(person.sages.first().name, line.heRef) {
        val ids = person.sages.mapTo(HashSet()) { it.id }
        val mentions = withContext(Dispatchers.IO) { sages?.at(line.heRef).orEmpty() }
        mentions.firstOrNull { it.sageId in ids && it.text.isNotEmpty() }?.let { value = it.text }
    }
    SourceRow(line, accent, around = name, selected = selected, onOpen = onTap)
}

// The persons around it, its card's and Sefaria's as one: a pill that opens the page of each that has one, its name in
// the text's colour (request 104 of desktop's stage 3), the others as they are named, dimmer
@Composable
private fun PeopleAround(
    around: Map<Around, List<Neighbour>>,
    accent: Color,
    onPerson: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        around.forEach { (kind, neighbours) ->
            ChipSection(kind.title, neighbours.size) {
                neighbours.forEach { neighbour ->
                    val person = neighbour.person
                    if (person == null) {
                        NameChip(neighbour.name)
                    } else {
                        SefariaChip(neighbour.name, person.places.takeIf { it > 0 }, false, accent) { onPerson(person.key) }
                    }
                }
            }
        }
    }
}

// The title of a section of the persons around
private val Around.title: String
    get() =
        when (this) {
            Around.TEACHERS -> SAGE_TEACHERS
            Around.STUDENTS -> SAGE_STUDENTS
            Around.FAMILY -> SAGE_FAMILY
            Around.GROUPS -> SAGE_GROUPS
        }

/** A name Sefaria could not tell between persons: those persons, to pick one. */
@Composable
private fun ColumnScope.AmbiguousPage(
    name: AmbiguousSage,
    people: People,
    accent: Color,
    onBack: () -> Unit,
    onPerson: (String) -> Unit,
) {
    val options = remember(name, people) { name.options.mapNotNull(people::of).distinctBy { it.key } }
    BackTitle(name.name, Zayit.colors.text, onBack)
    Text(SAGE_AMBIGUOUS.format(options.size), fontSize = 15.sp, color = Zayit.colors.text)
    ChipFlow { options.forEach { person -> SefariaChip(person.name, person.places, false, accent) { onPerson(person.key) } } }
}

private const val MAX_LISTED = 300
private const val MAX_PLACES = 400
private const val TRACTATES = 12
private const val MISSING = "missing"
private const val NONE_FOUND = "none-found"

// Desktop's strings (home_widget_name_sages, sefaria_sages_*, sefaria_sage_*, biographies_credit)
internal const val SAGES = DesktopStrings.homeWidgetNameSages
private const val SAGES_CREDIT = DesktopStrings.sefariaSagesCredit
private const val BIOGRAPHIES_CREDIT = DesktopStrings.biographiesCredit
private const val SAGES_SEARCH_HINT = DesktopStrings.sefariaSagesSearchHint
private const val SAGES_NONE_FOUND = DesktopStrings.sefariaSagesNoneFound
private const val SAGES_CARDS_WAIT = DesktopStrings.sefariaSagesCardsWait
private const val SAGES_SEFARIA_NEEDED = DesktopStrings.sefariaSagesSefariaNeeded
private const val SAGE_TEACHERS = DesktopStrings.sefariaSageTeachers
private const val SAGE_STUDENTS = DesktopStrings.sefariaSageStudents
private const val SAGE_FAMILY = DesktopStrings.sefariaSageFamily
private const val SAGE_GROUPS = DesktopStrings.sefariaSageGroups
private const val SAGE_MENTIONED = DesktopStrings.sefariaSageMentioned
private const val SAGE_ALL = DesktopStrings.sefariaSageAll
private const val SAGE_AMBIGUOUS = DesktopStrings.sefariaSageAmbiguous
