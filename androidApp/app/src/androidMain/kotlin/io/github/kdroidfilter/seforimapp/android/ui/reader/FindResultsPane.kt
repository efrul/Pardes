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
import io.github.kdroidfilter.seforimapp.android.ui.onboarding.DesktopStrings
import io.github.kdroidfilter.seforimapp.android.ui.search.SnippetText
import io.github.kdroidfilter.seforimapp.android.ui.theme.Zayit
import io.github.kdroidfilter.seforimapp.core.presentation.text.withBackground
import io.github.kdroidfilter.seforimapp.features.bookcontent.find.FindRow
import io.github.kdroidfilter.seforimapp.features.bookcontent.find.FoundLine
import io.github.kdroidfilter.seforimapp.features.bookcontent.find.entryTitles
import io.github.kdroidfilter.seforimapp.features.bookcontent.find.filterFindRows
import io.github.kdroidfilter.seforimapp.features.bookcontent.find.findRows
import io.github.kdroidfilter.seforimapp.features.bookcontent.find.findSnippet
import io.github.kdroidfilter.seforimapp.features.bookcontent.find.foundLines
import io.github.kdroidfilter.seforimapp.features.bookcontent.find.meaningSnippet
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// Android variant of Pardes desktop's features/bookcontent/find/FindResultsPane.kt (ec08be05, 0e92d00e, 705bc172):
// every match of a book's find in a pane, under the entries of its table of contents, each line with a piece of it
// around its match; on the daf its matches with the comments printed on it, a comment's book named over its piece
// (FindState.onDaf, Pardes desktop 1.0.11). Its lines, its rows, their pieces and places, and the rows its search
// keeps are desktop's (foundLines, findRows, findSnippet, meaningSnippet, entryTitles and filterFindRows, of
// find/FoundLines.kt and find/FindRows.kt, which the build compiles as they are); the pane is drawn for touch: a tap
// goes to a line, as desktop's click (its keys and focus have no touch counterpart), on a tablet beside the text, on a
// phone in the pane under it. A PDF book's find, listed there too on desktop, has its own list under its bar
// (pdf/PdfFind's PdfFindResults).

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
            PaneSearchField(
                typed,
                DesktopStrings.tocSearch,
                onQuery = { search = it },
                onClose = { search = null },
                onEnter = { filtered?.bestMatchId?.let { select(it.toInt()) } },
            )
        }
        // As desktop's PaneSearchLayout: the pane's list while no title is typed, "לא נמצאו כותרות" when none matches
        if (filtered != null && !typed.isNullOrBlank()) {
            if (filtered.matchIds.isEmpty()) {
                Text(DesktopStrings.tocSearchNoResults, color = c.textSecondary, fontSize = 13.sp, modifier = Modifier.padding(16.dp))
            } else {
                LazyColumn(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 6.dp)) {
                    itemsIndexed(filtered.rows) { index, row ->
                        when (row) {
                            is FindRow.Entry -> EntryTitle(row.title, filtered.highlights[index].orEmpty())
                            is FindRow.Found ->
                                FoundLineRow(row.line, find.query, smart, vm.bookId, selected = row.line.lineIndex == current) {
                                    select(row.line.lineIndex)
                                }
                            // A PDF book's matches, which have their own list (PdfFindResults)
                            is FindRow.InPage -> Unit
                        }
                    }
                }
            }
            return@Column
        }
        val count =
            if (smart) {
                DesktopStrings.findResultsByMeaning.format(lines.size)
            } else {
                DesktopStrings.findResultsCount.format(matches.occurrences, lines.size)
            }
        Text(count, color = c.textSecondary, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp))
        LazyColumn(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 6.dp), state = list) {
            itemsIndexed(rows) { _, row ->
                when (row) {
                    is FindRow.Entry -> EntryTitle(row.title)
                    is FindRow.Found ->
                        FoundLineRow(row.line, find.query, smart, vm.bookId, selected = row.line.lineIndex == current) {
                            vm.goToFindLine(row.line.lineIndex)
                        }
                    is FindRow.InPage -> Unit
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

// The pane's title and the find bar's button that shows it, desktop's (the reader's screen, model and find bar name
// them so), and desktop's find_results_none without its "(Ctrl+F)", a key a phone has not
internal const val FIND_RESULTS_PANE = DesktopStrings.findResultsPane
internal const val FIND_RESULTS_TOGGLE = DesktopStrings.findResultsToggle
private const val FIND_RESULTS_NONE = "חיפוש בספר יציג כאן את כל התוצאות, לפי תוכן העניינים."
