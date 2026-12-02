// Android variant of Pardes desktop's SeforimApp/src/jvmMain/.../features/bookcontent/daf/DafLinkedAmud.kt (7412c653,
// 5118b8dc, 17bbccad and on), same package and names: an amud's text tied to the library, its words' taps, marks and
// selection the text's. [loadLinks], [dafHighlight], [clickOn], [isMarked], [segmentOf] and [rememberLocated] are
// desktop's word for word. Android: no right-click menu (desktop's text menu on the selection, the review's actions on
// a line), the daf's own bar is it (DafView), given where the selection is in the library by the amud that holds it
// (AmudSelection.onLocated, in desktop's LocalLocatedSelection's place); the user's highlights and notes read from the
// app's UserDataStore; the selection's marks as the reader set them in Settings › צורת הדף, on AppPrefs (desktop's
// DafSelectionSettings); a word tapped is not selected in the text (desktop's onWordInText: the daf takes the text's
// place on Android).
package io.github.kdroidfilter.seforimapp.features.bookcontent.daf

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import io.github.kdroidfilter.seforim.htmlparser.buildAnnotatedFromHtml
import io.github.kdroidfilter.seforimapp.android.ZayitApplication
import io.github.kdroidfilter.seforimapp.android.ui.theme.Zayit
import io.github.kdroidfilter.seforimapp.core.coroutines.runSuspendCatching
import io.github.kdroidfilter.seforimapp.features.bookcontent.ui.panels.bookcontent.views.LocatedSelection
import io.github.kdroidfilter.seforimlibrary.core.models.Book
import io.github.kdroidfilter.seforimlibrary.core.models.ConnectionType
import io.github.kdroidfilter.seforimlibrary.dao.repository.SeforimRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// An amud's text tied to the library, as the daf shows it (DafView). Its words' taps, marks and selection are the text's.

/** How an amud is drawn: [perPoint] pixels a point (laid out at [LAYOUT_SCALE]), in [gemara] and [rashi] letters. */
internal class DafLook(
    val perPoint: Float,
    val gemara: FontFamily,
    val rashi: FontFamily,
    val ink: Color,
    /** The marks' color: the tab's selection, the comments on it. */
    val color: Color,
)

/** What the tab marks on an amud: its selected segments ([marked]), its selected passage's comments, the find in page. */
internal class DafMarks(
    val marked: Set<Long>,
    val passage: Set<Long>,
    val find: DafFind,
)

/**
 * What an amud's taps do, as the text's lines': select a segment, or a passage with its comments; a comment tapped
 * itself, focused ([onFocusComment]). [onClear]: where a second tap on what is marked lets the selection go; null where
 * it selects again.
 */
internal class DafClicks(
    val onSelectLine: (Long, Boolean) -> Unit,
    val onSelectPassage: (Long, Set<Long>, Set<Long>) -> Unit,
    val onFocusComment: (Long?) -> Unit,
    val onClear: (() -> Unit)? = null,
)

/**
 * An amud's own selection of its words ([range], each change given to [onRange]); [onPress] comes on any press on it.
 * Android: [onLocated] is given, while the amud holds the selection, where it is in the library ([rememberLocated]).
 */
internal class AmudSelection(
    val range: DafRange?,
    val onRange: (DafRange?) -> Unit,
    val onPress: () -> Unit,
    val onLocated: (() -> LocatedSelection?) -> Unit = {},
)

/** The daf's layout scale, pixels a point: an amud is laid out once at it, and drawn at any width. */
internal const val LAYOUT_SCALE = 2f

/**
 * The amud [amud] of [book] laid out ([layout]; null while it is being laid out), [look]'s size, tied to the library
 * (its links, read once): the tab's [marks] on its words (behind them or at their lines' side, as the reader set it:
 * DafSelectionMarks), the user's highlights and notes, the find in page's matches; its words' [clicks] as the text's, a
 * long press selecting them ([selection]); the lines the alignment is not sure of lighter ([markUnsure]) and the lines a
 * review [tints] (by index); on a book's own pages, the [passages] its anchors mark, with the comments on them.
 */
@Composable
internal fun LinkedAmud(
    book: Book,
    amud: DafAmud,
    layout: AmudLayout?,
    look: DafLook,
    marks: DafMarks,
    selection: AmudSelection,
    clicks: DafClicks,
    modifier: Modifier = Modifier,
    markUnsure: Boolean = false,
    tints: Map<Int, Color> = emptyMap(),
    passages: Map<Long, List<Pair<IntRange, Set<Long>>>> = emptyMap(),
) {
    val app = LocalContext.current.applicationContext as ZayitApplication
    val density = LocalDensity.current
    // The page's comments and the lines they are on, read once for the page
    val links by produceState<DafAmudLinks?>(null, book.id, amud, passages) {
        value = runSuspendCatching { loadLinks(app.libraryStore.repository(), book.id, amud, passages) }.getOrNull()
    }
    val words = linkedWords(book.id, links, marks, tints, look.color)
    val located = rememberLocated(amud, book.id, selection.range, links)
    // Android: the daf's bar, its text menu, told where the selection is once this amud holds it
    val holds = selection.range != null
    val currentOnLocated by rememberUpdatedState(selection.onLocated)
    LaunchedEffect(located, holds) { if (holds) currentOnLocated(located) }
    val width = (amud.block[2] - amud.block[0]) * look.perPoint
    val height = (amud.block[3] - amud.block[1]) * look.perPoint
    with(density) {
        Box(modifier.width(width.toDp()).height(height.toDp())) {
            if (layout == null) {
                CircularProgressIndicator(Modifier.align(Alignment.Center).size(32.dp), color = Zayit.colors.accent)
                return@Box
            }
            DafAmudText(
                layout = layout,
                k = look.perPoint / LAYOUT_SCALE,
                gemara = look.gemara,
                rashi = look.rashi,
                ink = look.ink,
                highlight = words.highlight,
                stripe = words.stripe,
                range = selection.range,
                selectionColor = look.color.copy(alpha = SELECTION_ALPHA),
                onRange = selection.onRange,
                onWordClick = { word, withModifier -> links?.let { clicks.onWord(it, word, withModifier, marks) } },
                onPress = selection.onPress,
                markUnsure = markUnsure,
                underlined = words.noted,
                underlineColor = Zayit.colors.textSecondary,
            )
        }
    }
}

/** The selection [range] of [amud] located in the library, for the text's menu: its highlights, its note and its link. */
@Composable
private fun rememberLocated(
    amud: DafAmud,
    bookId: Long,
    range: DafRange?,
    links: DafAmudLinks?,
): () -> LocatedSelection? {
    val currentRange by rememberUpdatedState(range)
    val currentLinks by rememberUpdatedState(links)
    return remember(amud, bookId) {
        {
            val r = currentRange
            val l = currentLinks
            if (r == null || l == null) null else locate(amud, r, l.anchors, bookId) { w -> l.segmentOf(w) }
        }
    }
}

/** An amud's words as marked: their colors behind them, those a note is on, and the bars at their lines' side. */
private class LinkedWords(
    val highlight: DafHighlight,
    val noted: Set<DafWord>,
    val stripe: DafHighlight,
)

/**
 * The marks on an amud's words: the find in page's matches strongest, then the tab's selection (in [color]), the
 * user's highlights and the review's [tints]; and the words the main book's ([bookId]) notes are on. The highlights and
 * notes are kept in the library's text, and found on the words they are on (DafAnchors.kt): the highlights of the
 * page's books, the notes of the main book (the text's notes are its own).
 */
@Composable
private fun linkedWords(
    bookId: Long,
    links: DafAmudLinks?,
    marks: DafMarks,
    tints: Map<Int, Color>,
    color: Color,
): LinkedWords {
    val app = LocalContext.current.applicationContext as ZayitApplication
    val userData = app.userData
    val anchorBooks =
        remember(links) {
            links
                ?.anchors
                ?.values
                ?.mapTo(HashSet()) { it.bookId }
                .orEmpty()
        }
    LaunchedEffect(anchorBooks) { anchorBooks.forEach { runSuspendCatching { userData.loadHighlights(it) } } }
    LaunchedEffect(bookId) { runSuspendCatching { userData.loadNotes(bookId) } }
    val highlightsByBook by userData.highlightsByBook.collectAsState()
    val notesByBook by userData.notesByBook.collectAsState()
    val userColors =
        remember(links, highlightsByBook) { links?.let { highlightedWords(it.anchors, highlightsByBook, USER_HIGHLIGHT_ALPHA) }.orEmpty() }
    val noted =
        remember(links, notesByBook, bookId) { links?.let { notedWords(it.anchors, notesByBook[bookId].orEmpty(), bookId) }.orEmpty() }
    // The find in page's matches, as the text view finds them in the library's lines, the current one strongest
    val find = marks.find
    val foundColor = Zayit.colors.accent.copy(alpha = FOUND_ALPHA)
    val currentColor = Zayit.colors.accent.copy(alpha = CURRENT_FOUND_ALPHA)
    val found =
        remember(links, find, foundColor, currentColor) {
            val l = links
            when {
                l == null -> emptyMap()
                find.query != null -> foundWords(l.anchors, l.texts, find.query, find.current, foundColor, currentColor)
                else -> wordsOfLines(l.anchors, find.lines, foundColor)
            }
        }
    // The selection's marks as the reader set them: a highlight, or a bar at the lines' side (request 102 of stage 3)
    val how by app.prefs.dafSelectionMarks.collectAsState()
    val stripe = remember(links, marks.marked, marks.passage, color, how) { dafStripe(links, marks.marked, marks.passage, color, how) }
    val highlight =
        remember(links, marks.marked, marks.passage, color, tints, userColors, found, how) {
            val selected = dafHighlight(links, marks.marked, marks.passage, color, how)
            if (tints.isEmpty() && userColors.isEmpty() && found.isEmpty()) {
                selected
            } else {
                DafHighlight { word -> found[word] ?: selected.colorOf(word) ?: userColors[word] ?: tints[word.line] }
            }
        }
    return LinkedWords(highlight, noted, stripe)
}

/**
 * The page's ties to the library: its comments' Gemara lines and books, in one read each. The Gemara lines are the
 * comments' sources (the library's COMMENTARY links, read backward), one for each link: getSourcesForLines gives each
 * Gemara line once, for the first comment on it.
 */
internal suspend fun loadLinks(
    repository: SeforimRepository,
    bookId: Long,
    amud: DafAmud,
    passages: Map<Long, List<Pair<IntRange, Set<Long>>>> = emptyMap(),
): DafAmudLinks {
    val comments = DafAmudLinks.commentIdsOf(amud)
    val bases =
        runSuspendCatching { repository.getCommentarySummariesForLines(comments.toList(), includeSources = true) }
            .getOrDefault(emptyList())
            .map { it.link }
            .filter { it.connectionType == ConnectionType.SOURCE && it.targetBookId == bookId }
            .groupBy({ it.sourceLineId }, { it.targetLineId })
            .mapValues { (_, ids) -> ids.toSet() }
    // The page's library lines, the Gemara's and the comments', for the comments' books and the words' places in them
    val lines =
        runSuspendCatching {
            repository.getLinesByIds(
                amud.lines.flatMapTo(LinkedHashSet()) { it.lineIds },
            )
        }.getOrDefault(emptyList())
    val books = lines.filter { it.id in comments }.associate { it.id to it.bookId }
    return withContext(Dispatchers.Default) {
        val texts =
            lines.associate { line ->
                line.id to
                    LibraryLine(line.bookId, line.lineIndex, buildAnnotatedFromHtml(line.content, baseTextSize = 16f, boldScale = 1f).text)
            }
        DafAmudLinks(amud, bases, books, anchorsOf(amud, texts), texts.mapValues { it.value.text }, passages)
    }
}

/** How strong a user's highlight is behind the daf's words, as behind the text's (applyUserHighlights). */
private const val USER_HIGHLIGHT_ALPHA = 0.4f

/** How strong each mark is: the passage selected, the segments selected, the comments on them. */
private const val PASSAGE_ALPHA = 0.32f
private const val SELECTED_ALPHA = 0.18f
private const val RELATED_ALPHA = 0.08f

/** Android: the words selected by a long press, and the find's matches (desktop's SearchHighlightColor, CurrentFindMatchColor). */
private const val SELECTION_ALPHA = 0.35f
private const val FOUND_ALPHA = 0.3f
private const val CURRENT_FOUND_ALPHA = 0.6f

/**
 * The page's marks: the selected passage (its comments and the Gemara words they quote) strongest, then the selected
 * segments, then the comments on the selected segments, lightest. Nothing follows the pointer: the page reads as
 * the text does, where only a selection is marked. Each as the reader has it marked ([how], request 102 of stage 3):
 * what has a bar at its side instead ([dafStripe]), or no mark, has no color here; the words a comment quotes always
 * have theirs, a bar being a whole line's.
 */
internal fun dafHighlight(
    links: DafAmudLinks?,
    selected: Set<Long>,
    passage: Set<Long>,
    color: Color,
    how: DafSelectionMarks = DafSelectionMarks(),
): DafHighlight {
    if (links == null || (selected.isEmpty() && passage.isEmpty())) return DafHighlight.NONE
    val related =
        if (how.comments ==
            SelectionMark.Highlight
        ) {
            selected.flatMapTo(HashSet()) { links.commentsOn[it].orEmpty() }
        } else {
            emptySet()
        }
    val quotedWords = passage.flatMapTo(HashSet()) { links.quoted[it].orEmpty() }
    val ofSelection = how.selection == SelectionMark.Highlight
    val strong = color.copy(alpha = PASSAGE_ALPHA)
    val selectedColor = color.copy(alpha = SELECTED_ALPHA)
    val relatedColor = color.copy(alpha = RELATED_ALPHA)
    return DafHighlight { word ->
        val id = links.lineIdOf(word) ?: return@DafHighlight null
        when {
            word in quotedWords -> strong
            id in passage -> strong.takeIf { ofSelection }
            id in selected -> selectedColor.takeIf { ofSelection }
            id in related -> relatedColor
            else -> null
        }
    }
}

/**
 * A click on [word]: a Gemara word inside words a dibbur quotes selects that passage, another one its segment (with a
 * modifier, added to the selection); a comment's word selects the comment, on its segment.
 */
internal fun clickOn(
    links: DafAmudLinks,
    word: DafWord,
    withModifier: Boolean,
    onSelectLine: (Long, Boolean) -> Unit,
    onSelectPassage: (Long, Set<Long>, Set<Long>) -> Unit,
) {
    val id = links.lineIdOf(word) ?: return
    if (links.isGemara(word)) {
        val passage = if (withModifier) emptySet() else links.passageAt(word)
        if (passage.isEmpty()) {
            onSelectLine(id, withModifier)
        } else {
            onSelectPassage(id, passage, passage.mapNotNullTo(HashSet()) { links.bookOf[it] })
        }
    } else {
        val base = links.segmentOf(word) ?: return
        onSelectPassage(base, setOf(id), setOfNotNull(links.bookOf[id]))
    }
}

/**
 * A tap on [word]: what it selects ([clickOn]) and the comment it focuses. A second tap on what is marked already lets
 * the selection go, where the amud does so ([DafClicks.onClear]).
 */
private fun DafClicks.onWord(
    links: DafAmudLinks,
    word: DafWord,
    withModifier: Boolean,
    marks: DafMarks,
) {
    val clear = onClear?.takeIf { !withModifier && links.isMarked(word, marks) }
    if (clear != null) {
        onFocusComment(null)
        clear()
        return
    }
    clickOn(links, word, withModifier, onSelectLine, onSelectPassage)
    onFocusComment(links.lineIdOf(word)?.takeUnless { links.isGemara(word) })
}

/**
 * Whether a click on [word] would select what [marks] show already: its comment alone, the passage it is in with its
 * line, or its line alone outside any passage.
 */
internal fun DafAmudLinks.isMarked(
    word: DafWord,
    marks: DafMarks,
): Boolean {
    val id = lineIdOf(word) ?: return false
    if (!isGemara(word)) return marks.passage == setOf(id)
    val passage = passageAt(word)
    return if (passage.isEmpty()) marks.passage.isEmpty() && marks.marked == setOf(id) else marks.passage == passage && id in marks.marked
}

/** The Gemara segment of [word]: its own line, or for a comment's word the segment it is on (the one on this page). */
internal fun DafAmudLinks.segmentOf(word: DafWord): Long? {
    val id = lineIdOf(word) ?: return null
    if (isGemara(word)) return id
    val bases = baseOf[id].orEmpty()
    return bases.firstOrNull { it in wordsOf } ?: bases.firstOrNull()
}
