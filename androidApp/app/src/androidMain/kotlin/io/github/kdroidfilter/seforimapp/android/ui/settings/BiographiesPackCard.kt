package io.github.kdroidfilter.seforimapp.android.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kdroidfilter.seforimapp.android.ui.components.AccentButton
import io.github.kdroidfilter.seforimapp.android.ui.components.OutlineButton
import io.github.kdroidfilter.seforimapp.android.ui.onboarding.DesktopStrings
import io.github.kdroidfilter.seforimapp.android.ui.theme.Zayit
import io.github.kdroidfilter.seforimapp.features.biographies.BiographiesDownloads

// Port of Pardes desktop's features/biographies/BiographiesPackCard.kt (763a4ce4): abaye's biographies beside the library,
// in Settings › ניהול נתונים, and the hint the biographies' tool shows while they are missing, with the download in place.
// His credit and licence on the card, as his licence asks.

/**
 * Settings › ניהול נתונים: abaye's biographies beside the library (BiographiesPack): what the folder has, whether his
 * latest release is newer, its download or its update, its removal, and his credit and licence.
 */
@Composable
internal fun BiographiesPackCard() {
    val downloads = BiographiesDownloads.shared
    val state by downloads.state.collectAsState()
    LaunchedEffect(Unit) { downloads.refresh() }
    val c = Zayit.colors
    SettingsCard(title = DesktopStrings.biographiesPackTitle) {
        Text(DesktopStrings.biographiesPackDescription, fontSize = 13.sp, lineHeight = 19.sp, color = c.textSecondary)
        val release = state.release?.let { " · " + DesktopStrings.biographiesPackRelease.format(it) }.orEmpty()
        Text(
            if (state.installed != null) DesktopStrings.biographiesPackInstalled.format(state.cards) + release else DesktopStrings.biographiesPackMissing,
            fontSize = 14.sp,
            color = c.text,
        )
        Text(availableText(state), fontSize = 13.sp, color = c.textSecondary)
        PackWork(state)
        PackButtons(state, downloads)
        Text(DesktopStrings.biographiesCredit + " · " + DesktopStrings.biographiesLicense, fontSize = 12.sp, lineHeight = 17.sp, color = c.textSecondary)
    }
}

/** Where the biographies' tool shows they are missing: what they are, and their download in place. */
@Composable
internal fun BiographiesPackHint(modifier: Modifier = Modifier) {
    val downloads = BiographiesDownloads.shared
    val state by downloads.state.collectAsState()
    LaunchedEffect(Unit) { downloads.refresh() }
    val c = Zayit.colors
    Column(modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(DesktopStrings.biographiesPackNeeded, fontSize = 13.sp, lineHeight = 19.sp, color = c.textSecondary)
        PackWork(state)
        PackButtons(state, downloads, removable = false)
        Text(DesktopStrings.biographiesCredit, fontSize = 12.sp, color = c.textSecondary)
    }
}

// The download or the update while the release is newer, its cancel while it goes on, and the removal of the folder's
// biographies where they can be removed
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PackButtons(
    state: BiographiesDownloads.State,
    downloads: BiographiesDownloads,
    removable: Boolean = true,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        when {
            state.downloading -> OutlineButton(DesktopStrings.biographiesPackCancel, downloads::cancel)
            state.newer ->
                AccentButton(
                    if (state.installed == null) DesktopStrings.biographiesPackDownload else DesktopStrings.biographiesPackUpdate,
                    downloads::download,
                )
        }
        if (removable && state.installed != null && !state.downloading) OutlineButton(DesktopStrings.biographiesPackRemove, downloads::remove)
    }
}

// That the download goes on, or why the last check or download stopped
@Composable
private fun ColumnScope.PackWork(state: BiographiesDownloads.State) {
    val c = Zayit.colors
    if (state.downloading) {
        // The bundle is a few megabytes, read in one go: no measure of it to show
        LinearProgressIndicator(Modifier.fillMaxWidth(), color = c.accent, trackColor = c.divider)
        Text(DesktopStrings.biographiesPackDownloading, fontSize = 12.sp, color = c.textSecondary)
    }
    state.problem?.let { ErrorBanner(DesktopStrings.biographiesPackProblem.format(it), Modifier.fillMaxWidth()) }
}

// What is out: checking, a newer release, or that the folder has the latest
private fun availableText(state: BiographiesDownloads.State): String =
    when {
        state.checking || !state.checked -> DesktopStrings.biographiesPackChecking
        state.latest == null -> ""
        state.newer -> DesktopStrings.biographiesPackAvailable
        else -> DesktopStrings.biographiesPackCurrent
    }
