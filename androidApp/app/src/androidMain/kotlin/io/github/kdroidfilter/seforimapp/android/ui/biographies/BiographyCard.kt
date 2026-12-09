package io.github.kdroidfilter.seforimapp.android.ui.biographies

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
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
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kdroidfilter.seforimapp.android.ZayitApplication
import io.github.kdroidfilter.seforimapp.android.ui.onboarding.DesktopStrings
import io.github.kdroidfilter.seforimapp.android.ui.theme.Zayit
import io.github.kdroidfilter.seforimapp.features.biographies.Biographies
import io.github.kdroidfilter.seforimapp.features.biographies.Biography
import io.github.kdroidfilter.seforimapp.features.biographies.Mention
import io.github.kdroidfilter.seforimapp.features.biographies.MentionPlace
import io.github.kdroidfilter.seforimapp.features.biographies.MentionRefs
import io.github.kdroidfilter.seforimapp.features.biographies.MentionTarget
import io.github.kdroidfilter.seforimapp.features.biographies.mentionLinks
import io.github.kdroidfilter.seforimapp.features.biographies.shown
import io.github.kdroidfilter.seforimapp.features.biographies.sourceCredits
import io.github.kdroidfilter.seforimapp.features.biographies.sourceLinks
import io.github.kdroidfilter.seforimapp.features.biographies.workLinks

// Port of Pardes desktop's features/biographies/BiographyCard.kt (ea683fbc): the parts of a sage's card of abaye's
// (desktop's Biographies.kt, which Android compiles as it is) on its person's page in the persons' tool (SagesWidget;
// desktop's request of 2026-12-09, "אני רוצה לאחד לגמרי שלא יהיה שתי כרטיסים"): its era, names, dates and roles, its
// summary, the places it is mentioned in, each a link to its line in the library (MentionRefs, BiographyPlaces), its
// works (those the library has open their book), what to remember of it, and its sources with their credits, which their
// licences ask to keep, then abaye's. A place its summary or what to remember writes is a link too. The persons around it
// are the page's own, which joins Sefaria's to them. Drawn for touch: a link is its accent alone, with no pointer to
// underline it under.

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
    val link: TextLinkStyles,
)

/** [card] of [biographies] as its page shows it, its places and books read in the library off the UI thread: none until they are. */
@Composable
internal fun rememberBiographyCard(
    biographies: Biographies,
    card: Biography,
    accent: Color,
): BiographyCard {
    val places = (LocalContext.current.applicationContext as ZayitApplication).biographyPlaces
    val mentions = remember(card.id) { card.mentionedIn?.let(MentionRefs::parse).orEmpty() }
    val summarized = remember(card.id) { card.summary?.let(MentionRefs::prose).orEmpty() }
    val remembered = remember(card.id) { card.remember?.let(MentionRefs::prose).orEmpty() }
    val opened by produceState(emptyMap<MentionTarget, MentionPlace>(), card.id) {
        value = places.placesOf((mentions + summarized + remembered).map { it.target })
    }
    val books by produceState(emptyMap<String, Long>(), card.id) {
        value = places.booksOf(card.works.map { it.title }, listOf(card.name) + card.knownAs)
    }
    return BiographyCard(biographies, card, mentions, summarized, remembered, opened, books, TextLinkStyles(SpanStyle(color = accent)))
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
    card.summary?.let { summary -> item(key = "card-summary") { CardText(linked(summary, shown.summarized, shown, onOpen)) } }
    card.mentionedIn?.let { text ->
        item(key = "card-mentioned") { CardSection(MENTIONED) { CardText(linked(text, shown.mentions, shown, onOpen)) } }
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
        item(key = "card-works") { CardSection(WORKS) { CardText(workLinks(card.works, shown.books, shown.link) { onOpen(it, null) }) } }
    }
    card.remember?.let { remember -> item(key = "card-remember") { Remember(linked(remember, shown.remembered, shown, onOpen), accent) } }
}

/** How many items [cardTail] puts in the list for [card]. */
internal fun cardTailItems(card: Biography): Int = listOfNotNull(card.works.takeIf { it.isNotEmpty() }, card.remember).size

/** Its sources, each a link to its page, the credit of each source used as its licence asks, then abaye's and his licence. */
internal fun LazyListScope.cardSources(shown: BiographyCard) {
    item(key = "card-sources") {
        val uri = LocalUriHandler.current
        val c = Zayit.colors
        val biographies = shown.biographies
        val card = shown.card
        CardSection(SOURCES) {
            Text(
                sourceLinks(biographies, card, shown.link) { runCatching { uri.openUri(it) } },
                fontSize = 13.sp,
                lineHeight = 19.sp,
                color = c.text,
            )
            sourceCredits(biographies, card).forEach { credit ->
                Text(credit, fontSize = 11.sp, lineHeight = 16.sp, color = c.textSecondary)
            }
            Text("$CREDIT · $LICENSE", fontSize = 11.sp, lineHeight = 16.sp, color = c.textSecondary)
        }
    }
}

// A text of the card, each of its places the library has a link that opens it
private fun linked(
    text: String,
    found: List<Mention>,
    shown: BiographyCard,
    onOpen: (bookId: Long, lineId: Long?) -> Unit,
): AnnotatedString = mentionLinks(text, found, shown.opened, shown.link) { onOpen(it.bookId, it.lineId) }

// A text of the card at the size the card is read at
@Composable
private fun CardText(text: AnnotatedString) = Text(text, fontSize = 15.sp, lineHeight = 23.sp, color = Zayit.colors.text)

// Its era and generation and lands, its other names, its birth, death and resting place, and its roles
@Composable
private fun CardAbout(
    biographies: Biographies,
    card: Biography,
    alsoNamed: List<String>,
) {
    val c = Zayit.colors
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            listOfNotNull(biographies.eraLabel(card.era), card.generation, card.region.joinToString(", ").ifEmpty { null })
                .joinToString(" · "),
            fontSize = 13.sp,
            color = c.textSecondary,
        )
        val others = (Biographies.values(card.name).second + card.knownAs + alsoNamed).distinct()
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

/** A person without a page of its own, as a pill that opens nothing, dimmer than those that open one. */
@Composable
internal fun NameChip(text: String) {
    val c = Zayit.colors
    Text(
        text,
        fontSize = 14.sp,
        color = c.textSecondary,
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

/** A titled part of the card. */
@Composable
internal fun CardSection(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Zayit.colors.textSecondary)
        content()
    }
}

// Desktop's strings (biographies_*)
private const val CREDIT = DesktopStrings.biographiesCredit
private const val LICENSE = DesktopStrings.biographiesLicense
private const val OTHER_NAMES = DesktopStrings.biographiesOtherNames
private const val BORN = DesktopStrings.biographiesBorn
private const val DIED = DesktopStrings.biographiesDied
private const val BURIED = DesktopStrings.biographiesBuried
private const val ROLES = DesktopStrings.biographiesRoles
private const val MENTIONED = DesktopStrings.biographiesMentioned
private const val WORKS = DesktopStrings.biographiesWorks
private const val REMEMBER = DesktopStrings.biographiesRemember
private const val SOURCES = DesktopStrings.biographiesSources
