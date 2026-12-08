package io.github.kdroidfilter.seforimapp.features.siddur

import androidx.compose.runtime.Immutable
import io.github.kdroidfilter.seforimapp.siddur.BookSection
import io.github.kdroidfilter.seforimapp.siddur.MARK_START
import io.github.kdroidfilter.seforimapp.siddur.SKIP_END
import io.github.kdroidfilter.seforimapp.siddur.SiddurLine
import io.github.kdroidfilter.seforimapp.siddur.SiddurPart
import io.github.kdroidfilter.seforimlibrary.core.models.TocEntry
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.datetime.LocalDate

internal data class LoadedSiddurBook(
    val date: LocalDate,
    val showAll: Boolean,
    val sections: List<BookSection>,
    val items: List<BookItem>,
)

/** What the book's column shows: a tefila's title, what changes in it today, its choices, and its lines. */
@Immutable
internal sealed interface BookItem {
    val section: BookSection

    data class Title(
        override val section: BookSection,
    ) : BookItem

    data class Options(
        override val section: BookSection,
    ) : BookItem

    data class MealOriginNote(
        override val section: BookSection,
    ) : BookItem

    data class Text(
        override val section: BookSection,
        val line: SiddurLine,
    ) : BookItem
}

internal fun bookItems(book: List<BookSection>): List<BookItem> =
    book.flatMap { section ->
        buildList {
            add(BookItem.Title(section))
            if (section.part.options.isNotEmpty()) add(BookItem.Options(section))
            // The book titles each tefila itself: the template's own opening title ("מנחה לימות החול") would repeat it
            val opening = section.lines.firstOrNull()?.takeIf { it.kind == SiddurLine.Kind.HEADING }
            section.lines.forEach { if (it !== opening) add(BookItem.Text(section, it)) }
            if (section.part == SiddurPart.MEEIN_SHALOSH && section.lines.isNotEmpty()) add(BookItem.MealOriginNote(section))
        }
    }

/** A section's name in the saved table of contents: its part, and tonight's meal apart from the day's. */
private val BookSection.key get() = if (night && !part.night) "${part.name}/night" else part.name

private data class SiddurItemAnchor(
    val section: String,
    val type: Int,
    val text: String?,
)

private fun List<BookItem>.scrollAnchors(): List<Pair<SiddurItemAnchor, Int>> {
    val occurrences = mutableMapOf<SiddurItemAnchor, Int>()
    return map { item ->
        val text = (item as? BookItem.Text)?.line?.html?.filterNot { it in MARK_START..SKIP_END }
        val anchor = SiddurItemAnchor(item.section.key, item.contentType, text)
        val count = occurrences.getOrDefault(anchor, 0)
        occurrences[anchor] = count + 1
        anchor to count
    }
}

internal fun retainedSiddurPosition(
    before: List<BookItem>,
    after: List<BookItem>,
    index: Int,
    offset: Int,
): Pair<Int, Int>? {
    if (index !in before.indices || after.isEmpty()) return null
    val oldKeys = before.scrollAnchors()
    val newIndices = after.scrollAnchors().withIndex().associate { (index, key) -> key to index }
    newIndices[oldKeys[index]]?.let { return it to offset }
    // The current line can itself be filtered out. Prefer the next surviving line at equal distance.
    for (distance in 1..maxOf(index, oldKeys.lastIndex - index)) {
        oldKeys.getOrNull(index + distance)?.let(newIndices::get)?.let { return it to 0 }
        oldKeys.getOrNull(index - distance)?.let(newIndices::get)?.let { return it to 0 }
    }
    return null
}

/** The book's table of contents, as the book view's: a tefila per root, its headings nested by level. */
@Immutable
internal class BookToc(
    val roots: ImmutableList<TocEntry>,
    val children: Map<Long, List<TocEntry>>,
    /** The item each entry scrolls to. */
    val itemOf: Map<Long, Int>,
    /** The entry each item index starts (the last one at or above the top is the one being read). */
    val anchors: java.util.SortedMap<Int, Long>,
    /** A stable key of each expandable entry (the tefila and its heading), for the session. */
    val keyOf: Map<Long, String>,
) {
    fun entryIds(keys: Set<String>): Set<Long> = keyOf.filterValues { it in keys }.keys
}

internal fun bookToc(
    items: List<BookItem>,
    title: (BookSection) -> String,
): BookToc {
    val roots = mutableListOf<TocEntry>()
    val children = mutableMapOf<Long, MutableList<TocEntry>>()
    val itemOf = mutableMapOf<Long, Int>()
    val anchors = java.util.TreeMap<Int, Long>()
    val keyOf = mutableMapOf<Long, String>()
    // The open entries above the next heading, by level (the tefila at level 0)
    val stack = ArrayDeque<Pair<Int, Long>>()
    var nextId = 1L
    items.forEachIndexed { index, item ->
        when {
            item is BookItem.Title -> {
                val id = nextId++
                roots += TocEntry(id = id, bookId = 0, text = title(item.section), level = 0)
                itemOf[id] = index
                anchors[index] = id
                keyOf[id] = item.section.key
                stack.clear()
                stack.addLast(0 to id)
            }
            item is BookItem.Text && item.line.kind == SiddurLine.Kind.HEADING && item.line.headingLevel <= 5 -> {
                val level = item.line.headingLevel
                while (stack.size > 1 && stack.last().first >= level) stack.removeLast()
                val parent = stack.lastOrNull()?.second ?: return@forEachIndexed
                val id = nextId++
                val text =
                    item.line.html
                        .replace(TAGS, "")
                        .trim()
                children.getOrPut(parent) { mutableListOf() } +=
                    TocEntry(id = id, bookId = 0, parentId = parent, text = text, level = level)
                itemOf[id] = index
                anchors[index] = id
                keyOf[id] = "${item.section.key}/$text/$index"
                stack.addLast(level to id)
            }
        }
    }

    // The book view's tree marks parents and last children itself from these flags
    fun fix(list: List<TocEntry>) =
        list.mapIndexed { i, e -> e.copy(hasChildren = children[e.id]?.isNotEmpty() == true, isLastChild = i == list.lastIndex) }
    val fixedChildren = children.mapValues { (_, list) -> fix(list) }
    return BookToc(fix(roots).toImmutableList(), fixedChildren, itemOf, anchors, keyOf)
}

internal val TAGS = Regex("<[^>]+>")

/** Which items can share a composition as the list scrolls: titles with titles, paragraphs with paragraphs... */
internal val BookItem.contentType: Int
    get() =
        when (this) {
            is BookItem.Title -> 0
            is BookItem.Options -> 1
            is BookItem.MealOriginNote -> 2 + SiddurLine.Kind.entries.size
            is BookItem.Text -> 2 + line.kind.ordinal
        }
