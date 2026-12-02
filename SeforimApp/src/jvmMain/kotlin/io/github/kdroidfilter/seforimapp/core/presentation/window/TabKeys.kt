package io.github.kdroidfilter.seforimapp.core.presentation.window

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import io.github.kdroidfilter.seforim.tabs.TabsEvents
import io.github.kdroidfilter.seforim.tabs.TabsViewModel
import io.github.kdroidfilter.seforimapp.core.presentation.tabs.tabSwitcherKey
import io.github.kdroidfilter.seforimapp.features.search.searchAnywhereKey
import io.github.kdroidfilter.seforimapp.framework.desktop.LocalOpenWindow

/**
 * The window's tab shortcuts ([tabKeyAction]) for [tabsViewModel]'s strip, in the window's layout direction: a key
 * event taken, or not. Ctrl/Cmd+Tab is among them, from the right in a right-to-left strip as Chrome reads it in Hebrew
 * (Zayit's own went from the left).
 */
@Composable
internal fun rememberTabKeys(tabsViewModel: TabsViewModel): (KeyEvent) -> Boolean {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    // The search from anywhere's key is the window's too (request 85): it opens the bar, and closes it
    val openWindow = LocalOpenWindow.current
    return remember(tabsViewModel, rtl, openWindow) {
        keys@{ event ->
            // The tabs are listed while Ctrl stays down after Ctrl+Tab, the one marked selected when it is let go
            // (request 95)
            if (openWindow.tabSwitcherKey(event, rtl)) return@keys true
            if (openWindow.searchAnywhereKey(event)) return@keys true
            val ctrl = event.isCtrlPressed || event.isMetaPressed
            val state = tabsViewModel.state.value
            val action =
                if (event.type == KeyEventType.KeyDown && ctrl && !event.isAltPressed) {
                    tabKeyAction(event.key, event.isShiftPressed, state.selectedTabIndex, state.tabs.size, rtl)
                } else {
                    null
                }
            when (action) {
                is TabKeyAction.Select -> tabsViewModel.onEvent(TabsEvents.OnSelect(action.index))
                is TabKeyAction.Move -> tabsViewModel.onEvent(TabsEvents.OnReorder(state.selectedTabIndex, action.index))
                null -> Unit
            }
            action != null
        }
    }
}
