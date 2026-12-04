// Android's side of desktop's features/bookcontent/references/LineReferences.kt, which Android ports in
// ui/reader/LineReferences.kt, for Pardes desktop's files that Android compiles as they are (TopicPlaces): desktop's
// names for the places listed as a line's, given the port's.
package io.github.kdroidfilter.seforimapp.features.bookcontent.references

import io.github.kdroidfilter.seforimlibrary.core.models.Category
import io.github.kdroidfilter.seforimlibrary.dao.repository.LineReference
import io.github.kdroidfilter.seforimlibrary.dao.repository.SeforimRepository
import io.github.kdroidfilter.seforimapp.android.ui.reader.categoryPath as portCategoryPath
import io.github.kdroidfilter.seforimapp.android.ui.reader.groupReferences as portGroupReferences

/** The places listed, a book at a time (the port's). */
typealias LineReferences = io.github.kdroidfilter.seforimapp.android.ui.reader.LineReferences

/** Category [categoryId]'s path from its root (the port's). */
internal suspend fun categoryPath(
    repository: SeforimRepository,
    categoryId: Long,
): List<Category> = portCategoryPath(repository, categoryId)

/** [references] grouped by kind and book, with their tabs (the port's). */
internal fun groupReferences(
    references: List<LineReference>,
    paths: Map<Long, List<Category>>,
    byCount: Boolean = true,
    quotedOf: (LineReference) -> String?,
): LineReferences = portGroupReferences(references, paths, byCount, quotedOf)
