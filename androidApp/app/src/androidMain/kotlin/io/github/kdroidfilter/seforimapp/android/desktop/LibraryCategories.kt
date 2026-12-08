// Android's side of desktop's features/search/domain/LibraryCategories.kt, for Pardes desktop's files that Android
// compiles as they are (CommentatorDefaults): desktop's name, given the app's own categories
// (search/LibraryCategories.kt), those of the library open when they are asked.
package io.github.kdroidfilter.seforimapp.features.search.domain

import io.github.kdroidfilter.seforimlibrary.core.models.CatalogBook
import io.github.kdroidfilter.seforimapp.android.search.LibraryCategories as AppCategories

/** The library's categories: the app's own, of the library open now ([current]), read again when it changes. */
class LibraryCategories(
    private val current: suspend () -> AppCategories,
) {
    /** Every book of the catalog, by id, with its title and category. */
    suspend fun books(): Map<Long, CatalogBook> = current().books()

    /** [bookId]'s title and the titles of its categories, the root first; null for a book the catalog doesn't have. */
    suspend fun bookPlace(bookId: Long): Pair<String, List<String>>? = current().bookPlace(bookId)

    /** The commentaries on [bookId], by id, with their titles. */
    suspend fun commentariesOn(bookId: Long): Map<Long, String> = current().commentariesOn(bookId)
}
