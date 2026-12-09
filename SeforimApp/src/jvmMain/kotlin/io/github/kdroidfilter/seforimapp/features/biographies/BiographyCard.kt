package io.github.kdroidfilter.seforimapp.features.biographies

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kdroidfilter.seforim.tabs.TabsDestination
import io.github.kdroidfilter.seforimapp.features.sefaria.BackTitle
import io.github.kdroidfilter.seforimapp.features.sefaria.ChipSection
import io.github.kdroidfilter.seforimapp.features.sefaria.SefariaChip
import io.github.kdroidfilter.seforimapp.framework.di.LocalAppGraph
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.jewel.foundation.theme.JewelTheme
import org.jetbrains.jewel.ui.component.Text
import seforimapp.seforimapp.generated.resources.Res
import seforimapp.seforimapp.generated.resources.biographies_born
import seforimapp.seforimapp.generated.resources.biographies_buried
import seforimapp.seforimapp.generated.resources.biographies_credit
import seforimapp.seforimapp.generated.resources.biographies_died
import seforimapp.seforimapp.generated.resources.biographies_family
import seforimapp.seforimapp.generated.resources.biographies_license
import seforimapp.seforimapp.generated.resources.biographies_mentioned
import seforimapp.seforimapp.generated.resources.biographies_other_names
import seforimapp.seforimapp.generated.resources.biographies_remember
import seforimapp.seforimapp.generated.resources.biographies_roles
import seforimapp.seforimapp.generated.resources.biographies_sources
import seforimapp.seforimapp.generated.resources.biographies_students
import seforimapp.seforimapp.generated.resources.biographies_teachers
import seforimapp.seforimapp.generated.resources.biographies_works
import java.util.UUID

/**
 * A sage's card (BiographiesTool): its era, names, dates and roles, its summary, the places it is mentioned in, each a
 * link to its line in the library (MentionRefs, BiographyPlaces), the persons around it (those with a card of their own
 * open it), its works (those the library has open their book), what to remember of it, and its sources with their
 * credits, which their licences ask to keep, then abaye's. A place its summary or what to remember writes is a link too.
 */
@Composable
internal fun ColumnScope.BiographyPage(
    biographies: Biographies,
    card: Biography,
    accent: Color,
    onBack: () -> Unit,
    onPerson: (String) -> Unit,
    onOpen: (TabsDestination) -> Unit,
) {
    val places = LocalAppGraph.current.biographyPlaces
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
    val open = { bookId: Long, lineId: Long? ->
        onOpen(TabsDestination.BookContent(bookId = bookId, tabId = UUID.randomUUID().toString(), lineId = lineId))
    }
    val link =
        TextLinkStyles(SpanStyle(color = accent), hoveredStyle = SpanStyle(color = accent, textDecoration = TextDecoration.Underline))
    val linked = { text: String, found: List<Mention> -> mentionLinks(text, found, opened, link) { open(it.bookId, it.lineId) } }
    BackTitle(
        listOfNotNull(Biographies.values(card.name).first, card.honorific).joinToString(" "),
        JewelTheme.globalColors.text.normal,
        onBack,
    )
    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { BiographyAbout(biographies, card) }
        card.summary?.let { summary -> item { Text(linked(summary, summarized), fontSize = 14.sp, lineHeight = 22.sp) } }
        card.mentionedIn?.let { text ->
            item {
                Section(stringResource(Res.string.biographies_mentioned)) {
                    Text(linked(text, mentions), fontSize = 14.sp, lineHeight = 22.sp)
                }
            }
        }
        item { BiographyPeople(card, biographies, accent, onPerson) }
        if (card.works.isNotEmpty()) {
            item {
                Section(stringResource(Res.string.biographies_works)) {
                    Text(workLinks(card.works, books, link) { open(it, null) }, fontSize = 14.sp, lineHeight = 22.sp)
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
    val info = JewelTheme.globalColors.text.info
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            listOfNotNull(
                biographies.eraLabel(card.era),
                card.generation,
                card.region.joinToString(", ").ifEmpty {
                    null
                },
            ).joinToString(" · "),
            fontSize = 13.sp,
            color = info,
        )
        val others = Biographies.values(card.name).second + card.knownAs
        if (others.isNotEmpty()) Text(stringResource(Res.string.biographies_other_names, others.joinToString(" · ")), fontSize = 13.sp)
        card.born?.shown()?.let { Text(stringResource(Res.string.biographies_born, it), fontSize = 13.sp) }
        card.died?.shown()?.let { Text(stringResource(Res.string.biographies_died, it), fontSize = 13.sp) }
        card.buried?.let { Text(stringResource(Res.string.biographies_buried, it), fontSize = 13.sp) }
        if (card.roles.isNotEmpty()) Text(stringResource(Res.string.biographies_roles, card.roles.joinToString(" · ")), fontSize = 13.sp)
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
        listOf(
            Res.string.biographies_teachers to card.teachers,
            Res.string.biographies_students to card.students,
            Res.string.biographies_family to card.family,
        ).forEach { (title, people) ->
            ChipSection(stringResource(title), people.size) {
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
    Text(
        text,
        fontSize = 13.sp,
        maxLines = 1,
        modifier =
            Modifier
                .clip(RoundedCornerShape(50))
                .background(
                    JewelTheme.globalColors.text.normal
                        .copy(alpha = 0.05f),
                ).padding(horizontal = 10.dp, vertical = 3.dp),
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
            withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = accent)) { append(stringResource(Res.string.biographies_remember)) }
            append(" ")
            append(text)
        },
        fontSize = 14.sp,
        lineHeight = 22.sp,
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
    val info = JewelTheme.globalColors.text.info
    Section(stringResource(Res.string.biographies_sources)) {
        Text(
            buildAnnotatedString {
                card.sources.forEachIndexed { index, source ->
                    if (index > 0) append(" · ")
                    val name = biographies.bundle.credits[source.credit]?.name ?: source.credit
                    val shown = listOfNotNull(name, source.title).joinToString(" - ")
                    withLink(LinkAnnotation.Clickable(source.url, link) { runCatching { uri.openUri(source.url) } }) { append(shown) }
                }
            },
            fontSize = 12.sp,
            lineHeight = 18.sp,
        )
        card.sources
            .map { it.credit }
            .distinct()
            .mapNotNull { biographies.bundle.credits[it] }
            .filter { !it.attribution.isNullOrBlank() }
            .forEach { credit ->
                Text(
                    listOfNotNull(credit.attribution, credit.license).joinToString(" · "),
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                    color = info,
                )
            }
        Text(
            stringResource(Res.string.biographies_credit) + " · " + stringResource(Res.string.biographies_license),
            fontSize = 11.sp,
            color = info,
        )
    }
}

// A titled part of the card
@Composable
private fun Section(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = JewelTheme.globalColors.text.info)
        content()
    }
}

/** A text of a card (its "mentioned in", its summary...), each of its [mentions] the library has ([opened]) a link that opens it. */
internal fun mentionLinks(
    text: String,
    mentions: List<Mention>,
    opened: Map<MentionTarget, MentionPlace>,
    style: TextLinkStyles,
    onOpen: (MentionPlace) -> Unit,
): AnnotatedString =
    buildAnnotatedString {
        var at = 0
        mentions.forEach { mention ->
            val place = opened[mention.target] ?: return@forEach
            append(text.substring(at, mention.start))
            withLink(
                LinkAnnotation.Clickable("mention-${mention.start}", style) {
                    onOpen(place)
                },
            ) { append(text.substring(mention.start, mention.end)) }
            at = mention.end
        }
        append(text.substring(at))
    }

// Its works, one to a line, each the library has ([books]) a link that opens its book, and what each is
private fun workLinks(
    works: List<BiographyWork>,
    books: Map<String, Long>,
    style: TextLinkStyles,
    onOpen: (Long) -> Unit,
): AnnotatedString =
    buildAnnotatedString {
        works.forEachIndexed { index, work ->
            if (index > 0) append("\n")
            val book = books[work.title]
            if (book != null) {
                withLink(LinkAnnotation.Clickable("work-$index", style) { onOpen(book) }) { append(work.title) }
            } else {
                withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(work.title) }
            }
            work.description?.let { append(" – $it") }
        }
    }

// A birth or a death as the card says it: its Hebrew date, its Gregorian one in brackets, then its place
private fun BiographyLife.shown(): String? =
    listOfNotNull(
        listOfNotNull(hebrew, gregorian?.let { if (hebrew != null) "($it)" else it }).joinToString(" ").ifEmpty { null },
        place,
    ).joinToString(", ").ifEmpty { null }
