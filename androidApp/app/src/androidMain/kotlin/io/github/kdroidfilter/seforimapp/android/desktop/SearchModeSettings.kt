// Android's side of Pardes desktop's features/search/domain/SearchModeSettings.kt, for its SearchModes.kt, which Android
// compiles as it is: the home page's choice of a mode for the next search, kept in Android's preferences
// (AppPrefs.searchModeLast, under desktop's key) where desktop keeps it in its settings.
package io.github.kdroidfilter.seforimapp.features.search.domain

import io.github.kdroidfilter.seforimapp.android.data.AppPrefs

/** The mode a search takes when its tab has none ([defaultSearchMode]): the home page's choice, else by what is installed. */
fun AppPrefs.defaultSearchMode(meaning: Boolean): SearchMode = defaultSearchMode(searchModeLast.value, meaning)

/** The mode of a new search ([defaultSearchMode]), the home page's choice taken by it: the searches after it, by meaning again. */
fun AppPrefs.takeSearchMode(meaning: Boolean): SearchMode = defaultSearchMode(meaning).also { setSearchModeLast(null) }
