package io.github.kdroidfilter.seforimapp.features.bookcontent.ui.panels.bookcontent.views

import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isMetaPressed
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.pointerInput
import io.github.kdroidfilter.seforim.htmlparser.CommentAnchor
import io.github.kdroidfilter.seforim.htmlparser.buildAnnotatedFromHtml
import io.github.kdroidfilter.seforimapp.core.coroutines.runSuspendCatching
import io.github.kdroidfilter.seforimapp.features.bookcontent.BookContentEvent
import io.github.kdroidfilter.seforimapp.features.bookcontent.daf.awaitPassage
import io.github.kdroidfilter.seforimapp.features.bookcontent.daf.baseOf
import io.github.kdroidfilter.seforimapp.features.bookcontent.segments.SelectedPassage
import io.github.kdroidfilter.seforimapp.features.bookcontent.segments.commentAnchorIndex
import io.github.kdroidfilter.seforimapp.features.bookcontent.segments.commentSegments
import io.github.kdroidfilter.seforimapp.features.bookcontent.state.BookContentState
import io.github.kdroidfilter.seforimapp.features.bookcontent.state.ContentState
import io.github.kdroidfilter.seforimapp.framework.di.LocalAppGraph
import io.github.kdroidfilter.seforimlibrary.core.models.Line
import io.github.kdroidfilter.seforimlibrary.dao.repository.CommentaryWithText
import io.github.kdroidfilter.seforimlibrary.dao.repository.SeforimRepository
import io.github.santimattius.structured.annotations.StructuredScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext

/**
 * The comment of a commentaries pane that a click on it focused, which the arrows step from through its commentary, the
 * text following, as the daf view's arrows step through Rashi and Tosafot (request 110 of docs/DESKTOP_STAGE3_PLAN.md).
 * Each comment is selected as the passage of its line, as a click on that passage in the text selects it: the pane
 * tints it and brings it in view, the text selects its line and shows it, with the words it explains where the book's
 * anchors tell them. The pane ([CommentFocusArea]) holds the keys, not the comment's column: a step to another line
 * can take the column out of the composition.
 */
@Stable
internal class CommentFocus(
    private val repository: SeforimRepository,
    @StructuredScope private val scope: CoroutineScope,
    private val content: () -> ContentState,
    private val bookId: () -> Long?,
    private val onEvent: (BookContentEvent) -> Unit,
) {
    /** The pane's own place for the keys, which a step to another line leaves in place. */
    val keys = FocusRequester()

    /** The comment the arrows step from: none until a click, nor once the selection moved on some other way. */
    var focused by mutableStateOf<Long?>(null)
        private set

    private val stepping = Mutex()

    /** A click on [commentary], of the line selected alone: it becomes the line's passage, and the keys come here. */
    fun focus(commentary: CommentaryWithText) {
        val state = content()
        val line = state.primaryLine ?: return
        // The commentaries of lines selected together stay so: a click there selects no line of them
        if (state.selectedLineIds.size > 1 && !state.isTocEntrySelection) return
        focused = commentary.link.targetLineId
        keys.requestFocus()
        scope.launch { select(line, commentary.link.targetLineId, commentary.link.targetBookId) }
    }

    /** Up or Down with a comment focused: the comment before it or after it in its commentary, and its line. */
    fun onKey(event: KeyEvent): Boolean {
        val from = focused ?: return false
        val modified = event.isCtrlPressed || event.isAltPressed || event.isMetaPressed || event.isShiftPressed
        if (event.type != KeyEventType.KeyDown || modified) return false
        val forward =
            when (event.key) {
                Key.DirectionDown -> true
                Key.DirectionUp -> false
                else -> return false
            }
        scope.launch { step(from, forward) }
        return true
    }

    private suspend fun step(
        from: Long,
        forward: Boolean,
    ) {
        // One step at a time: a key held down waits for the selection it asked for
        if (!stepping.tryLock()) return
        try {
            // The selection moved on some other way (the text, the table of contents, a search): the arrows step no more
            if (awaitPassage(from) { content().selectedPassage }) {
                stepFrom(from, forward)
            } else {
                focused = null
            }
        } finally {
            stepping.unlock()
        }
    }

    // The comment after [from] or before it in its commentary that the library ties to a line of the book, selected as
    // the passage of that line
    private suspend fun stepFrom(
        from: Long,
        forward: Boolean,
    ) {
        val book = bookId() ?: return
        val line = content().primaryLine ?: return
        var next = runSuspendCatching { repository.getLine(from) }.getOrNull()?.let { neighbourOf(it, forward) }
        // A comment the library ties to no line of the book is passed over
        repeat(MOST_PASSED) {
            val comment = next ?: return
            val base = baseOf(repository, book, comment.id) { it == line.id }
            if (base != null) {
                val baseLine = if (base.first == line.id) line else runSuspendCatching { repository.getLine(base.first) }.getOrNull()
                focused = comment.id
                select(baseLine ?: return, comment.id, base.second)
                awaitPassage(comment.id) { content().selectedPassage }
                return
            }
            next = neighbourOf(comment, forward)
        }
    }

    private suspend fun neighbourOf(
        comment: Line,
        forward: Boolean,
    ): Line? =
        runSuspendCatching {
            if (forward) {
                repository.getNextLine(comment.bookId, comment.lineIndex)
            } else {
                repository.getPreviousLine(comment.bookId, comment.lineIndex)
            }
        }.getOrNull()

    // The comment [comment] of [commentBook] as the passage of [line], which it is on
    private suspend fun select(
        line: Line,
        comment: Long,
        commentBook: Long,
    ) {
        val anchors = withContext(Dispatchers.IO) { anchorsOf(line, comment) }
        onEvent(BookContentEvent.PassageSelected(line, SelectedPassage(line.id, anchors, setOf(comment), setOf(commentBook))))
    }
}

/** The comment focused in the commentaries pane, for its columns; null outside one ([CommentFocusArea]). */
internal val LocalCommentFocus = staticCompositionLocalOf<CommentFocus?> { null }

/**
 * A commentaries pane of the tab [uiState] ([content]), whose comments a click focuses and the arrows then step
 * through ([CommentFocus]): it holds the keys, around its columns.
 */
@Composable
internal fun CommentFocusArea(
    uiState: BookContentState,
    onEvent: (BookContentEvent) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val repository = LocalAppGraph.current.repository
    val scope = rememberCoroutineScope()
    val state by rememberUpdatedState(uiState.content)
    val bookId by rememberUpdatedState(uiState.navigation.selectedBook?.id)
    val currentOnEvent by rememberUpdatedState(onEvent)
    val focus = remember(repository, scope) { CommentFocus(repository, scope, { state }, { bookId }) { currentOnEvent(it) } }
    Box(
        modifier
            .focusRequester(focus.keys)
            // A stop of Tab's only while a comment is focused
            .focusProperties { canFocus = focus.focused != null }
            .focusable()
            .onKeyEvent(focus::onKey),
    ) {
        CompositionLocalProvider(LocalCommentFocus provides focus, content = content)
    }
}

/**
 * A click on the comment [commentary] focuses it ([CommentFocus.focus]): a plain one of the primary button, not a drag
 * that selects its words, nor one with Ctrl, which opens it, or Shift, which extends a selection.
 */
internal fun Modifier.focusOnClick(
    focus: CommentFocus?,
    commentary: CommentaryWithText,
): Modifier =
    if (focus == null) {
        this
    } else {
        pointerInput(focus, commentary.link.id) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val modifiers = currentEvent.keyboardModifiers
                val modified = modifiers.isCtrlPressed || modifiers.isMetaPressed || modifiers.isShiftPressed
                if (!currentEvent.buttons.isPrimaryPressed || modified) return@awaitEachGesture
                val up = waitForUpOrCancellation() ?: return@awaitEachGesture
                if ((up.position - down.position).getDistance() <= viewConfiguration.touchSlop) focus.focus(commentary)
            }
        }
    }

/**
 * The anchors of [line]'s passage that [comment] explains, as the text's segments have them, where the book's anchors
 * lead to it; else anchors of its own, which no segment of the text has (as the daf's passages).
 */
internal fun anchorsOf(
    line: Line,
    comment: Long,
): Set<CommentAnchor> {
    val index = commentAnchorIndex(line.bookId)
    val leading = index.of(line.id).filterValues { comment in it.lineIds }.keys
    if (leading.isEmpty()) return setOf(CommentAnchor(FOCUSED_COMMENT, comment.toInt()))
    val segments = buildAnnotatedFromHtml(line.content, ANCHORS_TEXT_SIZE, anchorCommentators = index.commentators).commentSegments()
    return segments.firstOrNull { segment -> segment.anchors.any { it in leading } }?.anchors ?: leading
}

/** The comments tied to no line of the book that one step passes over at most. */
private const val MOST_PASSED = 20

private const val FOCUSED_COMMENT = "comment"

// The size the line's text is parsed at for its segments, which do not depend on it
private const val ANCHORS_TEXT_SIZE = 16f
