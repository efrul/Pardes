package io.github.kdroidfilter.seforimapp.features.home.widgets.study

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import io.github.kdroidfilter.seforimapp.core.study.DayChange
import io.github.kdroidfilter.seforimapp.core.study.StudyClock
import io.github.kdroidfilter.seforimapp.core.study.SunTimes
import io.github.kdroidfilter.seforimapp.earthwidget.EarthWidgetLocation
import io.github.kdroidfilter.seforimapp.earthwidget.ZmanimOpinion
import io.github.kdroidfilter.seforimapp.earthwidget.ZmanimTimes
import io.github.kdroidfilter.seforimapp.earthwidget.computeZmanimTimes
import io.github.kdroidfilter.seforimapp.features.home.widgets.HomeWidgetsState
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.Date

// Pardes: the day of a study plan that changes at sunset or at first light. The times are the Home's zmanim (the same
// computeZmanimTimes, the user's own place and community), so that the plan's day agrees with what the zmanim widget shows.

/** The sun at the user's place: sunset and first light as the zmanim of [opinion] have them, each date's computed once. */
private class UserSun(
    private val location: EarthWidgetLocation,
    private val opinion: ZmanimOpinion,
    private val inIsrael: Boolean,
) : SunTimes {
    private val times = HashMap<LocalDate, ZmanimTimes>()

    private fun timesOf(date: LocalDate) = times.getOrPut(date) { computeZmanimTimes(date, location, opinion, inIsrael) }

    private fun Date?.local(): LocalDateTime? = this?.toInstant()?.atZone(location.timeZone.toZoneId())?.toLocalDateTime()

    override fun sunset(date: LocalDate): LocalDateTime? = timesOf(date).sunset.local()

    override fun dawn(date: LocalDate): LocalDateTime? = timesOf(date).alosHashachar.local()
}

/** The clock of a plan whose day changes as [change] says, at the user's own place; midnight's needs no sun. */
internal fun HomeWidgetsState.studyClock(change: DayChange): StudyClock =
    if (change == DayChange.MIDNIGHT) StudyClock.Midnight else StudyClock(change, UserSun(userLocation, zmanimOpinion, userInIsrael))

/** Now for a plan whose day changes as [change] says: in the user's place's time zone, but for midnight's, the system's as it was. */
internal fun HomeWidgetsState.studyNow(change: DayChange): LocalDateTime =
    if (change == DayChange.MIDNIGHT) LocalDateTime.now() else LocalDateTime.now(userLocation.timeZone.toZoneId())

/** The day it is for a plan whose day changes as [change] says. */
internal fun HomeWidgetsState.studyToday(change: DayChange): LocalDate = studyClock(change).dayAt(studyNow(change))

/**
 * A number that goes up each time the day changes for a plan that changes it at sunset or first light, to read the plans
 * again by: checked at least every minute, so that a sleeping computer finds the day changed when it wakes.
 */
@Composable
internal fun rememberStudyTick(state: HomeWidgetsState): Int {
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(state) {
        val changes = listOf(DayChange.SUNSET, DayChange.DAWN)
        val clocks = changes.associateWith { state.studyClock(it) }
        var seen = changes.map { clocks.getValue(it).dayAt(state.studyNow(it)) }
        while (true) {
            val now = state.studyNow(DayChange.SUNSET)
            val wait = clocks.values.minOf { Duration.between(now, it.nextChange(now)).toMillis() }
            delay((wait + ONE_SECOND).coerceIn(ONE_SECOND, ONE_MINUTE))
            val days = changes.map { clocks.getValue(it).dayAt(state.studyNow(it)) }
            if (days != seen) {
                seen = days
                tick++
            }
        }
    }
    return tick
}

private const val ONE_SECOND = 1_000L
private const val ONE_MINUTE = 60_000L
