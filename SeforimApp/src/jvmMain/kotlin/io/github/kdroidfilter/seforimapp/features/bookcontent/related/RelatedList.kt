package io.github.kdroidfilter.seforimapp.features.bookcontent.related

import androidx.compose.runtime.Immutable
import kotlinx.collections.immutable.ImmutableList

// Pardes (the related books, RelatedBooks.kt): the list's parts, groups and books, and a book's road from the open one,
// apart from the service that reads them, so that Pardes for Android compiles them as they are, with the queries
// (RelatedLinks.kt, RelatedRules.kt) and the book each tab reads (RelatedReadings.kt).

/** A step of the road from the open book to a related one: [up] to a book it is based on, or down to one based on it. */
@Immutable
data class RelatedStep(
    val bookId: Long,
    val up: Boolean,
)

/** A related book, named as its part of the list names it, and its road from the open book ([RelatedBooks.lineIn]). */
@Immutable
data class RelatedBook(
    val bookId: Long,
    val name: String,
    val road: ImmutableList<RelatedStep>,
)

/** A group of a part of the list, labelled as the commentaries pane labels a line's ("ראשונים על התלמוד"), or not at all. */
@Immutable
data class RelatedGroup(
    val label: String,
    val books: ImmutableList<RelatedBook>,
)

/** A part of the list: the books based on [commentatorsOf] (the open book, or one of its bases), or its bases (null). */
@Immutable
data class RelatedPart(
    val commentatorsOf: String?,
    val groups: ImmutableList<RelatedGroup>,
)
