package io.github.kdroidfilter.seforimapp.features.pdf

import androidx.compose.runtime.Immutable
import io.github.kdroidfilter.seforimlibrary.core.models.TocEntry
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList

// A PDF book's bookmarks as its contents, kept apart from PdfBookToc.kt, whose pane Pardes for Android cannot compile, so
// that it compiles this file as it is.

/** "עמוד N" ([label], "עמוד %1$d") for the page [page] (from 0), or a dash for none. */
internal fun pageLabel(
    label: String,
    page: Int?,
): String = page?.let { label.replace("%1\$d", "${it + 1}") } ?: "—"

/**
 * A PDF book's bookmarks as the contents pane draws them ([BookTocView]): the [roots], each entry's [children] by its
 * id, every entry in the book's order ([entries], as a book's whole contents are searched), and the page each one goes
 * to; the ids count the entries in the book's order, from 1.
 */
@Immutable
internal class PdfOutlineToc(
    val roots: ImmutableList<TocEntry>,
    val children: Map<Long, List<TocEntry>>,
    val entries: List<TocEntry>,
    private val pages: Map<Long, Int>,
    private val parents: Map<Long, Long>,
) {
    /** The page (from 0) the entry [id] goes to, or null when it goes to none. */
    fun pageOf(id: Long): Int? = pages[id]

    /**
     * The entry read at [page]: the one that starts nearest before it or on it, the last of those that start together.
     */
    fun entryAt(page: Int): Long? =
        pages.entries
            .filter { it.value <= page }
            .maxWithOrNull(compareBy({ it.value }, { it.key }))
            ?.key

    /** The entries above the entry [id], which open to show it. */
    fun pathTo(id: Long): Set<Long> = generateSequence(parents[id]) { parents[it] }.toSet()

    /** The entries under the entry [id], at every depth, which close with it. */
    fun below(id: Long): Set<Long> = children[id].orEmpty().flatMapTo(HashSet()) { below(it.id) + it.id }
}

/**
 * The bookmarks [outline] of the book [bookId] as its contents, an untitled entry named by [untitled] from its page.
 */
internal fun pdfOutlineToc(
    bookId: Long,
    outline: List<PdfOutlineEntry>,
    untitled: (Int?) -> String,
): PdfOutlineToc {
    val children = HashMap<Long, List<TocEntry>>()
    val pages = HashMap<Long, Int>()
    val parents = HashMap<Long, Long>()
    var last = 0L

    fun add(
        entries: List<PdfOutlineEntry>,
        parent: Long?,
        level: Int,
    ): List<TocEntry> =
        entries.mapIndexed { index, entry ->
            val id = ++last
            entry.page?.let { pages[id] = it }
            parent?.let { parents[id] = it }
            val under = add(entry.children, id, level + 1)
            if (under.isNotEmpty()) children[id] = under
            TocEntry(
                id = id,
                bookId = bookId,
                parentId = parent,
                text = entry.title.ifBlank { untitled(entry.page) },
                level = level,
                isLastChild = index == entries.lastIndex,
                hasChildren = under.isNotEmpty(),
            )
        }
    val roots = add(outline, parent = null, level = 0)
    val entries = (roots + children.values.flatten()).sortedBy { it.id }
    return PdfOutlineToc(roots.toImmutableList(), children, entries, pages, parents)
}
