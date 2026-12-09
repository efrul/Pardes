package io.github.kdroidfilter.seforimapp.features.bookcontent.related

import kotlinx.collections.immutable.persistentListOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RelatedReadingsTest {
    private val sukkah = RelatedBook(SUKKAH, "סוכה", persistentListOf(RelatedStep(SUKKAH, up = true)))
    private val ritva =
        RelatedBook(RITVA, "ריטב״א", persistentListOf(RelatedStep(SUKKAH, up = true), RelatedStep(RITVA, up = false)))

    @Test
    fun `a tab reads no related book until one of its list is clicked, then the last one clicked`() {
        val readings = RelatedReadings()
        assertNull(readings.of(TAB))
        readings.show(TAB, TOSAFOT, sukkah)
        assertEquals(RelatedReading(TOSAFOT, sukkah), readings.of(TAB))
        readings.show(TAB, TOSAFOT, ritva)
        assertEquals(RelatedReading(TOSAFOT, ritva), readings.of(TAB))
    }

    @Test
    fun `each tab reads its own related book`() {
        val readings = RelatedReadings()
        readings.show(TAB, TOSAFOT, sukkah)
        readings.show(OTHER_TAB, TOSAFOT, ritva)
        assertEquals(sukkah, readings.of(TAB)?.book)
        assertEquals(ritva, readings.of(OTHER_TAB)?.book)
        readings.close(TAB)
        assertNull(readings.of(TAB))
        assertEquals(ritva, readings.of(OTHER_TAB)?.book)
    }

    @Test
    fun `a related book stays while the tab reads the book it was picked from, and goes when it reads another`() {
        val readings = RelatedReadings()
        readings.show(TAB, TOSAFOT, sukkah)
        readings.keepFor(TAB, TOSAFOT)
        assertEquals(sukkah, readings.of(TAB)?.book)
        readings.keepFor(TAB, BERAKHOT)
        assertNull(readings.of(TAB))
        // Nothing to let go of
        readings.keepFor(TAB, TOSAFOT)
        assertNull(readings.of(TAB))
    }

    @Test
    fun `each tab lists its book's related books once asked, whatever book it reads, until it is asked again`() {
        val readings = RelatedReadings()
        assertFalse(readings.isListShown(TAB))
        readings.toggleList(TAB)
        assertTrue(readings.isListShown(TAB))
        assertFalse(readings.isListShown(OTHER_TAB))
        readings.keepFor(TAB, BERAKHOT)
        assertTrue(readings.isListShown(TAB))
        readings.toggleList(TAB)
        assertFalse(readings.isListShown(TAB))
    }

    private companion object {
        const val TAB = "tab"
        const val OTHER_TAB = "other"
        const val TOSAFOT = 10L
        const val SUKKAH = 20L
        const val RITVA = 30L
        const val BERAKHOT = 40L
    }
}
