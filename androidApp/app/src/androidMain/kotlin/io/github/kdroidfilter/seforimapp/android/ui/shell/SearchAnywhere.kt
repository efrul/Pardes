package io.github.kdroidfilter.seforimapp.android.ui.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.kdroidfilter.seforimapp.android.ZayitApplication
import io.github.kdroidfilter.seforimapp.android.ui.AppViewModel
import io.github.kdroidfilter.seforimapp.android.ui.Destination
import io.github.kdroidfilter.seforimapp.android.ui.search.NextSearchModeSwitch
import io.github.kdroidfilter.seforimapp.android.ui.search.SearchBarActions
import io.github.kdroidfilter.seforimapp.android.ui.search.SearchBarViewModel
import io.github.kdroidfilter.seforimapp.android.ui.search.UnifiedSearchBar
import io.github.kdroidfilter.seforimapp.android.ui.theme.Zayit
import io.github.kdroidfilter.seforimapp.features.search.OpensIn
import io.github.kdroidfilter.seforimapp.features.search.closesSearchAnywhere
import io.github.kdroidfilter.seforimapp.features.search.domain.AuthorNames
import io.github.kdroidfilter.seforimapp.features.search.rememberHeldKeys
import io.github.kdroidfilter.seforimlibrary.core.models.Book
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlin.math.roundToInt

// Pardes desktop's search from anywhere (features/search/SearchAnywhere.kt, requests 85 and 96 of its stage 3): the
// Home's search bar opened over any screen by Ctrl+L, as a browser's address bar is, with no button of its own. What it
// finds opens in the tab it was opened over, or where the keys held as it is chosen say (desktop's keys of it, which
// the build compiles as they are: SearchAnywhereKeys.kt). One window here: what desktop opens in a new window opens in
// a new tab.

/**
 * The search from anywhere, over the window while [visible]: under the tablet's title bar (the box's place; on a
 * phone, under the status bar), in the window's upper third, as desktop's. A book it opens in its tab is shown in the
 * books' tree ([onRevealBook]), as the Home's bar's is.
 */
@Composable
fun SearchAnywhere(visible: Boolean, wide: Boolean, appVm: AppViewModel, onRevealBook: (Book) -> Unit, onDismiss: () -> Unit) {
    val view = LocalView.current
    val statusBar = WindowInsets.statusBars.getTop(LocalDensity.current)
    // The title bar's bottom, in the window: from the box's place, its bounds being those of no room at all
    var titleBarBottom by remember { mutableIntStateOf(0) }
    Box(Modifier.onGloballyPositioned { titleBarBottom = it.positionInWindow().y.roundToInt() + it.size.height }) {
        if (visible) {
            // The window's size, read outside the popup, whose own is what it holds
            val window = IntSize(view.rootView.width, view.rootView.height)
            Popup(
                popupPositionProvider = WindowOrigin,
                onDismissRequest = onDismiss,
                // A press beside the bar closes it here (SearchAnywhereLayer): the bar's suggestions are a popup of
                // their own, and a press on them is not one outside. Over the status bar too, so that the layer is
                // the window's, from its corner
                properties = PopupProperties(focusable = true, dismissOnClickOutside = false, clippingEnabled = false),
            ) {
                SearchAnywhereLayer(window, maxOf(titleBarBottom, statusBar), wide, appVm, onRevealBook, onDismiss)
            }
        }
    }
}

// The whole window, from its corner: the layer takes every press beside the bar
private object WindowOrigin : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset = IntOffset.Zero
}

private val BarShape = RoundedCornerShape(12.dp)
private val BarMaxWidth = 640.dp
private val BarGap = 6.dp
private val PhoneMargin = 12.dp

/**
 * The bar in the middle of the window's upper third, a share of its height down it and never over the title bar or
 * the status bar ([top], in pixels), as desktop's; a tablet's a share of the window's width, a phone's the screen's but
 * its margins. A press anywhere beside it closes it.
 */
@Composable
private fun SearchAnywhereLayer(
    window: IntSize,
    top: Int,
    wide: Boolean,
    appVm: AppViewModel,
    onRevealBook: (Book) -> Unit,
    onDismiss: () -> Unit,
) {
    val density = LocalDensity.current
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    val width = with(density) { window.width.toDp() }
    val height = with(density) { window.height.toDp() }
    Box(
        Modifier.size(width, height).pointerInput(Unit) { detectTapGestures { currentOnDismiss() } },
        contentAlignment = Alignment.TopCenter,
    ) {
        val barWidth = if (wide) width * BAR_WIDTH_SHARE else width - PhoneMargin * 2
        val barTop = with(density) { maxOf(top.toDp() + BarGap, height * BAR_TOP_SHARE) }
        SearchAnywhereBar(
            modifier = Modifier.padding(top = barTop).width(barWidth.coerceAtMost(BarMaxWidth)),
            wide = wide,
            appVm = appVm,
            onRevealBook = onRevealBook,
            onDismiss = onDismiss,
        )
    }
}

@Composable
private fun SearchAnywhereBar(
    modifier: Modifier,
    wide: Boolean,
    appVm: AppViewModel,
    onRevealBook: (Book) -> Unit,
    onDismiss: () -> Unit,
) {
    val app = LocalContext.current.applicationContext as ZayitApplication
    val c = Zayit.colors
    // The bar's own state, as a results page's has its own; gone with the bar (desktop's newSearchBarViewModel)
    val owner = remember { BarViewModels() }
    DisposableEffect(owner) { onDispose { owner.viewModelStore.clear() } }
    val vm: SearchBarViewModel =
        viewModel(
            viewModelStoreOwner = owner,
            factory = SearchBarViewModel.factory(app.libraryStore.repository(), app.search, pdfBooks = app.pdfBookStore),
        )
    val currentOnRevealBook by rememberUpdatedState(onRevealBook)
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    // The keys held as a row is chosen: where it opens (desktop's request 96)
    val held = rememberHeldKeys()
    val actions = remember(appVm, held) {
        // What the bar found, opened where the keys held say, a book in its tab shown in the tree; then the bar is done
        fun open(destination: Destination, title: String, book: Book? = null) {
            if (held.opensIn() == OpensIn.Place) {
                book?.let { currentOnRevealBook(it) }
                appVm.openInCurrentTab(destination, title)
            } else {
                appVm.openInNewTab(destination, title)
            }
            currentOnDismiss()
        }
        SearchBarActions(
            openBook = { book, lineId -> open(Destination.Book(book.id, lineId, book.title), book.title, book) },
            openAuthor = { author ->
                val name = AuthorNames.display(author.name)
                open(Destination.Author(author.id, name), name)
            },
            textSearch = { query, scope, extended -> open(Destination.Search(query, scope = scope, globalExtended = extended), query) },
            openDestination = { destination ->
                when (destination) {
                    is Destination.Book -> open(destination, destination.title)
                    is Destination.Search -> open(destination, destination.query)
                    else -> Unit
                }
            },
        )
    }
    // A workspace's link opens its workspace (the bar does it itself): the bar is done then too
    LaunchedEffect(appVm) {
        appVm.state.map { it.activeWorkspaceId }.distinctUntilChanged().drop(1).collect { currentOnDismiss() }
    }
    // The field has the keys as the bar opens, with no wait for the Home's own bar's (desktop's request 96)
    val barFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        runCatching { barFocus.requestFocus() }
    }
    Column(
        modifier
            .shadow(16.dp, BarShape)
            .background(c.panel, BarShape)
            .border(1.dp, c.panelBorder, BarShape)
            // A press on the bar's own frame is not one beside it
            .pointerInput(Unit) { detectTapGestures { } }
            .onPreviewKeyEvent { event ->
                if (event.key == Key.Enter || event.key == Key.NumPadEnter) held.noteEnter()
                closesSearchAnywhere(event).also { if (it) onDismiss() }
            }.padding(12.dp),
    ) {
        UnifiedSearchBar(
            vm = vm,
            actions = actions,
            wide = wide,
            autoFocus = false,
            fieldFocus = barFocus,
            // The mode of the next search, which it takes once (Pardes desktop NextSearchModeSwitch)
            trailing = { NextSearchModeSwitch() },
        )
    }
}

// The bar's ViewModel's store, cleared as the bar closes
private class BarViewModels : ViewModelStoreOwner {
    override val viewModelStore = ViewModelStore()
}

private const val BAR_WIDTH_SHARE = 0.6f

/** How far down the window the bar's top is, of the window's height: the bar in the window's upper third. */
private const val BAR_TOP_SHARE = 0.2f
