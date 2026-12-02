// Android variant of Pardes desktop's SeforimApp/src/jvmMain/.../features/settings/downloads/StartOffers.kt (eb0c7aba,
// fce2c7d4), same package and names: what a start has to offer for download, and the settings opened on it, word for
// word but for Android's own. MainActivity runs it once the start is Ready, on a start of the app's own (its session in
// by then, the settings an overlay of the one window, so there is no window to wait for); the settings' pages are
// SettingsPage, the preferences AppPrefs', the library's folder LibraryStore's, and the semantic search's files are
// offered only where the model runs (SemanticPackPrompt, SemanticSearchSupport). A newer pack's card is framed too, as
// the comment says: desktop reads the pack offered after keeping the newest one, so it frames a missing pack's alone.
package io.github.kdroidfilter.seforimapp.features.settings.downloads

import android.util.Log
import io.github.kdroidfilter.seforimapp.android.ZayitApplication
import io.github.kdroidfilter.seforimapp.android.data.LibraryStore
import io.github.kdroidfilter.seforimapp.android.search.SemanticSearchSupport
import io.github.kdroidfilter.seforimapp.android.ui.settings.SettingsPage
import io.github.kdroidfilter.seforimapp.core.coroutines.runSuspendCatching
import io.github.kdroidfilter.seforimapp.features.bookcontent.daf.DafDownloads
import io.github.kdroidfilter.seforimapp.features.bookcontent.daf.DafLayouts
import io.github.kdroidfilter.seforimapp.features.bookcontent.daf.newerFor
import io.github.kdroidfilter.seforimapp.features.search.semantic.pack.InstalledPack
import io.github.kdroidfilter.seforimapp.features.search.semantic.pack.SemanticPackReleases
import io.github.kdroidfilter.seforimapp.features.sefaria.pack.SefariaPack
import io.github.kdroidfilter.seforimapp.features.sefaria.pack.SefariaPackPrompt
import io.github.kdroidfilter.seforimapp.features.settings.semantic.SemanticPackPrompt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import kotlin.time.Duration.Companion.seconds

/**
 * What a start has to offer for download, the settings opened on it (MainActivity): the semantic search's files when
 * none are in use (at every start, until they are or the user unticks it on their card, [SemanticPackPrompt]) or a newer
 * version of them than the one in use, and a newer version of an installed tractate's daf layout. The settings open on
 * the first page that has one, its card marked and brought into view; another page that has one is marked in the list
 * of pages ([marked]). A newer version is offered once: the version offered is kept (AppPrefs), and a start after the
 * settings were closed on it does not open them again for it, until the next one. The releases are read once for both
 * ([ReleaseLists]), and only while the app checks for updates by itself (Settings › כללי). Pardes: so does Sefaria's
 * data (SefariaPack) on the same page, its own card: while it is missing and a pack is out (until the user unticks it),
 * and a newer pack once.
 */
object StartOffers {
    private const val TAG = "StartOffers"

    // How long the releases may take at start: past it, the start offers what it knows without them
    private val NETWORK_WAIT = 20.seconds

    private val _marked = MutableStateFlow<Set<SettingsPage>>(emptySet())

    /** The settings' pages that have something new this start, until their card was shown. */
    val marked: StateFlow<Set<SettingsPage>> = _marked.asStateFlow()

    /** What the start found: the semantic search's files missing, a newer pack or daf release than the one in use. */
    data class Found(
        val missingPack: Boolean = false,
        val installedPack: Int? = null,
        val newestPack: Int? = null,
        // The newest release of layouts, when it has a newer version of a tractate the folder has
        val newerDaf: Int? = null,
        // Pardes: Sefaria's data missing from the library's folder while a pack is out, the pack it has, the newest one out
        val missingSefaria: Boolean = false,
        val installedSefaria: Int? = null,
        val newestSefaria: Int? = null,
    )

    /**
     * Opens the settings with [open] on the first page of what this start offers, after an update dialog shown at start
     * ([updateDialogVisible]). Android: the session is in by the time MainActivity runs it, and there is one window.
     */
    suspend fun openAtStart(
        app: ZayitApplication,
        updateDialogVisible: Flow<Boolean>,
        open: (SettingsPage) -> Unit,
    ) {
        val prefs = app.prefs
        val found = withContext(Dispatchers.IO) { find(app) }
        val offeredPack = prefs.offeredSemanticPack
        val offeredSefaria = prefs.offeredSefariaPack
        val pages = pagesFor(found, offeredPack, prefs.offeredDafRelease, offeredSefaria)
        if (pages.isEmpty()) return
        updateDialogVisible.first { !it }
        found.newestPack?.takeIf { SettingsPage.Data in pages && !found.missingPack }?.let(prefs::setOfferedSemanticPack)
        found.newerDaf?.takeIf { SettingsPage.Daf in pages }?.let(prefs::setOfferedDafRelease)
        // Each card of the page that has something new comes into view, Sefaria's offered once
        if (found.missingPack || newerPack(found, offeredPack)) SemanticPackPrompt.opened()
        if (found.missingSefaria || newerSefaria(found, offeredSefaria)) {
            found.newestSefaria?.takeIf { !found.missingSefaria }?.let(prefs::setOfferedSefariaPack)
            SefariaPackPrompt.opened()
        }
        _marked.value = pages.toSet()
        open(pages.first())
    }

    /**
     * The pages [found] opens the settings on, in order: the semantic search's (ניהול נתונים) when its files are missing,
     * or a newer pack than the one in use is out that was not offered yet ([offeredPack]); the daf view's when a newer
     * release of layouts is out for an installed tractate, not offered yet ([offeredDaf]).
     */
    internal fun pagesFor(
        found: Found,
        offeredPack: Int,
        offeredDaf: Int,
        offeredSefaria: Int = 0,
    ): List<SettingsPage> =
        buildList {
            val sefaria = found.missingSefaria || newerSefaria(found, offeredSefaria)
            if (found.missingPack || newerPack(found, offeredPack) || sefaria) add(SettingsPage.Data)
            if (found.newerDaf != null && found.newerDaf > offeredDaf) add(SettingsPage.Daf)
        }

    // A newer semantic pack than the one in use, not offered yet
    private fun newerPack(
        found: Found,
        offered: Int,
    ): Boolean {
        val installed = found.installedPack
        val newest = found.newestPack
        return installed != null && newest != null && newest > installed && newest > offered
    }

    // Pardes: a newer pack of Sefaria's data than the folder's, not offered yet
    private fun newerSefaria(
        found: Found,
        offered: Int,
    ): Boolean {
        val installed = found.installedSefaria
        val newest = found.newestSefaria
        return installed != null && newest != null && newest > installed && newest > offered
    }

    /** Takes [page]'s mark once its card is shown; whether it had one. */
    fun take(page: SettingsPage): Boolean {
        val had = page in _marked.value
        _marked.update { it - page }
        return had
    }

    // What this start has to offer: the library's folder read, and the releases while the app checks for updates
    private suspend fun find(app: ZayitApplication): Found {
        val prefs = app.prefs
        val dir = app.libraryStore.libraryDir
        val missingPack = SemanticPackPrompt.shouldOpen(prefs, dir, app.filesDir)
        // Pardes: Sefaria's data, read from the folder: the pack it has, or none while the start offers one
        val library = LibraryStore.hasDatabase(dir)
        val installedSefaria = if (library) SefariaPack.installedIn(dir) else null
        val wantSefaria = library && installedSefaria == null && prefs.sefariaPackPrompt.value
        val offline = Found(missingPack = missingPack, installedSefaria = installedSefaria)
        if (!prefs.appUpdateCheck.value || !library) return offline
        // Android: the files in use count only where the model runs, as their card is there only then
        val installed = (InstalledPack.read(dir) as? InstalledPack.InUse)?.pack?.takeIf { SemanticSearchSupport.supported }
        return withTimeoutOrNull(NETWORK_WAIT) {
            val newestPack =
                if (installed == null) {
                    null
                } else {
                    runSuspendCatching { SemanticPackReleases().newest(InstalledPack.libraryVersion(dir))?.pack }
                        .onFailure { Log.w(TAG, "Semantic packs not read: ${it.message}") }
                        .getOrNull()
                }
            // The releases read once for both (ReleaseLists); the missing data offered only when a pack is out to download
            val newestSefaria =
                if (installedSefaria != null || wantSefaria) {
                    runSuspendCatching { SefariaPack.select(SefariaPack.releases())?.number }
                        .onFailure { Log.w(TAG, "Sefaria's packs not read: ${it.message}") }
                        .getOrNull()
                } else {
                    null
                }
            val missingSefaria = wantSefaria && newestSefaria != null
            Found(missingPack, installed, newestPack, newerDaf(dir), missingSefaria, installedSefaria, newestSefaria)
        } ?: offline.copy(installedPack = installed)
    }

    // The newest release of layouts when it has a newer version of a tractate the library's folder has, else null
    private suspend fun newerDaf(dir: File): Int? {
        val layouts = DafLayouts.of(dir)
        if (!layouts.hasAny()) return null
        val downloads = DafDownloads.of(layouts)
        downloads.refresh()
        val state = downloads.state.first { it.checked && !it.checking }
        val release = state.release ?: return null
        val tractates = state.manifest?.tractates.orEmpty()
        return release.number.takeIf { tractates.any { state.newerFor(it.tractate) != null } }
    }
}
