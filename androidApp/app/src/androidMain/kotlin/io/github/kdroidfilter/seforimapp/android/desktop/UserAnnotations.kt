// Android's side of desktop's core/annotations (HighlightStore.kt, NoteStore.kt), for Pardes desktop's files that Android
// compiles as they are: desktop's names, given the app's own (data/UserDataStore.kt), in the same user database.
package io.github.kdroidfilter.seforimapp.core.annotations

/** A highlight the user made: the app's own, its range [start, end) and its color as ARGB (DafAnnotations.kt). */
typealias UserHighlight = io.github.kdroidfilter.seforimapp.android.data.UserHighlight

/** A note the user wrote: the app's own. */
typealias UserNote = io.github.kdroidfilter.seforimapp.android.data.UserNote
