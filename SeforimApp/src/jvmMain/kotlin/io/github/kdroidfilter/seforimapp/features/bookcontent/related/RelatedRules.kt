package io.github.kdroidfilter.seforimapp.features.bookcontent.related

import io.github.kdroidfilter.seforimapp.features.bookcontent.usecases.sanitizeCommentatorName
import kotlin.math.abs

// Pardes: the rules of the related books (RelatedBooks.kt), apart from the queries that read what they judge
// (RelatedLinks.kt).

/** A source of a book, by the links into it of [RelatedLinks.KINDS]: whether the book declares it its base, and how many. */
internal data class LinkedSource(
    val bookId: Long,
    val declared: Boolean,
    val links: Int,
)

/**
 * A link between a line of the book read, at its index [at], and a line of another book, [lineId] at its [index]: the
 * lines a related book may open at.
 */
internal data class LinkedLine(
    val at: Int,
    val lineId: Long,
    val index: Int,
)

/** Which books are based on which, and where a related book opens, as Klei Kodesh judges them. */
internal object RelatedRules {
    /** The links a book that declares no base needs from a book (half of its own too) to be based on it. */
    const val MIN_LINKS = 10

    /**
     * The books a book is based on, of its [sources] in their order: those it declares; when it declares none, the one
     * that holds half of its links, [MIN_LINKS] at least (בית יוסף on the Tur).
     */
    fun basesAmong(sources: List<LinkedSource>): List<Long> {
        val declared = sources.filter { it.declared }
        if (declared.isNotEmpty()) return declared.map { it.bookId }
        val total = sources.sumOf { it.links }
        return sources.filter { it.links * 2 >= total && it.links >= MIN_LINKS }.map { it.bookId }
    }

    /**
     * Of [candidates] (the books linked from the book [baseId] titled [baseTitle], with their titles and their
     * [sources]), those based on it, each with the book it is reached through: [baseId] itself, or a book based on it
     * that the book declares its base (רבינו יונה, through the Rif of Berakhot). A book whose base is another, which
     * only quotes this one, is left out (the Rif of Shabbat among Berakhot's).
     */
    fun basedOn(
        baseId: Long,
        baseTitle: String,
        candidates: Map<Long, String>,
        sources: Map<Long, List<LinkedSource>>,
    ): Map<Long, Long> {
        val direct = candidates.filter { (id, title) -> isBasedOn(baseId, baseTitle, title, sources[id].orEmpty()) }.keys
        val found = LinkedHashMap<Long, Long>()
        candidates.keys.forEach { id ->
            val via = if (id in direct) baseId else sources[id].orEmpty().firstOrNull { it.declared && it.bookId in direct }?.bookId
            if (via != null) found[id] = via
        }
        return found
    }

    /**
     * Of [rows], the line the other book opens at for the line at [index], among the links that go on in both books'
     * order ([inOrder]): going [up] to a base, the nearest, ahead before behind; going down to a commentary, the nearest
     * behind, before one ahead half as far, as a comment on the passage's start covers the line. A line linked to more
     * than one opens at the first.
     */
    fun placeAmong(
        rows: List<LinkedLine>,
        index: Int,
        up: Boolean,
    ): LinkedLine? {
        val kept = inOrder(rows)
        return if (up) {
            kept.minWithOrNull(compareBy({ abs(it.at - index) }, { if (it.at >= index) 0 else 1 }, { it.index }))
        } else {
            kept.minWithOrNull(compareBy({ if (it.at <= index) index - it.at else 2 * (it.at - index) }, { it.index }))
        }
    }

    /**
     * The longest run of [rows] that goes on in both books' order: a link out of it is a passage that discusses a line
     * far from its own place (Tosafot on 2a linked from a line of 27a), not where the other book's text goes on here.
     */
    fun inOrder(rows: List<LinkedLine>): List<LinkedLine> {
        val sorted = rows.sortedWith(compareBy({ it.at }, { it.index }))
        // For each length, the run's last row with the lowest index, and each row's row before it in its run
        val ends = IntArray(sorted.size)
        val before = IntArray(sorted.size) { -1 }
        var longest = 0
        sorted.forEachIndexed { i, row ->
            var low = 0
            var high = longest
            while (low < high) {
                val middle = (low + high) / 2
                if (sorted[ends[middle]].index <= row.index) low = middle + 1 else high = middle
            }
            if (low > 0) before[i] = ends[low - 1]
            ends[low] = i
            if (low == longest) longest++
        }
        val run = ArrayList<LinkedLine>(longest)
        var i = if (longest > 0) ends[longest - 1] else -1
        while (i >= 0) {
            run += sorted[i]
            i = before[i]
        }
        return run.asReversed()
    }

    // Whether the book titled [title], of [sources], is based on the book [baseId] itself: it declares it its base; or it
    // declares none, and names it ("רש״י על ברכות") or has half of its links from it, ten at least
    private fun isBasedOn(
        baseId: Long,
        baseTitle: String,
        title: String,
        sources: List<LinkedSource>,
    ): Boolean {
        val declared = sources.filter { it.declared }
        if (declared.isNotEmpty()) return declared.any { it.bookId == baseId }
        val total = sources.sumOf { it.links }
        val fromBase = sources.find { it.bookId == baseId }?.links ?: 0
        return sanitizeCommentatorName(title, baseTitle) != title.trim() || (fromBase * 2 >= total && fromBase >= MIN_LINKS)
    }
}
