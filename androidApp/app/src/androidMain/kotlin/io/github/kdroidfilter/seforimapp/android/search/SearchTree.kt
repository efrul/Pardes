// Android variant of Pardes desktop's SeforimApp/src/jvmMain/.../features/search/SearchTree.kt (9c56b4ac, 7fd52aa2,
// 8494d480, 3d9693cb), same package and names: the library's whole tree as a search's tree of books shows it, with the
// search's own nodes here (SearchTreeCategory with its books, their counts apart). Which tabs show it, the marks and the
// library's shape they follow are desktop's SearchMarks.kt, which the build compiles as it is (syncDesktopSearch);
// desktop's toggle through the book tree's event (SearchTreeToggle) is the search's rail button here.
package io.github.kdroidfilter.seforimapp.features.search

import io.github.kdroidfilter.seforimapp.android.ui.search.SearchTreeBook
import io.github.kdroidfilter.seforimapp.android.ui.search.SearchTreeCategory
import io.github.kdroidfilter.seforimlibrary.core.models.CatalogCategory
import io.github.kdroidfilter.seforimlibrary.core.models.toBook
import io.github.kdroidfilter.seforimlibrary.core.models.toCategory

/**
 * The library's whole tree as a search's tree of books shows it ([roots], its catalog's): every category and every
 * book, in the library's order, each with what the search found in it ([found], the results' own tree, and the counts
 * of its books, [bookCounts]) and none where it found nothing. So that what was not found in can be checked too, and
 * searched again in.
 */
internal fun libraryTree(
    roots: List<CatalogCategory>,
    found: List<SearchTreeCategory>,
    bookCounts: Map<Long, Int>,
): List<SearchTreeCategory> {
    val inCategory = HashMap<Long, Int>()

    fun count(node: SearchTreeCategory) {
        inCategory[node.category.id] = node.count
        node.children.forEach(::count)
    }
    found.forEach(::count)

    fun node(category: CatalogCategory): SearchTreeCategory =
        SearchTreeCategory(
            category = category.toCategory(),
            count = inCategory[category.id] ?: 0,
            children = category.subcategories.map(::node),
            books = category.books.map { SearchTreeBook(it.toBook(), bookCounts[it.id] ?: 0) },
        )
    return roots.map(::node)
}
