// Copy of Pardes desktop's SeforimApp/src/jvmTest/.../features/bookcontent/daf/BookDafCommentatorsTest.kt, its cases of a
// check, a move and a commentator's own letters word for word, on Android's BookDafStyle; not those of a name dragged
// on a page, which Android's BookDafHeads moves by its buttons alone (no headDrop nor dropped).
package io.github.kdroidfilter.seforimapp.features.bookcontent.daf

import kotlin.test.Test
import kotlin.test.assertEquals

// Pardes (requests 92 and 93 of docs/DESKTOP_STAGE3_PLAN.md): a book's commentators on its pages as the reader chooses
// them: a check in their list, a commentator's name dragged among the bands or beside the text, its own letters.
class BookDafCommentatorsTest {
    private val own = BookDafCommentators(shown = listOf(1L, 2L, 3L))

    @Test
    fun `a commentator checked comes after those shown, and one unchecked leaves the pages and the text's side`() {
        assertEquals(listOf(1L, 2L, 3L, 9L), own.checked(listOf(9L, 2L), checked = true).shown)
        val beside = own.besideText(2L, on = true)
        assertEquals(BookDafCommentators(shown = listOf(1L, 3L)), beside.checked(listOf(2L), checked = false))
        assertEquals(listOf(4L), BookDafCommentators().checked(listOf(4L), checked = true).shown, "the first one chosen")
    }

    @Test
    fun `a commentator moves before another, or after them all, and is then no longer beside the text`() {
        assertEquals(listOf(3L, 1L, 2L), own.moved(3L, before = 1L).shown)
        assertEquals(listOf(2L, 3L, 1L), own.moved(1L, before = null).shown)
        assertEquals(listOf(1L, 2L, 3L), own.moved(2L, before = 3L).shown, "where it was")
        assertEquals(null, own.besideText(3L, on = true).moved(3L, before = 1L).beside)
    }

    @Test
    fun `a commentator's own letters are kept until they set nothing apart`() {
        val styled = own.styled(2L, BandStyle(columns = 1))
        assertEquals(mapOf(2L to BandStyle(columns = 1)), styled.bands)
        assertEquals(emptyMap(), styled.styled(2L, BandStyle()).bands)
    }
}
