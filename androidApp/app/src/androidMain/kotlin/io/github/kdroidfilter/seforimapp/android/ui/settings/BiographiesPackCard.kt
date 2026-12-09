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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kdroidfilter.seforimapp.android.ui.components.AccentButton
import io.github.kdroidfilter.seforimapp.android.ui.components.OutlineButton
import io.github.kdroidfilter.seforimapp.android.ui.onboarding.DesktopStrings
import io.github.kdroidfilter.seforimapp.android.ui.theme.Zayit
import io.github.kdroidfilter.seforimapp.features.biographies.BiographiesDownloads
import io.github.kdroidfilter.seforimapp.features.biographies.BiographiesPack
import kotlinx.coroutines.flow.map

// Port of Pardes desktop's features/biographies/BiographiesPackCard.kt (44ea7afc): abaye's biographies beside the library,
// in Settings › ניהול נתונים, and the hint the biographies' tool shows while they are missing, with the download and the
// import in place (his release's file brought from another computer: PickedFiles.kt, the picker gives no path). His
// credit and licence on the card, as his licence asks.

/**
 * Settings › ניהול נתונים: abaye's biographies beside the library (BiographiesPack): what the folder has, whether his
 * latest release is newer, its download or its update, its import from a file, its removal, and his credit and licence.
 */
@Composable
internal fun BiographiesPackCard() {
    val downloads = BiographiesDownloads.shared
    val state by downloads.state.collectAsState()
    val pick = rememberPackImport(downloads)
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
        PackButtons(state, downloads, pick)
        Text(
            DesktopStrings.biographiesPackOffline.format(
                isolatedFile(BiographiesPack.REPOSITORY.removePrefix("https://") + "/releases"),
                isolatedFile(BiographiesPack.FILE_NAME),
            ),
            fontSize = 12.sp,
            lineHeight = 17.sp,
            color = c.textSecondary,
        )
        Text(DesktopStrings.biographiesCredit + " · " + DesktopStrings.biographiesLicense, fontSize = 12.sp, lineHeight = 17.sp, color = c.textSecondary)
    }
}

/** Where the biographies' tool shows they are missing: what they are, and their download and import in place. */
@Composable
internal fun BiographiesPackHint(modifier: Modifier = Modifier) {
    val downloads = BiographiesDownloads.shared
    val state by downloads.state.collectAsState()
    val pick = rememberPackImport(downloads)
    LaunchedEffect(Unit) { downloads.refresh() }
    val c = Zayit.colors
    Column(modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(DesktopStrings.biographiesPackNeeded, fontSize = 13.sp, lineHeight = 19.sp, color = c.textSecondary)
        PackWork(state)
        PackButtons(state, downloads, pick, removable = false)
        Text(DesktopStrings.biographiesCredit, fontSize = 12.sp, color = c.textSecondary)
    }
}

// The picker of his release's file, gzipped as it is or not, which [downloads] imports
@Composable
private fun rememberPackImport(downloads: BiographiesDownloads): () -> Unit {
    val importing = remember(downloads) { downloads.state.map { it.importing } }
    return rememberFilesImport(multiple = false, importing = importing) { files -> downloads.importFile(files.single()) }
}

// The download or the update while the release is newer, its cancel while it goes on, the import of a file, offline too,
// and the removal of the folder's biographies where they can be removed
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PackButtons(
    state: BiographiesDownloads.State,
    downloads: BiographiesDownloads,
    pick: () -> Unit,
    removable: Boolean = true,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        when {
            state.downloading -> OutlineButton(DesktopStrings.biographiesPackCancel, downloads::cancel)
            state.newer && !state.importing ->
                AccentButton(
                    if (state.installed == null) DesktopStrings.biographiesPackDownload else DesktopStrings.biographiesPackUpdate,
                    downloads::download,
                )
        }
        if (!state.downloading && !state.importing) OutlineButton(DesktopStrings.biographiesPackImport, pick)
        if (removable && state.installed != null && !state.downloading && !state.importing) {
            OutlineButton(DesktopStrings.biographiesPackRemove, downloads::remove)
        }
    }
}

// That the download or the import goes on, or why the last check, download or import stopped
@Composable
private fun ColumnScope.PackWork(state: BiographiesDownloads.State) {
    val c = Zayit.colors
    if (state.downloading || state.importing) {
        // The bundle is a few megabytes, read in one go: no measure of it to show
        LinearProgressIndicator(Modifier.fillMaxWidth(), color = c.accent, trackColor = c.divider)
        Text(
            if (state.downloading) DesktopStrings.biographiesPackDownloading else DesktopStrings.biographiesPackImporting,
            fontSize = 12.sp,
            color = c.textSecondary,
        )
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
