package io.github.kdroidfilter.seforimapp.core.study

import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** How a plan's days are reported and counted, in each of the three tracking modes. */
class StudyTrackingTest {
    private val today = LocalDate.of(2026, 11, 20)
    private val past = today.minusDays(3)

    private fun outcome(
        mode: TrackingMode,
        report: DayReport?,
        day: LocalDate = past,
        studyDay: Boolean = true,
        paused: Boolean = false,
        started: Boolean = true,
    ) = dayOutcome(day, today, mode, report, studyDay, paused, started)

    @Test
    fun `positive tracking counts a day without a report as missed`() {
        assertEquals(DayOutcome.MISSED, outcome(TrackingMode.POSITIVE, null))
        assertEquals(DayOutcome.DONE, outcome(TrackingMode.POSITIVE, DayReport.DONE))
    }

    @Test
    fun `negative tracking counts a day without a report as done`() {
        assertEquals(DayOutcome.DONE, outcome(TrackingMode.NEGATIVE, null))
        assertEquals(DayOutcome.MISSED, outcome(TrackingMode.NEGATIVE, DayReport.NOT_DONE))
    }

    @Test
    fun `full tracking counts a day without a report as neither`() {
        assertEquals(DayOutcome.UNREPORTED, outcome(TrackingMode.FULL, null))
        assertFalse(DayOutcome.UNREPORTED == DayOutcome.MISSED)
    }

    @Test
    fun `a partly done day is partial in every mode`() {
        TrackingMode.entries.forEach { assertEquals(DayOutcome.PARTIAL, outcome(it, DayReport.PARTIAL)) }
    }

    @Test
    fun `today without a report, the future, rest days, pauses and days before the start are not counted`() {
        TrackingMode.entries.forEach { mode ->
            assertEquals(DayOutcome.PENDING, outcome(mode, null, day = today))
            assertEquals(DayOutcome.NOT_YET, outcome(mode, null, day = today.plusDays(1)))
            assertEquals(DayOutcome.REST, outcome(mode, null, studyDay = false))
            assertEquals(DayOutcome.PAUSED, outcome(mode, null, paused = true))
            assertEquals(DayOutcome.NOT_YET, outcome(mode, null, started = false))
        }
        assertTrue(listOf(DayOutcome.PENDING, DayOutcome.NOT_YET, DayOutcome.REST, DayOutcome.PAUSED).none { it.counted })
    }

    @Test
    fun `the same reports are read by each mode, so switching mode loses none`() {
        val reports = listOf(DayReport.DONE, null, DayReport.NOT_DONE, DayReport.PARTIAL)
        val kept = reports.map { outcome(TrackingMode.FULL, it) }
        // The reported days read alike under every mode; only the days without a report change
        reports.forEachIndexed { at, report ->
            if (report != null) TrackingMode.entries.forEach { assertEquals(kept[at], outcome(it, report)) }
        }
    }

    @Test
    fun `statistics count each kind, the share of the goal kept, and the streaks`() {
        val outcomes =
            listOf(
                DayOutcome.DONE,
                DayOutcome.DONE,
                DayOutcome.REST,
                DayOutcome.DONE,
                DayOutcome.MISSED,
                DayOutcome.PAUSED,
                DayOutcome.DONE,
                DayOutcome.DONE,
                DayOutcome.PENDING,
            )
        val stats = studyStats(outcomes)
        assertEquals(5, stats.done)
        assertEquals(1, stats.missed)
        // 5 of 6 counted days
        assertEquals(83, stats.ratePercent)
        // Rest, pause and today's pending day do not end a run
        assertEquals(3, stats.bestStreak)
        assertEquals(2, stats.currentStreak)
    }

    @Test
    fun `a partly done or unreported day ends a run and a plan without counted days has no share`() {
        assertEquals(0, studyStats(listOf(DayOutcome.DONE, DayOutcome.PARTIAL)).currentStreak)
        assertEquals(0, studyStats(listOf(DayOutcome.DONE, DayOutcome.UNREPORTED)).currentStreak)
        assertEquals(1, studyStats(listOf(DayOutcome.DONE, DayOutcome.UNREPORTED)).bestStreak)
        assertNull(studyStats(listOf(DayOutcome.REST, DayOutcome.NOT_YET, DayOutcome.PENDING)).ratePercent)
        assertNull(studyStats(emptyList()).ratePercent)
    }

    @Test
    fun `a pause is a period from a day up to another left out, open while it has no end`() {
        val pause = PausePeriod(LocalDate.of(2026, 11, 10), LocalDate.of(2026, 11, 13))
        assertTrue(LocalDate.of(2026, 11, 10) in pause)
        assertTrue(LocalDate.of(2026, 11, 12) in pause)
        assertFalse(LocalDate.of(2026, 11, 13) in pause)
        assertTrue(LocalDate.of(2030, 1, 1) in PausePeriod(LocalDate.of(2026, 11, 10)))
    }

    @Test
    fun `a code the version does not know reads as the default`() {
        assertEquals(TrackingMode.POSITIVE, TrackingMode.of(99))
        assertEquals(TrackingMode.FULL, TrackingMode.of(2))
        assertNull(DayReport.of(99))
        assertEquals(DayReport.PARTIAL, DayReport.of(2))
    }

    @Test
    fun `the mode in force on a day is the last change from that day or before it`() {
        val changes =
            listOf(
                TrackingChange(today.minusDays(5), TrackingMode.FULL),
                TrackingChange(today.minusDays(1), TrackingMode.NEGATIVE),
            )
        assertEquals(TrackingMode.POSITIVE, trackingOn(TrackingMode.POSITIVE, changes, today.minusDays(6)))
        assertEquals(TrackingMode.FULL, trackingOn(TrackingMode.POSITIVE, changes, today.minusDays(5)))
        assertEquals(TrackingMode.FULL, trackingOn(TrackingMode.POSITIVE, changes, today.minusDays(2)))
        assertEquals(TrackingMode.NEGATIVE, trackingOn(TrackingMode.POSITIVE, changes, today))
        assertEquals(TrackingMode.POSITIVE, trackingOn(TrackingMode.POSITIVE, emptyList(), today))
    }

    @Test
    fun `a filter lists the days of its kind, and missing is the days not done or not reported`() {
        fun listed(filter: HistoryFilter) = DayOutcome.entries.filter { filter.matches(it) }
        assertEquals(DayOutcome.entries, listed(HistoryFilter.ALL))
        assertEquals(listOf(DayOutcome.DONE), listed(HistoryFilter.DONE))
        assertEquals(listOf(DayOutcome.PARTIAL), listed(HistoryFilter.PARTIAL))
        assertEquals(listOf(DayOutcome.MISSED), listed(HistoryFilter.NOT_DONE))
        assertEquals(listOf(DayOutcome.MISSED, DayOutcome.UNREPORTED), listed(HistoryFilter.MISSING))
    }

    @Test
    fun `a day paused alone is a pause of one day, joined to the ones it meets`() {
        val one = withDayPaused(emptyList(), today, true)
        assertEquals(listOf(PausePeriod(today, today.plusDays(1))), one)
        assertEquals(one, withDayPaused(one, today, true))
        val joined = withDayPaused(one, today.plusDays(1), true)
        assertEquals(listOf(PausePeriod(today, today.plusDays(2))), joined)
        val apart = withDayPaused(joined, today.plusDays(5), true)
        assertEquals(listOf(PausePeriod(today, today.plusDays(2)), PausePeriod(today.plusDays(5), today.plusDays(6))), apart)
        // The day between fills the gap
        val gap = withDayPaused(withDayPaused(apart, today.plusDays(3), true), today.plusDays(4), true)
        assertEquals(listOf(PausePeriod(today, today.plusDays(2)), PausePeriod(today.plusDays(3), today.plusDays(6))), gap)
    }

    @Test
    fun `a day taken out of a pause splits it, and out of an open one leaves it open after the day`() {
        val long = listOf(PausePeriod(today, today.plusDays(10)))
        assertEquals(
            listOf(PausePeriod(today, today.plusDays(3)), PausePeriod(today.plusDays(4), today.plusDays(10))),
            withDayPaused(long, today.plusDays(3), false),
        )
        assertEquals(listOf(PausePeriod(today.plusDays(1), today.plusDays(10))), withDayPaused(long, today, false))
        assertEquals(listOf(PausePeriod(today, today.plusDays(9))), withDayPaused(long, today.plusDays(9), false))
        assertEquals(emptyList(), withDayPaused(listOf(PausePeriod(today, today.plusDays(1))), today, false))
        val open = listOf(PausePeriod(today.minusDays(4), null))
        assertEquals(
            listOf(PausePeriod(today.minusDays(4), today.minusDays(2)), PausePeriod(today.minusDays(1), null)),
            withDayPaused(open, today.minusDays(2), false),
        )
        // A day that was not paused stays so
        assertEquals(long, withDayPaused(long, today.minusDays(2), false))
    }

    @Test
    fun `the days between two are taken in the list's order, whichever was chosen first`() {
        val days = (0L..5L).map { today.plusDays(it) }
        assertEquals(days.subList(1, 4), daysBetween(days, days[1], days[3]))
        assertEquals(days.subList(1, 4), daysBetween(days, days[3], days[1]))
        assertEquals(listOf(days[2]), daysBetween(days, days[2], days[2]))
        assertEquals(emptyList(), daysBetween(days, days[2], today.plusDays(9)))
    }

    @Test
    fun `a day's mark goes round done, partly, not done, from what its mode shows it as`() {
        // Where the days done are reported, a day with no report is empty: a click makes it done, then partly, then empty again
        assertEquals(DayReport.DONE, nextReport(null, TrackingMode.POSITIVE))
        assertEquals(DayReport.PARTIAL, nextReport(DayReport.DONE, TrackingMode.POSITIVE))
        assertEquals(DayReport.NOT_DONE, nextReport(DayReport.PARTIAL, TrackingMode.POSITIVE))
        assertEquals(DayReport.DONE, nextReport(DayReport.NOT_DONE, TrackingMode.POSITIVE))
        // Where the days missed are, it starts done: partly, then not done, then done again
        assertEquals(DayReport.DONE, shownReport(null, TrackingMode.NEGATIVE))
        assertEquals(DayReport.PARTIAL, nextReport(null, TrackingMode.NEGATIVE))
        assertEquals(DayReport.NOT_DONE, nextReport(DayReport.PARTIAL, TrackingMode.NEGATIVE))
        assertEquals(DayReport.DONE, nextReport(DayReport.NOT_DONE, TrackingMode.NEGATIVE))
        // All of them: it starts empty, as where the days done are
        assertEquals(DayReport.NOT_DONE, shownReport(null, TrackingMode.FULL))
        assertEquals(DayReport.DONE, nextReport(null, TrackingMode.FULL))
    }
}
