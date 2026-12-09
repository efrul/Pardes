package io.github.kdroidfilter.seforimapp.features.biographies

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle

// Pardes: a biography card's texts as its card writes them (BiographyCard.kt), apart from its drawing, which Pardes for
// Android draws its own of: the places, works and sources that are links, a birth's or a death's words, and the credits
// its sources' licences ask for.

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

/** Its works, one to a line, each the library has ([books]) a link that opens its book, and what each is. */
internal fun workLinks(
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

/** Its sources, each a link to its page ([onOpen] its address), named by its credit's name and its title. */
internal fun sourceLinks(
    biographies: Biographies,
    card: Biography,
    style: TextLinkStyles,
    onOpen: (String) -> Unit,
): AnnotatedString =
    buildAnnotatedString {
        card.sources.forEachIndexed { index, source ->
            if (index > 0) append(" · ")
            val name = biographies.bundle.credits[source.credit]?.name ?: source.credit
            val shown = listOfNotNull(name, source.title).joinToString(" - ")
            withLink(LinkAnnotation.Clickable(source.url, style) { onOpen(source.url) }) { append(shown) }
        }
    }

/** The credit of each source the card is based on, once, as its licence asks: its words, then its licence. */
internal fun sourceCredits(
    biographies: Biographies,
    card: Biography,
): List<String> =
    card.sources
        .map { it.credit }
        .distinct()
        .mapNotNull { biographies.bundle.credits[it] }
        .filter { !it.attribution.isNullOrBlank() }
        .map { credit -> listOfNotNull(credit.attribution, credit.license).joinToString(" · ") }

/** A birth or a death as the card says it: its Hebrew date, its Gregorian one in brackets, then its place. */
internal fun BiographyLife.shown(): String? =
    listOfNotNull(
        listOfNotNull(hebrew, gregorian?.let { if (hebrew != null) "($it)" else it }).joinToString(" ").ifEmpty { null },
        place,
    ).joinToString(", ").ifEmpty { null }
