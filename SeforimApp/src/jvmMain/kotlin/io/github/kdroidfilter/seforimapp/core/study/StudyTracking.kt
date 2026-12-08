package io.github.kdroidfilter.seforimapp.core.study

import java.time.LocalDate

// Pardes: how a study plan's days are reported and counted. Plain Kotlin on java.time alone, no Compose and no DB, so the
// logic can be taken out of Pardes: the store (StudyPlanStore.kt) keeps the reports, the Home's widget shows what is
// worked out here.

/** What the user reports for a day of a plan. */
enum class DayReport(
    val code: Long,
) {
    /** The day's goal was reached. */
    DONE(1),

    /** Some of it was. */
    PARTIAL(2),

    /** None of it was. */
    NOT_DONE(3),
    ;

    companion object {
        /** The report kept as [code], null for a code this version does not know. */
        fun of(code: Long): DayReport? = entries.firstOrNull { it.code == code }
    }
}

/**
 * Which days the user reports, and so what a day without a report means. Switching from one to another loses nothing:
 * the reports kept are the same, and the days before the switch keep the reading they had ([TrackingChange]).
 */
enum class TrackingMode(
    val code: Long,
) {
    /** Only the days the goal was reached are reported; a day passed with no report was not. */
    POSITIVE(0),

    /** Only the days it was not reached are reported; a day passed with no report was. */
    NEGATIVE(1),

    /** Every day is reported; a day passed with no report is counted as neither. */
    FULL(2),
    ;

    companion object {
        /** The mode kept as [code]: [POSITIVE], what a plan had before it could be chosen, for a code not known. */
        fun of(code: Long): TrackingMode = entries.firstOrNull { it.code == code } ?: POSITIVE
    }
}

/** Where a plan stands: learning, paused by the user, or over. */
enum class PlanState { ACTIVE, PAUSED, FINISHED }

/** From [from] on, [perDay] units a part: a change of a plan's goal, kept after the goals before it, whose days stay as they were. */
data class GoalChange(
    val from: LocalDate,
    val perDay: Int,
)

/** From [from] on, the days of a plan are reported as [mode]: a change of the tracking, kept after the modes before it. */
data class TrackingChange(
    val from: LocalDate,
    val mode: TrackingMode,
)

/** The mode in force on [day]: the last of [changes] from that day or before it, else [start], the one the plan began with. */
fun trackingOn(
    start: TrackingMode,
    changes: List<TrackingChange>,
    day: LocalDate,
): TrackingMode = changes.filter { it.from <= day }.maxByOrNull { it.from }?.mode ?: start

/** Days a plan was paused, from [from] up to [until] left out; while [until] is null, it still is. */
data class PausePeriod(
    val from: LocalDate,
    val until: LocalDate? = null,
) {
    /** Whether [day] is within the pause. */
    operator fun contains(day: LocalDate): Boolean = day >= from && (until == null || day < until)
}

/**
 * [pauses] with [day] paused or, with [paused] false, taken out of its pause: a day inside a longer pause splits it in two,
 * a day outside any makes a pause of that one day; the periods that meet are joined, so there are no two of a day.
 */
fun withDayPaused(
    pauses: List<PausePeriod>,
    day: LocalDate,
    paused: Boolean,
): List<PausePeriod> {
    val next = day.plusDays(1)
    val changed =
        if (paused) {
            if (pauses.any { day in it }) pauses else pauses + PausePeriod(day, next)
        } else {
            pauses.flatMap { period ->
                if (day !in period) {
                    listOf(period)
                } else {
                    listOfNotNull(
                        PausePeriod(period.from, day).takeIf { day > period.from },
                        PausePeriod(next, period.until).takeIf { period.until == null || next < period.until },
                    )
                }
            }
        }
    return joined(changed)
}

// The periods in order, those that overlap or meet made one; one with no end swallows what follows it
private fun joined(pauses: List<PausePeriod>): List<PausePeriod> {
    val joined = ArrayList<PausePeriod>()
    pauses.sortedBy { it.from }.forEach { period ->
        val last = joined.lastOrNull()
        when {
            last == null || last.until != null && period.from > last.until -> joined += period
            last.until == null || period.until == null -> joined[joined.lastIndex] = PausePeriod(last.from, null)
            else -> joined[joined.lastIndex] = PausePeriod(last.from, maxOf(last.until, period.until))
        }
    }
    return joined
}

/** The days of [days], in its order, from [first] through [last], whichever comes first; empty when either is not in it. */
fun daysBetween(
    days: List<LocalDate>,
    first: LocalDate,
    last: LocalDate,
): List<LocalDate> {
    val from = days.indexOf(first)
    val to = days.indexOf(last)
    if (from < 0 || to < 0) return emptyList()
    return days.subList(minOf(from, to), maxOf(from, to) + 1)
}

/** What a day of a plan was, for the history and the statistics. */
enum class DayOutcome {
    /** The goal was reached. */
    DONE,

    /** Some of it was. */
    PARTIAL,

    /** It was not. */
    MISSED,

    /** A day of [TrackingMode.FULL] passed with no report. */
    UNREPORTED,

    /** Today, with no report yet: not counted either way. */
    PENDING,

    /** Not a day of study: a weekday the plan skips, Yom Tov, or a day after the plan's end. */
    REST,

    /** A day the plan was paused. */
    PAUSED,

    /** Before the plan's first day, or in the future. */
    NOT_YET,
    ;

    /** Whether the day counts in the statistics, for or against the goal. */
    val counted: Boolean get() = this == DONE || this == PARTIAL || this == MISSED || this == UNREPORTED
}

/**
 * What [day] was, seen on [today]: by the [report] the user made for it or, with none, by [mode]. A day that is not a
 * day of study ([studyDay]), a [paused] one, one before the plan [started] and the future are not counted; neither is
 * today without a report, which may still come.
 */
fun dayOutcome(
    day: LocalDate,
    today: LocalDate,
    mode: TrackingMode,
    report: DayReport?,
    studyDay: Boolean,
    paused: Boolean,
    started: Boolean,
): DayOutcome =
    when {
        !started || day > today -> DayOutcome.NOT_YET
        paused -> DayOutcome.PAUSED
        !studyDay -> DayOutcome.REST
        report == DayReport.DONE -> DayOutcome.DONE
        report == DayReport.PARTIAL -> DayOutcome.PARTIAL
        report == DayReport.NOT_DONE -> DayOutcome.MISSED
        day == today -> DayOutcome.PENDING
        mode == TrackingMode.NEGATIVE -> DayOutcome.DONE
        mode == TrackingMode.POSITIVE -> DayOutcome.MISSED
        else -> DayOutcome.UNREPORTED
    }

/** What a day with no report shows as: done where only the days missed are reported, not done where the days done are, or all. */
fun defaultReport(mode: TrackingMode): DayReport = if (mode == TrackingMode.NEGATIVE) DayReport.DONE else DayReport.NOT_DONE

/** What a day shows as: what was reported, else what [mode] reads a day with no report as. */
fun shownReport(
    report: DayReport?,
    mode: TrackingMode,
): DayReport = report ?: defaultReport(mode)

/**
 * The report a click on a day's mark makes, going round: done, then partly done, then not done, then done again; a day with no
 * report starts from what its [mode] shows it as (done for the days missed alone, else not done), so a day shown done goes to
 * partly, to not done and back, and one shown not done goes to done, to partly and back.
 */
fun nextReport(
    report: DayReport?,
    mode: TrackingMode,
): DayReport =
    when (shownReport(report, mode)) {
        DayReport.DONE -> DayReport.PARTIAL
        DayReport.PARTIAL -> DayReport.NOT_DONE
        DayReport.NOT_DONE -> DayReport.DONE
    }

/** Which days of a plan's history are listed: all of them, or those of one kind. */
enum class HistoryFilter {
    /** Every day the plan counted or paused. */
    ALL,

    /** The days the goal was reached. */
    DONE,

    /** The days some of it was. */
    PARTIAL,

    /** The days it was not. */
    NOT_DONE,

    /** What is missing: the days it was not reached and the days of [TrackingMode.FULL] that were never reported. */
    MISSING,
    ;

    /** Whether a day that was [outcome] is listed. */
    fun matches(outcome: DayOutcome): Boolean =
        when (this) {
            ALL -> true
            DONE -> outcome == DayOutcome.DONE
            PARTIAL -> outcome == DayOutcome.PARTIAL
            NOT_DONE -> outcome == DayOutcome.MISSED
            MISSING -> outcome == DayOutcome.MISSED || outcome == DayOutcome.UNREPORTED
        }
}

/** What the days of a plan add up to: each kind of day, the share of the goal kept, and the runs of days it was reached. */
data class StudyStats(
    val done: Int = 0,
    val partial: Int = 0,
    val missed: Int = 0,
    val unreported: Int = 0,
    val currentStreak: Int = 0,
    val bestStreak: Int = 0,
) {
    /** The share of the reported days the goal was reached on, 0 to 100; null while there is none. */
    val ratePercent: Int?
        get() = (done + partial + missed).takeIf { it > 0 }?.let { (done * 100.0 / it).toInt() }
}

/**
 * The statistics of [outcomes], the days of a plan in order, the latest last. A run of days reached goes on over days
 * that were not days of study, paused ones and today's, which has no report yet; a day partly done, missed or unreported
 * ends it.
 */
fun studyStats(outcomes: List<DayOutcome>): StudyStats {
    var run = 0
    var best = 0
    outcomes.forEach { outcome ->
        when (outcome) {
            DayOutcome.DONE -> best = maxOf(best, ++run)
            DayOutcome.PARTIAL, DayOutcome.MISSED, DayOutcome.UNREPORTED -> run = 0
            else -> Unit
        }
    }
    return StudyStats(
        done = outcomes.count { it == DayOutcome.DONE },
        partial = outcomes.count { it == DayOutcome.PARTIAL },
        missed = outcomes.count { it == DayOutcome.MISSED },
        unreported = outcomes.count { it == DayOutcome.UNREPORTED },
        currentStreak = run,
        bestStreak = best,
    )
}
