package io.github.kdroidfilter.seforimapp.android.ui.search

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.platform.LocalContext
import io.github.kdroidfilter.seforimapp.android.ZayitApplication
import io.github.kdroidfilter.seforimapp.android.ui.Destination
import io.github.kdroidfilter.seforimapp.android.ui.Overlay
import io.github.kdroidfilter.seforimapp.android.ui.ToolKind
import io.github.kdroidfilter.seforimapp.android.ui.home.widgets.DictionaryLookup
import io.github.kdroidfilter.seforimapp.android.ui.home.widgets.lookupWord
import io.github.kdroidfilter.seforimapp.android.ui.reader.LINE_UNITS
import io.github.kdroidfilter.seforimapp.android.ui.reader.ListSelection
import io.github.kdroidfilter.seforimapp.android.ui.reader.SelectionAction
import io.github.kdroidfilter.seforimapp.android.ui.reader.SelectionMenuSpec
import io.github.kdroidfilter.seforimapp.android.ui.reader.buildCopyWithSourcePayload
import io.github.kdroidfilter.seforimapp.android.ui.reader.copyText
import io.github.kdroidfilter.seforimapp.android.ui.reader.resolveLineRangeFromSelection
import io.github.kdroidfilter.seforimapp.android.ui.shell.LocalAppViewModel
import io.github.kdroidfilter.seforimapp.android.ui.shell.bookShareLink
import io.github.kdroidfilter.seforimapp.android.ui.shell.copyLink
import io.github.kdroidfilter.seforimapp.core.lettersOnly
import io.github.kdroidfilter.seforimapp.features.search.domain.SearchEntity
import io.github.kdroidfilter.seforimlibrary.core.models.Line
import io.github.kdroidfilter.seforimlibrary.core.text.HebrewTextUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

// Android variant of Pardes desktop's features/search/PassageReading.kt (a5d9d1ec, 9bebe0e0): the passage beside the
// results read as a book is. Its reading is desktop's (more of the book past the passage's ends, 30 lines at a time up to
// 600); its text is selected as the reader's (SelectableArea: a long press, the handles, the bar and its sheet), under the
// actions a passage not opened can do. A link opens only itself already: its click is the line's no more. Lines added
// before those read keep what is read in its place, as the passage's list keeps its rows by their keys.

/**
 * The passage beside the results, read as a book is: more of the book's lines when a drag goes past one of its ends
 * ([more], [pastEnds]), and the lines a selection covers ([linesIn]).
 */
@Stable
internal class PassageReading(
    first: List<PreviewLine>,
    private val scope: CoroutineScope,
    // The book's lines from one index to another, both in
    private val bookLines: suspend (from: Int, to: Int) -> List<PreviewLine>,
) {
    /** The passage's lines: the result's own, then those read before and after them. */
    var lines: List<PreviewLine> by mutableStateOf(first)
        private set

    private var loading: Job? = null
    private var noneBefore = false
    private var noneAfter = false

    /** A scroll the passage could not take, at one of its ends: more of the book that way. */
    val pastEnds =
        object : NestedScrollConnection {
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (available.y != 0f) more(before = available.y > 0f)
                return Offset.Zero
            }
        }

    /**
     * Reads [MORE_LINES] more lines of the book [before] the passage or after it, once at a time, until the book's
     * end or [MAX_LINES] lines: further, the book is to be opened.
     */
    fun more(before: Boolean) {
        if (loading?.isActive == true || lines.size >= MAX_LINES || (if (before) noneBefore else noneAfter)) return
        val edge = (if (before) lines.firstOrNull() else lines.lastOrNull())?.line?.lineIndex ?: return
        val (from, to) = if (before) (edge - MORE_LINES).coerceAtLeast(0) to edge - 1 else edge + 1 to edge + MORE_LINES
        if (to < from) return
        loading =
            scope.launch {
                val more = runCatching { bookLines(from, to) }.getOrDefault(emptyList())
                when {
                    more.isEmpty() -> if (before) noneBefore = true else noneAfter = true
                    before -> lines = more + lines
                    else -> lines = lines + more
                }
            }
    }

    /** The passage's lines a selection's [units] cover ([LINE_UNITS] a line, by its index in the book); all of them without. */
    fun linesIn(units: LongRange?): List<Line> {
        val all = lines.map { it.line }
        units ?: return all
        val indexes = (units.first / LINE_UNITS).toInt()..(units.last / LINE_UNITS).toInt()
        return all.filter { it.lineIndex in indexes }.ifEmpty { all }
    }

    companion object {
        /** A line's first unit in a selection: its index in the book, so that lines added before keep their units. */
        fun unitOf(line: Line): Long = line.lineIndex * LINE_UNITS

        private const val MORE_LINES = 30
        private const val MAX_LINES = 600
    }
}

/** The reading of [preview]'s passage, anew for each result shown; [readLines] reads more of its book. */
@Composable
internal fun rememberPassageReading(
    preview: PassagePreview,
    readLines: suspend (from: Int, to: Int) -> List<PreviewLine>,
): PassageReading {
    val scope = rememberCoroutineScope()
    val read by rememberUpdatedState(readLines)
    return remember(preview) { PassageReading(preview.lines, scope) { from, to -> read(from, to) } }
}

/**
 * What a passage not opened can do with its text selected (desktop's PassageActions): the copies (without nikud, the
 * words alone, with its source once its book is read, [book]), the link to its line, the search of the text in a tab of
 * its own, the dictionary, and the book opened at the selection's first line ([onOpenLine]); what needs the book open (a
 * note, a highlight, the find) is the reader's alone.
 */
@Composable
internal fun rememberPassageMenu(
    passage: PassageReading,
    preview: PassagePreview,
    selection: ListSelection,
    book: SearchEntity.BookEntity?,
    onOpenLine: (lineId: Long) -> Unit,
): SelectionMenuSpec {
    val context = LocalContext.current
    val app = context.applicationContext as ZayitApplication
    val appVm = LocalAppViewModel.current
    val openLine by rememberUpdatedState(onOpenLine)
    return remember(passage, preview, selection, book, appVm) {
        val hit = preview.hit
        // The first line of the selection, else the found one
        fun firstLine(text: String): Long {
            val lines = passage.linesIn(selection.lastUnits)
            return (resolveLineRangeFromSelection(text, lines)?.first ?: lines.firstOrNull())?.id ?: hit.lineId
        }
        SelectionMenuSpec(
            main = false,
            canCopyWithoutNikud = { text -> HebrewTextUtils.containsNikud(text) || HebrewTextUtils.containsTeamim(text) },
            onAction = { action, text ->
                when (action) {
                    SelectionAction.Copy -> copyText(context, text)
                    SelectionAction.CopyWithoutNikud -> copyText(context, HebrewTextUtils.removeAllDiacritics(text))
                    SelectionAction.CopyLettersOnly -> copyText(context, lettersOnly(text))
                    SelectionAction.CopyWithSource ->
                        book?.let { copyText(context, buildCopyWithSourcePayload(text, it.book, it.categories.firstOrNull(), passage.linesIn(selection.lastUnits))) }
                    SelectionAction.CopyLink -> copyLink(context, bookShareLink(hit.bookId, firstLine(text)))
                    SelectionAction.SearchDatabase ->
                        text.replace(SPACES, " ").trim().takeIf { it.isNotEmpty() }?.let { query -> appVm?.openInNewTab(Destination.Search(query), query) }
                    SelectionAction.OpenInDictionary ->
                        lookupWord(text)?.let { DictionaryLookup.entryOf(app, it) }?.let { entry ->
                            DictionaryLookup.word = entry
                            appVm?.push(Overlay.Tool(ToolKind.Dictionary))
                        }
                    SelectionAction.OpenBook -> openLine(firstLine(text))
                    else -> Unit
                }
            },
            onHighlight = { _, _ -> },
            only = if (book != null) PASSAGE_ACTIONS else PASSAGE_ACTIONS - SelectionAction.CopyWithSource,
            highlights = false,
        )
    }
}

// Desktop's menu of the passage, in the reader's order
private val PASSAGE_ACTIONS =
    setOf(
        SelectionAction.Copy,
        SelectionAction.CopyWithoutNikud,
        SelectionAction.CopyLettersOnly,
        SelectionAction.CopyWithSource,
        SelectionAction.CopyLink,
        SelectionAction.SearchDatabase,
        SelectionAction.OpenInDictionary,
        SelectionAction.OpenBook,
    )

private val SPACES = Regex("\\s+")
