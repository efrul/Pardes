// Android variant of Pardes desktop's SeforimApp/src/jvmMain/.../features/settings/semantic/SemanticPackPrompt.kt, same
// package and names, so that desktop's SemanticPackPromptTest runs on the port unchanged. The start opens the settings
// through StartOffers, as desktop's (eb0c7aba). Changes, marked "Android:": the library's folder is LibraryStore's, the
// preference AppPrefs', and a device that cannot run the model shows no card (SemanticSearchSupport), so it opens
// nothing.
package io.github.kdroidfilter.seforimapp.features.settings.semantic

import io.github.kdroidfilter.seforimapp.android.data.AppPrefs
import io.github.kdroidfilter.seforimapp.android.data.LibraryStore
import io.github.kdroidfilter.seforimapp.android.search.SemanticSearchSupport
import io.github.kdroidfilter.seforimapp.android.ui.settings.SettingsPage
import io.github.kdroidfilter.seforimapp.features.search.semantic.pack.InstalledPack
import io.github.kdroidfilter.seforimapp.features.search.semantic.pack.PendingSemanticPack
import io.github.kdroidfilter.seforimapp.features.settings.downloads.StartOffers
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/**
 * A start whose library has no semantic pack in use opens Settings › ניהול נתונים on the semantic search card
 * (StartOffers), which then says what it is and how to install it: at every start, until a pack is in use or the user
 * unticks it on the card. So does a newer pack than the one in use, once.
 */
object SemanticPackPrompt {
    // Set as the settings open for the card, taken once by the card to come into view
    private val focus = AtomicBoolean(false)

    /** Whether this start opens the settings on the card. It reads the library's folder: off the UI thread. */
    fun shouldOpen(
        prefs: AppPrefs,
        libraryDir: File,
        markerDir: File,
    ): Boolean =
        // Android: the card is there only where the model can run
        SemanticSearchSupport.supported &&
            prefs.semanticPackPrompt.value &&
            needsPack(libraryDir, PendingSemanticPack.read(markerDir))

    /** The library at [libraryDir] is there and its semantic search is off, with no pack [pending] for the next start. */
    internal fun needsPack(
        libraryDir: File,
        pending: PendingSemanticPack.Request?,
    ): Boolean = LibraryStore.hasDatabase(libraryDir) && pending == null && InstalledPack.read(libraryDir) !is InstalledPack.InUse

    /** Whether the settings were opened for the card, once; the page's mark in the list of pages goes with it. */
    fun takeFocus(): Boolean = focus.getAndSet(false).also { StartOffers.take(SettingsPage.Data) }

    internal fun opened() = focus.set(true)
}
