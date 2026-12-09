package io.github.kdroidfilter.seforimapp.features.biographies

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kdroidfilter.seforimapp.framework.di.LocalAppGraph
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.jewel.foundation.theme.JewelTheme
import org.jetbrains.jewel.ui.component.Text
import seforimapp.seforimapp.generated.resources.Res
import seforimapp.seforimapp.generated.resources.biographies_born
import seforimapp.seforimapp.generated.resources.biographies_buried
import seforimapp.seforimapp.generated.resources.biographies_credit
import seforimapp.seforimapp.generated.resources.biographies_died
import seforimapp.seforimapp.generated.resources.biographies_license
import seforimapp.seforimapp.generated.resources.biographies_mentioned
import seforimapp.seforimapp.generated.resources.biographies_other_names
import seforimapp.seforimapp.generated.resources.biographies_remember
import seforimapp.seforimapp.generated.resources.biographies_roles
import seforimapp.seforimapp.generated.resources.biographies_sources
import seforimapp.seforimapp.generated.resources.biographies_works

// Pardes: the parts of a sage's card of abaye's on its person's page (SagesTool, the user's request of 2026-12-09: a
// person and its card as one, "שלא יהיה שתי כרטיסים"): its era, names, dates and roles, its summary, the places it is
// mentioned in, each a link to its line in the library (MentionRefs, BiographyPlaces), its works (those the library has
// open their book), what to remember of it, and its sources with their credits, which their licences ask to keep, then
// abaye's. A place its summary or what to remember writes is a link too. The persons around it are the page's own,
// which joins Sefaria's to them.

/**
 * A card as its person's page shows it: the card, the cards it is of, and what its texts link to: the places they write
 * ([mentions] its "mentioned in"), found in the library, and its works' books.
 */
@Immutable
internal class BiographyCard(
    val biographies: Biographies,
    val card: Biography,
    val mentions: List<Mention>,
    val summarized: List<Mention>,
    val remembered: List<Mention>,
    val opened: Map<MentionTarget, MentionPlace>,
    val books: Map<String, Long>,
    val style: TextLinkStyles,
)

/** [card] of [biographies] as its page shows it, its places and books read in the library off the UI thread: none until they are. */
@Composable
internal fun rememberBiographyCard(
    biographies: Biographies,
    card: Biography,
    accent: Color,
): BiographyCard {
    val places = LocalAppGraph.current.biographyPlaces
    val mentions = remember(card.id) { card.mentionedIn?.let(MentionRefs::parse).orEmpty() }
    val summarized = remember(card.id) { card.summary?.let(MentionRefs::prose).orEmpty() }
    val remembered = remember(card.id) { card.remember?.let(MentionRefs::prose).orEmpty() }
    val opened by produceState(emptyMap<MentionTarget, MentionPlace>(), card.id) {
        value = places.placesOf((mentions + summarized + remembered).map { it.target })
    }
    val books by produceState(emptyMap<String, Long>(), card.id) {
        value = places.booksOf(card.works.map { it.title }, listOf(card.name) + card.knownAs)
    }
    val style =
        TextLinkStyles(SpanStyle(color = accent), hoveredStyle = SpanStyle(color = accent, textDecoration = TextDecoration.Underline))
    return BiographyCard(biographies, card, mentions, summarized, remembered, opened, books, style)
}

/**
 * The card's head on its page: its era and lands, its other names and [alsoNamed] (as Sefaria names it), its dates and
 * roles; its summary, and the places it is mentioned in, each opening its line ([onOpen]).
 */
internal fun LazyListScope.cardHead(
    shown: BiographyCard,
    alsoNamed: List<String>,
    onOpen: (bookId: Long, lineId: Long?) -> Unit,
) {
    val card = shown.card
    item(key = "card-about") { CardAbout(shown.biographies, card, alsoNamed) }
    card.summary?.let { summary ->
        item(key = "card-summary") { Text(linked(summary, shown.summarized, shown, onOpen), fontSize = 14.sp, lineHeight = 22.sp) }
    }
    card.mentionedIn?.let { text ->
        item(key = "card-mentioned") {
            CardSection(stringResource(Res.string.biographies_mentioned)) {
                Text(linked(text, shown.mentions, shown, onOpen), fontSize = 14.sp, lineHeight = 22.sp)
            }
        }
    }
}

/** How many items [cardHead] puts in the list for [card]: what comes below them is found by its place in it. */
internal fun cardHeadItems(card: Biography): Int = 1 + listOfNotNull(card.summary, card.mentionedIn).size

/** The card's works, those the library has opening their book, and what to remember of it. */
internal fun LazyListScope.cardTail(
    shown: BiographyCard,
    accent: Color,
    onOpen: (bookId: Long, lineId: Long?) -> Unit,
) {
    val card = shown.card
    if (card.works.isNotEmpty()) {
        item(key = "card-works") {
            CardSection(stringResource(Res.string.biographies_works)) {
                Text(workLinks(card.works, shown.books, shown.style) { onOpen(it, null) }, fontSize = 14.sp, lineHeight = 22.sp)
            }
        }
    }
    card.remember?.let { remember -> item(key = "card-remember") { Remember(linked(remember, shown.remembered, shown, onOpen), accent) } }
}

/** How many items [cardTail] puts in the list for [card]. */
internal fun cardTailItems(card: Biography): Int = listOfNotNull(card.works.takeIf { it.isNotEmpty() }, card.remember).size

/** Its sources, each a link to its page, the credit of each source used as its licence asks, then abaye's and his licence. */
internal fun LazyListScope.cardSources(shown: BiographyCard) {
    item(key = "card-sources") {
        val uri = LocalUriHandler.current
        val info = JewelTheme.globalColors.text.info
        val biographies = shown.biographies
        val card = shown.card
        CardSection(stringResource(Res.string.biographies_sources)) {
            Text(sourceLinks(biographies, card, shown.style) { runCatching { uri.openUri(it) } }, fontSize = 12.sp, lineHeight = 18.sp)
            sourceCredits(biographies, card).forEach { credit -> Text(credit, fontSize = 11.sp, lineHeight = 16.sp, color = info) }
            Text(
                stringResource(Res.string.biographies_credit) + " · " + stringResource(Res.string.biographies_license),
                fontSize = 11.sp,
                color = info,
            )
        }
    }
}

// A text of the card, each of its places the library has a link that opens it
private fun linked(
    text: String,
    found: List<Mention>,
    shown: BiographyCard,
    onOpen: (bookId: Long, lineId: Long?) -> Unit,
): AnnotatedString = mentionLinks(text, found, shown.opened, shown.style) { onOpen(it.bookId, it.lineId) }

// Its era and generation and lands, its other names, its birth, death and resting place, and its roles
@Composable
private fun CardAbout(
    biographies: Biographies,
    card: Biography,
    alsoNamed: List<String>,
) {
    val info = JewelTheme.globalColors.text.info
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            listOfNotNull(biographies.eraLabel(card.era), card.generation, card.region.joinToString(", ").ifEmpty { null })
                .joinToString(" · "),
            fontSize = 13.sp,
            color = info,
        )
        val others = (Biographies.values(card.name).second + card.knownAs + alsoNamed).distinct()
        if (others.isNotEmpty()) Text(stringResource(Res.string.biographies_other_names, others.joinToString(" · ")), fontSize = 13.sp)
        card.born?.shown()?.let { Text(stringResource(Res.string.biographies_born, it), fontSize = 13.sp) }
        card.died?.shown()?.let { Text(stringResource(Res.string.biographies_died, it), fontSize = 13.sp) }
        card.buried?.let { Text(stringResource(Res.string.biographies_buried, it), fontSize = 13.sp) }
        if (card.roles.isNotEmpty()) Text(stringResource(Res.string.biographies_roles, card.roles.joinToString(" · ")), fontSize = 13.sp)
    }
}

/** A person without a page of its own, as a pill that opens nothing, dimmer than those that open one. */
@Composable
internal fun NameChip(text: String) {
    Text(
        text,
        fontSize = 13.sp,
        color = JewelTheme.globalColors.text.info,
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

/** A titled part of the card. */
@Composable
internal fun CardSection(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = JewelTheme.globalColors.text.info)
        content()
    }
}
