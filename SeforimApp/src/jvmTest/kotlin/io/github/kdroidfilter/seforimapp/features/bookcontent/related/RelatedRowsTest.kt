package io.github.kdroidfilter.seforimapp.features.bookcontent.related

import kotlinx.collections.immutable.persistentListOf
import kotlin.test.Test
import kotlin.test.assertEquals

class RelatedRowsTest {
    private val sukkah = book(SUKKAH, "סוכה")
    private val rashi = book(RASHI, "רש״י")
    private val ritva = book(RITVA, "ריטב״א")
    private val maharsha = book(MAHARSHA, "מהרש״א")
    private val parts =
        listOf(
            RelatedPart(null, persistentListOf(RelatedGroup("", persistentListOf(sukkah)))),
            RelatedPart(
                "סוכה",
                persistentListOf(
                    RelatedGroup("ראשונים על התלמוד", persistentListOf(rashi, ritva)),
                    RelatedGroup("", persistentListOf(maharsha)),
                ),
            ),
        )

    @Test
    fun `every part and group is a folder over its books, a group with no label its books alone`() {
        assertEquals(
            listOf(
                RelatedRow.Part("part-0", null, open = true),
                RelatedRow.Book("book-0-0-$SUKKAH", 1, sukkah),
                RelatedRow.Part("part-1", "סוכה", open = true),
                RelatedRow.Group("group-1-0", "ראשונים על התלמוד", open = true),
                RelatedRow.Book("book-1-0-$RASHI", 2, rashi),
                RelatedRow.Book("book-1-0-$RITVA", 2, ritva),
                RelatedRow.Book("book-1-1-$MAHARSHA", 1, maharsha),
            ),
            relatedRows(parts, emptySet()),
        )
    }

    @Test
    fun `a closed part hides its groups and books, a closed group its books`() {
        assertEquals(
            listOf(RelatedRow.Part("part-0", null, open = false), RelatedRow.Part("part-1", "סוכה", open = true)) +
                RelatedRow.Group("group-1-0", "ראשונים על התלמוד", open = false) +
                RelatedRow.Book("book-1-1-$MAHARSHA", 1, maharsha),
            relatedRows(parts, setOf("part-0", "group-1-0")),
        )
        assertEquals(listOf("part-0", "part-1"), relatedRows(parts, setOf("part-0", "part-1")).map { it.key })
    }

    private fun book(
        id: Long,
        name: String,
    ) = RelatedBook(id, name, persistentListOf(RelatedStep(id, up = false)))

    private companion object {
        const val SUKKAH = 1L
        const val RASHI = 2L
        const val RITVA = 3L
        const val MAHARSHA = 4L
    }
}
