package io.github.kdroidfilter.seforimapp.features.sefaria

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isMetaPressed
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.LocalWindowInfo

// Pardes (the user's approval of 2026-12-04, docs/DESKTOP_STAGE3_PLAN.md › 103–110): a source of a topic or a person read
// in place, below the list of its sources, rather than in a new tab, in the reader's topics pane and in the topics' and
// persons' windows; one code for the three, as the search reads its selected result in its preview. The source read and
// the keys here, apart from their drawing (SourcePeekView.kt), as Pardes keeps what Android can compile.

/** A source as its list names it: its line ([lineId], [lineIndex] in book [bookId]), its [book] and its [place]. */
@Immutable
data class PeekSource(
    val bookId: Long,
    val lineId: Long,
    val lineIndex: Int,
    val book: String,
    val place: String,
)

/** A line of the library as a source read in place, named by its heRef. */
fun SefariaLine.peekSource() = PeekSource(bookId, id, lineIndex, bookTitle, heRef.removePrefix(bookTitle).trimStart(',', ' '))

/**
 * The source of a list read in place ([shown]), as the search reads its selected result: a click shows it, the arrows
 * the next or the one before in the list's order ([list]), and Enter, a second click on it or Ctrl+click opens it in a
 * new tab, as a click did before ([onOpen]).
 */
@Stable
class SourcePeek(
    private val onOpen: (PeekSource) -> Unit,
) {
    /** The source read in place, null when none is. */
    var shown by mutableStateOf<PeekSource?>(null)
        private set

    /** The list's sources as it shows them, in its order: what the arrows go through. */
    var order by mutableStateOf(emptyList<PeekSource>())
        private set

    /** The area that takes the keys ([SourcePeekArea]), focused by a click on a source. */
    val focus = FocusRequester()

    private var lastClick = 0L

    // Where the last press was, and the one whose click showed the source: a second press there opens it ([press])
    private var pressedAt: Offset? = null
    private var shownAt: Offset? = null

    fun list(sources: List<PeekSource>) {
        order = sources
    }

    /**
     * A click on [source] at [time] (ms): opened when [newTab] (Ctrl held), or when it is the one shown clicked again
     * within [doubleClick] ms; else shown.
     */
    fun click(
        source: PeekSource,
        newTab: Boolean,
        time: Long,
        doubleClick: Long,
    ) {
        val again = source == shown && time - lastClick <= doubleClick
        lastClick = time
        shownAt = pressedAt.takeUnless { newTab || again }
        if (newTab || again) onOpen(source) else shown = source
    }

    /**
     * A press at [at] in the area at [time] (ms), before its list sees it: true, the source shown opened, when it is the
     * second of a double click on it, within [doubleClick] ms and [slop] px of the press whose click showed it. The list
     * gave its space below to the peek meanwhile, and the row clicked may have moved from under the pointer.
     */
    fun press(
        at: Offset,
        time: Long,
        doubleClick: Long,
        slop: Float,
    ): Boolean {
        val first = shownAt
        pressedAt = at
        shownAt = null
        val again = first != null && shown != null && time - lastClick <= doubleClick && (at - first).getDistance() <= slop
        if (again) openShown()
        return again
    }

    /** The source after the one shown in the list's order, or the one before unless [forward]; the first when none is. */
    fun step(forward: Boolean): Boolean {
        val at = order.indexOf(shown)
        val next =
            when {
                at < 0 -> 0
                forward -> at + 1
                else -> at - 1
            }
        shown = order.getOrNull(next) ?: return false
        shownAt = null
        return true
    }

    /** [source] opened in a new tab. */
    fun open(source: PeekSource) = onOpen(source)

    /** The source shown opened in a new tab. */
    fun openShown() {
        shownAt = null
        shown?.let(onOpen)
    }

    fun close() {
        shownAt = null
        shown = null
    }

    /** The area's keys: the arrows go through the sources, Enter opens the one shown and Escape closes it. */
    fun onKey(event: KeyEvent): Boolean {
        if (event.type != KeyEventType.KeyDown) return false
        return when (event.key) {
            Key.DirectionDown -> step(forward = true)
            Key.DirectionUp -> step(forward = false)
            Key.Enter, Key.NumPadEnter -> shown?.let(onOpen) != null
            Key.Escape -> (shown != null).also { close() }
            else -> false
        }
    }
}

/** The presses of [peek]'s area, seen before its list's rows: the second of a double click opens the source shown. */
fun Modifier.peekPresses(peek: SourcePeek): Modifier =
    pointerInput(peek) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                // A press of the primary button alone, or a finger's (Android's, whose buttons are none): the others, and the
                // moves and releases, are the list's
                val change =
                    event.changes.firstOrNull()?.takeIf {
                        event.type == PointerEventType.Press && (event.buttons.isPrimaryPressed || it.type == PointerType.Touch)
                    }
                val wait = viewConfiguration.doubleTapTimeoutMillis
                if (change != null && peek.press(change.position, System.currentTimeMillis(), wait, viewConfiguration.touchSlop)) {
                    change.consume()
                }
            }
        }
    }

/** The peek of a list, anew for each [key] (a page: none of its sources shown), opening a source with [onOpen]. */
@Composable
fun rememberSourcePeek(
    key: Any?,
    onOpen: (PeekSource) -> Unit,
): SourcePeek {
    val open by rememberUpdatedState(onOpen)
    return remember(key) { SourcePeek { open(it) } }
}

/**
 * What a click on a source of [peek]'s list does: the keys then go to its area, and Ctrl (⌘) held opens the source in
 * a new tab, read when the click comes, as the search's tabs read it.
 */
@Composable
fun rememberPeekClick(peek: SourcePeek): (PeekSource) -> Unit {
    val window = LocalWindowInfo.current
    val doubleClick = LocalViewConfiguration.current.doubleTapTimeoutMillis
    return remember(peek, window, doubleClick) {
        { source ->
            val keys = window.keyboardModifiers
            peek.focus.requestFocus()
            peek.click(source, keys.isCtrlPressed || keys.isMetaPressed, System.currentTimeMillis(), doubleClick)
        }
    }
}
