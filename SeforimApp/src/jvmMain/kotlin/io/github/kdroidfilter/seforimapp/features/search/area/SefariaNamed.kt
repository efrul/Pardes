package io.github.kdroidfilter.seforimapp.features.search.area

import androidx.compose.runtime.Immutable
import io.github.kdroidfilter.seforimapp.features.search.domain.AuthorNames
import io.github.kdroidfilter.seforimapp.features.search.domain.SearchEntity
import io.github.kdroidfilter.seforimapp.features.search.domain.searchKey
import io.github.kdroidfilter.seforimapp.features.sefaria.Sage
import io.github.kdroidfilter.seforimapp.features.sefaria.SefariaData
import io.github.kdroidfilter.seforimapp.features.sefaria.SefariaSages
import io.github.kdroidfilter.seforimapp.features.sefaria.SefariaTopics
import io.github.kdroidfilter.seforimapp.features.sefaria.Topic
import io.github.kdroidfilter.seforimapp.framework.search.CommonSource
import io.github.kdroidfilter.seforimlibrary.core.models.SearchResult

// The area beside a search's results apart from its drawing (SearchArea.kt, AreaSources.kt): what the query names, and a
// source as a result. Kept apart for Pardes for Android, which compiles this file as it is and draws the area its own way.

/** The person and the topic of Sefaria's a query names, with the data they are read from. */
@Immutable
internal class SefariaNamed(
    val sages: SefariaSages,
    val topics: SefariaTopics,
    val sage: Sage?,
    val topic: Topic?,
) {
    /** Whether the query names a person or a topic of Sefaria's. */
    val any: Boolean get() = sage != null || topic != null

    companion object {
        /** What [query] names in Sefaria's data; null without the data (SefariaPack). Reads the file: off the UI thread. */
        fun of(query: String): SefariaNamed? {
            val data = SefariaData.current() ?: return null
            val sages = data.sages
            val topics = data.topics
            return SefariaNamed(sages, topics, sages.named(query), topics.named(query)?.takeIf { topics.sourceCount(it.id) > 0 })
        }
    }
}

// What the query names: Zayit's book or author, then Sefaria's person and topic
internal fun facetsOf(
    query: String,
    entity: SearchEntity?,
    named: SefariaNamed?,
): List<Facet> =
    buildList {
        when (entity) {
            is SearchEntity.BookEntity -> {
                val title = entity.book.title
                add(Facet(FacetKind.BOOK, entity.book.id, listOf(title), byTitle = title.searchKey() == query.searchKey()))
            }
            is SearchEntity.AuthorEntity -> {
                val details = entity.details
                add(Facet(FacetKind.AUTHOR, details.id, listOf(details.name, AuthorNames.display(details.name)) + details.aliases))
            }
            null -> Unit
        }
        named?.sage?.let { add(Facet(FacetKind.SAGE, it.id.toLong(), listOf(it.name) + it.others)) }
        named?.topic?.let { add(Facet(FacetKind.TOPIC, it.id.toLong(), listOf(it.name) + it.others)) }
    }

// The kinds Zayit's panel shows
internal val ZAYIT_KINDS = setOf(FacetKind.BOOK, FacetKind.AUTHOR)

/** [this] source as a result of the list, to show it in the preview beside it. */
fun CommonSource.asResult(): SearchResult = SearchResult(bookId, bookTitle, lineId, lineIndex, text, 0.0)
