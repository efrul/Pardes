package io.github.kdroidfilter.seforimapp.android.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kdroidfilter.seforimapp.android.ui.components.AccentButton
import io.github.kdroidfilter.seforimapp.android.ui.components.OutlineButton
import io.github.kdroidfilter.seforimapp.android.ui.onboarding.DesktopStrings
import io.github.kdroidfilter.seforimapp.android.ui.theme.Zayit
import io.github.kdroidfilter.seforimapp.features.bookcontent.daf.DafDownloads
import io.github.kdroidfilter.seforimapp.features.bookcontent.daf.DafLayouts
import io.github.kdroidfilter.seforimapp.features.bookcontent.daf.DafManifest
import io.github.kdroidfilter.seforimapp.features.bookcontent.daf.DafReleases
import io.github.kdroidfilter.seforimapp.features.bookcontent.daf.SelectionMark
import io.github.kdroidfilter.seforimapp.features.bookcontent.daf.rememberDafLayouts
import io.github.kdroidfilter.seforimapp.features.settings.downloads.StartOffers
import kotlinx.coroutines.flow.map
import java.util.Locale

// Port of Pardes desktop's Settings › צורת הדף (features/settings/daf: DafSettingsScreen, DafLayoutsCard 44ea7afc,
// DafScansCard, DafSelectionCard 17bbccad): the daf's layouts as released, downloaded at once or one by one, each
// tractate's version in the folder and the release's, marked and brought into view when a start opened the settings for
// a newer version (StartOffers), and files brought from another computer imported, several at once (PickedFiles.kt: the
// picker gives no path); the folder of the tractates' scans (DafScansCard.kt); and how the daf marks the selection; and
// a book's own pages, an experiment (BookDafCard.kt).

/**
 * Settings › צורת הדף: the daf's layouts ([DafLayoutsCard]), the tractates' scans ([DafScansCard]), how a page marks
 * the selection ([DafSelectionCard]) and a book's own pages ([BookDafCard]), in desktop's order.
 */
@Composable
internal fun DafSettings(wide: Boolean) {
    SettingsColumn(wide) {
        DafLayoutsCard()
        DafScansCard()
        DafSelectionCard()
        BookDafCard()
    }
}

/**
 * The daf view's layouts as released for download, how many of them the library's folder has as released, and every
 * one it lacks, or has otherwise, downloaded at once or one by one ([DafDownloads]): each tractate has a version of its
 * own, and a row with the folder's and the release's. The download goes on when the settings close. Marked and brought
 * into view when a start opened the settings for a newer version (StartOffers). Files brought from another computer,
 * several at once, are imported there too.
 */
@Composable
private fun DafLayoutsCard() {
    val c = Zayit.colors
    val offered = remember { StartOffers.take(SettingsPage.Daf) }
    val inView = remember { BringIntoViewRequester() }
    val layouts = rememberDafLayouts()
    val downloads = remember(layouts) { DafDownloads.of(layouts) }
    val state by downloads.state.collectAsState()
    val importing = remember(downloads) { downloads.state.map { it.importing } }
    val pick = rememberFilesImport(multiple = true, importing = importing, import = downloads::importFiles)
    // Each time the card is shown: a tractate may have been imported or downloaded from its page since
    LaunchedEffect(downloads) {
        downloads.refresh()
        downloads.recount()
    }
    if (offered) {
        // Once the screen is laid out, and again once the check has settled the card's lines
        LaunchedEffect(state.checking) {
            withFrameNanos {}
            inView.bringIntoView()
        }
    }
    SettingsCard(Modifier.bringIntoViewRequester(inView), title = DAF_LAYOUTS_TITLE, marked = offered) {
        Text(DAF_LAYOUTS_DESCRIPTION.format(DafLayouts.DIR_NAME), fontSize = 13.sp, lineHeight = 19.sp, color = c.textSecondary)
        val manifest = state.manifest
        val work = state.work
        when {
            work != null -> {
                val percent = if (work.total > 0) (work.done * PERCENT / work.total).toInt() else 0
                Text(DAF_LAYOUTS_PROGRESS.format(work.tractateHe, work.index + 1, work.count, percent), fontSize = 13.sp, color = c.text)
                LinearProgressIndicator(
                    progress = { percent / PERCENT.toFloat() },
                    modifier = Modifier.fillMaxWidth(),
                    color = c.accent,
                    trackColor = c.divider,
                )
                OutlineButton(DAF_LAYOUTS_CANCEL, downloads::cancel)
            }
            state.checking -> Text(DAF_LAYOUTS_CHECKING, fontSize = 13.sp, color = c.textSecondary)
            manifest != null -> ReleaseLines(manifest, state, downloads::download)
            state.checked && state.problem == null -> Text(DAF_LAYOUTS_NONE, fontSize = 13.sp, color = c.textSecondary)
        }
        state.problem?.takeIf { work == null }?.let { problem ->
            ErrorBanner(DAF_DOWNLOAD_FAILED.format(problem), Modifier.fillMaxWidth())
            OutlineButton(DAF_DOWNLOAD_RETRY, {
                if (state.manifest != null) downloads.download(state.toGet) else downloads.refresh(force = true)
            })
        }
        ImportLines(state, pick)
    }
}

/** The import of files picked, brought from another computer: its button, what it brought, and where to get them offline. */
@Composable
private fun ImportLines(
    state: DafDownloads.State,
    onImport: () -> Unit,
) {
    val c = Zayit.colors
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        when {
            state.importing -> Text(DAF_LAYOUTS_IMPORTING, fontSize = 13.sp, color = c.textSecondary)
            state.work == null -> OutlineButton(DAF_LAYOUTS_IMPORT, onImport)
        }
        state.imported?.let { imported ->
            if (imported.tractates.isNotEmpty()) {
                Text(DAF_LAYOUTS_IMPORTED.format(imported.tractates.joinToString(", ")), fontSize = 13.sp, color = c.text)
            }
            if (imported.notLayouts.isNotEmpty()) {
                val names = imported.notLayouts.joinToString(", ") { isolatedFile(it) }
                Text(DAF_LAYOUTS_IMPORT_NOT_LAYOUTS.format(names), fontSize = 13.sp, color = c.error)
            }
            for (failed in imported.failed) Text(DAF_IMPORT_FAILED.format(failed), fontSize = 13.sp, color = c.error)
        }
        Text(
            DAF_LAYOUTS_OFFLINE.format(
                isolatedFile(DafReleases.RELEASES_PAGE.removePrefix("https://")),
                isolatedFile(DafReleases.ZIP_NAME),
                isolatedFile("Berakhot.json.gz"),
            ),
            fontSize = 12.sp,
            lineHeight = 17.sp,
            color = c.textSecondary,
        )
    }
}

/** The release's lines: how many tractates are current, a button that downloads the others, and each tractate's row. */
@Composable
private fun ReleaseLines(
    manifest: DafManifest,
    state: DafDownloads.State,
    onDownload: (List<DafManifest.Entry>) -> Unit,
) {
    val c = Zayit.colors
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val current = manifest.tractates.count { state.installedOf(it) == DafDownloads.Installed.CURRENT }
        Text(DAF_LAYOUTS_STATUS.format(current, manifest.tractates.size, manifest.daf), fontSize = 13.sp, color = c.text)
        val toGet = state.toGet
        if (toGet.isEmpty()) {
            Text(DAF_LAYOUTS_CURRENT, fontSize = 13.sp, color = c.text)
        } else {
            AccentButton(DAF_LAYOUTS_DOWNLOAD.format(toGet.size, megabytes(toGet.sumOf { it.size })), { onDownload(toGet) })
            if (toGet.any { state.installedOf(it) == DafDownloads.Installed.OTHER }) {
                Text(DAF_LAYOUTS_UPDATE_HINT, fontSize = 12.sp, lineHeight = 17.sp, color = c.textSecondary)
            }
        }
        Tractates(manifest, state, onDownload)
    }
}

/**
 * A row for each tractate of the release: its version in the folder and the release's, and, for one the folder lacks or
 * has otherwise, a link that downloads it alone. Those to download are always listed, the others when asked.
 */
@Composable
private fun Tractates(
    manifest: DafManifest,
    state: DafDownloads.State,
    onDownload: (List<DafManifest.Entry>) -> Unit,
) {
    var all by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        for (entry in manifest.tractates) {
            val installed = state.installedOf(entry)
            if (installed == DafDownloads.Installed.CURRENT && !all) continue
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    tractateLine(entry, installed, state.versions[entry.tractate]),
                    fontSize = 13.sp,
                    color = Zayit.colors.text,
                    modifier = Modifier.weight(1f),
                )
                if (installed != DafDownloads.Installed.CURRENT) {
                    val missing = installed == DafDownloads.Installed.MISSING
                    LinkText(if (missing) DAF_LAYOUTS_GET_ONE else DAF_LAYOUTS_UPDATE_ONE, onClick = { onDownload(listOf(entry)) })
                }
            }
        }
        LinkText(if (all) DAF_LAYOUTS_HIDE_ALL else DAF_LAYOUTS_SHOW_ALL, onClick = { all = !all })
    }
}

/** A tractate's line: its name, what the folder has of it ([mine]: its file's version), and the release's version. */
private fun tractateLine(
    entry: DafManifest.Entry,
    installed: DafDownloads.Installed,
    mine: Int?,
): String {
    val released = entry.version
    val parts =
        when (installed) {
            DafDownloads.Installed.CURRENT -> listOfNotNull(released?.let { DAF_LAYOUTS_VERSION.format(it) })
            DafDownloads.Installed.MISSING ->
                listOfNotNull(DAF_LAYOUTS_NOT_INSTALLED, released?.let { DAF_LAYOUTS_AVAILABLE_VERSION.format(it) })
            DafDownloads.Installed.OTHER ->
                listOfNotNull(
                    mine?.let { DAF_LAYOUTS_INSTALLED_VERSION.format(it) } ?: DAF_LAYOUTS_INSTALLED_OTHER,
                    released?.let { DAF_LAYOUTS_AVAILABLE_VERSION.format(it) },
                )
        }
    return (listOf(entry.tractateHe) + parts).joinToString(" · ")
}

/** The ways the comments on the selected segments are marked, as the card lists them: not at all first. */
private val COMMENTS_MARKS = listOf(null, SelectionMark.Highlight, SelectionMark.Stripe)

/**
 * How a page marks the tab's selection (DafSelectionMarks, request 102 of desktop's docs/DESKTOP_STAGE3_PLAN.md): what is
 * selected, behind its words or by a bar at its lines' side as the text view's, and the comments on it, either way or not
 * at all.
 */
@Composable
private fun DafSelectionCard() {
    val prefs = appPrefs()
    val marks by prefs.dafSelectionMarks.collectAsState()
    SettingsCard(title = DAF_SELECTION_TITLE) {
        Text(DAF_SELECTION_DESCRIPTION, fontSize = 13.sp, lineHeight = 19.sp, color = Zayit.colors.textSecondary)
        val highlight = DAF_SELECTION_HIGHLIGHT
        val stripe = DAF_SELECTION_STRIPE
        LabeledControl(DAF_SELECTION_SELECTED) { m ->
            ZDropdown(
                listOf(highlight, stripe),
                marks.selection.ordinal,
                { prefs.setDafSelectionMarks(marks.copy(selection = SelectionMark.entries[it])) },
                m,
            )
        }
        LabeledControl(DAF_SELECTION_COMMENTS) { m ->
            ZDropdown(
                listOf(DAF_SELECTION_NONE, highlight, stripe),
                COMMENTS_MARKS.indexOf(marks.comments),
                { prefs.setDafSelectionMarks(marks.copy(comments = COMMENTS_MARKS[it])) },
                m,
            )
        }
    }
}

// Bytes as megabytes, one decimal, as desktop's formatBytes writes them
private fun megabytes(bytes: Long): String = String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))

private const val PERCENT = 100L

// Desktop's strings (daf_layouts_*, daf_download_failed, daf_download_retry, daf_selection_*)
private const val DAF_LAYOUTS_TITLE = DesktopStrings.dafLayoutsTitle
private const val DAF_LAYOUTS_DESCRIPTION =
    "הקבצים של צורת הדף במסכתות הבבלי: כל שורה של הגמרא, רש״י ותוספות במקומה בדף של ש״ס וילנא. " +
        "מורידים אותם מעמוד הגרסאות של פרדס, והם נשמרים בתיקייה %1\$s שליד הספרייה."
private const val DAF_LAYOUTS_CHECKING = DesktopStrings.dafLayoutsChecking
private const val DAF_LAYOUTS_NONE = DesktopStrings.dafLayoutsNone
private const val DAF_LAYOUTS_STATUS = DesktopStrings.dafLayoutsStatus
private const val DAF_LAYOUTS_CURRENT = DesktopStrings.dafLayoutsCurrent
private const val DAF_LAYOUTS_DOWNLOAD = DesktopStrings.dafLayoutsDownload
private const val DAF_LAYOUTS_UPDATE_HINT =
    "מסכת שהקובץ שלה שונה מזה שבגרסה, מקובץ שייבאתם או מגרסה קודמת, מתעדכנת. הסימונים של בדיקת השורות נשמרים."
private const val DAF_LAYOUTS_PROGRESS = "מוריד את מסכת %1\$s (%2\$d מתוך %3\$d)… %4\$d%%"
private const val DAF_LAYOUTS_CANCEL = DesktopStrings.dafLayoutsCancel
private const val DAF_LAYOUTS_VERSION = DesktopStrings.dafLayoutsVersion
private const val DAF_LAYOUTS_INSTALLED_VERSION = DesktopStrings.dafLayoutsInstalledVersion
private const val DAF_LAYOUTS_INSTALLED_OTHER = DesktopStrings.dafLayoutsInstalledOther
private const val DAF_LAYOUTS_NOT_INSTALLED = DesktopStrings.dafLayoutsNotInstalled
private const val DAF_LAYOUTS_AVAILABLE_VERSION = DesktopStrings.dafLayoutsAvailableVersion
private const val DAF_LAYOUTS_UPDATE_ONE = DesktopStrings.dafLayoutsUpdateOne
private const val DAF_LAYOUTS_GET_ONE = DesktopStrings.dafLayoutsGetOne
private const val DAF_LAYOUTS_SHOW_ALL = DesktopStrings.dafLayoutsShowAll
private const val DAF_LAYOUTS_HIDE_ALL = DesktopStrings.dafLayoutsHideAll
private const val DAF_LAYOUTS_IMPORT = DesktopStrings.dafLayoutsImport
private const val DAF_LAYOUTS_IMPORTING = DesktopStrings.dafLayoutsImporting
private const val DAF_LAYOUTS_IMPORTED = DesktopStrings.dafLayoutsImported
private const val DAF_LAYOUTS_IMPORT_NOT_LAYOUTS = DesktopStrings.dafLayoutsImportNotLayouts
private const val DAF_LAYOUTS_OFFLINE = DesktopStrings.dafLayoutsOffline
private const val DAF_IMPORT_FAILED = DesktopStrings.dafImportFailed
private const val DAF_DOWNLOAD_FAILED = DesktopStrings.dafDownloadFailed
private const val DAF_DOWNLOAD_RETRY = DesktopStrings.dafDownloadRetry
private const val DAF_SELECTION_TITLE = DesktopStrings.dafSelectionTitle
private const val DAF_SELECTION_DESCRIPTION =
    "איך הדף מסמן את מה שנבחר, בצורת הדף של הגמרא ובעמודים של שאר הספרים: בהדגשה מאחורי המילים, " +
        "או בפס בצד השורות כמו בתצוגת הטקסט. המילים שמפרש מצטט מודגשות תמיד."
private const val DAF_SELECTION_SELECTED = DesktopStrings.dafSelectionSelected
private const val DAF_SELECTION_COMMENTS = DesktopStrings.dafSelectionComments
private const val DAF_SELECTION_HIGHLIGHT = DesktopStrings.dafSelectionHighlight
private const val DAF_SELECTION_STRIPE = DesktopStrings.dafSelectionStripe
private const val DAF_SELECTION_NONE = DesktopStrings.dafSelectionNone
