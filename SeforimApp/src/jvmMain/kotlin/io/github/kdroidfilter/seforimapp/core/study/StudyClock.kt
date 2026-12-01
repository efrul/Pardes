package io.github.kdroidfilter.seforimapp.core.study

import java.time.LocalDate
import java.time.LocalDateTime

// Pardes: when a study plan's day changes. A plan's day used to be the civil date, changing at midnight; a plan can ask for
// it to change at sunset, as a Jewish day does, or at first light. Plain Kotlin on java.time alone, as StudyTracking.kt
// is: the sun's times come in through [SunTimes], from the Home's zmanim.

/** When the day of a plan changes. */
enum class DayChange(
    val code: Long,
) {
    /** At midnight, as every plan's day did. */
    MIDNIGHT(0),

    /** At sunset: the day of a date begins on the evening before it, as a Jewish day does. */
    SUNSET(1),

    /** At first light (עלות השחר): the hours of the night after midnight are still the day before. */
    DAWN(2),
    ;

    companion object {
        /** The change kept as [code]: [MIDNIGHT], what a plan had before it could be chosen, for a code not known. */
        fun of(code: Long): DayChange = entries.firstOrNull { it.code == code } ?: MIDNIGHT
    }
}

/** The moments of a civil date in the user's place: sunset and first light, null where the sun does not set or the light does not come. */
interface SunTimes {
    /** Sunset on [date], in the place's local time. */
    fun sunset(date: LocalDate): LocalDateTime?

    /** First light on [date], in the place's local time. */
    fun dawn(date: LocalDate): LocalDateTime?
}

/**
 * The day of a plan as [change] reckons it, from the [sun]'s times. A day is named by its civil date: with [DayChange.SUNSET]
 * the day of a date runs from the sunset before it through its own; with [DayChange.DAWN], from its first light through the
 * next date's. Where the sun gives no time, the day changes at midnight.
 */
class StudyClock(
    val change: DayChange,
    private val sun: SunTimes,
) {
    /** The day it is at [now]: the civil date, but the next one once the sunset has passed, or the one before it until first light. */
    fun dayAt(now: LocalDateTime): LocalDate {
        val date = now.toLocalDate()
        return when (change) {
            DayChange.MIDNIGHT -> date
            DayChange.SUNSET -> if (sun.sunset(date)?.let { now >= it } == true) date.plusDays(1) else date
            DayChange.DAWN -> if (sun.dawn(date)?.let { now < it } == true) date.minusDays(1) else date
        }
    }

    /** The moment [day] begins: its midnight, the sunset before it, or its first light. */
    fun dayStart(day: LocalDate): LocalDateTime =
        when (change) {
            DayChange.MIDNIGHT -> day.atStartOfDay()
            DayChange.SUNSET -> sun.sunset(day.minusDays(1)) ?: day.atStartOfDay()
            DayChange.DAWN -> sun.dawn(day) ?: day.atStartOfDay()
        }

    /** The moment the day after the one at [now] begins: when the day shown has to be reckoned again. */
    fun nextChange(now: LocalDateTime): LocalDateTime {
        val next = dayStart(dayAt(now).plusDays(1))
        return if (next > now) next else now.toLocalDate().plusDays(1).atStartOfDay()
    }

    companion object {
        /** The clock of a plan whose day changes at midnight, which needs no sun. */
        val Midnight = StudyClock(DayChange.MIDNIGHT, NoSun)
    }
}

private object NoSun : SunTimes {
    override fun sunset(date: LocalDate): LocalDateTime? = null

    override fun dawn(date: LocalDate): LocalDateTime? = null
}
