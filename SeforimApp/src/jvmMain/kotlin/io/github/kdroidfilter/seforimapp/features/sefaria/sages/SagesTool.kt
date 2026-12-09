package io.github.kdroidfilter.seforimapp.features.sefaria.sages

import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kdroidfilter.seforim.tabs.TabsDestination
import io.github.kdroidfilter.seforimapp.features.biographies.BiographiesPackHint
import io.github.kdroidfilter.seforimapp.features.biographies.NameChip
import io.github.kdroidfilter.seforimapp.features.biographies.cardHead
import io.github.kdroidfilter.seforimapp.features.biographies.cardHeadItems
import io.github.kdroidfilter.seforimapp.features.biographies.cardSources
import io.github.kdroidfilter.seforimapp.features.biographies.cardTail
import io.github.kdroidfilter.seforimapp.features.biographies.cardTailItems
import io.github.kdroidfilter.seforimapp.features.biographies.rememberBiographies
import io.github.kdroidfilter.seforimapp.features.biographies.rememberBiographyCard
import io.github.kdroidfilter.seforimapp.features.bookcontent.ui.components.revealItem
import io.github.kdroidfilter.seforimapp.features.home.widgets.CellSpan
import io.github.kdroidfilter.seforimapp.features.home.widgets.DefaultToolWindow
import io.github.kdroidfilter.seforimapp.features.home.widgets.HomeWidget
import io.github.kdroidfilter.seforimapp.features.home.widgets.HomeWidgetsState
import io.github.kdroidfilter.seforimapp.features.home.widgets.HoverBox
import io.github.kdroidfilter.seforimapp.features.home.widgets.PanelCard
import io.github.kdroidfilter.seforimapp.features.home.widgets.WIDGET_LOADING_TAG
import io.github.kdroidfilter.seforimapp.features.home.widgets.rememberAccentColor
import io.github.kdroidfilter.seforimapp.features.sefaria.AmbiguousSage
import io.github.kdroidfilter.seforimapp.features.sefaria.BackTitle
import io.github.kdroidfilter.seforimapp.features.sefaria.ChipFlow
import io.github.kdroidfilter.seforimapp.features.sefaria.ChipSection
import io.github.kdroidfilter.seforimapp.features.sefaria.LocalSefariaWindow
import io.github.kdroidfilter.seforimapp.features.sefaria.PeekSource
import io.github.kdroidfilter.seforimapp.features.sefaria.SefariaChip
import io.github.kdroidfilter.seforimapp.features.sefaria.SefariaLine
import io.github.kdroidfilter.seforimapp.features.sefaria.SefariaSages
import io.github.kdroidfilter.seforimapp.features.sefaria.SourcePeek
import io.github.kdroidfilter.seforimapp.features.sefaria.SourcePeekArea
import io.github.kdroidfilter.seforimapp.features.sefaria.SourceRow
import io.github.kdroidfilter.seforimapp.features.sefaria.generationLabel
import io.github.kdroidfilter.seforimapp.features.sefaria.pack.SefariaPackHint
import io.github.kdroidfilter.seforimapp.features.sefaria.peekSource
import io.github.kdroidfilter.seforimapp.features.sefaria.rememberPeekClick
import io.github.kdroidfilter.seforimapp.features.sefaria.rememberSefaria
import io.github.kdroidfilter.seforimapp.features.sefaria.rememberSourcePeek
import io.github.kdroidfilter.seforimapp.framework.di.LocalAppGraph
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.jewel.foundation.theme.JewelTheme
import org.jetbrains.jewel.ui.component.CircularProgressIndicator
import org.jetbrains.jewel.ui.component.Icon
import org.jetbrains.jewel.ui.component.Text
import org.jetbrains.jewel.ui.component.TextField
import org.jetbrains.jewel.ui.icons.AllIconsKeys
import seforimapp.seforimapp.generated.resources.Res
import seforimapp.seforimapp.generated.resources.biographies_credit
import seforimapp.seforimapp.generated.resources.home_widget_name_sages
import seforimapp.seforimapp.generated.resources.sefaria_loading
import seforimapp.seforimapp.generated.resources.sefaria_sage_all
import seforimapp.seforimapp.generated.resources.sefaria_sage_ambiguous
import seforimapp.seforimapp.generated.resources.sefaria_sage_family
import seforimapp.seforimapp.generated.resources.sefaria_sage_groups
import seforimapp.seforimapp.generated.resources.sefaria_sage_mentioned
import seforimapp.seforimapp.generated.resources.sefaria_sage_students
import seforimapp.seforimapp.generated.resources.sefaria_sage_teachers
import seforimapp.seforimapp.generated.resources.sefaria_sages_cards_wait
import seforimapp.seforimapp.generated.resources.sefaria_sages_credit
import seforimapp.seforimapp.generated.resources.sefaria_sages_none_found
import seforimapp.seforimapp.generated.resources.sefaria_sages_search_hint
import seforimapp.seforimapp.generated.resources.sefaria_sages_sefaria_needed
import java.util.UUID

/**
 * The persons of the library, each once (People.kt; the user's request of 2026-12-09, "אני רוצה לאחד לגמרי שלא יהיה שתי
 * כרטיסים"): those the Mishnah and the Talmud mention, from Sefaria's data, and the sages of abaye's biographies, from the
 * Tanakh's to our time's. An index of them, the most mentioned first, by era, or found by name, and a person's page: its
 * card of abaye's (BiographyCard.kt), the persons around it, its card's and Sefaria's as one, and every line that
 * mentions it, by tractate, each opening in the reader. A Home card and a tool window, as the dictionary's, its window
 * opened on a person by a name's link (SageLinks). The names are drawn as the text is, not in the accent, and Sefaria's
 * description of a person and its Wikipedia page are not shown (request 104 of docs/DESKTOP_STAGE3_PLAN.md, and the
 * user's decision of 2026-12-04); abaye's credit wherever his cards are, as his licence asks.
 */
internal object SagesTool : HomeWidget {
    override val id = "sefaria_sages"
    override val title = Res.string.home_widget_name_sages
    override val defaultSpan = CellSpan(6, 5)
    override val minSpan = CellSpan(4, 4)
    override val maxSpan = CellSpan(10, 10)
    override val toolWindowSize = DpSize(560.dp, 720.dp)
    override val toolWindowMinSize = DpSize(400.dp, 440.dp)
    override val toolSymbol = "person.2"

    @Composable
    override fun ToolWindow(
        state: HomeWidgetsState,
        onClose: () -> Unit,
    ) = CompositionLocalProvider(LocalSefariaWindow provides true) { DefaultToolWindow(this, state, onClose) }

    @Composable
    override fun Content(
        state: HomeWidgetsState,
        modifier: Modifier,
    ) {
        val windows = LocalAppGraph.current.sefariaWindows
        // Pardes: Sefaria's data from its file beside the library (SefariaPack) and abaye's cards from theirs
        // (BiographiesPack), the download of each offered while it is missing
        val read = rememberSefaria { it.sages }
        val cards = rememberBiographies()
        var trail by remember { mutableStateOf(emptyList<String>()) }
        if (LocalSefariaWindow.current) {
            LaunchedEffect(windows.sageAsks) { windows.sage?.let { trail = listOf(People.keyOf(it)) } }
        }
        val accent = rememberAccentColor(JewelTheme.isDark)
        PanelCard(modifier) {
            // Still loading, as the other widgets' loading card: its tag is what the size test waits for
            if (read == null || cards == null) {
                return@PanelCard CircularProgressIndicator(Modifier.align(Alignment.Center).testTag(WIDGET_LOADING_TAG))
            }
            val people = remember(read, cards) { People(read.value, cards.value) }
            if (people.sages == null && cards.value == null) return@PanelCard Missing(Modifier.align(Alignment.Center))
            Column(Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val open = { bookId: Long, lineId: Long? ->
                    state.openTab(TabsDestination.BookContent(bookId = bookId, tabId = UUID.randomUUID().toString(), lineId = lineId))
                }
                when (val page = trail.lastOrNull()) {
                    null -> PeopleIndex(people, accent) { trail = listOf(it) }
                    else -> Page(people, page, accent, onBack = { trail = trail.dropLast(1) }, onPerson = { trail = trail + it }, open)
                }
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
@Composable
private fun ColumnScope.PeopleIndex(
    people: People,
    accent: Color,
    onPerson: (String) -> Unit,
) {
    val query = rememberTextFieldState()
    var era by remember(people) { mutableStateOf<String?>(null) }
    val info = JewelTheme.globalColors.text.info
    // The title, as the widgets' (WidgetTitle), and the credits at its end, on a line of their own when they don't fit
    FlowRow(
        Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(Res.string.home_widget_name_sages), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        Text(credits(people), fontSize = 11.sp, color = info)
    }
    TextField(
        state = query,
        placeholder = { Text(stringResource(Res.string.sefaria_sages_search_hint)) },
        leadingIcon = { Icon(AllIconsKeys.Actions.Find, null, Modifier.padding(end = 6.dp)) },
        textStyle = TextStyle(fontSize = 14.sp),
        modifier = Modifier.fillMaxWidth(),
    )
    val typed = query.text.toString()
    if (typed.isBlank() && people.eras.isNotEmpty()) {
        ChipFlow {
            SefariaChip(stringResource(Res.string.sefaria_sage_all), people.persons.size, era == null, accent) { era = null }
            people.eras.forEach { (shown, persons) -> SefariaChip(shown.label, persons.size, era == shown.key, accent) { era = shown.key } }
        }
    }
    val found =
        remember(people, typed, era) {
            when {
                typed.isNotBlank() -> people.search(typed, MAX_LISTED)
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
                    stringResource(Res.string.sefaria_sages_none_found),
                    fontSize = 13.sp,
                    color = info,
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
        people.waitsForPack -> item(key = MISSING) { SefariaPackHint(text = stringResource(Res.string.sefaria_sages_cards_wait)) }
        people.biographies == null -> item(key = MISSING) { BiographiesPackHint() }
        people.sages == null -> item(key = MISSING) { SefariaPackHint(text = stringResource(Res.string.sefaria_sages_sefaria_needed)) }
    }
}

// The credits of what the tool shows: Sefaria's, and abaye's while his cards are shown, as his licence asks
@Composable
private fun credits(people: People): String =
    listOfNotNull(
        stringResource(Res.string.sefaria_sages_credit).takeIf { people.sages != null },
        stringResource(Res.string.biographies_credit).takeIf { people.biographies != null },
    ).joinToString(" · ")

// A person of the index: its name, underlined under the pointer as a name's link in the text, what it is (by its card,
// its era and generation and its years; by Sefaria's, its generation) and how many lines mention it
@Composable
private fun PersonRow(
    person: Person,
    people: People,
    onClick: () -> Unit,
) {
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    val info = JewelTheme.globalColors.text.info
    val card = person.card
    val biographies = people.biographies
    val about =
        if (card != null && biographies != null) {
            listOfNotNull(biographies.eraLabel(card.era), card.generation, card.died?.hebrew ?: card.born?.hebrew).joinToString(" · ")
        } else {
            person.sages.firstNotNullOfOrNull { generationLabel(it.generation) }.orEmpty()
        }
    HoverBox(onClick = onClick, modifier = Modifier.fillMaxWidth().hoverable(hover)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                person.name,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                textDecoration = if (hovered) TextDecoration.Underline else null,
            )
            Text(about, fontSize = 11.sp, color = info, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            if (person.places > 0) Text(person.places.toString(), fontSize = 11.sp, color = info, maxLines = 1)
        }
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
 * remember of it, the lines Sefaria finds it in, a tractate's at a time once picked, a line clicked read below them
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
    val card = person.card
    val biographies = people.biographies
    val shown = if (card != null && biographies != null) rememberBiographyCard(biographies, card, accent) else null
    val generation = person.sages.firstNotNullOfOrNull { generationLabel(it.generation) }.takeIf { shown == null }
    val around = remember(people, person) { Around.entries.associateWith { people.around(person, it) }.filterValues { it.isNotEmpty() } }
    val places = rememberPlaces(people.sages, person)
    val peek = rememberSourcePeek(person) { onOpen(it.bookId, it.lineId) }
    val click = rememberPeekClick(peek)
    // The items above the lines: the card's (or the generation), the persons around, then the count and the tractates
    val aboveCard = shown?.let { cardHeadItems(it.card) + cardTailItems(it.card) } ?: listOfNotNull(generation).size
    val above = aboveCard + around.size.coerceAtMost(1) + 2
    // The lines listed are those the arrows go through; the one read kept in view
    LaunchedEffect(peek, places.shown) { peek.list(places.shown.map { it.peekSource() }) }
    LaunchedEffect(peek.shown) {
        val at = places.shown.indexOfFirst { it.id == peek.shown?.lineId }
        if (at >= 0) places.list.revealItem(at + above)
    }
    BackTitle(listOfNotNull(person.name, card?.honorific).joinToString(" "), JewelTheme.globalColors.text.normal, onBack)
    SourcePeekArea(peek, Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), state = places.list, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (shown != null) {
                cardHead(shown, people.alsoNamed(person), onOpen)
            } else if (generation != null) {
                item(key = "generation") { Text(generation, fontSize = 13.sp, color = JewelTheme.globalColors.text.info) }
            }
            if (around.isNotEmpty()) item(key = "around") { PeopleAround(around, accent, onPerson) }
            shown?.let { cardTail(it, accent, onOpen) }
            if (person.sages.isNotEmpty()) places(person, places, accent, peek, click)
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
    val graph = LocalAppGraph.current
    val places = remember(sages, person) { Places(sages) }
    LaunchedEffect(places) {
        val refs = withContext(Dispatchers.IO) { person.sages.flatMap { sages?.placesOf(it.id).orEmpty() } }
        places.lines =
            graph.sefariaLines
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
    click: (PeekSource) -> Unit,
) {
    item(key = "mentioned") {
        Text(stringResource(Res.string.sefaria_sage_mentioned, person.places), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
    val found = places.lines
    if (found == null) {
        item(key = "loading") {
            Text(stringResource(Res.string.sefaria_loading), fontSize = 12.sp, color = JewelTheme.globalColors.text.info)
        }
        return
    }
    item(key = "tractates") {
        ChipFlow {
            SefariaChip(stringResource(Res.string.sefaria_sage_all), found.size, places.tractate == null, accent) { places.tractate = null }
            places.byBook.entries.sortedByDescending { it.value.size }.take(TRACTATES).forEach { (book, bookLines) ->
                SefariaChip(book, bookLines.size, places.tractate == book, accent) { places.tractate = book }
            }
        }
    }
    items(places.shown, key = { it.id }) { line ->
        PlaceRow(line, places.sages, person, accent, selected = line.id == peek.shown?.lineId) { click(line.peekSource()) }
    }
    item(key = "sefaria-credit") {
        Text(stringResource(Res.string.sefaria_sages_credit), fontSize = 11.sp, color = JewelTheme.globalColors.text.info)
    }
}

// A line that mentions [person], with its name as the line writes it bold, read from the file off the UI thread
@Composable
private fun PlaceRow(
    line: SefariaLine,
    sages: SefariaSages?,
    person: Person,
    accent: Color,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val name by produceState(person.sages.first().name, line.heRef) {
        val ids = person.sages.mapTo(HashSet()) { it.id }
        val mentions = withContext(Dispatchers.IO) { sages?.at(line.heRef).orEmpty() }
        mentions.firstOrNull { it.sageId in ids && it.text.isNotEmpty() }?.let { value = it.text }
    }
    SourceRow(line, accent, around = name, selected = selected, onOpen = onClick)
}

// The persons around it, its card's and Sefaria's as one: a pill that opens the page of each that has one, its name in
// the text's colour (request 104 of stage 3), the others as they are named, dimmer
@Composable
private fun PeopleAround(
    around: Map<Around, List<Neighbour>>,
    accent: Color,
    onPerson: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        around.forEach { (kind, neighbours) ->
            ChipSection(stringResource(kind.title), neighbours.size) {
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
private val Around.title: StringResource
    get() =
        when (this) {
            Around.TEACHERS -> Res.string.sefaria_sage_teachers
            Around.STUDENTS -> Res.string.sefaria_sage_students
            Around.FAMILY -> Res.string.sefaria_sage_family
            Around.GROUPS -> Res.string.sefaria_sage_groups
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
    BackTitle(name.name, JewelTheme.globalColors.text.normal, onBack)
    Text(stringResource(Res.string.sefaria_sage_ambiguous, options.size), fontSize = 14.sp)
    ChipFlow { options.forEach { person -> SefariaChip(person.name, person.places, false, accent) { onPerson(person.key) } } }
}

private const val MAX_LISTED = 300
private const val MAX_PLACES = 400
private const val TRACTATES = 12
private const val MISSING = "missing"
private const val NONE_FOUND = "none-found"
