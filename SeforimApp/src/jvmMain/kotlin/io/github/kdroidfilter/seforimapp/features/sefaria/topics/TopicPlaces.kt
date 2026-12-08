package io.github.kdroidfilter.seforimapp.features.sefaria.topics

import io.github.kdroidfilter.seforimapp.features.bookcontent.references.LineReferences
import io.github.kdroidfilter.seforimapp.features.bookcontent.references.categoryPath
import io.github.kdroidfilter.seforimapp.features.bookcontent.references.groupReferences
import io.github.kdroidfilter.seforimapp.features.sefaria.SefariaLine
import io.github.kdroidfilter.seforimapp.features.sefaria.SefariaLines
import io.github.kdroidfilter.seforimapp.features.sefaria.SefariaTopics
import io.github.kdroidfilter.seforimapp.features.sefaria.Topic
import io.github.kdroidfilter.seforimlibrary.core.models.ConnectionType
import io.github.kdroidfilter.seforimlibrary.core.models.Line
import io.github.kdroidfilter.seforimlibrary.dao.repository.LineReference
import io.github.kdroidfilter.seforimlibrary.dao.repository.SeforimRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// Pardes (request 105 of docs/DESKTOP_STAGE3_PLAN.md: "בתוצאות הנושא בצד התוכן יוצגו כל המקורות ולא רק ה2 הראשונים.
// בדומה למראי מקומות, יהיו גם טאבים לפי הקטגוריות של המקורות"): a topic's sources in the topics pane, listed as the
// references pane lists a line's places.

/**
 * Every source of [topic] the library has, but the line [heRef] the pane is open on, as the references pane lists a
 * line's places ([groupReferences]): a book at a time, the books with the most first, their places in their order, the
 * books' tabs by category. Each place's passage is cut around the topic's name where the search finds it.
 */
internal suspend fun loadTopicPlaces(
    topic: Topic,
    heRef: String,
    topics: SefariaTopics,
    lines: SefariaLines,
    repository: SeforimRepository,
): LineReferences {
    val heRefs = withContext(Dispatchers.IO) { topics.sourcesOf(topic.id) }.filter { it != heRef }
    val found = lines.linesOf(heRefs)
    val sources = heRefs.mapNotNull(found::get).distinctBy { it.id }
    if (sources.isEmpty()) return LineReferences.Empty
    val books =
        sources
            .map { it.bookId }
            .distinct()
            .mapNotNull { repository.getBookCore(it) }
            .associateBy { it.id }
    val references =
        sources.mapNotNull { source ->
            books[source.bookId]?.let { book -> source.reference(book.categoryId, book.order.toInt()) }
        }
    val paths = references.map { it.categoryId }.distinct().associateWith { categoryPath(repository, it) }
    return withContext(Dispatchers.Default) { groupReferences(references, paths) { topic.name } }
}

// A source as a reference to the line: no line of the book it is linked from, its book where the catalog puts it
private fun SefariaLine.reference(
    categoryId: Long,
    bookOrder: Int,
) = LineReference(
    connectionType = ConnectionType.REFERENCE,
    fromLineId = 0,
    line = Line(id = id, bookId = bookId, lineIndex = lineIndex, content = content, heRef = heRef),
    bookTitle = bookTitle,
    categoryId = categoryId,
    bookOrderIndex = bookOrder,
)
