package io.github.kdroidfilter.seforimapp.android.ui.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kdroidfilter.seforim.htmlparser.plainTextFromHtml
import io.github.kdroidfilter.seforimapp.android.ZayitApplication
import io.github.kdroidfilter.seforimapp.android.ui.search.SnippetText
import io.github.kdroidfilter.seforimapp.android.ui.theme.Zayit
import io.github.kdroidfilter.seforimapp.core.presentation.text.findAllMatchesNormalized
import io.github.kdroidfilter.seforimapp.core.presentation.text.normalizeQueryForHebrew
import io.github.kdroidfilter.seforimapp.core.presentation.text.withBackground
import io.github.kdroidfilter.seforimapp.features.bookcontent.usecases.TocTextMatch
import io.github.kdroidfilter.seforimapp.features.bookcontent.usecases.matchTocText
import io.github.kdroidfilter.seforimapp.features.bookcontent.usecases.tocQueryTokens
import io.github.kdroidfilter.seforimlibrary.core.models.TocEntry
import io.github.kdroidfilter.seforimlibrary.dao.repository.SeforimRepository
import io.github.kdroidfilter.seforimlibrary.search.SearchEngine
import io.github.kdroidfilter.seforimlibrary.search.SnippetSources
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// Android variant of Pardes desktop's features/bookcontent/find/FindResultsPane.kt and BookFindHub.kt's FoundLine
// (ec08be05, 0e92d00e, 705bc172): every match of a book's find in a pane, under the entries of its table of contents,
// each line with a piece of it around its match; on the daf its matches with the comments printed on it, a comment's
// book named over its piece (FindState.onDaf, Pardes desktop 1.0.11). The rows, the pieces and the places (foundLines,
// findRows, findSnippet, withOwnNumber, pieceAround, meaningSnippet, entryTitles, entryPaths) are desktop's word for
// word; the pane is drawn for touch: a tap goes to a line, as desktop's click (its keys and focus have no touch
// counterpart), on a tablet beside the text, on a phone in the pane under it. A PDF book's find, listed there too on
// desktop, has its own list under its bar (pdf/PdfFind's PdfFindResults).

/** A line of a book's find: its index and id in the book, and how many matches it has (desktop's BookFindHub). */
data class FoundLine(
    val lineIndex: Int,
    val lineId: Long,
    val count: Int,
)

/** The lines of these matches, each once with its count, in reading order. */
fun BookFindMatches.foundLines(): List<FoundLine> {
    var match = nextAfterLine(-1, forward = true) ?: return emptyList()
    val lines = ArrayList<FoundLine>()
    repeat(occurrences) {
        val last = lines.lastOrNull()
        if (last != null && last.lineIndex == match.lineIndex) {
            lines[lines.lastIndex] = last.copy(count = last.count + 1)
        } else {
            lines += FoundLine(match.lineIndex, match.lineId, 1)
        }
        match = next(match, forward = true) ?: return lines
    }
    return lines
}

/**
 * The find of the book's tab ([FindState]) as a list: under each entry of the book's table of contents its lines, each
 * with its text around its first match and how many it has, the current match's line marked and kept in view; a line
 * tapped is gone to in the text ([ReaderViewModel.goToFindLine]). A word on the find while it has no results. Under
 * [header], the pane's own (its title and the button that hides it, as the find bar's does), given the button of its
 * search, which keeps the lines under the entries whose title matches, as the contents' search matches theirs.
 */
@Composable
internal fun FindResultsPane(
    vm: ReaderViewModel,
    state: ReaderUiState,
    modifier: Modifier = Modifier,
    header: @Composable (searchButton: @Composable () -> Unit) -> Unit,
) {
    val c = Zayit.colors
    // Pardes desktop: on the daf, its matches with those of the comments printed on it (FindState.onDaf)
    val find = if (state.dafShown) state.find.onDaf() else state.find
    val matches = find.results?.takeIf { find.resultsQuery == find.query && find.query.trim().length >= 2 }
    // The search of the entries' titles: its bar shown (not null) with what is typed in it, for the pane's life
    var search by remember { mutableStateOf<String?>(null) }
    Column(modifier) {
        header { if (matches != null) TocSearchButton(search != null) { search = if (search == null) "" else null } }
        if (matches == null) {
            Box(Modifier.padding(16.dp)) { Text(FIND_RESULTS_NONE, color = c.textSecondary, fontSize = 13.sp) }
            return@Column
        }
        val app = LocalContext.current.applicationContext as ZayitApplication
        val smart = find.resultsSmart
        val lines = remember(matches) { matches.foundLines() }
        // The book's entries, and those of the other books its matches hold lines of (the daf's commentaries)
        val books = if (state.dafShown) vm.dafBooks() else emptySet()
        val titles by produceState(emptyMap<Long, String>(), vm.bookId, books) {
            value =
                withContext(Dispatchers.IO) {
                    runCatching {
                        val repository = app.libraryStore.repository()
                        (listOf(vm.bookId) + books).fold(emptyMap<Long, String>()) { all, id -> all + entryTitles(repository, id) }
                    }.getOrDefault(emptyMap())
                }
        }
        val rows = remember(lines, titles) { findRows(lines, titles) }
        val current = find.current?.takeIf { it in matches }?.lineIndex
        val list = rememberLazyListState()
        // The current match's line kept in view by the least scroll, as the text goes from match to match
        LaunchedEffect(current, rows) {
            val index = rows.indexOfFirst { it is FindRow.Found && it.line.lineIndex == current }
            if (index < 0) return@LaunchedEffect
            val shown = list.layoutInfo.visibleItemsInfo
            val inView = shown.any { it.index == index } && shown.firstOrNull()?.index != index && shown.lastOrNull()?.index != index
            if (!inView) list.animateScrollToItem((index - 2).coerceAtLeast(0))
        }
        val typed = search
        val filtered = remember(rows, typed) { typed?.let { filterFindRows(rows, it) } }
        // A line chosen in the search: gone to, and the bar hidden, as the contents' search opens its entry and hides
        val select: (Int) -> Unit = { lineIndex ->
            vm.goToFindLine(lineIndex)
            search = null
        }
        if (typed != null) {
            PaneSearchField(typed, TOC_SEARCH, onQuery = { search = it }, onClose = { search = null }, onEnter = { filtered?.bestMatch?.let(select) })
        }
        if (filtered != null && filtered.searched) {
            if (filtered.rows.isEmpty()) {
                Text(TOC_SEARCH_NO_RESULTS, color = c.textSecondary, fontSize = 13.sp, modifier = Modifier.padding(16.dp))
            } else {
                LazyColumn(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 6.dp)) {
                    itemsIndexed(filtered.rows) { index, row ->
                        when (row) {
                            is FindRow.Entry -> EntryTitle(row.title, filtered.highlights[index].orEmpty())
                            is FindRow.Found ->
                                FoundLineRow(row.line, find.query, smart, vm.bookId, selected = row.line.lineIndex == current) {
                                    select(row.line.lineIndex)
                                }
                        }
                    }
                }
            }
            return@Column
        }
        val count = if (smart) FIND_RESULTS_BY_MEANING.format(lines.size) else FIND_RESULTS_COUNT.format(matches.occurrences, lines.size)
        Text(count, color = c.textSecondary, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp))
        LazyColumn(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 6.dp), state = list) {
            itemsIndexed(rows) { _, row ->
                when (row) {
                    is FindRow.Entry -> EntryTitle(row.title)
                    is FindRow.Found ->
                        FoundLineRow(row.line, find.query, smart, vm.bookId, selected = row.line.lineIndex == current) {
                            vm.goToFindLine(row.line.lineIndex)
                        }
                }
            }
        }
    }
}

// An entry of the table of contents over its lines, the parts of its title a search matched ([ranges]) lit
@Composable
private fun EntryTitle(
    title: String,
    ranges: List<IntRange> = emptyList(),
) {
    val c = Zayit.colors
    val text = remember(title, ranges, c.searchHit) { AnnotatedString(title).withBackground(ranges, c.searchHit) }
    Text(text, color = c.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 8.dp, end = 8.dp, top = 10.dp, bottom = 2.dp))
}

/**
 * What the results' search keeps of the pane's rows ([filterFindRows]): the rows under the entries whose title matches,
 * in their order, with the ranges of each entry's title it matched ([highlights], by the entry's place in [rows]), and
 * the line gone to on Enter ([bestMatch]); nothing [searched] while the query has no word.
 */
@Immutable
internal data class FindFilterResult(
    val rows: List<FindRow> = emptyList(),
    val highlights: Map<Int, List<IntRange>> = emptyMap(),
    val bestMatch: Int? = null,
    val searched: Boolean = false,
)

/**
 * The [rows] under the entries whose title matches [query] as the contents' search matches theirs ([matchTocText]:
 * each word of the query the start of a word of the title, nikud, quotes and final letters aside). Enter goes to the
 * first line under the entry with the most whole words matched, as the contents' search opens its entry (desktop's
 * filterFindRows, its matches the lines' indexes).
 */
internal fun filterFindRows(
    rows: List<FindRow>,
    query: String,
): FindFilterResult {
    val tokens = tocQueryTokens(query)
    if (tokens.isEmpty()) return FindFilterResult()
    val kept = ArrayList<FindRow>()
    val highlights = HashMap<Int, List<IntRange>>()
    var entry: TocTextMatch? = null
    var best: Int? = null
    var bestWords = -1
    for (row in rows) {
        val match = entry
        when {
            row is FindRow.Entry ->
                entry =
                    matchTocText(row.title, tokens)?.also {
                        highlights[kept.size] = it.ranges
                        kept += row
                    }
            // A row under an entry that matches
            match != null && row is FindRow.Found -> {
                if (match.exactWords > bestWords) {
                    best = row.line.lineIndex
                    bestWords = match.exactWords
                }
                kept += row
            }
        }
    }
    return FindFilterResult(kept, highlights, best, searched = true)
}

// A line found: its text around its first match, the match marked (the find's words; by meaning, the passage closest in
// meaning, bold, as the search's results show it), and its count
@Composable
private fun FoundLineRow(
    line: FoundLine,
    query: String,
    smart: Boolean,
    bookId: Long,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val c = Zayit.colors
    val app = LocalContext.current.applicationContext as ZayitApplication
    // Read once it is on screen, off the UI thread; with the title of its book when it is another's (a comment of Rashi
    // or Tosafot, found on the daf: Pardes desktop)
    val shown by produceState("" to null as String?, line.lineId, query, smart) {
        value =
            withContext(Dispatchers.Default) {
                runCatching {
                    val repository = app.libraryStore.repository()
                    val found = repository.getLine(line.lineId)
                    val content = found?.content.orEmpty()
                    val engine = if (smart) app.search.engine() else null
                    val snippet =
                        if (engine != null) meaningSnippet(engine, content, query) else findSnippet(plainTextFromHtml(content), query)
                    snippet to found?.bookId?.takeIf { it != bookId }?.let { repository.getBookCore(it)?.title }
                }.onFailure { if (it is CancellationException) throw it }.getOrDefault("" to null)
            }
    }
    val (snippet, source) = shown
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) c.accent.copy(alpha = 0.12f) else c.panel)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Column(Modifier.weight(1f)) {
            if (source != null) Text(source, color = c.textSecondary, fontSize = 11.sp)
            SnippetText(snippet, findQuery = if (smart) "" else query, wide = true, maxLines = 2)
        }
        if (line.count > 1) Text("(${line.count})", color = c.textSecondary, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
    }
}

/** A row of the results pane: an entry of the table of contents, or a line found under it. */
internal sealed interface FindRow {
    data class Entry(
        val title: String,
    ) : FindRow

    data class Found(
        val line: FoundLine,
    ) : FindRow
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
 * A [piece] of [text] cut after the line's own number, the "(יז)" of a verse or a se'if, with it first, as the user
 * asked each result to say its verse with the level above it ("בראשית פרק כ,יז": the entry it comes under says the rest).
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
private val OWN_NUMBER = Regex("""^\s*\([א-ת"'׳״]{1,6}\)""")

/** A piece of [text] around [range], cut at words, with an ellipsis where it is cut. */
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
 * A line's [html] as the search's results show a line found by meaning: a piece around the passage of it closest in
 * meaning to [query] ([SearchEngine.highlights], the rule every view highlights a found line with), bold
 * ([SearchEngine.rangeSnippet]); [findSnippet] of its text when the search highlights nothing in it.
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
 * Each entry of the table of contents [entries] by its place, as the search's results write a line's: the titles from
 * the top entry down to it, joined by commas, the top one left out when it is the book's title [bookTitle] over another
 * (רש"י על בראשית › פרק כ › פסוק יז: "פרק כ, פסוק יז").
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

// Desktop's strings (find_results_pane, find_results_toggle, find_results_none, find_results_count,
// find_results_by_meaning, toc_search_no_results); the none's "(Ctrl+F)" is a key a phone has not
internal const val FIND_RESULTS_PANE = "תוצאות החיפוש בספר"
internal const val FIND_RESULTS_TOGGLE = "כל התוצאות בחלונית"
private const val FIND_RESULTS_NONE = "חיפוש בספר יציג כאן את כל התוצאות, לפי תוכן העניינים."
private const val FIND_RESULTS_COUNT = "%1\$d תוצאות ב־%2\$d שורות"
private const val FIND_RESULTS_BY_MEANING = "%1\$d שורות קרובות במשמעות"
private const val TOC_SEARCH = "חיפוש כותרת"
private const val TOC_SEARCH_NO_RESULTS = "לא נמצאו כותרות"
