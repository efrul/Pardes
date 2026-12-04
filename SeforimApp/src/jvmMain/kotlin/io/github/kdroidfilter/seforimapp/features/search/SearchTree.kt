package io.github.kdroidfilter.seforimapp.features.search

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import io.github.kdroidfilter.seforimapp.features.bookcontent.BookContentEvent
import io.github.kdroidfilter.seforimapp.features.bookcontent.state.BookFilterResult
import io.github.kdroidfilter.seforimapp.framework.di.LocalAppGraph
import io.github.kdroidfilter.seforimlibrary.core.models.CatalogCategory
import io.github.kdroidfilter.seforimlibrary.core.models.toBook
import io.github.kdroidfilter.seforimlibrary.core.models.toCategory

// Pardes (request 97 of docs/DESKTOP_STAGE3_PLAN.md: "שיכולו לפתוח את עץ הספרים בחיפוש, ברירת מחדל סגור - יפתח לפי
// בחירה. בחירה שם תהיה כמו בטאבים - תסמן בשורת החיפוש ויוכלו לחפש שוב"): a search's tree of books, Zayit's own pane
// (SearchCategoryTreePanel), which its category tabs took the place of. It is closed until the reader opens it, by the
// book tree's own button in the start bar, which a search's results now have (the user's word on the testers' build's
// button beside the search bar: "למה אייקון פתיחת העץ לא במקום הרגיל שלו?"), or by its key. It shows the whole library,
// with what the search found in each category and book, and what is checked in it is marked as a tab picked is. Which
// tabs show it, the marks and the library's shape they follow are SearchMarks.kt's, kept apart for Pardes for Android.

/**
 * The library's whole tree as a search's tree of books shows it ([roots], its catalog's): every category and every
 * book, in the library's order, each with what the search found in it ([found], the results' own tree) and none where
 * it found nothing. So that what was not found in can be checked too, and searched again in (the user's word on the
 * testers' build: "שיוצג תמיד העץ המלא, גם מה שלא נמצא בו כדי שיוכלו לסמן ולחפש בו שוב").
 */
internal fun libraryTree(
    roots: List<CatalogCategory>,
    found: List<SearchResultViewModel.SearchTreeCategory>,
): List<SearchResultViewModel.SearchTreeCategory> {
    val inCategory = HashMap<Long, Int>()
    val inBook = HashMap<Long, Int>()

    fun count(node: SearchResultViewModel.SearchTreeCategory) {
        inCategory[node.category.id] = node.count
        node.books.forEach { inBook[it.book.id] = it.count }
        node.children.forEach(::count)
    }
    found.forEach(::count)

    fun node(category: CatalogCategory): SearchResultViewModel.SearchTreeCategory =
        SearchResultViewModel.SearchTreeCategory(
            category = category.toCategory(),
            count = inCategory[category.id] ?: 0,
            children = category.subcategories.map(::node),
            books = category.books.map { SearchResultViewModel.SearchTreeBook(it.toBook(), inBook[it.id] ?: 0) },
        )
    return roots.map(::node)
}

/**
 * [this] tree of books narrowed to what the book tree's search found ([found]: its categories and its books), for a
 * search's tree searched as the book tree is: the categories and books found, with their counts and checks.
 */
internal fun List<SearchResultViewModel.SearchTreeCategory>.narrowedTo(
    found: BookFilterResult,
): List<SearchResultViewModel.SearchTreeCategory> {
    val books = found.books.mapTo(HashSet()) { it.id }

    fun narrow(node: SearchResultViewModel.SearchTreeCategory): SearchResultViewModel.SearchTreeCategory? =
        node.takeIf { it.category.id in found.categoryIds }?.copy(
            children = node.children.mapNotNull(::narrow),
            books = node.books.filter { it.book.id in books },
        )
    return mapNotNull(::narrow)
}

/**
 * A search tab's tree of books for its bars and its keys: whether it is [shown], and the tab's events ([onEvent]) with
 * the book tree's toggle turned to it.
 */
internal class SearchTreeToggle(
    val shown: Boolean,
    val onEvent: (BookContentEvent) -> Unit,
)

/**
 * The tree of books of the search tab [tabId], whose events are [onEvent]: the book tree's own button and key (the
 * start bar's "ספרים", Ctrl/Cmd+B) and its pane's close show it and hide it, where a book's tab shows the library's
 * tree.
 */
@Composable
internal fun rememberSearchTreeToggle(
    tabId: String,
    onEvent: (BookContentEvent) -> Unit,
): SearchTreeToggle {
    val trees = LocalAppGraph.current.searchTrees
    val current by rememberUpdatedState(onEvent)
    val events =
        remember(trees, tabId) {
            { event: BookContentEvent -> if (event == BookContentEvent.ToggleBookTree) trees.toggle(tabId) else current(event) }
        }
    return SearchTreeToggle(trees.isShown(tabId), events)
}
