package io.github.kdroidfilter.seforimapp.android.data

import io.github.kdroidfilter.kosherkotlin.hebrewcalendar.JewishCalendar
import io.github.kdroidfilter.seforimapp.features.home.widgets.luach.LibraryPlace
import io.github.kdroidfilter.seforimapp.features.home.widgets.luach.hebrewFormatter
import io.github.kdroidfilter.seforimlibrary.core.models.Book
import io.github.kdroidfilter.seforimlibrary.core.models.Line
import io.github.kdroidfilter.seforimlibrary.core.models.TocEntry
import io.github.kdroidfilter.seforimlibrary.dao.repository.SeforimRepository
import kotlinx.datetime.toKotlinLocalDate
import java.time.LocalDate
import java.util.Date

/*
 * What the luach widgets need beside desktop's features/home/widgets/luach/LuachData.kt (Zayit's, which the build
 * compiles as it is, syncDesktopHome): from its LuachWidgets.kt, the countdown and the library lookups
 * (rememberOpenInLibrary's linesOf), and the Hebrew date its rows write. Same library, same functions: the rows must
 * read as desktop's do.
 */

/** The day in the Hebrew calendar, "ב׳ חשון ה׳תשפ״ז" (desktop hebrewFormatter.format). */
internal fun hebrewDateOf(date: LocalDate, inIsrael: Boolean): String = hebrewFormatter.format(JewishCalendar(date.toKotlinLocalDate(), inIsrael))

/** "בעוד 12 דק׳" or "בעוד 3:05 שע׳" (desktop LuachWidgets.countdown). */
internal fun countdown(
    now: Date,
    target: Date,
): String {
    val minutes = ((target.time - now.time + 59_999) / 60_000).toInt()
    return if (minutes < 60) "בעוד $minutes דק׳" else "בעוד ${minutes / 60}:${(minutes % 60).toString().padStart(2, '0')} שע׳"
}

// ---- Opening a place in the library (LuachWidgets.kt rememberOpenInLibrary / linesOf) --------------------------------

/** A place resolved in the library: its book, the line it starts on and the one it ends on (for the reader to mark). */
internal data class OpenedPlace(val book: Book, val lineId: Long?, val endLineId: Long?)

/** [place] in the library, or null when it doesn't have the book. Reads the books DB: off the main thread. */
internal suspend fun SeforimRepository.resolvePlace(place: LibraryPlace): OpenedPlace? {
    val book = getBookByTitle(place.bookTitle) ?: return null
    val (lineId, endLineId) = linesOf(book, place)
    return OpenedPlace(book, lineId, endLineId)
}

/** The lines [place] starts and ends on in [book]: its end only when it says where it is, for the book to mark it. */
private suspend fun SeforimRepository.linesOf(
    book: Book,
    place: LibraryPlace,
): Pair<Long?, Long?> {
    place.parashaIndex?.let { index ->
        val parshiyos =
            getAltTocStructuresForBook(book.id)
                .firstOrNull { it.key == "Parasha" }
                ?.let { getAltRootToc(it.id).sortedBy { entry -> entry.id } }
                ?: return null to null
        // To the line before the next parsha's, or the book's end
        val next = parshiyos.getOrNull(index + place.parashaCount)?.lineId?.let { getLine(it)?.lineIndex }
        return parshiyos.getOrNull(index)?.lineId to lineIdAt(book, (next ?: book.totalLines) - 1)
    }
    val entries = if (place.toc.isNotEmpty() || place.endTocs.isNotEmpty()) getTocEntriesForBook(book.id) else emptyList()
    val tocEntry = entries.atPath(place.toc)
    val tocIndex = tocEntry?.lineId?.let { getLine(it)?.lineIndex }
    val start = place.ref?.let { lineOfRef(book, tocIndex ?: 0, it) }
    val startIndex = start?.lineIndex ?: tocIndex ?: 0
    val end =
        place.endRefs.firstNotNullOfOrNull { lastLineOfRef(book, startIndex, it) }
            ?: place.endTocs.firstNotNullOfOrNull { heading ->
                // A heading beside the first one, from it on
                entries
                    .firstOrNull { it.text == heading && it.parentId == tocEntry?.parentId && it.id >= (tocEntry?.id ?: 0) }
                    ?.let { entryEnd(book, entries, it) }
            }
    return (start?.id ?: tocEntry?.lineId) to end
}

/** The TOC entry at [path]: its first heading anywhere in the book, each next one right under it. */
private fun List<TocEntry>.atPath(path: List<String>): TocEntry? {
    var parent: TocEntry? = null
    for (heading in path) {
        parent = firstOrNull { it.text == heading && (parent == null || it.parentId == parent.id) } ?: return null
    }
    return parent
}

/** The last line of [entry]'s section: the one before the next heading not under it, or the book's last. */
private suspend fun SeforimRepository.entryEnd(
    book: Book,
    entries: List<TocEntry>,
    entry: TocEntry,
): Long? {
    val next = entries.firstOrNull { it.id > entry.id && it.level <= entry.level }?.lineId?.let { getLine(it)?.lineIndex }
    return lineIdAt(book, (next ?: book.totalLines) - 1)
}

private suspend fun SeforimRepository.lineIdAt(
    book: Book,
    index: Int,
) = getLineByIndex(book.id, index.coerceIn(0, book.totalLines - 1))?.id

private const val REF_SCAN_LINES = 500

private val SPACES = Regex("""\s+""")

/** Whether a line's reference is [ref] or one of its parts: "…א, ב" is "…א, ב, א" but not "…א, בב". */
private fun Line.isOf(ref: String): Boolean {
    val lineRef = heRef?.replace(SPACES, " ") ?: return false
    return lineRef == ref || lineRef.startsWith("$ref,")
}

/** The lines of [book] from [from] on, by chunks, until [visit] says to stop. */
private suspend fun SeforimRepository.scanLines(
    book: Book,
    from: Int,
    visit: (Line) -> Boolean,
) {
    var start = from
    while (start < book.totalLines) {
        val end = start + REF_SCAN_LINES - 1
        for (line in getLines(book.id, start, end)) if (!visit(line)) return
        start = end + 1
    }
}

/** The first line from [from] of [ref]; the library's references may space their parts twice. */
private suspend fun SeforimRepository.lineOfRef(
    book: Book,
    from: Int,
    ref: String,
): Line? {
    var found: Line? = null
    scanLines(book, from) { line -> (!line.isOf(ref)).also { if (!it) found = line } }
    return found
}

/** The last line of [ref] from [from]: its run ends at the first line of another reference (headings have none). */
private suspend fun SeforimRepository.lastLineOfRef(
    book: Book,
    from: Int,
    ref: String,
): Long? {
    var last: Line? = null
    scanLines(book, from) { line ->
        when {
            line.isOf(ref) -> {
                last = line
                true
            }
            else -> last == null || line.heRef.isNullOrBlank()
        }
    }
    return last?.id
}
