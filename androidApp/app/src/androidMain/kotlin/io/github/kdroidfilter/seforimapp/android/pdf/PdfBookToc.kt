// Android variant of Pardes desktop's SeforimApp/src/jvmMain/.../features/pdf/PdfBookToc.kt and PdfTocSearch.kt
// (requests 49, 52 and 53 of its stage 2, 48 of its stage 3), same package and names: the bookmarks as contents
// (PdfOutlineToc, pdfOutlineToc, pageLabel) word for word, without kotlinx's immutable list; the pane Android's
// (PdfContents): the reader's own contents tree (TocTree) and field (PaneSearchField) where desktop's is its BookTocView
// and pane search, the bookmarks over the pages as on desktop, their search desktop's (buildTocFilter over the bookmarks
// and then the pages, "12" finding "עמוד 12"), the pages told by the screen where desktop's store tells them.
package io.github.kdroidfilter.seforimapp.features.pdf

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kdroidfilter.seforimapp.android.ui.reader.PaneSearchField
import io.github.kdroidfilter.seforimapp.android.ui.reader.TocTree
import io.github.kdroidfilter.seforimapp.android.ui.reader.flatten
import io.github.kdroidfilter.seforimapp.android.ui.theme.Zayit
import io.github.kdroidfilter.seforimapp.features.bookcontent.state.TocFilterResult
import io.github.kdroidfilter.seforimapp.features.bookcontent.usecases.buildTocFilter
import io.github.kdroidfilter.seforimlibrary.core.models.TocEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The contents of the PDF book [bookId] of [pages] pages, the page [page] read at the top: its own bookmarks
 * ([outline]) above its pages as a book's two divisions are, or its pages alone when it has none; the entry of the page
 * read selected in each, an entry tapped going to its page ([goTo]), one with entries under it opening them, as in a
 * book's contents. With [searching], a field over them searches both ("12" finds "עמוד 12"), a match tapped going to its
 * page.
 */
@Composable
internal fun PdfContents(
    bookId: Long,
    outline: List<PdfOutlineEntry>,
    pages: Int,
    page: Int,
    goTo: (Int) -> Unit,
    searching: Boolean,
    onCloseSearch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        if (searching) {
            PdfTocSearch(bookId, outline, pages, goTo, onCloseSearch, Modifier.weight(1f))
            return@Column
        }
        if (outline.isNotEmpty()) {
            val toc = remember(bookId, outline) { pdfOutlineToc(bookId, outline) { page -> pageLabel(PDF_BOOK_TOC_PAGE, page) } }
            PdfOutlineView(toc, page, goTo, Modifier.weight(1f))
            HorizontalDivider(color = Zayit.colors.divider, modifier = Modifier.padding(vertical = 8.dp))
        }
        PdfPagesView(bookId, pages, page, goTo, Modifier.weight(1f))
    }
}

// The pages, "עמוד N" each, the one at the reader's top selected
@Composable
private fun PdfPagesView(
    bookId: Long,
    pages: Int,
    page: Int,
    goTo: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val rows =
        remember(bookId, pages) {
            val entries =
                (1..pages).map { TocEntry(id = it.toLong(), bookId = bookId, text = pageLabel(PDF_BOOK_TOC_PAGE, it - 1), level = 0) }
            flatten(entries, emptySet(), emptyMap())
        }
    TocTree(rows, page + 1L, null, onOpen = { goTo(it.id.toInt() - 1) }, onExpand = {}, modifier = modifier)
}

// The bookmarks, opened as a book's contents open: the first if it holds others, and those above the entry read
@Composable
private fun PdfOutlineView(
    toc: PdfOutlineToc,
    page: Int,
    goTo: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val selected = remember(toc, page) { toc.entryAt(page) }
    var expanded by rememberSaveable(toc) {
        mutableStateOf(
            toc.roots
                .firstOrNull()
                ?.takeIf { it.hasChildren }
                ?.let { setOf(it.id) }
                .orEmpty(),
        )
    }
    LaunchedEffect(toc, selected) { selected?.let { expanded = expanded + toc.pathTo(it) } }
    val rows = remember(toc, expanded) { flatten(toc.roots, expanded, toc.children) }
    TocTree(
        rows,
        selected,
        null,
        onOpen = { entry -> toc.pageOf(entry.id)?.let(goTo) },
        onExpand = { entry -> expanded = if (entry.id in expanded) expanded - entry.id - toc.below(entry.id) else expanded + entry.id },
        modifier = modifier,
    )
}

// Desktop's PdfTocSearch: the bookmarks as the pane draws them, then the pages, searched as a book's contents are
@Composable
private fun PdfTocSearch(
    bookId: Long,
    outline: List<PdfOutlineEntry>,
    pages: Int,
    goTo: (Int) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val toc =
        remember(bookId, outline, pages) {
            val all = outline + List(pages) { page -> PdfOutlineEntry(pageLabel(PDF_BOOK_TOC_PAGE, page), page) }
            pdfOutlineToc(bookId, all) { page -> pageLabel(PDF_BOOK_TOC_PAGE, page) }
        }
    val result by produceState(null as TocFilterResult?, toc, query) {
        value = if (query.isBlank()) null else withContext(Dispatchers.Default) { buildTocFilter(toc.entries, query) }
    }
    val pick: (TocEntry) -> Unit = { entry ->
        onClose()
        toc.pageOf(entry.id)?.let(goTo)
    }
    Column(modifier) {
        PaneSearchField(query, PDF_TOC_SEARCH, { query = it }, onClose, onEnter = {
            result?.bestMatchId?.let { id -> toc.entries.firstOrNull { it.id == id }?.let(pick) }
        })
        val found = result
        when {
            found == null -> Unit
            found.matchIds.isEmpty() ->
                Text(PDF_TOC_NONE, color = Zayit.colors.textSecondary, fontSize = 14.sp, modifier = Modifier.padding(16.dp))
            else ->
                TocTree(flatten(found.roots, found.children.keys, found.children), null, found.highlights, pick, pick, Modifier.weight(1f))
        }
    }
}

/** "עמוד N" ([label], "עמוד %1$d") for the page [page] (from 0), or a dash for none. */
internal fun pageLabel(
    label: String,
    page: Int?,
): String = page?.let { label.replace("%1\$d", "${it + 1}") } ?: "—"

/**
 * A PDF book's bookmarks as the contents pane draws them: the [roots], each entry's [children] by its id, every entry in
 * the book's order ([entries], as a book's whole contents are searched), and the page each one goes to; the ids count
 * the entries in the book's order, from 1.
 */
@Immutable
internal class PdfOutlineToc(
    val roots: List<TocEntry>,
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
    return PdfOutlineToc(roots, children, entries, pages, parents)
}

// Desktop's strings (pdf_book_toc_page; the reader's own field's "חיפוש כותרת" and its "לא נמצאו כותרות")
internal const val PDF_BOOK_TOC_PAGE = "עמוד %1\$d"
private const val PDF_TOC_SEARCH = "חיפוש כותרת"
private const val PDF_TOC_NONE = "לא נמצאו כותרות"
