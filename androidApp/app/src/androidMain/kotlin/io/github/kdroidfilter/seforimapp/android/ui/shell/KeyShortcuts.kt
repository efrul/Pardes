package io.github.kdroidfilter.seforimapp.android.ui.shell

import android.view.KeyEvent
import android.view.KeyboardShortcutGroup
import android.view.KeyboardShortcutInfo
import androidx.compose.ui.input.key.Key
import androidx.compose.runtime.staticCompositionLocalOf
import io.github.kdroidfilter.seforimapp.android.data.AppPrefs
import io.github.kdroidfilter.seforimapp.android.ui.AppViewModel
import io.github.kdroidfilter.seforimapp.android.ui.Destination
import io.github.kdroidfilter.seforimapp.android.ui.Overlay
import io.github.kdroidfilter.seforimapp.core.presentation.window.TabKeyAction
import io.github.kdroidfilter.seforimapp.core.presentation.window.tabKeyAction
import io.github.kdroidfilter.seforimapp.features.search.isSearchAnywhereKey
import androidx.compose.ui.input.key.KeyEvent as ComposeKeyEvent

/**
 * Hardware-keyboard shortcuts (tablets, DeX, Chromebooks). MainActivity forwards every key press here before the
 * views see it, so the shortcuts work whatever has the focus; ZayitApp installs the [handler] while it is shown.
 *
 * [fallback] gets the key presses no view used (MainActivity.onKeyDown), as desktop's window onKeyEvent gets what the
 * focused component leaves: the front reader tab's book shortcuts, so they work when nothing has the focus, a field
 * that has it still getting its keys first (desktop 0.6.5 f96e98f3).
 *
 * [switcher] gets every key before them, pressed and let go: Pardes desktop's tabs' list of Ctrl+Tab, whose tab is
 * selected when Ctrl is let go (TabSwitcher.kt).
 */
class KeyShortcuts {
    var handler: ((KeyEvent) -> Boolean)? = null
    var fallback: ((KeyEvent) -> Boolean)? = null
    var switcher: ((KeyEvent) -> Boolean)? = null

    fun dispatch(event: KeyEvent): Boolean =
        switcher?.invoke(event) == true || (event.action == KeyEvent.ACTION_DOWN && handler?.invoke(event) == true)

    fun dispatchUnused(event: KeyEvent): Boolean = event.action == KeyEvent.ACTION_DOWN && fallback?.invoke(event) == true
}

/** The activity's [KeyShortcuts], for the screens that add their own keys to [KeyShortcuts.fallback]. */
val LocalKeyShortcuts = staticCompositionLocalOf<KeyShortcuts?> { null }

/** What the shortcuts do that lives in ZayitApp's own state. */
class ShellKeyActions(
    val toggleTabSearch: () -> Unit,
    val toggleFullscreen: () -> Unit,
    val toggleSearchAnywhere: () -> Unit,
)

/**
 * The desktop window shortcuts (0.6.10 core/presentation/window/MainAppWindow.kt 362-482) and the zoom and find keys
 * of core/presentation/utils/WindowUtils.kt processKeyShortcuts, without the macOS variants, and Pardes desktop's
 * Ctrl+L. Ctrl+N makes a new workspace, as Ctrl+Alt+N (one window on Android). Returns true when the key was used.
 */
fun handleShellShortcut(event: KeyEvent, appVm: AppViewModel, prefs: AppPrefs, actions: ShellKeyActions): Boolean {
    val ctrl = event.isCtrlPressed
    val shift = event.isShiftPressed
    val alt = event.isAltPressed
    val code = event.keyCode
    // Chrome's tab keys (Pardes desktop's tabKeyAction, request 47): Ctrl with Tab or Page Down the next tab, Shift+Tab or
    // Page Up the one before, 1 to 8 the tab at that place and 9 the last, Shift+Page Down or Up the tab moved one place
    if (ctrl && !alt && tabKey(event, appVm)) return true
    // Pardes desktop's search from anywhere (request 85): Ctrl+L, as a browser's address bar, opens and closes it
    if (isSearchAnywhereKey(ComposeKeyEvent(event))) {
        actions.toggleSearchAnywhere()
        return true
    }
    when {
        ctrl && shift && code == KeyEvent.KEYCODE_W -> appVm.closeAll()
        ctrl && shift && code == KeyEvent.KEYCODE_T -> appVm.reopenClosedTab()
        ctrl && code == KeyEvent.KEYCODE_W -> appVm.closeSelectedTab(repeat = event.repeatCount > 0)
        ctrl && shift && code == KeyEvent.KEYCODE_A -> actions.toggleTabSearch()
        ctrl && !shift && code == KeyEvent.KEYCODE_H -> appVm.showPage(Destination.History)
        ctrl && shift && code == KeyEvent.KEYCODE_O -> appVm.showPage(Destination.Favorites)
        ctrl && alt && code == KeyEvent.KEYCODE_DPAD_RIGHT -> appVm.switchWorkspaceRelative(1)
        ctrl && alt && code == KeyEvent.KEYCODE_DPAD_LEFT -> appVm.switchWorkspaceRelative(-1)
        ctrl && code == KeyEvent.KEYCODE_N -> appVm.createWorkspace()
        ctrl && code == KeyEvent.KEYCODE_T -> appVm.newHomeTab()
        alt && code == KeyEvent.KEYCODE_MOVE_HOME -> appVm.goHome()
        ctrl && code == KeyEvent.KEYCODE_COMMA -> if (appVm.state.value.overlays.lastOrNull() !is Overlay.Settings) appVm.push(Overlay.Settings())
        code == KeyEvent.KEYCODE_F11 && !ctrl && !alt -> actions.toggleFullscreen()
        // Find-in-page of the current tab (desktop showFindBar): left alone where the tab has none.
        ctrl && code == KeyEvent.KEYCODE_F -> return appVm.requestFind()
        ctrl && code in ZOOM_IN -> prefs.setTextSize(prefs.textSize.value + TEXT_SIZE_INCREMENT)
        ctrl && code in ZOOM_OUT -> prefs.setTextSize(prefs.textSize.value - TEXT_SIZE_INCREMENT)
        else -> return false
    }
    return true
}

// The tab shortcut [event] is, done on the app's tabs; false for another key. The strip lays its first tab on the right
// in Hebrew, where it is read first: desktop's places as read are the tabs' own order, its rtl false
private fun tabKey(event: KeyEvent, appVm: AppViewModel): Boolean {
    val s = appVm.state.value
    val action = tabKeyAction(Key(event.keyCode), event.isShiftPressed, s.selectedIndex, s.tabs.size, rtl = false) ?: return false
    when (action) {
        is TabKeyAction.Select -> appVm.selectTab(action.index)
        is TabKeyAction.Move -> appVm.moveTab(s.selectedIndex, action.index)
    }
    return true
}

private val ZOOM_IN = setOf(KeyEvent.KEYCODE_PLUS, KeyEvent.KEYCODE_NUMPAD_ADD, KeyEvent.KEYCODE_EQUALS)
private val ZOOM_OUT = setOf(KeyEvent.KEYCODE_MINUS, KeyEvent.KEYCODE_NUMPAD_SUBTRACT)

/** Desktop AppSettings.TEXT_SIZE_INCREMENT. */
private const val TEXT_SIZE_INCREMENT = 2f

/** The shortcuts as the system's keyboard-shortcuts helper (Meta+/) lists them, with desktop's labels. */
fun shellKeyboardShortcuts(): KeyboardShortcutGroup {
    val ctrl = KeyEvent.META_CTRL_ON
    val shift = KeyEvent.META_SHIFT_ON
    fun item(label: String, key: Int, meta: Int) = KeyboardShortcutInfo(label, key, meta)
    return KeyboardShortcutGroup(
        "פרדס",
        listOf(
            item("לשונית חדשה", KeyEvent.KEYCODE_T, ctrl),
            item("סגור לשונית", KeyEvent.KEYCODE_W, ctrl),
            item("סגור את כל הלשוניות", KeyEvent.KEYCODE_W, ctrl or shift),
            item("הלשונית הבאה", KeyEvent.KEYCODE_PAGE_DOWN, ctrl),
            item("הלשונית הקודמת", KeyEvent.KEYCODE_PAGE_UP, ctrl),
            item("הלשונית הראשונה (עד השמינית: 1 עד 8)", KeyEvent.KEYCODE_1, ctrl),
            item("הלשונית האחרונה", KeyEvent.KEYCODE_9, ctrl),
            item("הזזת הלשונית מקום אחד הלאה", KeyEvent.KEYCODE_PAGE_DOWN, ctrl or shift),
            item("הזזת הלשונית מקום אחד אחורה", KeyEvent.KEYCODE_PAGE_UP, ctrl or shift),
            item("פתח מחדש לשונית שנסגרה", KeyEvent.KEYCODE_T, ctrl or shift),
            item("חיפוש בלשוניות ובהיסטוריה", KeyEvent.KEYCODE_A, ctrl or shift),
            item("חיפוש מכל מקום", KeyEvent.KEYCODE_L, ctrl),
            item("הצג את כל ההיסטוריה", KeyEvent.KEYCODE_H, ctrl),
            item("הצג את כל המועדפים", KeyEvent.KEYCODE_O, ctrl or shift),
            item("חפש בעמוד", KeyEvent.KEYCODE_F, ctrl),
            item("הגדל טקסט", KeyEvent.KEYCODE_EQUALS, ctrl),
            item("הקטן טקסט", KeyEvent.KEYCODE_MINUS, ctrl),
            item("עבור לדף הבית", KeyEvent.KEYCODE_MOVE_HOME, KeyEvent.META_ALT_ON),
            item("פתח הגדרות", KeyEvent.KEYCODE_COMMA, ctrl),
            item("מרחב חדש", KeyEvent.KEYCODE_N, ctrl or KeyEvent.META_ALT_ON),
        ),
    )
}
