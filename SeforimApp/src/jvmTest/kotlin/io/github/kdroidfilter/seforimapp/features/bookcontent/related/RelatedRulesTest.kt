package io.github.kdroidfilter.seforimapp.features.bookcontent.related

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class RelatedRulesTest {
    @Test
    fun `a book's bases are those it declares, else the one that holds half of its links`() {
        // Declared: whatever the links say
        assertEquals(listOf(2L), RelatedRules.basesAmong(listOf(LinkedSource(1, false, 500), LinkedSource(2, true, 3))))
        // בית יוסף, which declares none: the Tur holds most of its links
        assertEquals(listOf(5L), RelatedRules.basesAmong(listOf(LinkedSource(5, false, 80), LinkedSource(6, false, 20))))
        // Half of a few links, or no half at all: no base
        assertEquals(emptyList(), RelatedRules.basesAmong(listOf(LinkedSource(5, false, 6), LinkedSource(6, false, 3))))
        val spread = listOf(LinkedSource(5, false, 40), LinkedSource(6, false, 30), LinkedSource(7, false, 30))
        assertEquals(emptyList(), RelatedRules.basesAmong(spread))
    }

    @Test
    fun `the books based on a book are those that declare it, name it or draw on it, and those reached through them`() {
        val candidates =
            linkedMapOf(
                1735L to "רשב״א על ברכות",
                2000L to "רי״ף על ברכות",
                2001L to "רבינו יונה",
                2002L to "רי״ף על שבת",
                2003L to "בני יששכר",
                2004L to "תוספות",
                2005L to "הגהות",
            )
        val sources =
            mapOf(
                1735L to listOf(LinkedSource(BERAKHOT, true, 300)),
                // Declares nothing, and is named for Berakhot
                2000L to listOf(LinkedSource(BERAKHOT, false, 4)),
                // Declares the Rif, which is based on Berakhot
                2001L to listOf(LinkedSource(2000, true, 120), LinkedSource(BERAKHOT, false, 2)),
                // Based on Shabbat, quotes Berakhot once
                2002L to listOf(LinkedSource(SHABBAT, true, 400), LinkedSource(BERAKHOT, false, 1)),
                // Quotes it now and then
                2003L to listOf(LinkedSource(900, false, 197), LinkedSource(BERAKHOT, false, 3)),
                // Declares nothing, and most of its links are from Berakhot
                2004L to listOf(LinkedSource(BERAKHOT, false, 60), LinkedSource(901, false, 40)),
                // Declares a book that is not based on Berakhot
                2005L to listOf(LinkedSource(2002, true, 30), LinkedSource(BERAKHOT, false, 10)),
            )
        val based = RelatedRules.basedOn(BERAKHOT, "ברכות", candidates, sources)
        assertEquals(mapOf(1735L to BERAKHOT, 2000L to BERAKHOT, 2001L to 2000L, 2004L to BERAKHOT), based)
        // In the candidates' order
        assertEquals(listOf(1735L, 2000L, 2001L, 2004L), based.keys.toList())
    }

    @Test
    fun `the links kept are those that go on in both books' order`() {
        // Tosafot on 2a linked from a line of 27a, among those that go on there
        val rows = listOf(row(40, 300), row(45, 310), row(50, 5), row(55, 320), row(60, 330))
        assertEquals(listOf(row(40, 300), row(45, 310), row(55, 320), row(60, 330)), RelatedRules.inOrder(rows))
        // Lines linked to one comment are all kept, and the order the rows came in does not matter
        val one = listOf(row(42, 300), row(40, 300), row(41, 300))
        assertEquals(listOf(row(40, 300), row(41, 300), row(42, 300)), RelatedRules.inOrder(one))
        assertEquals(emptyList(), RelatedRules.inOrder(emptyList()))
    }

    @Test
    fun `going up a book opens at the nearest link, ahead before behind`() {
        assertEquals(row(52, 210), RelatedRules.placeAmong(listOf(row(48, 200), row(52, 210)), 50, up = true))
        assertEquals(row(48, 200), RelatedRules.placeAmong(listOf(row(48, 200), row(53, 210)), 50, up = true))
        // A link far from its place is not where the other book goes on
        val crossed = listOf(row(40, 300), row(45, 310), row(50, 5), row(55, 320), row(60, 330))
        assertEquals(row(55, 320), RelatedRules.placeAmong(crossed, 50, up = true))
        // A line linked to more than one opens at the first
        assertEquals(row(50, 300), RelatedRules.placeAmong(listOf(row(50, 301), row(50, 300)), 50, up = true))
        assertNull(RelatedRules.placeAmong(emptyList(), 50, up = true))
    }

    @Test
    fun `going down a book opens at the nearest link behind, before one ahead half as far`() {
        // The comment on the passage's start covers the line
        assertEquals(row(45, 100), RelatedRules.placeAmong(listOf(row(45, 100), row(53, 120)), 50, up = false))
        assertEquals(row(52, 120), RelatedRules.placeAmong(listOf(row(45, 100), row(52, 120)), 50, up = false))
        assertEquals(row(50, 110), RelatedRules.placeAmong(listOf(row(45, 100), row(50, 111), row(50, 110)), 50, up = false))
    }

    private fun row(
        at: Int,
        index: Int,
    ) = LinkedLine(at, lineId = 10_000L + index, index = index)

    private companion object {
        const val BERAKHOT = 103L
        const val SHABBAT = 104L
    }
}
