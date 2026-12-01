package io.github.kdroidfilter.seforimapp.features.home.widgets.study

import io.github.kdroidfilter.seforimapp.core.study.DayOutcome
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

/** The days chosen in a plan's history, and which of them can be reported or paused. */
class StudyHistorySelectionTest {
    private val first = LocalDate.of(2026, 11, 1)
    private val listed = (0L..5L).map { first.plusDays(it) }

    @Test
    fun `a click chooses the only day, again none, and Ctrl adds or lets go one`() {
        val selection = HistorySelection()
        selection.click(listed[2], listed, shift = false, toggle = false)
        assertEquals(setOf(listed[2]), selection.days)
        selection.click(listed[2], listed, shift = false, toggle = false)
        assertEquals(emptySet(), selection.days)
        selection.click(listed[1], listed, shift = false, toggle = false)
        selection.click(listed[4], listed, shift = false, toggle = true)
        assertEquals(setOf(listed[1], listed[4]), selection.days)
        selection.click(listed[1], listed, shift = false, toggle = true)
        assertEquals(setOf(listed[4]), selection.days)
        selection.click(listed[3], listed, shift = false, toggle = false)
        assertEquals(setOf(listed[3]), selection.days)
    }

    @Test
    fun `Shift chooses the days from the last clicked to this one, whichever comes first`() {
        val selection = HistorySelection()
        selection.click(listed[3], listed, shift = false, toggle = false)
        selection.click(listed[1], listed, shift = true, toggle = false)
        assertEquals(listed.subList(1, 4).toSet(), selection.days)
        // The range runs from the same day: Shift again, further, replaces it
        selection.click(listed[5], listed, shift = true, toggle = false)
        assertEquals(listed.subList(3, 6).toSet(), selection.days)
        // With none clicked before, Shift is a click
        val fresh = HistorySelection()
        fresh.click(listed[2], listed, shift = true, toggle = false)
        assertEquals(setOf(listed[2]), fresh.days)
        fresh.clear()
        assertEquals(emptySet(), fresh.days)
    }

    @Test
    fun `only the days of study can be reported or paused, and the paused ones taken out`() {
        fun day(
            index: Int,
            outcome: DayOutcome,
        ) = HistoryDay(CalendarDay(listed[index], true, outcome == DayOutcome.PAUSED, 1, 0, 0), null, outcome)
        val rows = listOf(day(0, DayOutcome.DONE), day(1, DayOutcome.REST), day(2, DayOutcome.PAUSED), day(3, DayOutcome.MISSED))
        val chosen = listed.take(4).toSet()
        assertEquals(listOf(listed[0], listed[3]), reportableDays(rows, chosen))
        assertEquals(listOf(listed[2]), pausedDays(rows, chosen))
        assertEquals(listOf(listed[3]), reportableDays(rows, setOf(listed[3], listed[5])))
    }
}
