package io.github.kdroidfilter.seforimapp.features.bookcontent.state

import kotlin.test.Test
import kotlin.test.assertEquals

class TabCommentatorsTest {
    private val rishonim = "ראשונים על התנ״ך"
    private val chasidut = "חסידות"

    private val rashi = 1L
    private val ramban = 2L

    @Test
    fun `a tab's content keeps each book's selection apart`() {
        val selection =
            CommentatorSelection(
                remembered = setOf(rashi),
                all = true,
                groups = setOf(rishonim),
                hiddenGroups = setOf(chasidut),
                excluded = setOf(ramban),
            )
        val content = ContentState().withCommentatorSelection(10L, selection)

        assertEquals(selection, content.commentatorSelection(10L))
        assertEquals(CommentatorSelection(), content.commentatorSelection(11L))
        // Back to none: nothing is left of the book in the content
        val cleared = content.withCommentatorSelection(10L, CommentatorSelection())
        assertEquals(emptyMap(), cleared.selectedCommentatorsByBook)
        assertEquals(emptySet(), cleared.allCommentatorsBooks)
        assertEquals(emptyMap(), cleared.commentatorGroupsByBook)
        assertEquals(emptyMap(), cleared.hiddenCommentatorGroupsByBook)
        assertEquals(emptyMap(), cleared.excludedCommentatorsByBook)
    }
}
