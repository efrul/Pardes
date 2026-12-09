package io.github.kdroidfilter.seforimapp.android.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kdroidfilter.seforimapp.android.ZayitApplication
import io.github.kdroidfilter.seforimapp.android.ui.components.AccentButton
import io.github.kdroidfilter.seforimapp.android.ui.components.OutlineButton
import io.github.kdroidfilter.seforimapp.android.ui.onboarding.DesktopStrings
import io.github.kdroidfilter.seforimapp.android.ui.theme.Zayit
import io.github.kdroidfilter.seforimapp.features.search.semantic.pack.SemanticPackReleases
import io.github.kdroidfilter.seforimapp.features.sefaria.pack.SefariaDownloads
import io.github.kdroidfilter.seforimapp.features.sefaria.pack.SefariaPack
import io.github.kdroidfilter.seforimapp.features.sefaria.pack.SefariaPackPrompt
import io.github.kdroidfilter.seforimapp.features.sefaria.pack.SefariaPackSettings
import kotlinx.coroutines.flow.map
import java.util.Locale

// Port of Pardes desktop's features/sefaria/pack/SefariaPackCard.kt (44ea7afc, ea683fbc, 04d047af): Sefaria's data and
// abaye's biographies, their one pack beside the library, in Settings › ניהול נתונים, with his credit and licence, whether
// a start offers it while it is missing (StartOffers), marked and brought into view when a start opened the settings for
// it, and the hint a screen of its data shows while it is missing, or while it needs a newer pack (the persons' tool, for
// abaye's cards), with the download or the update in place; its file imported, brought from another computer
// (PickedFiles.kt: the picker gives no path).

/**
 * Settings › ניהול נתונים: Sefaria's data, its pack beside the library (SefariaPack), and abaye's biographies, which it
 * carries, with his credit and licence: what the folder has, the newest pack and its size, its download or its update,
 * its import from a file, its removal, and whether a start offers it while it is missing.
 */
@Composable
internal fun SefariaPackCard() {
    val downloads = SefariaDownloads.shared
    val state by downloads.state.collectAsState()
    val pick = rememberPackImport(downloads)
    val app = LocalContext.current.applicationContext as ZayitApplication
    val prompt by app.appSettings.flow(SefariaPackSettings.prompt).collectAsState()
    LaunchedEffect(Unit) { downloads.refresh() }
    val marked = remember { SefariaPackPrompt.takeFocus() }
    val inView = remember { BringIntoViewRequester() }
    if (marked) {
        // Once the screen is laid out, and again once the check has settled the card's lines
        LaunchedEffect(state.checked) {
            withFrameNanos {}
            inView.bringIntoView()
        }
    }
    val c = Zayit.colors
    SettingsCard(Modifier.bringIntoViewRequester(inView), title = SefariaPackStrings.TITLE, marked = marked) {
        Text(SefariaPackStrings.DESCRIPTION, fontSize = 13.sp, lineHeight = 19.sp, color = c.textSecondary)
        // abaye's credit and licence, as his licence asks wherever his biographies are
        Text(SefariaPackStrings.BIOGRAPHIES, fontSize = 12.sp, lineHeight = 17.sp, color = c.textSecondary)
        Text(
            state.installed?.let { SefariaPackStrings.INSTALLED.format(it) } ?: SefariaPackStrings.MISSING,
            fontSize = 14.sp,
            color = c.text,
        )
        Text(availableText(state), fontSize = 13.sp, color = c.textSecondary)
        PackWork(state)
        PackButtons(state, downloads, pick)
        Text(
            SefariaPackStrings.OFFLINE.format(
                isolatedFile(SemanticPackReleases.RELEASES_PAGE.removePrefix("https://")),
                isolatedFile(SefariaPack.FILE_NAME),
            ),
            fontSize = 12.sp,
            lineHeight = 17.sp,
            color = c.textSecondary,
        )
        if (state.installed == null) CheckRow(SefariaPackStrings.PROMPT, prompt) { app.appSettings[SefariaPackSettings.prompt] = it }
    }
}

/**
 * Where a feature of Sefaria's data shows it is missing ([SefariaDownloads]), or needs a newer pack (the persons' tool, for
 * abaye's cards): what it is ([text]), and its download or update in place, with its progress, without opening the
 * settings.
 */
@Composable
internal fun SefariaPackHint(
    modifier: Modifier = Modifier,
    text: String = SefariaPackStrings.NEEDED,
) {
    val downloads = SefariaDownloads.shared
    val state by downloads.state.collectAsState()
    val pick = rememberPackImport(downloads)
    LaunchedEffect(Unit) { downloads.refresh() }
    val c = Zayit.colors
    Column(modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(text, fontSize = 13.sp, lineHeight = 19.sp, color = c.textSecondary)
        PackWork(state)
        val manifest = state.manifest
        when {
            state.work != null -> OutlineButton(SefariaPackStrings.CANCEL, downloads::cancel)
            manifest != null && state.newer && !state.importing ->
                AccentButton(
                    if (state.installed == null) {
                        SefariaPackStrings.DOWNLOAD.format(megabytes(manifest.size))
                    } else {
                        SefariaPackStrings.UPDATE.format(manifest.pack, megabytes(manifest.size))
                    },
                    downloads::download,
                )
            state.checking -> Text(SefariaPackStrings.CHECKING, fontSize = 12.sp, color = c.textSecondary)
        }
        // Offline too: a file brought from another computer
        if (state.work == null && !state.importing) OutlineButton(SefariaPackStrings.IMPORT, pick)
    }
}

// The picker of the pack's file, the release's gzipped or the data's own, which [downloads] imports
@Composable
private fun rememberPackImport(downloads: SefariaDownloads): () -> Unit {
    val importing = remember(downloads) { downloads.state.map { it.importing } }
    return rememberFilesImport(multiple = false, importing = importing) { files -> downloads.importFile(files.single()) }
}

// The download or the update while one is out, its cancel while it goes on, the import of a file, and the removal of the
// folder's pack
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PackButtons(
    state: SefariaDownloads.State,
    downloads: SefariaDownloads,
    pick: () -> Unit,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        val manifest = state.manifest
        when {
            state.work != null -> OutlineButton(SefariaPackStrings.CANCEL, downloads::cancel)
            manifest != null && state.newer && !state.importing ->
                AccentButton(
                    if (state.installed == null) {
                        SefariaPackStrings.DOWNLOAD.format(megabytes(manifest.size))
                    } else {
                        SefariaPackStrings.UPDATE.format(manifest.pack, megabytes(manifest.size))
                    },
                    downloads::download,
                )
        }
        if (state.work == null && !state.importing) OutlineButton(SefariaPackStrings.IMPORT, pick)
        if (state.installed != null && state.work == null && !state.importing) OutlineButton(SefariaPackStrings.REMOVE, downloads::remove)
    }
}

// The download's progress, that a file is imported, or why the last check, download or import stopped
@Composable
private fun ColumnScope.PackWork(state: SefariaDownloads.State) {
    val c = Zayit.colors
    if (state.importing) {
        LinearProgressIndicator(Modifier.fillMaxWidth(), color = c.accent, trackColor = c.divider)
        Text(SefariaPackStrings.IMPORTING, fontSize = 12.sp, color = c.textSecondary)
    }
    val work = state.work
    if (work != null) {
        LinearProgressIndicator(
            progress = { (work.done.toFloat() / work.total.coerceAtLeast(1L)).coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth(),
            color = c.accent,
            trackColor = c.divider,
        )
        Text(SefariaPackStrings.PROGRESS.format(megabytes(work.done), megabytes(work.total)), fontSize = 12.sp, color = c.textSecondary)
    }
    state.problem?.let { ErrorBanner(SefariaPackStrings.PROBLEM.format(it), Modifier.fillMaxWidth()) }
}

// What is out: checking, nothing yet, the newest pack and its size, or that the folder has it
private fun availableText(state: SefariaDownloads.State): String {
    val manifest = state.manifest
    return when {
        state.checking || !state.checked -> SefariaPackStrings.CHECKING
        manifest == null -> SefariaPackStrings.NONE
        !state.newer -> SefariaPackStrings.CURRENT
        else -> SefariaPackStrings.AVAILABLE.format(manifest.pack, megabytes(manifest.size))
    }
}

// Bytes as megabytes, one decimal
private fun megabytes(bytes: Long): String = String.format(Locale.US, "%.1f", bytes / (1024.0 * 1024.0))

// Desktop's strings (sefaria_pack_*, biographies_credit, biographies_license), its "התוכן של ספריא והביוגרפיות" card and
// its hint
private object SefariaPackStrings {
    const val TITLE = DesktopStrings.sefariaPackTitle
    const val DESCRIPTION = DesktopStrings.sefariaPackDescription
    const val BIOGRAPHIES = DesktopStrings.biographiesCredit + " · " + DesktopStrings.biographiesLicense
    const val INSTALLED = DesktopStrings.sefariaPackInstalled
    const val MISSING = DesktopStrings.sefariaPackMissing
    const val PROMPT = DesktopStrings.sefariaPackPrompt
    const val CHECKING = DesktopStrings.sefariaPackChecking
    const val NONE = DesktopStrings.sefariaPackNone
    const val CURRENT = DesktopStrings.sefariaPackCurrent
    const val AVAILABLE = DesktopStrings.sefariaPackAvailable
    const val DOWNLOAD = DesktopStrings.sefariaPackDownload
    const val UPDATE = DesktopStrings.sefariaPackUpdate
    const val CANCEL = DesktopStrings.sefariaPackCancel
    const val REMOVE = DesktopStrings.sefariaPackRemove
    const val PROGRESS = DesktopStrings.sefariaPackProgress
    const val PROBLEM = DesktopStrings.sefariaPackProblem
    const val IMPORT = DesktopStrings.sefariaPackImport
    const val IMPORTING = DesktopStrings.sefariaPackImporting
    const val OFFLINE = DesktopStrings.sefariaPackOffline
    const val NEEDED = DesktopStrings.sefariaPackNeeded
}
