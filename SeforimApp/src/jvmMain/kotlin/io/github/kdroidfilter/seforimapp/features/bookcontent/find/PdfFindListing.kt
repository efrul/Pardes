package io.github.kdroidfilter.seforimapp.features.bookcontent.find

import androidx.compose.runtime.Immutable

// Pardes (request 48 of docs/DESKTOP_STAGE3_PLAN.md): kept apart from BookFindHub.kt, which Pardes for Android cannot
// compile, so that it compiles this file as it is.

/**
 * A PDF book's find in a tab (request 48 of stage 3, its results listed as a book's: "חיפוש בספר PDF יציג את התוצאות
 * בחלונית"): its [query], its [matches] found so far in reading order, the [current] one (-1 before Enter), whether
 * every page was read ([done]), and whether the book has no text at all ([noText]: a scan with no text layer).
 */
@Immutable
data class PdfFindListing(
    val query: String,
    val matches: List<PdfFound>,
    val current: Int,
    val done: Boolean,
    val noText: Boolean,
)
