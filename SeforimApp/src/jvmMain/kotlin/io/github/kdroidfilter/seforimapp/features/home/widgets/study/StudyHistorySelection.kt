package io.github.kdroidfilter.seforimapp.features.home.widgets.study

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.kdroidfilter.seforimapp.core.study.DayOutcome
import io.github.kdroidfilter.seforimapp.core.study.daysBetween
import java.time.LocalDate

// Pardes (the history's upgrade): days of a plan's history chosen as files are, a click, Shift for a range from the last one clicked,
// Ctrl (or Command) to add or let go one; what is done with them is the window's bar (StudyHistory.kt).

/** The days chosen in a plan's history; [anchor] is the last one clicked, where a range with Shift begins. */
@Stable
internal class HistorySelection {
    /** The days chosen. */
    var days by mutableStateOf(emptySet<LocalDate>())
        private set

    private var anchor: LocalDate? = null

    /** Forgets the days chosen. */
    fun clear() {
        days = emptySet()
        anchor = null
    }

    /**
     * [day] clicked among the [listed] days: with [shift], all from the last clicked to it; with [toggle], added or let go; else the
     * only one chosen (clicked again, none).
     */
    fun click(
        day: LocalDate,
        listed: List<LocalDate>,
        shift: Boolean,
        toggle: Boolean,
    ) {
        val first = anchor
        when {
            shift && first != null && first in listed -> days = daysBetween(listed, first, day).toSet()
            toggle -> {
                days = if (day in days) days - day else days + day
                anchor = day
            }
            else -> {
                days = if (days == setOf(day)) emptySet() else setOf(day)
                anchor = day
            }
        }
    }
}

/** The days of [rows] chosen that can be reported, or paused: a day of study, not a rest day or a paused one. */
internal fun reportableDays(
    rows: List<HistoryDay>,
    chosen: Set<LocalDate>,
): List<LocalDate> = rows.filter { it.day in chosen && it.outcome != DayOutcome.REST && it.outcome != DayOutcome.PAUSED }.map { it.day }

/** The days of [rows] that are paused and can be taken out of it. */
internal fun pausedDays(
    rows: List<HistoryDay>,
    chosen: Set<LocalDate>,
): List<LocalDate> = rows.filter { it.day in chosen && it.outcome == DayOutcome.PAUSED }.map { it.day }
