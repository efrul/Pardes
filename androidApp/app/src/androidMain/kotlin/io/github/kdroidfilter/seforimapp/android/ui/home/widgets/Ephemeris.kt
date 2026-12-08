package io.github.kdroidfilter.seforimapp.android.ui.home.widgets

import io.github.kdroidfilter.kosherkotlin.hebrewcalendar.HebrewDateFormatter
import io.github.kdroidfilter.kosherkotlin.hebrewcalendar.HebrewMonth
import io.github.kdroidfilter.kosherkotlin.hebrewcalendar.JewishCalendar
import io.github.kdroidfilter.seforimapp.android.data.toDate
import io.github.kdroidfilter.seforimapp.android.data.toKotlin
import io.github.kdroidfilter.seforimapp.earthwidget.DEG_TO_RAD
import io.github.kdroidfilter.seforimapp.earthwidget.KiddushLevanaData
import io.github.kdroidfilter.seforimapp.earthwidget.KiddushLevanaEarliestOpinion
import io.github.kdroidfilter.seforimapp.earthwidget.KiddushLevanaLatestOpinion
import io.github.kdroidfilter.seforimapp.earthwidget.ORBIT_DAY_LABEL_START_DEGREES
import io.github.kdroidfilter.seforimapp.earthwidget.computeJulianDayUtc
import io.github.kdroidfilter.seforimapp.earthwidget.computeSunEclipticLongitude
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.toJavaLocalDate
import java.time.Instant
import java.time.LocalDate
import java.util.Date
import java.util.TimeZone
import kotlin.math.cos
import kotlin.math.sin

/*
 * The astronomy of the Earth, sky and solar-system widgets that desktop keeps in its views and scenes, verbatim
 * from desktop 0.6.10 earthwidget where it is plain math: SkyScene.kt (sky directions, the star field's turn),
 * SkyAtmosphere.kt (a star's tint), EarthWidgetZmanimView.kt (the Hebrew day, the moon's age, the Kiddush Levana
 * window on the orbit) and SolarSystemWidgetView.kt (the year's events). The Sun and the Moon are desktop's own,
 * compiled as they are (SolarPositionCalculator.kt, EarthEphemeris.kt: syncDesktopEarth), as are the Kiddush Levana
 * opinions and the window's data (KiddushLevanaData.kt). Desktop draws them with Filament (3D); Android draws them
 * in 2D (EarthWidget, SkyWidget, SolarSystemWidget).
 */

/** A mean lunation (desktop LUNAR_CYCLE_MILLIS). */
internal const val LUNAR_CYCLE_MILLIS = 29.0 * 86_400_000.0 + 12.0 * 3_600_000.0 + 793.0 * 10_000.0 / 3.0

internal fun normalizeAngle360(value: Float): Float {
    val mod = value % 360f
    return if (mod < 0f) mod + 360f else mod
}

// ---- The sky's frame (SkyScene.kt): +x east, +y up, -z north --------------------------------------------------------

internal data class Direction(val x: Float, val y: Float, val z: Float)

/** Unit direction for an azimuth (from north, clockwise) and an elevation, in degrees. */
internal fun skyDirection(
    azimuthDeg: Double,
    elevationDeg: Double,
): Direction {
    val az = azimuthDeg * DEG_TO_RAD
    val el = elevationDeg * DEG_TO_RAD
    return Direction((sin(az) * cos(el)).toFloat(), sin(el).toFloat(), (-cos(az) * cos(el)).toFloat())
}

/**
 * The columns of the rotation taking equatorial coordinates (x toward RA 0h, z to the celestial pole) to the sky at
 * local sidereal time [lstRad] and latitude [latitudeDeg] (desktop equatorialToSky, as a matrix).
 */
internal fun equatorialToSky(
    lstRad: Double,
    latitudeDeg: Double,
): Array<DoubleArray> {
    val phi = latitudeDeg * DEG_TO_RAD
    // Where the equator crosses the meridian, due east, and the pole
    val meridian = doubleArrayOf(0.0, cos(phi), sin(phi))
    val east = doubleArrayOf(1.0, 0.0, 0.0)
    val pole = doubleArrayOf(0.0, sin(phi), -cos(phi))
    val c = cos(lstRad)
    val s = sin(lstRad)
    val c0 = DoubleArray(3) { c * meridian[it] - s * east[it] }
    val c1 = DoubleArray(3) { s * meridian[it] + c * east[it] }
    return arrayOf(c0, c1, pole)
}

// ---- The Hebrew day and the moon's age (EarthWidgetZmanimView.kt) -----------------------------------------------------

internal fun jewishCalendarAt(
    time: Date,
    timeZone: TimeZone,
): JewishCalendar = JewishCalendar(kotlin.time.Instant.fromEpochMilliseconds(time.time), timeZone.toKotlin())

/** Moves the Jewish calendar to the previous Hebrew month. */
internal fun goToPreviousHebrewMonth(jewishCalendar: JewishCalendar) {
    jewishCalendar.setJewishDate(jewishCalendar.jewishYear, jewishCalendar.jewishMonth, 1)
    jewishCalendar.back() // lands on the last day of the previous month
    jewishCalendar.setJewishDate(jewishCalendar.jewishYear, jewishCalendar.jewishMonth, 1)
}

/**
 * The Hebrew calendar of one local day ([startMillis] until [endMillis]): its day of the month and the month's
 * length, and the moladot an instant of it is aged from.
 */
internal class HebrewDay(
    val startMillis: Long,
    val endMillis: Long,
    val dayOfMonth: Int,
    val daysInMonth: Int,
    val firstOfMonth: LocalDate,
    private val molad: Long,
    private val previousMolad: Long,
) {
    /** As desktop computeHalakhicPhaseAngle: the age since the last molad, as an angle. */
    fun phaseAngleAt(millis: Long): Float {
        val from = if (molad > millis) previousMolad else molad
        return (((millis - from).toDouble() / LUNAR_CYCLE_MILLIS) * 360.0).toFloat() % 360f
    }

    /** The last molad at or before [millis]. */
    fun moladBefore(millis: Long): Long = if (molad > millis) previousMolad else molad
}

internal fun hebrewDayAt(
    millis: Long,
    timeZone: TimeZone,
): HebrewDay {
    val zone = timeZone.toZoneId()
    val date = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()
    val start = date.atStartOfDay(zone).toInstant().toEpochMilli()
    val end = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
    val calendar = jewishCalendarAt(Date(millis), timeZone)
    val dayOfMonth = calendar.jewishDayOfMonth
    val daysInMonth = calendar.daysInJewishMonth
    val molad = calendar.moladAsInstant.toDate().time
    val firstOfMonth = date.minusDays((dayOfMonth - 1).toLong())
    goToPreviousHebrewMonth(calendar)
    val previousMolad = calendar.moladAsInstant.toDate().time
    return HebrewDay(start, end, dayOfMonth, daysInMonth, firstOfMonth, molad, previousMolad)
}

/** Where the moon is on its orbit at [millis]: gliding from its day's label to the next one, a turn a month. */
internal fun moonOrbitDegrees(
    hebrewDay: HebrewDay,
    millis: Long,
): Float {
    val daysInMonth = hebrewDay.daysInMonth
    val dayOfMonth = hebrewDay.dayOfMonth
    return if (daysInMonth > 0 && dayOfMonth in 1..daysInMonth) {
        val stepDegrees = 360f / daysInMonth.toFloat()
        val dayFraction = (millis - hebrewDay.startMillis).toFloat() / (hebrewDay.endMillis - hebrewDay.startMillis)
        normalizeAngle360(ORBIT_DAY_LABEL_START_DEGREES + (dayOfMonth - 1 + dayFraction) * stepDegrees)
    } else {
        normalizeAngle360(hebrewDay.phaseAngleAt(millis) + ORBIT_DAY_LABEL_START_DEGREES)
    }
}

internal fun orbitDegreesForDaysSinceMolad(
    daysSinceMolad: Double,
    daysInMonth: Int,
): Float {
    if (daysInMonth <= 0) return normalizeAngle360(ORBIT_DAY_LABEL_START_DEGREES)
    val stepDegrees = 360f / daysInMonth.toFloat()
    // Align "day N after molad" with the same day label (labels are 1-based).
    return normalizeAngle360(ORBIT_DAY_LABEL_START_DEGREES + ((daysSinceMolad - 1.0) * stepDegrees).toFloat())
}

/** The Kiddush Levana window on the moon's orbit (desktop computeKiddushLevanaData). */
internal fun computeKiddushLevanaData(
    referenceTime: Date,
    timeZone: TimeZone,
    earliestOpinion: KiddushLevanaEarliestOpinion,
    latestOpinion: KiddushLevanaLatestOpinion,
): KiddushLevanaData {
    val jewishCalendar = jewishCalendarAt(referenceTime, timeZone)
    val earliestTime =
        when (earliestOpinion) {
            KiddushLevanaEarliestOpinion.DAYS_3 -> jewishCalendar.tchilasZmanKidushLevana3Days
            KiddushLevanaEarliestOpinion.DAYS_7 -> jewishCalendar.tchilasZmanKidushLevana7Days
        }.toDate()
    val latestTime =
        when (latestOpinion) {
            KiddushLevanaLatestOpinion.BETWEEN_MOLDOS -> jewishCalendar.sofZmanKidushLevanaBetweenMoldos
            KiddushLevanaLatestOpinion.DAYS_15 -> jewishCalendar.sofZmanKidushLevana15Days
        }.toDate()
    var molad = jewishCalendar.moladAsInstant.toDate()
    if (molad.time > referenceTime.time) {
        goToPreviousHebrewMonth(jewishCalendar)
        molad = jewishCalendar.moladAsInstant.toDate()
    }
    val daysInMonth = jewishCalendar.daysInJewishMonth

    fun dateToOrbitDegrees(date: Date): Float = orbitDegreesForDaysSinceMolad((date.time - molad.time) / 86_400_000.0, daysInMonth)
    return KiddushLevanaData(
        startDegrees = dateToOrbitDegrees(earliestTime),
        endDegrees = dateToOrbitDegrees(latestTime),
        isCurrentlyAllowed = referenceTime.time >= earliestTime.time && referenceTime.time <= latestTime.time,
        startTimeMillis = earliestTime.time,
        endTimeMillis = latestTime.time,
    )
}

// ---- The year's events (SolarSystemWidgetView.kt) ----------------------------------------------------------------------

internal enum class SolarEventCategory(
    val colorRgb: Int,
    val major: Boolean,
) {
    YomTov(0xFFD166, major = true),
    Rabbinic(0x7FDBFF, major = true),
    Fast(0xFF8A80, major = true),
    RoshChodesh(0xB8B8B8, major = false),
}

/** A holiday / fast / Rosh Chodesh of a Hebrew year, spanning [start]..[end] (inclusive). */
internal data class SolarEvent(
    val name: String,
    val category: SolarEventCategory,
    val start: LocalDate,
    val end: LocalDate,
    /** Always named on the orbit (the landmarks of the year); the others only when tapped. */
    val pinned: Boolean = false,
)

private val PinnedFamilies =
    setOf(
        JewishCalendar.ROSH_HASHANA,
        JewishCalendar.SUCCOS,
        JewishCalendar.CHANUKAH,
        JewishCalendar.PURIM,
        JewishCalendar.PESACH,
        JewishCalendar.SHAVUOS,
        JewishCalendar.TISHA_BEAV,
    )

/** Groups KosherKotlin's per-day indices into one event per holiday (Sukkot with its Chol HaMoed, etc.). */
private fun holidayFamily(yomTovIndex: Int): Pair<Int, SolarEventCategory>? =
    when (yomTovIndex) {
        JewishCalendar.ROSH_HASHANA -> JewishCalendar.ROSH_HASHANA to SolarEventCategory.YomTov
        JewishCalendar.YOM_KIPPUR -> JewishCalendar.YOM_KIPPUR to SolarEventCategory.YomTov
        JewishCalendar.SUCCOS, JewishCalendar.CHOL_HAMOED_SUCCOS, JewishCalendar.HOSHANA_RABBA -> JewishCalendar.SUCCOS to SolarEventCategory.YomTov
        JewishCalendar.SHEMINI_ATZERES, JewishCalendar.SIMCHAS_TORAH -> JewishCalendar.SHEMINI_ATZERES to SolarEventCategory.YomTov
        JewishCalendar.PESACH, JewishCalendar.CHOL_HAMOED_PESACH -> JewishCalendar.PESACH to SolarEventCategory.YomTov
        JewishCalendar.SHAVUOS -> JewishCalendar.SHAVUOS to SolarEventCategory.YomTov
        JewishCalendar.CHANUKAH -> JewishCalendar.CHANUKAH to SolarEventCategory.Rabbinic
        JewishCalendar.TU_BESHVAT -> JewishCalendar.TU_BESHVAT to SolarEventCategory.Rabbinic
        JewishCalendar.PURIM, JewishCalendar.SHUSHAN_PURIM -> JewishCalendar.PURIM to SolarEventCategory.Rabbinic
        JewishCalendar.LAG_BAOMER -> JewishCalendar.LAG_BAOMER to SolarEventCategory.Rabbinic
        JewishCalendar.TU_BEAV -> JewishCalendar.TU_BEAV to SolarEventCategory.Rabbinic
        JewishCalendar.FAST_OF_GEDALYAH, JewishCalendar.TENTH_OF_TEVES, JewishCalendar.FAST_OF_ESTHER,
        JewishCalendar.SEVENTEEN_OF_TAMMUZ, JewishCalendar.TISHA_BEAV,
        -> yomTovIndex to SolarEventCategory.Fast
        else -> null
    }

/** Every holiday, fast and Rosh Chodesh of Hebrew [hebrewYear] (1 Tishrei → 29 Elul), in date order. */
internal fun computeHebrewYearEvents(
    hebrewYear: Int,
    inIsrael: Boolean,
): List<SolarEvent> {
    val formatter = HebrewDateFormatter().apply { isHebrewFormat = true }
    val calendar = JewishCalendar(hebrewYear, HebrewMonth.TISHREI, 1).apply { this.inIsrael = inIsrael }
    val events = ArrayList<SolarEvent>()

    // Holidays and Rosh Chodesh are tracked apart: Rosh Chodesh Tevet falls inside Chanukah.
    class Run(
        var key: Int?,
        var event: SolarEvent? = null,
    )
    val holiday = Run(null)
    val roshChodesh = Run(null)

    fun Run.step(
        family: Pair<Int, SolarEventCategory>?,
        date: LocalDate,
        name: () -> String,
    ) {
        val current = event
        if (current != null && family?.first == key && current.end == date.minusDays(1)) {
            event = current.copy(end = date)
        } else {
            current?.let { events += it }
            key = family?.first
            event = family?.let { SolarEvent(name(), it.second, date, date, pinned = it.first in PinnedFamilies) }
        }
    }

    repeat(calendar.daysInJewishYear) {
        val date = calendar.gregorianLocalDate.toJavaLocalDate()
        val family = holidayFamily(calendar.yomTovIndex)
        holiday.step(family, date) {
            // "א׳ חנוכה" → "חנוכה": one label for the eight days
            formatter.formatYomTov(calendar).let { if (family?.first == JewishCalendar.CHANUKAH) it.substringAfter(' ') else it }
        }
        roshChodesh.step(if (calendar.isRoshChodesh) 0 to SolarEventCategory.RoshChodesh else null, date) { "" }
        // Rosh Chodesh is named after the month it opens: its last day
        if (calendar.isRoshChodesh) roshChodesh.event = roshChodesh.event?.copy(name = formatter.formatMonth(calendar))
        calendar.forward(DateTimeUnit.DAY, 1)
    }
    listOf(holiday, roshChodesh).forEach { run -> run.event?.let { events += it } }
    return events.sortedBy { it.start }
}

/** Local time used to place a date on the orbit. */
private const val EVENT_HOUR = 12

/** Heliocentric longitude of the Earth on [date] (desktop earthLongitudeOn): the Sun's, plus 180°. */
internal fun earthLongitudeOn(
    date: LocalDate,
    timeZone: TimeZone,
): Float =
    normalizeAngle360(
        computeSunEclipticLongitude(computeJulianDayUtc(Date.from(date.atTime(EVENT_HOUR, 0).atZone(timeZone.toZoneId()).toInstant()))) + 180f,
    )

/** Heliocentric longitude of the Earth at [millis]. */
internal fun earthLongitudeAt(millis: Long): Float = normalizeAngle360(computeSunEclipticLongitude(computeJulianDayUtc(Date(millis))) + 180f)

/** "B-V" colour index → star tint (desktop SkyAtmosphere.bvToRgb). */
internal fun bvToRgb(bv: Double): Int {
    val b = bv.coerceIn(-0.4, 2.0)
    val t = 4600.0 * (1.0 / (0.92 * b + 1.7) + 1.0 / (0.92 * b + 0.62))
    val k = t / 100.0
    val r = if (k <= 66) 255.0 else 329.7 * Math.pow(k - 60, -0.1332)
    val g = if (k <= 66) 99.47 * Math.log(k) - 161.12 else 288.12 * Math.pow(k - 60, -0.0755)
    val bl = if (k >= 66) 255.0 else if (k <= 19) 0.0 else 138.52 * Math.log(k - 10) - 305.04

    fun c(v: Double) = v.coerceIn(0.0, 255.0).toInt()

    // Paler than the blackbody: stars look near white to the eye, only tinted
    fun pale(v: Int) = (v + (255 - v) * 0.45).toInt()
    return (pale(c(r)) shl 16) or (pale(c(g)) shl 8) or pale(c(bl))
}
