// Android's side of desktop's framework/di (AppGraph.kt, LocalAppGraph.kt), for Pardes desktop's files that Android
// compiles as they are (DafCommentary, BookDafStyle, BookTopics): desktop's names for what they read of its graph, given
// the app's own.
package io.github.kdroidfilter.seforimapp.framework.di

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import io.github.kdroidfilter.seforimapp.android.ZayitApplication
import io.github.kdroidfilter.seforimapp.core.settings.AppSettings
import io.github.kdroidfilter.seforimapp.features.bookcontent.daf.DafFocusRequests
import io.github.kdroidfilter.seforimapp.features.sefaria.SefariaLines
import io.github.kdroidfilter.seforimlibrary.dao.repository.SeforimRepository

/** What Pardes desktop's files that Android compiles read of desktop's graph: the app's own, one for the app. */
class AppGraph(
    private val app: ZayitApplication,
) {
    /** The library open now. */
    val repository: SeforimRepository get() = app.libraryStore.repository()

    /** The app's settings, desktop's typed ones among them (the app's own). */
    val appSettings: AppSettings get() = app.appSettings

    /** The comment each tab's daf is to select once it shows it (desktop's one for the app). */
    val dafFocusRequests = DafFocusRequests()

    /** The library's lines Sefaria's data names (the app's own). */
    val sefariaLines: SefariaLines get() = app.sefariaLines
}

/** The app's graph ([ZayitApplication.graph]), as desktop's composables read theirs: no provider needed. */
object LocalAppGraph {
    val current: AppGraph
        @Composable get() = (LocalContext.current.applicationContext as ZayitApplication).graph
}
