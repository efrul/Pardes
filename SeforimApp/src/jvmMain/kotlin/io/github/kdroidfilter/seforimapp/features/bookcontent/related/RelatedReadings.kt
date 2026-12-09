package io.github.kdroidfilter.seforimapp.features.bookcontent.related

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.mutableStateMapOf

// Pardes (the user's word of 2026-12-09 on the related books: "תבנה לפי ההמלצה ... צריך שלחיצה על ספר תפתח באותה לשונית
// ועם קונטרול לשונית חדשה ... את הלשונית של המפרש הקרוב יהיה ניתן להזיז למקום כמו המפרשים"): the related book each tab
// reads in its pane, apart from the pane's drawing (RelatedBookPane.kt).

/** A related book read in a tab's pane: [book], of the list of the book [fromBookId], whose selected line it follows. */
@Immutable
data class RelatedReading(
    val fromBookId: Long,
    val book: RelatedBook,
)

/**
 * The related book each tab reads in its pane, by the tab's id: none until a book of its list is clicked, let go when
 * the pane is closed or the tab reads another book. Kept while the app runs, as the link pane's source (LinkSources).
 */
class RelatedReadings {
    private val shown = mutableStateMapOf<String, RelatedReading>()

    /** The related book the tab [tabId] reads, null while it reads none. */
    fun of(tabId: String): RelatedReading? = shown[tabId]

    /** The book [book] of the list of the book [fromBookId] read in the pane of the tab [tabId], instead of any before. */
    fun show(
        tabId: String,
        fromBookId: Long,
        book: RelatedBook,
    ) {
        shown[tabId] = RelatedReading(fromBookId, book)
    }

    /** The pane of the tab [tabId] closed. */
    fun close(tabId: String) {
        shown.remove(tabId)
    }

    /** The tab [tabId] reads the book [bookId]: a related book picked from another book's list is let go. */
    fun keepFor(
        tabId: String,
        bookId: Long,
    ) {
        if (shown[tabId]?.let { it.fromBookId != bookId } == true) shown.remove(tabId)
    }
}
