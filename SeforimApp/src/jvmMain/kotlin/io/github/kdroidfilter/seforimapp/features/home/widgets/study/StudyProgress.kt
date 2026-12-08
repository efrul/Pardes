package io.github.kdroidfilter.seforimapp.features.home.widgets.study

import io.github.kdroidfilter.seforimapp.core.study.DayOutcome
import io.github.kdroidfilter.seforimapp.core.study.DayReport
import io.github.kdroidfilter.seforimapp.core.study.StudyPlan
import io.github.kdroidfilter.seforimapp.core.study.StudyStats
import io.github.kdroidfilter.seforimapp.core.study.dayOutcome
import io.github.kdroidfilter.seforimapp.core.study.studyStats
import java.time.LocalDate
import java.time.LocalDateTime

// Pardes (the daily portion's upgrade): what a plan's days were, for the history and the statistics. The day's part is
// still reckoned from the date; what was reported for it is the store's.

/** A day of a plan as the history shows it: its [calendar] day, what the user [reported], and what it [outcome] was. */
internal data class HistoryDay(
    val calendar: CalendarDay,
    val report: DayReport?,
    val outcome: DayOutcome,
) {
    val day: LocalDate get() = calendar.day
}

/** How far a book of a plan has come: [done] of its [total] units, counted in the range the plan studies. */
internal data class BookProgress(
    val bookId: Long,
    val done: Int,
    val total: Int,
)

/**
 * The books of [units] (the plan's range) in the order they come, each with how many of its units were done when [unitsDone]
 * units were, counted from [startIndex] and, for a plan that starts again, round the range.
 */
internal fun bookProgress(
    units: List<StudyUnit>,
    startIndex: Int,
    unitsDone: Long,
    restart: Boolean,
): List<BookProgress> {
    if (units.isEmpty()) return emptyList()
    val room = if (restart) units.size else units.size - startIndex
    val count = unitsDone.coerceIn(0L, room.toLong()).toInt()
    val done = (0 until count).map { units[(startIndex + it) % units.size].bookId }.groupingBy { it }.eachCount()
    return units.map { it.bookId }.distinct().map { id -> BookProgress(id, done[id] ?: 0, units.count { it.bookId == id }) }
}

/**
 * Every day of [plan] from its first through [now]'s, in order, each with its outcome: by what was reported, else by the
 * plan's tracking mode on that day ([StudyPlan.trackingOn]: a later change of the mode leaves the days before it as they
 * were; [dayOutcome]). With [reports] by day, and [count] units from [startIndex] studied (as [dayPartFrom] takes them),
 * a day after the content's end, when the plan does not start again, is not a day of study. Days past the first are not
 * counted before the plan's start minute is reached. [today] is the day it is for the plan, the civil date of [now] unless the
 * plan's day changes at sunset or first light.
 */
internal fun historyOf(
    plan: StudyPlan,
    calendar: PlanCalendar,
    reports: Map<LocalDate, DayReport>,
    now: LocalDateTime,
    count: Int,
    startIndex: Int,
    today: LocalDate = now.toLocalDate(),
): List<HistoryDay> {
    val period = plan.periodDays
    return calendar.days(today).map { row ->
        val part = dayPartFrom(startIndex, count, row.goal, plan.restart, row.unitsBefore, row.partsBefore + 1, studyDay = true)
        val hasPart = row.studyDay && part is DayPart.Part
        val started = row.day < today || row.day != plan.firstDay || calendar.startedBy(now)
        // A part of several days is reported on its first day, and counts once, on the first day the plan has in it
        val slot = periodStart(plan.firstDay, row.day, period)
        val report = reports[slot]
        val outcome =
            when {
                period <= 1 -> dayOutcome(row.day, today, plan.trackingOn(row.day), report, hasPart, row.paused, started)
                row.day != maxOf(slot, plan.firstDay) -> if (row.paused) DayOutcome.PAUSED else DayOutcome.REST
                // Its period still running, it may yet be reported
                report == null && !row.paused && hasPart && slot.plusDays(period.toLong()) > today -> DayOutcome.PENDING
                else -> dayOutcome(row.day, row.day.plusDays(1), plan.trackingOn(row.day), report, hasPart, row.paused, started)
            }
        HistoryDay(row, report, outcome)
    }
}

/** The statistics of [history]: the days by outcome, the share of the goal kept, the streaks. */
internal fun statsOf(history: List<HistoryDay>): StudyStats = studyStats(history.map { it.outcome })
