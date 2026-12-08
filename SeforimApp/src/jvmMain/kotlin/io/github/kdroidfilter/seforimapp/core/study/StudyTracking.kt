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

/** What a day of a plan was, by its report and the tracking mode. */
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

    /** Whether the day counts for or against the goal. */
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
