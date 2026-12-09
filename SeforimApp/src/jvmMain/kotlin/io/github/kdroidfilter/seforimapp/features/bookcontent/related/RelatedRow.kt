package io.github.kdroidfilter.seforimapp.features.bookcontent.related

import androidx.compose.runtime.Immutable

// Pardes (the user's word of 2026-12-09 on the related books' menu: "העיצוב של תפריט ספרים קרובים יהיה כשל תפריט צד כמו
// עץ תוכן עניינים ולא כמו של כלים"): the related books' list as the rows of a tree, as their pane beside the start bar
// draws it (RelatedBooksPane.kt), apart from its drawing, so that Pardes for Android draws the same tree.

/** A row of the related books' tree: a part's heading or a group's, a folder that opens and closes, or a book. */
@Immutable
sealed interface RelatedRow {
    /** The row's key in the tree, by which its keys go and a folder is kept closed. */
    val key: String

    /** Its depth in the tree. */
    val level: Int

    /** A folder of the tree, open or closed: a part's heading or a group's. */
    sealed interface Folder : RelatedRow {
        val open: Boolean
    }

    /** A part's heading: the books the open book is based on ([commentatorsOf] null), or those based on [commentatorsOf]. */
    @Immutable
    data class Part(
        override val key: String,
        val commentatorsOf: String?,
        override val open: Boolean,
    ) : Folder {
        override val level: Int get() = 0
    }

    /** A group's heading in its part, labelled as the commentaries pane labels a line's ("ראשונים על התלמוד"). */
    @Immutable
    data class Group(
        override val key: String,
        val label: String,
        override val open: Boolean,
    ) : Folder {
        override val level: Int get() = 1
    }

    /** A [book] of a part, under its group's heading, or under the part's where its group has no label. */
    @Immutable
    data class Book(
        override val key: String,
        override val level: Int,
        val book: RelatedBook,
    ) : RelatedRow
}

/**
 * The rows of the related books' [parts] as a tree, every part and group open but those whose keys are in [closed]: a
 * part's heading, then its groups, each a heading over its books, a group with no label its books alone.
 */
fun relatedRows(
    parts: List<RelatedPart>,
    closed: Set<String>,
): List<RelatedRow> =
    buildList {
        parts.forEachIndexed { p, part ->
            val partKey = "part-$p"
            add(RelatedRow.Part(partKey, part.commentatorsOf, partKey !in closed))
            if (partKey in closed) return@forEachIndexed
            part.groups.forEachIndexed { g, group ->
                val groupKey = "group-$p-$g"
                val labelled = group.label.isNotBlank()
                if (labelled) add(RelatedRow.Group(groupKey, group.label, groupKey !in closed))
                if (!labelled || groupKey !in closed) {
                    group.books.forEach { add(RelatedRow.Book("book-$p-$g-${it.bookId}", if (labelled) 2 else 1, it)) }
                }
            }
        }
    }
