package io.github.kdroidfilter.seforimapp.features.settings.hints

import androidx.compose.runtime.mutableStateListOf
import io.github.kdroidfilter.seforimapp.core.settings.SettingsGroup

// Pardes (request 109 of docs/DESKTOP_STAGE3_PLAN.md: "שיוכלו לסגור הערות כמו שיש בכתיבת הארה או כאשר לא נבחרו מפרשים
// וגם לבחור שלא יציג עוד בכלל"): a hint of the app's, which its ✕ closes until the next start and "אל תציג עוד" hides
// for good, as the line under the search from anywhere hides (SearchAnywhereSettings); Settings › כללי shows them again.
// The hints and those closed here, apart from their banner and card in Jewel (HintBanner.kt), as Pardes keeps what
// Android can compile.

/** The hints the reader can hide for good, each shown while its setting is true. */
object HintSettings : SettingsGroup("hints") {
    /** The notes pane's: a note can be written on some words of the line alone (NotesPanel). */
    val notesWordLevel by boolean(true)

    /** A book's own pages with no commentator chosen: where to choose them (BookDafView). */
    val bookDafNoCommentators by boolean(true)

    internal val hints = listOf(notesWordLevel, bookDafNoCommentators)

    /** The hints whose ✕ was clicked since the app started, by their setting's key. */
    internal val closed = mutableStateListOf<String>()
}
