// Android variant of Pardes desktop's SeforimApp/src/jvmMain/.../features/bookcontent/daf/DafLinkedAmud.kt (7412c653,
// 5118b8dc, 17bbccad and on), same package and names: an amud's text tied to the library, its words' taps, marks and
// selection the text's. Its links, its marks' colors and what a tap selects (loadLinks, dafHighlight, clickOn, isMarked,
// segmentOf, DafLook, DafMarks, LAYOUT_SCALE) are desktop's DafAmudMarks.kt, compiled as it is; [rememberLocated] is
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
import androidx.compose.ui.unit.dp
import io.github.kdroidfilter.seforimapp.android.ZayitApplication
import io.github.kdroidfilter.seforimapp.android.ui.theme.Zayit
import io.github.kdroidfilter.seforimapp.core.coroutines.runSuspendCatching
import io.github.kdroidfilter.seforimapp.features.bookcontent.ui.panels.bookcontent.views.LocatedSelection
import io.github.kdroidfilter.seforimlibrary.core.models.Book

// An amud's text tied to the library, as the daf shows it (DafView). Its words' taps, marks and selection are the text's.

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
    val highlightStore = app.userData.highlights
    val noteStore = app.userData.notes
    val anchorBooks =
        remember(links) {
            links
                ?.anchors
                ?.values
                ?.mapTo(HashSet()) { it.bookId }
                .orEmpty()
        }
    LaunchedEffect(anchorBooks) { anchorBooks.forEach { runSuspendCatching { highlightStore.loadBook(it) } } }
    LaunchedEffect(bookId) { runSuspendCatching { noteStore.loadBook(bookId) } }
    val highlightsByBook by highlightStore.highlightsByBook.collectAsState()
    val notesByBook by noteStore.notesByBook.collectAsState()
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

/** How strong a user's highlight is behind the daf's words, as behind the text's (applyUserHighlights). */
private const val USER_HIGHLIGHT_ALPHA = 0.4f

/** Android: the words selected by a long press, and the find's matches (desktop's SearchHighlightColor, CurrentFindMatchColor). */
private const val SELECTION_ALPHA = 0.35f
private const val FOUND_ALPHA = 0.3f
private const val CURRENT_FOUND_ALPHA = 0.6f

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
