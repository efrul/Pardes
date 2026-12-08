package io.github.kdroidfilter.seforimapp.features.settings.downloads

import io.github.kdroidfilter.seforimapp.core.settings.AppSettings
import io.github.kdroidfilter.seforimapp.features.settings.navigation.SettingsDestination
import io.github.kdroidfilter.seforimapp.framework.desktop.DesktopManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.seconds

private val FOCUS_WAIT = 5.seconds

/**
 * [StartOffers.openAtStart] over the app's windows (main.kt): once the session is [restored], over a window of
 * [desktopManager] (the focused one, unless none is within a few seconds), and after an update dialog shown at start
 * ([updateDialogVisible]). Kept apart from StartOffers, which Pardes for Android compiles as it is, with one window.
 */
suspend fun StartOffers.openAtStart(
    appSettings: AppSettings,
    restored: Flow<Boolean>,
    desktopManager: DesktopManager,
    updateDialogVisible: Flow<Boolean>,
    open: (SettingsDestination) -> Unit,
) {
    openAtStart(
        appSettings,
        ready = {
            restored.first { it }
            desktopManager.windows.first { it.isNotEmpty() }
            withTimeoutOrNull(FOCUS_WAIT) { desktopManager.focusedWindowId.first { it.isNotEmpty() } }
            updateDialogVisible.first { !it }
        },
        open = open,
    )
}
