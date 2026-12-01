package io.github.kdroidfilter.seforimapp.features.home.widgets.study

import io.github.kdroidfilter.seforimapp.core.study.DayOutcome
import io.github.kdroidfilter.seforimapp.core.study.StudyPlan
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

/** The rounds of a plan that starts again: which round a day is in, and how far each round's books came. */
class StudyRoundsTest {
    private val start = LocalDate.of(2026, 11, 1)

    // Two books of three units each: a round is six units
    private val units = (0 until 6).map { StudyUnit(it.toLong(), 1, listOf("פרק ${it + 1}"), it.toLong(), bookId = if (it < 3) 1L else 2L) }

    private fun shown(
        startIndex: Int,
        unitsBefore: Long,
        restart: Boolean = true,
    ) = ShownPlan(
        plan = StudyPlan(1, bookId = 1, bookTitle = "ספר", level = 1, start = listOf("פרק 1"), startDay = start, restart = restart),
        book = null,
        name = UnitName("פרק", "פרקים"),
        units = units,
        part = DayPart.Rest,
        startIndex = startIndex,
        unitsBefore = unitsBefore,
    )

    private fun day(unitsBefore: Long) = HistoryDay(CalendarDay(start, true, false, 1, unitsBefore, 0), null, DayOutcome.DONE)

    @Test
    fun `a day's round is how many times the plan went round before it`() {
        val plan = shown(startIndex = 2, unitsBefore = 20)
        assertEquals(0, roundOf(plan, day(0)))
        assertEquals(0, roundOf(plan, day(3)))
        assertEquals(1, roundOf(plan, day(4)))
        assertEquals(2, roundOf(plan, day(10)))
        // A plan that does not start again has one round
        assertEquals(0, roundOf(shown(startIndex = 2, unitsBefore = 20, restart = false), day(10)))
    }

    @Test
    fun `an earlier round is whole, and the last one counts from the range's start`() {
        // From unit 2, 20 units done: rounds 0 to 3, the last with 22 - 18 = 4 units done
        val plan = shown(startIndex = 2, unitsBefore = 20)
        assertEquals(listOf(BookProgress(1, 3, 3), BookProgress(2, 3, 3)), roundProgress(plan, 1, last = false))
        assertEquals(listOf(BookProgress(1, 3, 3), BookProgress(2, 1, 3)), roundProgress(plan, 3, last = true))
        // The first round, still going: from where the plan starts
        assertEquals(listOf(BookProgress(1, 1, 3), BookProgress(2, 2, 3)), roundProgress(shown(2, 3), 0, last = true))
    }
}
