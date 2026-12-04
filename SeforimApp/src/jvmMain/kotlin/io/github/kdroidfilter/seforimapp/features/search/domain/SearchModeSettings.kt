package io.github.kdroidfilter.seforimapp.features.search.domain

import io.github.kdroidfilter.seforimapp.core.settings.AppSettings
import io.github.kdroidfilter.seforimapp.core.settings.SettingsGroup

// Pardes: the home page's choice of a mode for the next search, kept in the app's settings, apart from SearchModes.kt so
// that Pardes for Android, which keeps it in its own preferences, compiles that file as it is.

/** The mode the home page's toggle chose for the next search, which that search takes once; none until one is chosen. */
object SearchModeSettings : SettingsGroup("search_mode") {
    val last by enumOrNull<SearchMode>()
}

/** The mode a search takes when its tab has none ([defaultSearchMode]): the home page's choice, else by what is installed. */
fun AppSettings.defaultSearchMode(meaning: Boolean): SearchMode = defaultSearchMode(this[SearchModeSettings.last], meaning)

/** The mode of a new search ([defaultSearchMode]), the home page's choice taken by it: the searches after it, by meaning again. */
fun AppSettings.takeSearchMode(meaning: Boolean): SearchMode = defaultSearchMode(meaning).also { reset(SearchModeSettings) }
