package io.github.kdroidfilter.seforimapp.core.study

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals

/** When a plan's day changes: at midnight, at sunset, or at first light. */
class StudyClockTest {
    private val day = LocalDate.of(2026, 11, 29)

    // A sun that sets at 16:40 and whose light comes at 05:10, every day
    private class FixedSun(
        private val sunset: LocalTime? = LocalTime.of(16, 40),
        private val dawn: LocalTime? = LocalTime.of(5, 10),
    ) : SunTimes {
        override fun sunset(date: LocalDate): LocalDateTime? = sunset?.let(date::atTime)

        override fun dawn(date: LocalDate): LocalDateTime? = dawn?.let(date::atTime)
    }

    private fun at(
        hour: Int,
        minute: Int = 0,
        date: LocalDate = day,
    ) = date.atTime(hour, minute)

    @Test
    fun `at midnight the day is the civil date, as it always was`() {
        val clock = StudyClock(DayChange.MIDNIGHT, FixedSun())
        assertEquals(day, clock.dayAt(at(0, 0)))
        assertEquals(day, clock.dayAt(at(23, 59)))
        assertEquals(day.plusDays(1), clock.nextChange(at(12)).toLocalDate())
        assertEquals(day, StudyClock.Midnight.dayAt(at(18)))
    }

    @Test
    fun `at sunset the day is the next date from the sunset on, through the midnight after it`() {
        val clock = StudyClock(DayChange.SUNSET, FixedSun())
        assertEquals(day, clock.dayAt(at(16, 39)))
        assertEquals(day.plusDays(1), clock.dayAt(at(16, 40)))
        assertEquals(day.plusDays(1), clock.dayAt(at(23, 59)))
        // After midnight it is still that day, till the next sunset
        assertEquals(day.plusDays(1), clock.dayAt(at(0, 5, day.plusDays(1))))
        assertEquals(day.plusDays(1), clock.dayAt(at(16, 39, day.plusDays(1))))
        assertEquals(day.plusDays(2), clock.dayAt(at(16, 40, day.plusDays(1))))
    }

    @Test
    fun `at first light the hours of the night are still the day before`() {
        val clock = StudyClock(DayChange.DAWN, FixedSun())
        assertEquals(day.minusDays(1), clock.dayAt(at(0, 0)))
        assertEquals(day.minusDays(1), clock.dayAt(at(5, 9)))
        assertEquals(day, clock.dayAt(at(5, 10)))
        assertEquals(day, clock.dayAt(at(23, 59)))
    }

    @Test
    fun `the next change is the moment the following day begins, from either side of the edge`() {
        val sunset = StudyClock(DayChange.SUNSET, FixedSun())
        assertEquals(at(16, 40), sunset.nextChange(at(10)))
        assertEquals(at(16, 40, day.plusDays(1)), sunset.nextChange(at(16, 40)))
        assertEquals(at(16, 40, day.plusDays(1)), sunset.nextChange(at(20)))
        val dawn = StudyClock(DayChange.DAWN, FixedSun())
        assertEquals(at(5, 10), dawn.nextChange(at(2)))
        assertEquals(at(5, 10, day.plusDays(1)), dawn.nextChange(at(5, 10)))
        assertEquals(at(5, 10, day.plusDays(1)), dawn.nextChange(at(15)))
    }

    @Test
    fun `a day begins at its midnight, the sunset before it, or its first light`() {
        assertEquals(at(0), StudyClock(DayChange.MIDNIGHT, FixedSun()).dayStart(day))
        assertEquals(at(16, 40, day.minusDays(1)), StudyClock(DayChange.SUNSET, FixedSun()).dayStart(day))
        assertEquals(at(5, 10), StudyClock(DayChange.DAWN, FixedSun()).dayStart(day))
    }

    @Test
    fun `where the sun gives no time the day changes at midnight`() {
        val none = FixedSun(sunset = null, dawn = null)
        assertEquals(day, StudyClock(DayChange.SUNSET, none).dayAt(at(23)))
        assertEquals(day, StudyClock(DayChange.DAWN, none).dayAt(at(1)))
        assertEquals(at(0), StudyClock(DayChange.DAWN, none).dayStart(day))
        assertEquals(at(0, 0, day.plusDays(1)), StudyClock(DayChange.SUNSET, none).nextChange(at(12)))
    }

    @Test
    fun `the codes are read, and one not known is midnight`() {
        assertEquals(DayChange.SUNSET, DayChange.of(1))
        assertEquals(DayChange.DAWN, DayChange.of(2))
        assertEquals(DayChange.MIDNIGHT, DayChange.of(99))
    }
}
