package io.github.kdroidfilter.seforimapp.android.ui.search

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kdroidfilter.seforimapp.android.ui.onboarding.DesktopStrings
import io.github.kdroidfilter.seforimapp.android.ui.theme.Zayit
import io.github.kdroidfilter.seforimapp.features.search.domain.searchKey

// Port of the pane of Pardes desktop's search's tree of books (features/search/SearchTree.kt, 9c56b4ac, 3d9693cb; drawn by
// Zayit's SearchCategoryTreePanel there): the whole library's categories and books, each with what the search found in
// it, checked to narrow the list and to be searched again in, as a tab picked is; the book tree's search narrows it. On
// a tablet beside the list, opened by the rail's "ספרים", a tab's own (SearchTrees). Drawn as the search's contents pane.

/** A row of the tree: a category (its [node]) or one of its books ([book]), [depth] deep. */
private class TreeRow(
    val node: SearchTreeCategory,
    val book: SearchTreeBook?,
    val depth: Int,
)

/**
 * The search's tree of books: [tree], the library's with its counts; [categories] the categories checked (with all under
 * them) and [books] the books checked one by one; [onCategory] and [onBook] check or uncheck one.
 */
@Composable
internal fun SearchTreePane(
    tree: List<SearchTreeCategory>,
    categories: Set<Long>,
    books: Set<Long>,
    onCategory: (id: Long, checked: Boolean) -> Unit,
    onBook: (id: Long, checked: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = Zayit.colors
    var expanded by rememberSaveable { mutableStateOf(emptySet<Long>()) }
    var filter by rememberSaveable { mutableStateOf("") }
    val key = filter.searchKey()
    val rows =
        remember(tree, expanded, key) {
            buildList {
                // With a filter: the categories and books whose names hold it, and the categories above them, all open
                fun matches(node: SearchTreeCategory): Boolean =
                    key in node.category.title.searchKey() ||
                        node.books.any { key in it.book.title.searchKey() } ||
                        node.children.any(::matches)

                fun walk(
                    node: SearchTreeCategory,
                    depth: Int,
                ) {
                    if (key.isNotEmpty() && !matches(node)) return
                    add(TreeRow(node, null, depth))
                    if (key.isEmpty() && node.category.id !in expanded) return
                    // Its books first, then its subcategories, as the library's tree
                    node.books
                        .filter { key.isEmpty() || key in it.book.title.searchKey() || key in node.category.title.searchKey() }
                        .forEach { add(TreeRow(node, it, depth + 1)) }
                    node.children.forEach { walk(it, depth + 1) }
                }
                tree.forEach { walk(it, 0) }
            }
        }
    Column(modifier.fillMaxSize()) {
        TreeFilter(filter) { filter = it }
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 8.dp)) {
            items(rows, key = { row -> row.book?.let { "b${it.book.id}" } ?: "c${row.node.category.id}" }) { row ->
                val book = row.book
                val id = book?.book?.id ?: row.node.category.id
                val checked = if (book == null) id in categories else id in books || row.node.category.id in categories
                val count = book?.count ?: row.node.count
                val open = book == null && (key.isNotEmpty() || id in expanded)
                val toggle = { if (book == null) onCategory(id, !checked) else onBook(id, !checked) }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 40.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(role = Role.Checkbox, onClick = toggle)
                        .padding(start = (row.depth * 14).dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .size(28.dp)
                            .clip(RoundedCornerShape(50))
                            .then(
                                if (book == null) Modifier.clickable { expanded = if (id in expanded) expanded - id else expanded + id } else Modifier,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (book == null) {
                            Icon(
                                if (open) Icons.Outlined.KeyboardArrowDown else Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
                                null,
                                tint = c.textSecondary,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                    Checkbox(
                        checked = checked,
                        onCheckedChange = { if (book == null) onCategory(id, it) else onBook(id, it) },
                        colors =
                            CheckboxDefaults.colors(checkedColor = c.accent, checkmarkColor = c.onAccent, uncheckedColor = c.textSecondary),
                        modifier = Modifier.size(32.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        book?.book?.title ?: row.node.category.title,
                        fontSize = 13.sp,
                        fontWeight = if (book == null && row.depth == 0) FontWeight.SemiBold else FontWeight.Normal,
                        // What the search found nothing in stays, greyed, to be checked and searched again in
                        color = if (count > 0) c.text else c.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (count > 0) {
                        Text(count.toString(), fontSize = 12.sp, color = c.textDisabled, modifier = Modifier.padding(horizontal = 6.dp))
                    }
                }
            }
        }
    }
}

// The book tree's search over the tree: what it holds narrows it
@Composable
private fun TreeFilter(
    text: String,
    onChange: (String) -> Unit,
) {
    val c = Zayit.colors
    val shape = RoundedCornerShape(8.dp)
    Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .heightIn(min = 40.dp)
            .clip(shape)
            .background(c.panel)
            .border(1.dp, c.panelBorder, shape)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (text.isEmpty()) Text(SEARCH_TREE_FILTER, fontSize = 13.sp, color = c.textDisabled)
        BasicTextField(
            text,
            onChange,
            singleLine = true,
            textStyle = TextStyle(color = c.text, fontSize = 14.sp),
            cursorBrush = SolidColor(c.accent),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

// Desktop's strings (the book tree's search field, and its pane's title)
private const val SEARCH_TREE_FILTER = DesktopStrings.bookSearch
internal const val SEARCH_TREE_TITLE = DesktopStrings.bookList
