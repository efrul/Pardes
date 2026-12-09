package io.github.kdroidfilter.seforimapp.features.sefaria.pack

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kdroidfilter.seforimapp.core.presentation.components.AnimatedHorizontalProgressBar
import io.github.kdroidfilter.seforimapp.features.search.semantic.pack.SemanticPackReleases
import io.github.kdroidfilter.seforimapp.features.settings.library.isolatedName
import io.github.kdroidfilter.seforimapp.framework.di.LocalAppGraph
import io.github.vinceglb.filekit.FileKit
import io.github.vinceglb.filekit.dialogs.FileKitType
import io.github.vinceglb.filekit.dialogs.openFilePicker
import io.github.vinceglb.filekit.path
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.jewel.foundation.theme.JewelTheme
import org.jetbrains.jewel.ui.component.CheckboxRow
import org.jetbrains.jewel.ui.component.DefaultButton
import org.jetbrains.jewel.ui.component.InlineErrorBanner
import org.jetbrains.jewel.ui.component.OutlinedButton
import org.jetbrains.jewel.ui.component.Text
import seforimapp.seforimapp.generated.resources.Res
import seforimapp.seforimapp.generated.resources.biographies_credit
import seforimapp.seforimapp.generated.resources.biographies_license
import seforimapp.seforimapp.generated.resources.sefaria_pack_available
import seforimapp.seforimapp.generated.resources.sefaria_pack_cancel
import seforimapp.seforimapp.generated.resources.sefaria_pack_checking
import seforimapp.seforimapp.generated.resources.sefaria_pack_current
import seforimapp.seforimapp.generated.resources.sefaria_pack_description
import seforimapp.seforimapp.generated.resources.sefaria_pack_download
import seforimapp.seforimapp.generated.resources.sefaria_pack_import
import seforimapp.seforimapp.generated.resources.sefaria_pack_importing
import seforimapp.seforimapp.generated.resources.sefaria_pack_installed
import seforimapp.seforimapp.generated.resources.sefaria_pack_missing
import seforimapp.seforimapp.generated.resources.sefaria_pack_needed
import seforimapp.seforimapp.generated.resources.sefaria_pack_none
import seforimapp.seforimapp.generated.resources.sefaria_pack_offline
import seforimapp.seforimapp.generated.resources.sefaria_pack_problem
import seforimapp.seforimapp.generated.resources.sefaria_pack_progress
import seforimapp.seforimapp.generated.resources.sefaria_pack_prompt
import seforimapp.seforimapp.generated.resources.sefaria_pack_remove
import seforimapp.seforimapp.generated.resources.sefaria_pack_title
import seforimapp.seforimapp.generated.resources.sefaria_pack_update
import java.io.File
import java.util.Locale

/**
 * Settings › ניהול נתונים: Sefaria's data, its pack beside the library (SefariaPack), and abaye's biographies, which it
 * carries, with his credit and licence: what the folder has, the newest pack and its size, its download or its update,
 * its import from a file brought from another computer, its removal, and whether a start offers it while it is missing.
 */
@Composable
fun SefariaPackCard() {
    val downloads = SefariaDownloads.shared
    val state by downloads.state.collectAsState()
    val pick = rememberPackPicker(downloads)
    val appSettings = LocalAppGraph.current.appSettings
    val prompt by appSettings.flow(SefariaPackSettings.prompt).collectAsState()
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
    val shape = RoundedCornerShape(8.dp)
    val colors = JewelTheme.globalColors
    Column(
        modifier =
            Modifier
                .bringIntoViewRequester(inView)
                .fillMaxWidth()
                .clip(shape)
                .border(if (marked) 2.dp else 1.dp, if (marked) colors.outlines.focused else colors.borders.normal, shape)
                .background(colors.panelBackground)
                .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(text = stringResource(Res.string.sefaria_pack_title), fontSize = 15.sp)
        PackDescription()
        Text(
            text =
                state.installed?.let { stringResource(Res.string.sefaria_pack_installed, it) }
                    ?: stringResource(Res.string.sefaria_pack_missing),
            fontSize = 13.sp,
        )
        Text(text = availableText(state), fontSize = 12.sp, color = colors.text.info)
        PackWork(state)
        PackButtons(state, downloads, pick)
        Text(
            text =
                stringResource(
                    Res.string.sefaria_pack_offline,
                    isolatedName(SemanticPackReleases.RELEASES_PAGE.removePrefix("https://")),
                    isolatedName(SefariaPack.FILE_NAME),
                ),
            fontSize = 12.sp,
            color = colors.text.info,
        )
        if (state.installed == null) {
            CheckboxRow(
                text = stringResource(Res.string.sefaria_pack_prompt),
                checked = prompt,
                onCheckedChange = { appSettings[SefariaPackSettings.prompt] = it },
            )
        }
    }
}

/**
 * Where a feature of Sefaria's data shows it is missing ([SefariaPack]), or needs a newer pack (the persons' tool, for
 * abaye's cards): what it is ([text]), and its download or update in place, with its progress, without opening the
 * settings.
 */
@Composable
fun SefariaPackHint(
    modifier: Modifier = Modifier,
    text: String = stringResource(Res.string.sefaria_pack_needed),
) {
    val downloads = SefariaDownloads.shared
    val state by downloads.state.collectAsState()
    val pick = rememberPackPicker(downloads)
    LaunchedEffect(Unit) { downloads.refresh() }
    Column(modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(text, fontSize = 13.sp, color = JewelTheme.globalColors.text.info)
        PackWork(state)
        val manifest = state.manifest
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            when {
                state.work != null -> OutlinedButton(onClick = downloads::cancel) { Text(stringResource(Res.string.sefaria_pack_cancel)) }
                manifest != null && state.newer && !state.importing ->
                    DefaultButton(onClick = downloads::download) {
                        Text(
                            if (state.installed == null) {
                                stringResource(Res.string.sefaria_pack_download, megabytes(manifest.size))
                            } else {
                                stringResource(Res.string.sefaria_pack_update, manifest.pack, megabytes(manifest.size))
                            },
                        )
                    }
                state.checking ->
                    Text(
                        stringResource(Res.string.sefaria_pack_checking),
                        fontSize = 12.sp,
                        color = JewelTheme.globalColors.text.info,
                    )
            }
            // Offline too: a file brought from another computer
            if (state.work == null && !state.importing) {
                OutlinedButton(onClick = pick) { Text(stringResource(Res.string.sefaria_pack_import)) }
            }
        }
    }
}

// The download or the update while one is out, its cancel while it goes on, the import of a file, and the removal of the
// folder's pack
@Composable
private fun PackButtons(
    state: SefariaDownloads.State,
    downloads: SefariaDownloads,
    pick: () -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        val manifest = state.manifest
        when {
            state.work != null ->
                OutlinedButton(onClick = downloads::cancel) { Text(stringResource(Res.string.sefaria_pack_cancel)) }
            manifest != null && state.newer && !state.importing ->
                DefaultButton(onClick = downloads::download) {
                    Text(
                        if (state.installed == null) {
                            stringResource(Res.string.sefaria_pack_download, megabytes(manifest.size))
                        } else {
                            stringResource(Res.string.sefaria_pack_update, manifest.pack, megabytes(manifest.size))
                        },
                    )
                }
        }
        if (state.work == null && !state.importing) {
            OutlinedButton(onClick = pick) { Text(stringResource(Res.string.sefaria_pack_import)) }
        }
        if (state.installed != null && state.work == null && !state.importing) {
            OutlinedButton(onClick = downloads::remove) { Text(stringResource(Res.string.sefaria_pack_remove)) }
        }
    }
}

/** The picker of a pack's file, the release's gzipped or its data unzipped, which [downloads] imports. */
@Composable
private fun rememberPackPicker(downloads: SefariaDownloads): () -> Unit {
    val scope = rememberCoroutineScope()
    return {
        scope.launch {
            // Off the GTK event-loop thread, as the data screen's other pickers (see pickDatabaseParts)
            val file = withContext(Dispatchers.IO) { FileKit.openFilePicker(type = FileKitType.File(extensions = setOf("gz", "db"))) }
            file?.let { downloads.importFile(File(it.path)) }
        }
    }
}

// What the pack is, and abaye's credit and licence, as his licence asks wherever his biographies are
@Composable
private fun ColumnScope.PackDescription() {
    val info = JewelTheme.globalColors.text.info
    Text(text = stringResource(Res.string.sefaria_pack_description), fontSize = 12.sp, color = info)
    Text(
        text = stringResource(Res.string.biographies_credit) + " · " + stringResource(Res.string.biographies_license),
        fontSize = 11.sp,
        color = info,
    )
}

// The download's progress, that a file is imported, or why the last check, download or import stopped
@Composable
private fun ColumnScope.PackWork(state: SefariaDownloads.State) {
    if (state.importing) {
        Text(stringResource(Res.string.sefaria_pack_importing), fontSize = 12.sp, color = JewelTheme.globalColors.text.info)
    }
    val work = state.work
    if (work != null) {
        AnimatedHorizontalProgressBar(value = work.done.toFloat() / work.total.coerceAtLeast(1L), modifier = Modifier.fillMaxWidth())
        Text(
            stringResource(Res.string.sefaria_pack_progress, megabytes(work.done), megabytes(work.total)),
            fontSize = 12.sp,
            color = JewelTheme.globalColors.text.info,
        )
    }
    state.problem?.let { InlineErrorBanner(text = stringResource(Res.string.sefaria_pack_problem, it), modifier = Modifier.fillMaxWidth()) }
}

// What is out: checking, nothing yet, the newest pack and its size, or that the folder has it
@Composable
private fun availableText(state: SefariaDownloads.State): String {
    val manifest = state.manifest
    return when {
        state.checking || !state.checked -> stringResource(Res.string.sefaria_pack_checking)
        manifest == null -> stringResource(Res.string.sefaria_pack_none)
        !state.newer -> stringResource(Res.string.sefaria_pack_current)
        else -> stringResource(Res.string.sefaria_pack_available, manifest.pack, megabytes(manifest.size))
    }
}

private fun megabytes(bytes: Long): String = String.format(Locale.ROOT, "%.1f", bytes / BYTES_PER_MB)

private const val BYTES_PER_MB = 1_048_576.0
