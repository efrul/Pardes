package io.github.kdroidfilter.seforimapp.features.bookcontent.ui.components

import io.github.kdroidfilter.seforimapp.features.bookcontent.state.NavigationState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** The trees' keys in the reader's window (request 47): the book tree's row selected, from the reader's state. */
class ReaderTreeKeysTest {
    @Test
    fun `the book tree's row selected, a book before its category, an override before the selection`() {
        val navigation = NavigationState()
        assertEquals("book_7", navigation.treeSelectedKey(bookOverride = 7, categoryOverride = 3))
        assertEquals("category_3", navigation.treeSelectedKey(categoryOverride = 3))
        assertNull(navigation.treeSelectedKey())
    }
}
