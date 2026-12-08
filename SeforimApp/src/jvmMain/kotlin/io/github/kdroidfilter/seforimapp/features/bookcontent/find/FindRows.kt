package io.github.kdroidfilter.seforimapp.features.bookcontent.find

import androidx.compose.runtime.Immutable
import io.github.kdroidfilter.seforim.htmlparser.plainTextFromHtml
import io.github.kdroidfilter.seforimapp.core.presentation.text.findAllMatchesNormalized
import io.github.kdroidfilter.seforimapp.core.presentation.text.normalizeQueryForHebrew
import io.github.kdroidfilter.seforimapp.features.bookcontent.state.PaneSearchResult
import io.github.kdroidfilter.seforimapp.features.bookcontent.usecases.TocTextMatch
import io.github.kdroidfilter.seforimapp.features.bookcontent.usecases.matchTocText
import io.github.kdroidfilter.seforimapp.features.bookcontent.usecases.tocQueryTokens
import io.github.kdroidfilter.seforimapp.features.pdf.PdfOutlineEntry
import io.github.kdroidfilter.seforimlibrary.core.models.TocEntry
import io.github.kdroidfilter.seforimlibrary.dao.repository.SeforimRepository
import io.github.kdroidfilter.seforimlibrary.search.SearchEngine
import io.github.kdroidfilter.seforimlibrary.search.SnippetSources

// The rows of a book's find in its results pane (FindResultsPane.kt) and what the pane's search keeps of them
// (FindResultsSearch.kt), kept apart from those files, which Pardes for Android cannot compile, so that it compiles
// this file as it is: the lines under their entries, each line's piece, the entries' places, and a PDF book's
// matches under its bookmarks.

/** A row of the results pane: an entry of the table of contents, or a line found under it. */
internal sealed interface FindRow {
    data class Entry(
        val title: String,
    ) : FindRow

    data class Found(
        val line: FoundLine,
    ) : FindRow

    /** A match of a PDF book's find: its place in the find's matches, and its page and piece. */
    data class InPage(
        val index: Int,
        val found: PdfFound,
    ) : FindRow
}

/** A match of a PDF book's find: its [page] (from 0), and the [piece] of the page's text around it. */
@Immutable
data class PdfFound(
    val page: Int,
    val piece: String,
)

/**
 * A row's match, by which the results' search goes to it ([FindRowsSearchLayout]): a line's index, or a PDF book's
 * match's place in its find; null for an entry.
 */
internal val FindRow.matchId: Long?
    get() =
        when (this) {
            is FindRow.Entry -> null
            is FindRow.Found -> line.lineIndex.toLong()
            is FindRow.InPage -> index.toLong()
        }

/** The lines found, each under the entry of the table of contents it belongs to ([titles], by line), once a run. */
internal fun findRows(
    lines: List<FoundLine>,
    titles: Map<Long, String>,
): List<FindRow> =
    buildList {
        var last: String? = null
        for (line in lines) {
            val title = titles[line.lineId]
            if (title != null && title != last) add(FindRow.Entry(title))
            last = title ?: last
            add(FindRow.Found(line))
        }
    }

/**
 * A piece of [text] around the first match of [query] ([findAllMatchesNormalized]: nikud and final letters aside),
 * cut at words, with an ellipsis where it is cut; the text's start when nothing matches (a line found by meaning).
 */
internal fun findSnippet(
    text: String,
    query: String,
): String {
    val match = findAllMatchesNormalized(text, normalizeQueryForHebrew(query)).firstOrNull() ?: return cut(text, 0, SNIPPET_SPAN)
    return withOwnNumber(text, pieceAround(text, match))
}

/**
 * Pardes (request 62 of docs/DESKTOP_STAGE3_PLAN.md): a [piece] of [text] cut after the line's own number, the "(יז)"
 * of a verse or a se'if, with it first, as the user asked each result to say its verse with the level above it
 * ("בראשית פרק כ,יז": the entry it comes under says the rest).
 */
internal fun withOwnNumber(
    text: String,
    piece: String,
): String {
    if (!piece.startsWith("…") && !piece.startsWith("...")) return piece
    val number = OWN_NUMBER.find(text)?.value?.trim() ?: return piece
    return "$number $piece"
}

// A line's own number at its start, as the books write it: a few Hebrew letters in parentheses, a geresh or gershayim
private val OWN_NUMBER = Regex("""^\s*\([\u05D0-\u05EA"'\u05F3\u05F4]{1,6}\)""")

/** A piece of [text] around [range], cut at words, with an ellipsis where it is cut: a found line's, or a PDF page's. */
internal fun pieceAround(
    text: String,
    range: IntRange,
): String = cut(text, range.first - SNIPPET_SPAN / 2, range.last + SNIPPET_SPAN / 2)

// [text] from [start] to [end], at the words around them, an ellipsis where it is cut
private fun cut(
    text: String,
    start: Int,
    end: Int,
): String {
    val from = if (start <= 0) 0 else text.lastIndexOf(' ', start).takeIf { it >= 0 }?.plus(1) ?: 0
    val to = if (end >= text.length) text.length else text.indexOf(' ', end).takeIf { it >= 0 } ?: text.length
    val piece = text.substring(from, to.coerceAtLeast(from)).trim()
    return (if (from > 0) "…" else "") + piece + (if (to < text.length) "…" else "")
}

/**
 * A line's [html] as the search's results show a line found by meaning (the user, 2026-11-19: "אין הדגשות במצב
 * סמנטי"): a piece around the passage of it closest in meaning to [query] ([SearchEngine.highlights], the rule every
 * view highlights a found line with), bold ([SearchEngine.rangeSnippet]); [findSnippet] of its text when the search
 * highlights nothing in it.
 */
internal suspend fun meaningSnippet(
    engine: SearchEngine,
    html: String,
    query: String,
): String {
    val text = SnippetSources.clean(html)
    val ranges =
        engine
            .highlights(listOf(text), query)
            .singleOrNull()
            ?.ranges
            .orEmpty()
    return if (ranges.isEmpty()) findSnippet(plainTextFromHtml(html), query) else withOwnNumber(text, engine.rangeSnippet(text, ranges))
}

/**
 * The entry of the table of contents of each line of the book [bookId], as its place reads ([entryPaths]), by the
 * line's id.
 */
internal suspend fun entryTitles(
    repository: SeforimRepository,
    bookId: Long,
): Map<Long, String> {
    val paths = entryPaths(repository.getBookToc(bookId), repository.getBookCore(bookId)?.title)
    return repository
        .getLineTocMappingsForBook(bookId)
        .mapNotNull { mapping ->
            paths[mapping.tocEntryId]?.let { mapping.lineId to it }
        }.toMap()
}

/**
 * Pardes (request 62 of docs/DESKTOP_STAGE3_PLAN.md): each entry of the table of contents [entries] by its place, as
 * the search's results write a line's (GetBreadcrumbPiecesUseCase): the titles from the top entry down to it, joined by
 * commas, the top one left out when it is the book's title [bookTitle] over another (רש"י על בראשית › פרק כ › פסוק יז:
 * "פרק כ, פסוק יז"), as the user asked each result's title with the level above it ("בראשית פרק כ,יז").
 */
internal fun entryPaths(
    entries: List<TocEntry>,
    bookTitle: String?,
): Map<Long, String> {
    val byId = entries.associateBy { it.id }
    return entries.associate { entry ->
        val path = ArrayList<String>()
        var at: TocEntry? = entry
        // Bounded, as the search's breadcrumb is, against an entry that would be its own ancestor
        while (at != null && path.size < MAX_DEPTH) {
            path += at.text
            at = at.parentId?.let(byId::get)
        }
        path.reverse()
        if (path.size > 1 && path.first() == bookTitle) path.removeAt(0)
        entry.id to path.joinToString(", ")
    }
}

// The deepest entry a place is read to
private const val MAX_DEPTH = 64

// The letters a line's piece holds around its match, half on each side
private const val SNIPPET_SPAN = 120

/**
 * A PDF book's [matches], each under the last of its [bookmarks] (read in order, at any depth) whose page is not after
 * the match's, once a run; under its page's title ([pageTitle], from its page from 0) before the first bookmark and in
 * a book with none.
 */
internal fun pdfFindRows(
    matches: List<PdfFound>,
    bookmarks: List<PdfOutlineEntry>,
    pageTitle: (Int) -> String,
): List<FindRow> {
    val marks = buildList { bookmarks.flattenInto(this) }.sortedBy { it.first }
    return buildList {
        var last: String? = null
        matches.forEachIndexed { index, found ->
            val title = marks.lastOrNull { it.first <= found.page }?.second ?: pageTitle(found.page)
            if (title != last) add(FindRow.Entry(title))
            last = title
            add(FindRow.InPage(index, found))
        }
    }
}

// The bookmarks with a page, depth first in reading order, as (page, title)
private fun List<PdfOutlineEntry>.flattenInto(out: MutableList<Pair<Int, String>>) {
    for (entry in this) {
        entry.page?.let { out += it to entry.title }
        entry.children.flattenInto(out)
    }
}

/**
 * What the results' search keeps of the pane's rows ([filterFindRows]): the rows under the entries whose title matches,
 * in their order, with the ranges of each entry's title it matched ([highlights], by the entry's place in [rows]).
 */
@Immutable
internal data class FindFilterResult(
    val rows: List<FindRow> = emptyList(),
    val highlights: Map<Int, List<IntRange>> = emptyMap(),
    override val matchIds: List<Long> = emptyList(),
    override val bestMatchId: Long? = null,
) : PaneSearchResult

/**
 * The [rows] under the entries whose title matches [query] as the contents' search matches theirs ([matchTocText]:
 * each word of the query the start of a word of the title, nikud, quotes and final letters aside). Its matches are the
 * lines (or a PDF book's matches) under them, [FindRow.matchId]; Enter goes to the first under the entry with the most
 * whole words matched, as the contents' search opens its entry.
 */
internal fun filterFindRows(
    rows: List<FindRow>,
    query: String,
): FindFilterResult {
    val tokens = tocQueryTokens(query)
    if (tokens.isEmpty()) return FindFilterResult()
    val kept = ArrayList<FindRow>()
    val highlights = HashMap<Int, List<IntRange>>()
    val ids = ArrayList<Long>()
    var entry: TocTextMatch? = null
    var best: Long? = null
    var bestWords = -1
    for (row in rows) {
        val match = entry
        val id = row.matchId
        when {
            row is FindRow.Entry ->
                entry =
                    matchTocText(row.title, tokens)?.also {
                        highlights[kept.size] = it.ranges
                        kept += row
                    }
            // A row under an entry that matches
            match != null && id != null -> {
                if (match.exactWords > bestWords) {
                    best = id
                    bestWords = match.exactWords
                }
                kept += row
                ids += id
            }
        }
    }
    return FindFilterResult(kept, highlights, ids, best)
}
