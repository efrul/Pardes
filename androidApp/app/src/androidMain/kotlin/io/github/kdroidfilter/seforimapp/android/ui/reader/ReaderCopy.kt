package io.github.kdroidfilter.seforimapp.android.ui.reader

import io.github.kdroidfilter.seforimapp.core.presentation.text.DiacriticsMode
import io.github.kdroidfilter.seforimapp.core.presentation.text.stripNikudTeamimWithMap
import io.github.kdroidfilter.seforimapp.features.bookcontent.ui.panels.bookcontent.views.LocatedRange
import io.github.kdroidfilter.seforimlibrary.core.models.Book
import io.github.kdroidfilter.seforimlibrary.core.models.Line
import io.github.kdroidfilter.seforimlibrary.core.text.HebrewTextUtils
import io.github.kdroidfilter.seforimlibrary.dao.repository.SeforimRepository
import org.jsoup.Jsoup
import java.net.URLEncoder

// Ports of desktop 0.6.10 core/CopyWithSource.kt, core/BookErrorReport.kt and core/annotations/HighlightSelectionResolver.kt.

private val WHITESPACE_REGEX = Regex("\\s+")
private const val MIN_EDGE_OVERLAP = 8

// Title of the Talmud root category: its citations drop the in-page line ("סוכה ב., ב" → "סוכה ב.").
private const val TALMUD_ROOT_TITLE = "תלמוד"

private fun normalizeForMatch(text: String): String = HebrewTextUtils.removeAllDiacritics(text).replace(WHITESPACE_REGEX, " ").trim()

private fun stripHtmlToPlainText(html: String): String = normalizeForMatch(Jsoup.parse(html).text())

/**
 * The first and last of [lines] a free-form [selectedText] overlaps, edges partially (desktop resolveLineRangeFromSelection).
 * Looked for from each end of the lines in order, which gives the same pair as testing them all: a selection the edge
 * scroll drew out spans thousands of lines, each test scans the whole selection, and the ends are found at once.
 */
fun resolveLineRangeFromSelection(selectedText: String, lines: List<Line>): Pair<Line, Line>? {
    val cleaned = normalizeForMatch(selectedText)
    if (cleaned.isEmpty() || lines.isEmpty()) return null
    fun matches(line: Line): Boolean {
        val plain = stripHtmlToPlainText(line.content)
        return plain.isNotEmpty() && (
            cleaned.contains(plain) || plain.contains(cleaned) ||
                (plain.length >= MIN_EDGE_OVERLAP && cleaned.endsWith(plain.take(MIN_EDGE_OVERLAP))) ||
                (plain.length >= MIN_EDGE_OVERLAP && cleaned.startsWith(plain.takeLast(MIN_EDGE_OVERLAP)))
            )
    }
    val sorted = lines.sortedBy { it.lineIndex }
    val first = sorted.firstOrNull(::matches) ?: return null
    return first to (sorted.lastOrNull(::matches) ?: first)
}

/** "בראשית א, ב – בראשית א, ה", "ברכות ב." (desktop formatHebrewSourceReference). */
fun formatHebrewSourceReference(book: Book, rootTitle: String?, firstLine: Line, lastLine: Line): String {
    val bookRef = book.heRef?.takeIf { it.isNotBlank() } ?: book.title
    val isTalmud = rootTitle == TALMUD_ROOT_TITLE
    val prefixes = listOfNotNull(book.heRef, book.title).filter { it.isNotBlank() }.distinct()

    fun fullRefFor(heRef: String?): String? {
        if (heRef.isNullOrBlank()) return null
        val base = if (prefixes.any { heRef.startsWith(it) }) heRef else "$bookRef $heRef"
        // A ref whose first segment is a daf is cited by its daf alone, a commentary's too, whose marker has two segments
        // ("רש"י על בבא בתרא ב., א, א": the Gemara's segment, the comment; Pardes desktop 14973fee)
        val trimmed =
            if (isTalmud) {
                base.substringBefore(',').trim().takeIf { it.endsWith('.') || it.endsWith(':') }
                    ?: base.substringBeforeLast(',').trim()
            } else {
                base.trim()
            }
        return trimmed.replace(WHITESPACE_REGEX, " ").ifEmpty { null }
    }

    val first = fullRefFor(firstLine.heRef)
    val last = fullRefFor(lastLine.heRef)
    return when {
        first == null && last == null -> bookRef
        first == null -> last!!
        last == null || first == last -> first
        else -> "$first – $last"
    }
}

/**
 * "$text\n\n(<reference>)" (desktop buildCopyWithSourcePayload), the text cut of the spaces at its ends, which a
 * selection begun at a word's gap takes (Pardes desktop 221cc696).
 */
fun buildCopyWithSourcePayload(selectedText: String, book: Book, rootTitle: String?, loadedLines: List<Line>, lineRange: Pair<Line, Line>? = null): String {
    val range = lineRange ?: resolveLineRangeFromSelection(selectedText, loadedLines)
    val reference = range?.let { formatHebrewSourceReference(book, rootTitle, it.first, it.second) } ?: book.heRef?.takeIf { it.isNotBlank() } ?: book.title
    return "${selectedText.trim()}\n\n($reference)"
}

// Port of Pardes desktop's core/CommentarySource.kt (14973fee, request 40 of docs/DESKTOP_STAGE2.md): "העתק עם מקור" of a
// selection made in a commentary or targum cites the commentary itself, its own book and lines ("רשב״א על בבא בתרא
// ב."), not the book open in the tab. Here a pane's column is its links (book and line of each commentary) with their
// texts, as the pane shows them. The daf view's selection cites the lines it locates itself (locatedLinesOf).

/** A commentary of a pane's column: its book and line, and its text as the pane shows it (HTML). */
class CommentaryLineRef(val bookId: Long, val lineId: Long, val content: String)

// The least a selection must share with a commentary it begins or ends in, as Zayit's match of a book's lines
private const val MIN_OVERLAP = 8

// Deeper than any category tree of the library (as the reader's own walk up, ReaderViewModel)
private const val MAX_DEPTH = 64

/**
 * The first and last commentaries of [column] that [selectedText] covers; null when none (desktop commentaryRangeOf).
 * A commentary is covered when one text holds the other, or the selection starts with the commentary's end or ends with
 * its start: a selection begun or ended inside a commentary, wherever in it.
 */
fun commentaryRangeOf(selectedText: String, column: List<CommentaryLineRef>): Pair<CommentaryLineRef, CommentaryLineRef>? {
    val selection = normalizeForMatch(selectedText)
    if (column.isEmpty() || selection.isEmpty()) return null
    val covered = column.filter { overlaps(stripHtmlToPlainText(it.content), selection) }
    return covered.firstOrNull()?.let { it to covered.last() }
}

/**
 * Whether [line] and [selection] share text: one holds the other, or one's end is the other's start, over
 * [MIN_OVERLAP] letters at least (desktop's, as it is).
 */
private fun overlaps(line: String, selection: String): Boolean {
    if (line.isEmpty()) return false
    if (selection.contains(line) || line.contains(selection)) return true
    if (line.length < MIN_OVERLAP || selection.length < MIN_OVERLAP) return false
    // Begun inside the line: the line's end, from an occurrence of the selection's first letters, is its start
    val head = selection.take(MIN_OVERLAP)
    var at = line.indexOf(head)
    while (at >= 0) {
        if (selection.regionMatches(0, line, at, line.length - at)) return true
        at = line.indexOf(head, at + 1)
    }
    // Ended inside the line: the line's start, up to an occurrence of the selection's last letters, is its end
    val tail = selection.takeLast(MIN_OVERLAP)
    at = line.indexOf(tail)
    while (at >= 0) {
        val end = at + MIN_OVERLAP
        if (end <= selection.length && selection.regionMatches(selection.length - end, line, 0, end)) return true
        at = line.indexOf(tail, at + 1)
    }
    return false
}

/**
 * [selectedText] with the source of the commentaries of [column] it covers, read from the library: their book's
 * reference and their lines' (desktop commentaryCopyWithSource). Across the commentaries of two books, the first one's.
 * Null when the selection is not among them, or their book is not found.
 */
suspend fun commentaryCopyWithSource(selectedText: String, column: List<CommentaryLineRef>, repository: SeforimRepository): String? {
    val (first, last) = commentaryRangeOf(selectedText, column) ?: return null
    val firstLine = repository.getLine(first.lineId) ?: return null
    val lastLine = last.takeIf { it.bookId == first.bookId }?.let { repository.getLine(it.lineId) } ?: firstLine
    return copyWithSourceOf(selectedText, firstLine to lastLine, repository)
}

/**
 * The first and last lines, in their book's order, of the library lines [ranges] locate in the first one's book (the
 * daf view's selection: the Gemara's, Rashi's or Tosafot's); null when none is found (desktop's locatedLinesOf).
 */
suspend fun locatedLinesOf(ranges: List<LocatedRange>, repository: SeforimRepository): Pair<Line, Line>? {
    val bookId = ranges.firstOrNull()?.bookId ?: return null
    val lines =
        ranges
            .filter { it.bookId == bookId }
            .map { it.lineId }
            .distinct()
            .mapNotNull { repository.getLine(it) }
    val first = lines.minByOrNull { it.lineIndex } ?: return null
    return first to lines.maxBy { it.lineIndex }
}

/**
 * [selectedText] with the source of the lines [range], first to last, in their own book: its reference and theirs, as
 * the copy with source cites a book's lines (desktop's copyWithSourceOf). Null when their book is not found.
 */
suspend fun copyWithSourceOf(selectedText: String, range: Pair<Line, Line>, repository: SeforimRepository): String? {
    val book = repository.getBookCore(range.first.bookId) ?: return null
    // Its root category's title, for the Talmud's citation by daf (desktop's CatalogCache.getRootForBook)
    var category = repository.getCategory(book.categoryId)
    var depth = 0
    while (depth++ < MAX_DEPTH) {
        val parent = category?.parentId?.takeIf { it != 0L } ?: break
        category = repository.getCategory(parent)
    }
    return "${selectedText.trim()}\n\n(${formatHebrewSourceReference(book, category?.title, range.first, range.second)})"
}

private const val SEFARIA_SOURCE = "Sefaria"
private const val SEFARIA_CORRECTIONS_EMAIL = "corrections@sefaria.org"
private const val OTZARIA_CORRECTIONS_EMAIL = "otzaria.200@gmail.com"
private const val MAX_QUOTED_CHARS = 400

/**
 * The mailto reporting an error in [book] at [lines] (desktop bookErrorReportMailto): Sefaria's books go to Sefaria
 * with a pre-filled message, every other one came through Otzaria and goes to its team.
 */
suspend fun bookErrorReportMailto(repository: SeforimRepository, book: Book, rootTitle: String?, lines: Pair<Line, Line>?, selectedText: String): String {
    val reference = lines?.let { formatHebrewSourceReference(book, rootTitle, it.first, it.second) } ?: book.heRef?.takeIf { it.isNotBlank() } ?: book.title
    if (repository.getSourceById(book.sourceId)?.name != SEFARIA_SOURCE) {
        return mailto(OTZARIA_CORRECTIONS_EMAIL, "טעות ב$reference", body = null)
    }
    val quoted = selectedText.trim().ifEmpty { lines?.first?.let { Jsoup.parse(it.content).text() }.orEmpty() }
    val versions = repository.getBookEditions(book.id).map { it.title }.distinct()
    return mailto(SEFARIA_CORRECTIONS_EMAIL, "טעות ב$reference", sefariaReportBody(reference, versions, quoted))
}

internal fun sefariaReportBody(reference: String, versions: List<String>, quoted: String): String = buildString {
    appendLine("שלום לצוות ספריא,")
    appendLine()
    appendLine("מצאתי טעות בטקסט הבא.")
    appendLine()
    appendLine("מקור: $reference")
    if (versions.isNotEmpty()) appendLine("מהדורה: ${versions.joinToString(" / ")}")
    appendLine()
    appendLine("הנוסח הנוכחי:")
    appendLine(if (quoted.length > MAX_QUOTED_CHARS) quoted.take(MAX_QUOTED_CHARS) + "…" else quoted)
    appendLine()
    appendLine("הטעות:")
    appendLine("[נא לתאר כאן את הטעות]")
    appendLine()
    appendLine("התיקון המוצע:")
    appendLine("[נא לכתוב כאן את הנוסח הנכון]")
    appendLine()
    append("נשלח מתוך פרדס, אפליקציה לאנדרואיד המבוססת על זית")
}

private fun mailto(email: String, subject: String, body: String?): String {
    val query = listOfNotNull("subject" to subject, body?.let { "body" to it })
    return "mailto:$email?" + query.joinToString("&") { (k, v) -> "$k=${URLEncoder.encode(v, "UTF-8").replace("+", "%20")}" }
}

// ---- Highlight ranges from a selection (HighlightSelectionResolver.kt) ----

/** A resolved highlight range for one line, in original (with-diacritics) coordinates. */
data class LineHighlightRange(val lineId: Long, val range: IntRange)

/** Where [selectedText] lies in [linePlainText] (with diacritics), in its coordinates; null when not found. */
fun resolveHighlightRange(linePlainText: String, selectedText: String, diacritics: DiacriticsMode): IntRange? {
    val needle = selectedText.trim()
    if (needle.isEmpty() || linePlainText.isEmpty()) return null
    if (diacritics == DiacriticsMode.All) {
        val start = linePlainText.indexOf(needle)
        if (start < 0) return null
        return start until (start + needle.length)
    }
    val (stripped, strippedToOriginal) = stripNikudTeamimWithMap(linePlainText, diacritics)
    val start = stripped.indexOf(needle)
    if (start < 0) return null
    val end = start + needle.length
    val originalStart = if (start < strippedToOriginal.size) strippedToOriginal[start] else linePlainText.length
    val originalEnd = if (end < strippedToOriginal.size) strippedToOriginal[end] else linePlainText.length
    if (originalEnd <= originalStart) return null
    return originalStart until originalEnd
}

/**
 * The ranges a (possibly multi-line) selection covers in [sortedVisibleLines] — (lineId, plain text with diacritics)
 * in reading order: the first segment anchored on the line ending with it, the next ones on the following lines.
 */
fun resolveHighlightRangesForSelection(sortedVisibleLines: List<Pair<Long, String>>, selectedText: String, diacritics: DiacriticsMode): List<LineHighlightRange> {
    if (sortedVisibleLines.isEmpty()) return emptyList()
    val segments = selectedText.split('\n').map { it.trim() }.filter { it.isNotEmpty() }
    if (segments.isEmpty()) return emptyList()

    fun displayed(plain: String): String = diacritics.apply(plain)

    if (segments.size == 1) {
        val seg = segments.first()
        val line = sortedVisibleLines.firstOrNull { displayed(it.second).contains(seg) } ?: return emptyList()
        val range = resolveHighlightRange(line.second, seg, diacritics) ?: return emptyList()
        return listOf(LineHighlightRange(line.first, range))
    }
    val firstSeg = segments.first()
    var startIndex = sortedVisibleLines.indexOfFirst { displayed(it.second).trimEnd().endsWith(firstSeg) }
    if (startIndex < 0) startIndex = sortedVisibleLines.indexOfFirst { displayed(it.second).contains(firstSeg) }
    if (startIndex < 0) return emptyList()
    val result = mutableListOf<LineHighlightRange>()
    for (offset in segments.indices) {
        val lineIndex = startIndex + offset
        if (lineIndex > sortedVisibleLines.lastIndex) break
        val (lineId, plain) = sortedVisibleLines[lineIndex]
        result += LineHighlightRange(lineId, resolveHighlightRange(plain, segments[offset], diacritics) ?: (0 until plain.length))
    }
    return result
}
