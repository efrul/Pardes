// Pardes for Android: what its PDF books' screen shows of desktop's find in a PDF book (features/pdf/PdfFind.kt, which
// the build compiles as it is), where desktop's bar is Zayit's FindInPageBar (PdfFindBar.kt) and its results go to its
// find results pane through BookFindHub: the matches counted by the reader's own bar (FindBar) as a book's lines
// (asLines), and listed under it by the screen (PdfFindResults). Its string is desktop's.
package io.github.kdroidfilter.seforimapp.features.pdf

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kdroidfilter.seforimapp.android.ui.onboarding.DesktopStrings
import io.github.kdroidfilter.seforimapp.android.ui.theme.Zayit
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
 * The matches of [find] listed under the bar, each its page and its piece of the page's text, the current one bold, a
 * tap going to it ([onPick]); the book with no text says so, as desktop's bar does.
 */
@Composable
internal fun PdfFindResults(
    find: PdfFind,
    onPick: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = Zayit.colors
    Column(modifier) {
        if (find.done && find.noText) {
            Text(DesktopStrings.pdfFindNoText, Modifier.padding(12.dp), color = c.textSecondary, fontSize = 13.sp)
            return@Column
        }
        LazyColumn(Modifier.fillMaxWidth()) {
            itemsIndexed(find.matches) { index, match ->
                Column(Modifier.fillMaxWidth().clickable { onPick(index) }.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Text(pageLabel(PDF_BOOK_TOC_PAGE, match.page), color = c.textSecondary, fontSize = 12.sp)
                    Text(
                        match.piece,
                        color = c.text,
                        fontSize = 14.sp,
                        fontWeight = if (index == find.current) FontWeight.Bold else FontWeight.Normal,
                        maxLines = 2,
                    )
                }
            }
        }
    }
}
