package io.github.kdroidfilter.seforimapp.android.ui.biographies

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kdroidfilter.seforimapp.android.ZayitApplication
import io.github.kdroidfilter.seforimapp.android.ui.ToolKind
import io.github.kdroidfilter.seforimapp.android.ui.home.widgets.HomeWidget
import io.github.kdroidfilter.seforimapp.android.ui.home.widgets.HomeWidgetsState
import io.github.kdroidfilter.seforimapp.android.ui.home.widgets.PanelCard
import io.github.kdroidfilter.seforimapp.android.ui.home.widgets.rememberToolsState
import io.github.kdroidfilter.seforimapp.android.ui.onboarding.DesktopStrings
import io.github.kdroidfilter.seforimapp.android.ui.sefaria.SearchField
import io.github.kdroidfilter.seforimapp.android.ui.settings.BiographiesPackHint
import io.github.kdroidfilter.seforimapp.android.ui.theme.Zayit
import io.github.kdroidfilter.seforimapp.android.ui.tools.ToolPage
import io.github.kdroidfilter.seforimapp.android.ui.tools.inToolPanel
import io.github.kdroidfilter.seforimapp.features.biographies.Biographies
import io.github.kdroidfilter.seforimapp.features.biographies.Biography
import io.github.kdroidfilter.seforimapp.features.biographies.Mention
import io.github.kdroidfilter.seforimapp.features.biographies.MentionPlace
import io.github.kdroidfilter.seforimapp.features.biographies.MentionRefs
import io.github.kdroidfilter.seforimapp.features.biographies.MentionTarget
import io.github.kdroidfilter.seforimapp.features.biographies.mentionLinks
import io.github.kdroidfilter.seforimapp.features.biographies.rememberBiographies
import io.github.kdroidfilter.seforimapp.features.biographies.shown
import io.github.kdroidfilter.seforimapp.features.biographies.sourceCredits
import io.github.kdroidfilter.seforimapp.features.biographies.sourceLinks
import io.github.kdroidfilter.seforimapp.features.biographies.workLinks
import io.github.kdroidfilter.seforimapp.features.home.widgets.CellSpan
import io.github.kdroidfilter.seforimapp.features.sefaria.BackTitle
import io.github.kdroidfilter.seforimapp.features.sefaria.ChipFlow
import io.github.kdroidfilter.seforimapp.features.sefaria.ChipSection
import io.github.kdroidfilter.seforimapp.features.sefaria.SefariaChip
import io.github.kdroidfilter.seforimapp.features.sefaria.SefariaHint
import kotlinx.coroutines.launch

// Port of Pardes desktop's features/biographies/BiographiesTool.kt and BiographyCard.kt (763a4ce4): abaye's biographies
// of the sages (desktop's Biographies.kt, which Android compiles as it is), from the Tanakh's to our time's: an index of
// them by era, in their order, or found by name, and a sage's card, where each place it is mentioned opens in the reader
// (MentionRefs, BiographyPlaces), each teacher, student or relative with a card of its own opens it, and each of its works
// the library has opens its book. A Home card and a tool page, as Sefaria's persons' (SagesWidget); his credit on both,
// as his licence asks. Drawn for touch: the rows are lit when pressed, not under a pointer, and a link is its accent alone.

/** abaye's biographies: a Home card, and the tool page that shows it alone. */
internal object BiographiesTool : HomeWidget {
    override val id = "biographies"
    override val title = BIOGRAPHIES
    override val defaultSpan = CellSpan(6, 5)
    override val minSpan = CellSpan(4, 4)
    override val maxSpan = CellSpan(10, 10)
    override val tool = ToolKind.Biographies

    @Composable
    override fun Content(
        state: HomeWidgetsState,
        modifier: Modifier,
    ) = BiographiesCard(state, modifier)
}

/** The biographies' tool page: the card alone. */
@Composable
internal fun BiographiesToolPage(onBack: () -> Unit) {
    val state = rememberToolsState()
    ToolPage(ToolKind.Biographies.title, onBack) {
        if (inToolPanel()) {
            BiographiesCard(state, Modifier.fillMaxSize())
            return@ToolPage
        }
        Box(Modifier.fillMaxSize().padding(10.dp), contentAlignment = Alignment.TopCenter) {
            BiographiesCard(state, Modifier.widthIn(max = 760.dp).fillMaxWidth().fillMaxSize())
        }
    }
}

/** The card: the index, or a sage's card on a trail the way back goes down; their download while they are missing. */
@Composable
private fun BiographiesCard(
    state: HomeWidgetsState,
    modifier: Modifier,
) {
    val read = rememberBiographies()
    var trail by remember { mutableStateOf(emptyList<String>()) }
    val scope = rememberCoroutineScope()
    val accent = Zayit.colors.accent
    PanelCard(modifier) {
        if (read == null) return@PanelCard CircularProgressIndicator(Modifier.align(Alignment.Center), color = accent)
        val loaded = read.value ?: return@PanelCard BiographiesPackHint(Modifier.align(Alignment.Center))
        Column(Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val page = trail.lastOrNull()?.let(loaded.byId::get)
            when {
                page != null ->
                    BiographyPage(loaded, page, accent, onBack = { trail = trail.dropLast(1) }, onPerson = { trail = trail + it }) { place ->
                        // A place or a book opens in a new tab, as a source of Sefaria's persons does
                        scope.launch {
                            runCatching { state.app.libraryStore.repository().getBookCore(place.bookId) }
                                .getOrNull()
                                ?.let { state.openBook(it, place.lineId) }
                        }
                    }
                else -> BiographiesIndex(loaded, accent) { trail = listOf(it) }
            }
        }
    }
}

/** The sages of an era picked (all at first), in their order, or those whose name holds what is typed. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColumnScope.BiographiesIndex(
    biographies: Biographies,
    accent: Color,
    onPerson: (String) -> Unit,
) {
    val c = Zayit.colors
    var query by remember { mutableStateOf("") }
    var era by remember { mutableStateOf<String?>(null) }
    // The title and abaye's credit at its end, on a line of its own when both don't fit
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(BIOGRAPHIES, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = c.text, maxLines = 1)
        Text(CREDIT, fontSize = 11.sp, color = c.textSecondary)
    }
    SearchField(query, SEARCH_HINT) { query = it }
    if (query.isBlank()) {
        ChipFlow {
            SefariaChip(ALL, biographies.bundle.entries.size, era == null, accent) { era = null }
            biographies.eras.forEach { (shown, cards) -> SefariaChip(shown.label, cards.size, era == shown.key, accent) { era = shown.key } }
        }
    }
    val found =
        remember(biographies, query, era) {
            when {
                query.isNotBlank() -> biographies.search(query, MAX_FOUND)
                era != null ->
                    biographies.eras
                        .firstOrNull { it.first.key == era }
                        ?.second
                        .orEmpty()
                else -> biographies.bundle.entries
            }
        }
    if (found.isEmpty()) return SefariaHint(NONE_FOUND)
    LazyColumn(Modifier.fillMaxSize()) {
        items(found, key = { it.id }) { card -> BiographyRow(card, biographies) { onPerson(card.id) } }
    }
}

// A sage of the index: its name, its era and generation, and its years
@Composable
private fun BiographyRow(
    card: Biography,
    biographies: Biographies,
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
        Text(Biographies.values(card.name).first, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = c.text, maxLines = 1)
        Text(
            listOfNotNull(biographies.eraLabel(card.era), card.generation, card.died?.hebrew ?: card.born?.hebrew).joinToString(" · "),
            fontSize = 11.sp,
            color = c.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

/**
 * A sage's card: its era, names, dates and roles, its summary, the places it is mentioned in, each a link to its line in
 * the library, the persons around it (those with a card of their own open it), its works (those the library has open
 * their book), what to remember of it, and its sources with their credits, then abaye's. A place its summary or what to
 * remember writes is a link too.
 */
@Composable
private fun ColumnScope.BiographyPage(
    biographies: Biographies,
    card: Biography,
    accent: Color,
    onBack: () -> Unit,
    onPerson: (String) -> Unit,
    onOpen: (MentionPlace) -> Unit,
) {
    val places = (LocalContext.current.applicationContext as ZayitApplication).biographyPlaces
    val c = Zayit.colors
    val mentions = remember(card.id) { card.mentionedIn?.let(MentionRefs::parse).orEmpty() }
    val summarized = remember(card.id) { card.summary?.let(MentionRefs::prose).orEmpty() }
    val remembered = remember(card.id) { card.remember?.let(MentionRefs::prose).orEmpty() }
    // Where the mentions and the works open, read in the library off the UI thread: none until they are
    val opened by produceState(emptyMap<MentionTarget, MentionPlace>(), card.id) {
        value = places.placesOf((mentions + summarized + remembered).map { it.target })
    }
    val books by produceState(emptyMap<String, Long>(), card.id) {
        value = places.booksOf(card.works.map { it.title }, listOf(card.name) + card.knownAs)
    }
    val link = TextLinkStyles(SpanStyle(color = accent))
    val linked = { text: String, found: List<Mention> -> mentionLinks(text, found, opened, link, onOpen) }
    BackTitle(listOfNotNull(Biographies.values(card.name).first, card.honorific).joinToString(" "), c.text, onBack)
    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { BiographyAbout(biographies, card) }
        card.summary?.let { summary -> item { Text(linked(summary, summarized), fontSize = 15.sp, lineHeight = 23.sp, color = c.text) } }
        card.mentionedIn?.let { text ->
            item { Section(MENTIONED) { Text(linked(text, mentions), fontSize = 15.sp, lineHeight = 23.sp, color = c.text) } }
        }
        item { BiographyPeople(card, biographies, accent, onPerson) }
        if (card.works.isNotEmpty()) {
            item {
                Section(WORKS) {
                    Text(workLinks(card.works, books, link) { onOpen(MentionPlace(it, null)) }, fontSize = 15.sp, lineHeight = 23.sp, color = c.text)
                }
            }
        }
        card.remember?.let { remember -> item { Remember(linked(remember, remembered), accent) } }
        item { BiographySources(biographies, card, link) }
    }
}

// Its era and generation and lands, its other names, its birth, death and resting place, and its roles
@Composable
private fun BiographyAbout(
    biographies: Biographies,
    card: Biography,
) {
    val c = Zayit.colors
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            listOfNotNull(biographies.eraLabel(card.era), card.generation, card.region.joinToString(", ").ifEmpty { null }).joinToString(" · "),
            fontSize = 13.sp,
            color = c.textSecondary,
        )
        val others = Biographies.values(card.name).second + card.knownAs
        val lines =
            listOfNotNull(
                others.takeIf { it.isNotEmpty() }?.let { OTHER_NAMES.format(it.joinToString(" · ")) },
                card.born?.shown()?.let { BORN.format(it) },
                card.died?.shown()?.let { DIED.format(it) },
                card.buried?.let { BURIED.format(it) },
                card.roles.takeIf { it.isNotEmpty() }?.let { ROLES.format(it.joinToString(" · ")) },
            )
        lines.forEach { Text(it, fontSize = 13.sp, color = c.text) }
    }
}

// Its teachers, students and relatives, each with a card of its own a pill that opens it, the others as they are named
@Composable
private fun BiographyPeople(
    card: Biography,
    biographies: Biographies,
    accent: Color,
    onPerson: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(TEACHERS to card.teachers, STUDENTS to card.students, FAMILY to card.family).forEach { (title, people) ->
            ChipSection(title, people.size) {
                people.forEach { person ->
                    val shown = listOfNotNull(person.relation, person.name).joinToString(": ")
                    val ref = person.ref?.takeIf { it in biographies.byId }
                    if (ref != null) SefariaChip(shown, null, true, accent) { onPerson(ref) } else NameChip(shown)
                }
            }
        }
    }
}

// A person without a card of its own, as a pill that opens nothing
@Composable
private fun NameChip(text: String) {
    val c = Zayit.colors
    Text(
        text,
        fontSize = 14.sp,
        color = c.text,
        maxLines = 1,
        modifier =
            Modifier
                .clip(RoundedCornerShape(50))
                .background(c.text.copy(alpha = 0.05f))
                .heightIn(min = 36.dp)
                .padding(horizontal = 12.dp, vertical = 8.dp),
    )
}

// What to remember of it, as abaye's viewer sets it apart
@Composable
private fun Remember(
    text: AnnotatedString,
    accent: Color,
) {
    Text(
        buildAnnotatedString {
            withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = accent)) { append(REMEMBER) }
            append(" ")
            append(text)
        },
        fontSize = 15.sp,
        lineHeight = 23.sp,
        color = Zayit.colors.text,
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(accent.copy(alpha = 0.10f))
                .padding(10.dp),
    )
}

// Its sources, each a link to its page, the credit of each source used as its licence asks, then abaye's and his licence
@Composable
private fun BiographySources(
    biographies: Biographies,
    card: Biography,
    link: TextLinkStyles,
) {
    val uri = LocalUriHandler.current
    val c = Zayit.colors
    Section(SOURCES) {
        Text(sourceLinks(biographies, card, link) { runCatching { uri.openUri(it) } }, fontSize = 13.sp, lineHeight = 19.sp, color = c.text)
        sourceCredits(biographies, card).forEach { credit -> Text(credit, fontSize = 11.sp, lineHeight = 16.sp, color = c.textSecondary) }
        Text("$CREDIT · $LICENSE", fontSize = 11.sp, lineHeight = 16.sp, color = c.textSecondary)
    }
}

// A titled part of the card
@Composable
private fun Section(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Zayit.colors.textSecondary)
        content()
    }
}

private const val MAX_FOUND = 300

// Desktop's strings (home_widget_name_biographies, biographies_*)
internal const val BIOGRAPHIES = DesktopStrings.homeWidgetNameBiographies
private const val CREDIT = DesktopStrings.biographiesCredit
private const val LICENSE = DesktopStrings.biographiesLicense
private const val SEARCH_HINT = DesktopStrings.biographiesSearchHint
private const val NONE_FOUND = DesktopStrings.biographiesNoneFound
private const val ALL = DesktopStrings.biographiesAll
private const val OTHER_NAMES = DesktopStrings.biographiesOtherNames
private const val BORN = DesktopStrings.biographiesBorn
private const val DIED = DesktopStrings.biographiesDied
private const val BURIED = DesktopStrings.biographiesBuried
private const val ROLES = DesktopStrings.biographiesRoles
private const val MENTIONED = DesktopStrings.biographiesMentioned
private const val TEACHERS = DesktopStrings.biographiesTeachers
private const val STUDENTS = DesktopStrings.biographiesStudents
private const val FAMILY = DesktopStrings.biographiesFamily
private const val WORKS = DesktopStrings.biographiesWorks
private const val REMEMBER = DesktopStrings.biographiesRemember
private const val SOURCES = DesktopStrings.biographiesSources
