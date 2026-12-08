// Android's side of desktop's earthwidget/EarthWidgetZmanimView.kt (Zayit's, drawn with Filament), for the desktop
// files Android compiles as they are (Zayit's LuachData.kt and its test): desktop's names, given Android's own zmanim
// (data/ZmanimEngine.kt, the port of that file's).
package io.github.kdroidfilter.seforimapp.earthwidget

import io.github.kdroidfilter.seforimapp.android.data.ZmanimTimes
import java.time.LocalDate

/** A place the zmanim are reckoned at: Android's own. */
typealias EarthWidgetLocation = io.github.kdroidfilter.seforimapp.android.data.EarthWidgetLocation

/** The luach the zmanim are read from: Android's own. */
typealias ZmanimOpinion = io.github.kdroidfilter.seforimapp.android.data.ZmanimOpinion

/** The zmanim of [date] at [location], as [opinion]'s luach prints them: Android's own. */
fun computeZmanimTimes(
    date: LocalDate,
    location: EarthWidgetLocation,
    opinion: ZmanimOpinion = ZmanimOpinion.DEFAULT,
    inIsrael: Boolean = false,
): ZmanimTimes = io.github.kdroidfilter.seforimapp.android.data.computeZmanimTimes(date, location, opinion, inIsrael)
