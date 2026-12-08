// Pardes for Android: what its PDF books' screen shows of desktop's find in a PDF book (features/pdf/PdfFind.kt, which
// the build compiles as it is), where desktop's bar is Zayit's FindInPageBar (PdfFindBar.kt) and its results go to its
// find results pane through BookFindHub: the matches counted by the reader's own bar (FindBar) as a book's lines
// (asLines), and listed by the screen in a pane (PdfFindResults) as desktop's pane lists them (find/FindResultsPane.kt),
// under the book's bookmarks (pdfFindRows, of find/FindRows.kt, which the build compiles as it is), with the list and
// rows of a book's results (FoundRows, FoundRow). Its strings are desktop's.
package io.github.kdroidfilter.seforimapp.features.pdf

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kdroidfilter.seforimapp.android.ui.onboarding.DesktopStrings
import io.github.kdroidfilter.seforimapp.android.ui.reader.FIND_RESULTS_NONE
import io.github.kdroidfilter.seforimapp.android.ui.reader.FoundRow
import io.github.kdroidfilter.seforimapp.android.ui.reader.FoundRows
import io.github.kdroidfilter.seforimapp.android.ui.reader.TocSearchButton
import io.github.kdroidfilter.seforimapp.android.ui.search.SnippetText
import io.github.kdroidfilter.seforimapp.android.ui.theme.Zayit
import io.github.kdroidfilter.seforimapp.features.bookcontent.find.FindRow
import io.github.kdroidfilter.seforimapp.features.bookcontent.find.PdfFindListing
import io.github.kdroidfilter.seforimapp.features.bookcontent.find.pdfFindRows
import io.github.kdroidfilter.seforimapp.features.bookcontent.usecases.BookFindMatches

/**
 * The matches of this find as the reader's find bar counts a book's ([BookFindMatches]), a page each of its lines,
 * and the current one among them; null before any page was read.
 */
internal fun PdfFind.asLines(): Pair<BookFindMatches, BookFindMatches.Match?>? {
    if (!done && matches.isEmpty()) return null
    val pages = matches.map { it.page }.distinct()
    val counts = pages.map { page -> matches.count { it.page == page } }
    val first = IntArray(pages.size + 1).also { for (i in pages.indices) it[i + 1] = it[i] + counts[i] }
    val lines = BookFindMatches(pages.toIntArray(), pages.map { it.toLong() }.toLongArray(), first)
    val at =
        matches.getOrNull(current)?.let { match ->
            val ordinal = matches.subList(0, current).count { it.page == match.page }
            BookFindMatches.Match(match.page, match.page.toLong(), ordinal, current + 1)
        }
    return lines to at
}

/**
 * The find [pdf] of a PDF book as desktop's pane lists it: "12 תוצאות ב־5 עמודים", then each match under the book's
 * bookmark it comes after ([outline]), or under its page when the book has none ([pdfFindRows]), with the piece of the
 * page around it, the find's words marked; the current match marked and kept in view, a match tapped gone to on its page
 * ([onPick], by its place in the find), and searched by the titles over them as a book's results are. A scan with no
 * text says so, and the pane says what it will show before the find has results. Under [header], the pane's own (its
 * title and the button that hides it), given the button of its search.
 */
@Composable
internal fun PdfFindResults(
    pdf: PdfFindListing?,
    outline: List<PdfOutlineEntry>,
    onPick: (Int) -> Unit,
    modifier: Modifier = Modifier,
    header: @Composable (searchButton: @Composable () -> Unit) -> Unit,
) {
    val c = Zayit.colors
    // The search of the titles over the matches: its bar shown (not null) with what is typed in it, for the pane's life
    var search by remember { mutableStateOf<String?>(null) }
    Column(modifier) {
        val noText = pdf != null && pdf.done && pdf.noText
        header { if (pdf != null && !noText) TocSearchButton(search != null) { search = if (search == null) "" else null } }
        if (pdf == null || noText) {
            val said = if (noText) DesktopStrings.pdfFindNoText else FIND_RESULTS_NONE
            Box(Modifier.padding(16.dp)) { Text(said, color = c.textSecondary, fontSize = 13.sp) }
            return@Column
        }
        val rows = remember(pdf.matches, outline) { pdfFindRows(pdf.matches, outline) { pageLabel(DesktopStrings.pdfBookTocPage, it) } }
        val pages = remember(pdf.matches) { pdf.matches.distinctBy { it.page }.size }
        FoundRows(
            rows = rows,
            count = DesktopStrings.findResultsPagesCount.format(pdf.matches.size, pages),
            current = pdf.current.takeIf { it >= 0 }?.toLong(),
            search = search,
            onSearch = { search = it },
            onSelect = { onPick(it.toInt()) },
        ) { row, selected, onClick ->
            // A book's lines are listed by FindResultsPane
            if (row is FindRow.InPage) {
                FoundRow(selected, onClick) { SnippetText(row.found.piece, findQuery = pdf.query, wide = true, maxLines = 2) }
            }
        }
    }
}
