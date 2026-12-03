// Android variant of Pardes desktop's SeforimApp/src/jvmMain/.../features/pdf/PdfFind.kt (request 48 of its stage 3),
// same package and names, word for word but for what Android has: a page's characters read by PDFium through the book's
// reader (PdfiumReader.chars) where desktop's come from Nucleus's text layout; the matching the reader's port of
// desktop's (ReaderText.kt), the pieces desktop's own (pieceAround, of find/FindRows.kt, which the build compiles as
// it is); the bar the reader's own (FindBar), its counter fed by the matches as a book's lines (asLines), where
// desktop's is Zayit's FindInPageBar; the results listed by the screen (PdfFindResults) where desktop's go to its find
// results pane through BookFindHub. Its string is desktop's.
package io.github.kdroidfilter.seforimapp.features.pdf

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kdroidfilter.seforimapp.android.ui.theme.Zayit
import io.github.kdroidfilter.seforimapp.core.presentation.text.findAllMatchesNormalized
import io.github.kdroidfilter.seforimapp.core.presentation.text.normalizeQueryForHebrew
import io.github.kdroidfilter.seforimapp.features.bookcontent.find.pieceAround
import io.github.kdroidfilter.seforimapp.features.bookcontent.usecases.BookFindMatches
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * A match of the find in a PDF book: its [page] (from 0), and its boxes there, a box a line it runs over, each a
 * fraction of the page's width and height from its top left (the page drawn at any size marks it at once); the
 * [piece] of the page's text around it, as the results list it.
 */
@Immutable
data class PdfMatch(
    val page: Int,
    val boxes: List<Rect>,
    val piece: String = "",
)

/**
 * A page's characters and their boxes in points from its bottom left, [width] by [height] points: as PDFium reads them
 * ([PdfiumReader.chars]), or as a test writes them.
 */
internal interface PageChars {
    val count: Int
    val width: Float
    val height: Float

    fun codepoint(i: Int): Int

    fun left(i: Int): Float

    fun bottom(i: Int): Float

    fun right(i: Int): Float

    fun top(i: Int): Float
}

/**
 * The matches of [query] in the text of the page [index] ([page]), matched as a book's lines are (nikud and final
 * letters aside, `findAllMatchesNormalized`), each match's characters' boxes joined line by line; when none, the query
 * backwards, for a PDF that keeps its Hebrew from left to right.
 */
internal fun pageMatches(
    page: PageChars,
    index: Int,
    query: String,
): List<PdfMatch> {
    val q = normalizeQueryForHebrew(query)
    if (q.length < MIN_QUERY) return emptyList()
    val (text, chars) = pageText(page)
    return textMatches(text, q).map { match ->
        PdfMatch(index, boxesOf(page, match.range.mapNotNull { chars.getOrNull(it) }), match.piece)
    }
}

// A match's range in its page's text, and its piece of that text, read in its order
private class TextMatch(
    val range: IntRange,
    val piece: String,
)

// The matches of the normalized query [q] in a page's [text]; when none, of [q] backwards, their pieces turned round
private fun textMatches(
    text: String,
    q: String,
): List<TextMatch> {
    val ahead = findAllMatchesNormalized(text, q)
    if (ahead.isNotEmpty()) return ahead.map { TextMatch(it, pieceOf(text, it)) }
    return findAllMatchesNormalized(text, q.reversed()).map { TextMatch(it, pieceOf(text, it).reversed()) }
}

// The page's text around [range], on one line: PDFium parts its lines with line breaks
private fun pieceOf(
    text: String,
    range: IntRange,
): String = pieceAround(text, range).replace(LINE_BREAKS, " ")

private val LINE_BREAKS = Regex("\\s+")

/** The page's characters as a text, and the character of each of its letters (a code point may be two). */
internal fun pageText(page: PageChars): Pair<String, IntArray> {
    val text = StringBuilder()
    val chars = ArrayList<Int>()
    for (i in 0 until page.count) {
        val letters = Character.toChars(page.codepoint(i).takeIf { Character.isValidCodePoint(it) } ?: ' '.code)
        text.append(letters)
        repeat(letters.size) { chars += i }
    }
    return text.toString() to chars.toIntArray()
}

/**
 * The boxes of the characters [chars] of [page], joined a box a line, as fractions of the page from its top left;
 * characters with no box (a line break PDFium adds) left aside.
 */
internal fun boxesOf(
    page: PageChars,
    chars: List<Int>,
): List<Rect> {
    val width = page.width.takeIf { it > 0f } ?: return emptyList()
    val height = page.height.takeIf { it > 0f } ?: return emptyList()
    val lines = ArrayList<Rect>()
    for (i in chars.distinct()) {
        val box =
            Rect(
                left = min(page.left(i), page.right(i)) / width,
                top = (height - max(page.top(i), page.bottom(i))) / height,
                right = max(page.left(i), page.right(i)) / width,
                bottom = (height - min(page.top(i), page.bottom(i))) / height,
            )
        if (box.width <= 0f || box.height <= 0f) continue
        val last = lines.lastOrNull()
        // On the same line: its middle within the last box's height
        if (last != null && abs(box.center.y - last.center.y) < max(last.height, box.height) / 2) {
            lines[lines.lastIndex] =
                Rect(min(last.left, box.left), min(last.top, box.top), max(last.right, box.right), max(last.bottom, box.bottom))
        } else {
            lines += box
        }
    }
    return lines
}

/** The find's shortest query, as a book's. */
private const val MIN_QUERY = 2

/** A box of a match drawn over its page: a fraction of the page from its top left, and whether it is the current one. */
@Immutable
data class PageMark(
    val box: Rect,
    val current: Boolean,
)

/**
 * The find of a PDF book's reader as it goes: its [query], the [matches] found so far, page by page, the [current]
 * one (-1 before Enter), whether every page was read ([done]) and whether the book has no text at all ([noText]: a
 * scan with no text layer). The pages' text is read once a book, the boxes of a page's matches once a query.
 */
@Stable
internal class PdfFind {
    var query by mutableStateOf("")
        private set
    var matches by mutableStateOf<List<PdfMatch>>(emptyList())
        private set
    var current by mutableIntStateOf(-1)
        private set
    var done by mutableStateOf(false)
        private set
    var noText by mutableStateOf(false)
        private set

    // Each page's text and the character of each of its letters, read once
    private val texts = HashMap<Int, Pair<String, IntArray>>()

    /** The marks of each page with matches, the current one marked so. */
    val marks: Map<Int, List<PageMark>>
        get() =
            matches
                .withIndex()
                .groupBy({ it.value.page }) { (index, match) -> match.boxes.map { PageMark(it, index == current) } }
                .mapValues { (_, boxes) -> boxes.flatten() }

    /** Finds [query] in [reader]'s pages, one after the other, the matches told as each page's come. */
    suspend fun run(
        reader: PdfiumReader,
        query: String,
    ) {
        this.query = query
        matches = emptyList()
        current = -1
        done = false
        noText = false
        val q = normalizeQueryForHebrew(query)
        if (q.length < MIN_QUERY) return
        val found = ArrayList<PdfMatch>()
        var letters = 0
        for (page in 0 until reader.pageCount) {
            val (text, chars) = textOf(reader, page) ?: continue
            letters += text.length
            val inPage = matchesIn(reader, page, text to chars, q)
            if (inPage.isNotEmpty()) {
                found += inPage
                matches = found.toList()
            }
        }
        noText = letters == 0
        done = true
    }

    // The page's text and the character of each of its letters, read once; null when it cannot be read
    private suspend fun textOf(
        reader: PdfiumReader,
        page: Int,
    ): Pair<String, IntArray>? = texts[page] ?: reader.chars(page)?.let { pageText(it) }?.also { texts[page] = it }

    // The matches of the normalized query [q] in the page [page], of the [text] read ([pageText]); the boxes from the
    // page's characters again, as only a page with matches keeps them; none when it cannot be read
    private suspend fun matchesIn(
        reader: PdfiumReader,
        page: Int,
        text: Pair<String, IntArray>,
        q: String,
    ): List<PdfMatch> {
        val (content, chars) = text
        val ranges = withContext(Dispatchers.Default) { textMatches(content, q) }
        if (ranges.isEmpty()) return emptyList()
        val layout = reader.chars(page) ?: return emptyList()
        return ranges.map { match -> PdfMatch(page, boxesOf(layout, match.range.mapNotNull { chars.getOrNull(it) }), match.piece) }
    }

    /** The match after the current one, or before it ([forward] false), round the book; null with none. */
    fun step(forward: Boolean): PdfMatch? {
        val all = matches.ifEmpty { return null }
        current = if (current < 0) (if (forward) 0 else all.lastIndex) else (current + if (forward) 1 else -1).mod(all.size)
        return all[current]
    }

    /** The match [index], made the current one, as the results list asks; null when there is none such. */
    fun select(index: Int): PdfMatch? {
        val match = matches.getOrNull(index) ?: return null
        current = index
        return match
    }

    /**
     * Android: the matches as the reader's find bar counts a book's ([BookFindMatches]), a page each of its lines, and
     * the current one among them; null before any page was read.
     */
    fun asLines(): Pair<BookFindMatches, BookFindMatches.Match?>? {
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
}

/**
 * Android: the matches of [find] listed under the bar, each its page and its piece of the page's text, the current one
 * bold, a tap going to it ([onPick]); the book with no text says so, as desktop's bar does.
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
            Text(PDF_FIND_NO_TEXT, Modifier.padding(12.dp), color = c.textSecondary, fontSize = 13.sp)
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

/** Draws a page's find [marks] over what it draws, outside the dark theme's colours (request 42). */
internal fun Modifier.findMarks(marks: List<PageMark>?): Modifier =
    if (marks.isNullOrEmpty()) {
        this
    } else {
        drawWithContent {
            drawContent()
            for (mark in marks) {
                drawRect(
                    color = if (mark.current) CURRENT_MARK else MARK,
                    topLeft = Offset(mark.box.left * size.width, mark.box.top * size.height),
                    size = Size(mark.box.width * size.width, mark.box.height * size.height),
                )
            }
        }
    }

private val MARK = Color(0x66FFD54F)
private val CURRENT_MARK = Color(0x99FF9800)

// Desktop's string (pdf_find_no_text)
internal const val PDF_FIND_NO_TEXT = "אין טקסט בקובץ: זו סריקה בלי שכבת טקסט, ואין בה מה לחפש"
