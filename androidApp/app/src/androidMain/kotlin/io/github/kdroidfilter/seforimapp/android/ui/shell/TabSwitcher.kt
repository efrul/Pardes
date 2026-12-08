package io.github.kdroidfilter.seforimapp.android.ui.shell

import android.view.KeyEvent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import io.github.kdroidfilter.seforimapp.android.ui.AppUiState
import io.github.kdroidfilter.seforimapp.android.ui.AppViewModel
import io.github.kdroidfilter.seforimapp.android.ui.Tab
import io.github.kdroidfilter.seforimapp.android.ui.theme.Zayit
import io.github.kdroidfilter.seforimapp.core.presentation.tabs.tabSwitcherStep
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds
import androidx.compose.ui.input.key.KeyEvent as ComposeKeyEvent

// Pardes desktop's tabs' list of Ctrl+Tab (TabSwitcher.kt, request 95), Android's own drawing over desktop's keys of it
// (TabSwitcherKeys.kt, which the build compiles as it is): while Ctrl stays down after Ctrl+Tab, the tabs are listed,
// each Tab marks the next one, the one marked is selected when Ctrl is let go, and Escape lets the list go.

/**
 * A key [event] for the tabs' list, before the shortcuts ([KeyShortcuts.switcher]): the tab it marks kept in [mark],
 * the one it selects selected; whether it was taken. The strip lays its first tab on the right, where it is read
 * first: desktop's places as read are the tabs' own order, its rtl false (as the shell's other tab keys).
 */
fun tabSwitcherKey(event: KeyEvent, appVm: AppViewModel, mark: MutableState<Int?>): Boolean {
    val s = appVm.state.value
    val step = tabSwitcherStep(ComposeKeyEvent(event), rtl = false, mark.value, s.selectedIndex, s.tabs.size)
    mark.value = step.mark
    step.select?.let(appVm::selectTab)
    return step.taken
}

// Ctrl+Tab let go at once shows no list: it flashes otherwise at every step through the tabs (desktop's)
private val SHOW_AFTER = 180.milliseconds

// Desktop's: as wide as its hidden tabs' menu, as tall as its own list
private val ListWidth = 280.dp
private val ListMaxHeight = 480.dp
private val ListShape = RoundedCornerShape(6.dp)

/**
 * The workspace's tabs, in the order they are read, listed under the title bar in the middle of the screen while Ctrl
 * stays down after Ctrl+Tab, 180 ms on (desktop's TabSwitcher): the one [mark]ed shown and kept in view; a press on a
 * row selects its tab. On a phone, whose top bar is its screen's, the list comes under the status bar.
 */
@Composable
fun TabSwitcher(state: AppUiState, appVm: AppViewModel, mark: MutableState<Int?>) {
    val marked = mark.value
    val held = marked != null
    // A window that lost the keys never hears the Ctrl let go: no tab is selected then
    val focused = LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(focused) { if (!focused) mark.value = null }
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(held) {
        if (held) delay(SHOW_AFTER)
        shown = held
    }
    if (!shown || state.tabs.size < 2) return
    val c = Zayit.colors
    val statusBar = WindowInsets.statusBars.getTop(LocalDensity.current)
    val position = remember(statusBar) { UnderTitleBarMiddle(statusBar) }
    Popup(popupPositionProvider = position, properties = PopupProperties(focusable = false)) {
        Column(
            Modifier
                .width(ListWidth)
                .shadow(8.dp, ListShape)
                .background(c.panel, ListShape)
                .border(1.dp, c.panelBorder, ListShape)
                .padding(4.dp)
                .heightIn(max = ListMaxHeight)
                .verticalScroll(rememberScrollState()),
        ) {
            state.tabs.forEachIndexed { i, tab ->
                TabSwitcherItem(tab, i == marked) {
                    // The list let go first, so that Ctrl let go after it selects nothing more
                    mark.value = null
                    appVm.selectTab(i)
                }
            }
        }
    }
}

// A row, [selected] when marked, as the strip draws its tab (its icon and what it reads); a press selects it
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TabSwitcherItem(tab: Tab, selected: Boolean, onPick: () -> Unit) {
    val c = Zayit.colors
    val inView = remember { BringIntoViewRequester() }
    LaunchedEffect(selected) { if (selected) inView.bringIntoView() }
    Row(
        Modifier
            .fillMaxWidth()
            .bringIntoViewRequester(inView)
            .background(if (selected) c.accentTint else Color.Transparent, RoundedCornerShape(4.dp))
            // The list takes no focus, as desktop's: with a keyboard in use, the first row got it as the list showed
            .focusProperties { canFocus = false }
            .clickable(onClick = onPick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(tabIcon(tab), null, tint = c.text, modifier = Modifier.size(16.dp))
        Text(stripLabel(tab), fontSize = 14.sp, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

// Under the title bar (the list's anchor), never over the status bar ([top], in pixels), in the middle of the screen
private class UnderTitleBarMiddle(private val top: Int) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ) = IntOffset((windowSize.width - popupContentSize.width) / 2, maxOf(anchorBounds.bottom, top))
}
