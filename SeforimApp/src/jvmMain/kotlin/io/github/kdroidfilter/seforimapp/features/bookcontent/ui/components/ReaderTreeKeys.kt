package io.github.kdroidfilter.seforimapp.features.bookcontent.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import io.github.kdroidfilter.seforimapp.core.presentation.window.focusStops
import io.github.kdroidfilter.seforimapp.features.bookcontent.state.NavigationState
import io.github.kdroidfilter.seforimapp.framework.desktop.LocalOpenWindow
import io.github.kdroidfilter.seforimapp.framework.di.AppScope
import io.github.kdroidfilter.seforimapp.framework.di.LocalAppGraph
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update

// Pardes (request 47 of docs/DESKTOP_STAGE3_PLAN.md): the trees' keys (TreeKeys.kt) in the reader's window, a tree of
// one of its panes as a part its focus keys stop at, which takes the keyboard's focus as the pane opens, and the book
// tree's row selected, from the reader's state; kept apart from TreeKeys.kt, which Pardes for Android compiles as it is,
// in trees of its own.

/**
 * The tree of [keys] in a reader's pane: a part its window's focus keys stop at while the pane is docked in it, which
 * takes the keyboard's focus once drawn when the pane was just opened ([PaneFocusRequests], by [LocalPaneFocusKey]).
 */
@Composable
internal fun TreePaneFocus(keys: TreeKeys) {
    // Only in a reader's pane, which has the graph (a test of the tree alone has neither)
    val focusKey = LocalPaneFocusKey.current
    if (focusKey != null) {
        // A pane pulled out is drawn in a window of its own, which has no OpenWindow and none of its window's keys
        if (LocalPaneSatellite.current?.isDocked != false) TreeFocusStop(keys)
        val requests = LocalAppGraph.current.paneFocusRequests
        LaunchedEffect(keys, focusKey) {
            requests.await(focusKey)
            // Once the tree is laid out, its focus requester attached
            withFrameNanos { }
            runCatching { keys.focusRequester.requestFocus() }
        }
    }
}

// The tree of [keys] as a part its window's focus keys stop at, while drawn
@Composable
private fun TreeFocusStop(keys: TreeKeys) {
    val stops = LocalOpenWindow.current.focusStops
    DisposableEffect(keys, stops) {
        stops.add(keys.stop)
        onDispose { stops.remove(keys.stop) }
    }
}

/** The pane a tree is drawn in, by its window and its own id ("<window>:<pane>"), for [PaneFocusRequests]; none outside one. */
val LocalPaneFocusKey = staticCompositionLocalOf<String?> { null }

/**
 * The panes asked to give their tree the keyboard's focus once drawn: a window's book tree or contents just opened by
 * the user (its button, Ctrl/Cmd+B), as a code editor's tree takes the focus as it opens; by "<window>:<pane>", each
 * request once.
 */
@Inject
@SingleIn(AppScope::class)
class PaneFocusRequests {
    private val pending = MutableStateFlow<Set<String>>(emptySet())

    /** The panes of these [keys] were just opened. */
    fun opened(keys: Collection<String>) {
        if (keys.isNotEmpty()) pending.update { it + keys }
    }

    // Waits for a request for [key], and takes it
    internal suspend fun await(key: String) {
        pending.first { key in it }
        pending.update { it - key }
    }
}

/**
 * The book tree's key of its row selected: the book's ([bookOverride], else the selected book's), else the category's
 * ([categoryOverride], else the selected category's); null with neither.
 */
fun NavigationState.treeSelectedKey(
    bookOverride: Long? = null,
    categoryOverride: Long? = null,
): String? =
    (bookOverride ?: selectedBook?.id)?.let { "book_$it" }
        ?: (categoryOverride ?: selectedCategory?.id)?.let { "category_$it" }
