// Android's side of desktop's features/home/widgets/zmanim/ZmanimWidget.kt (Zayit's), for the desktop files Android
// compiles as they are (Zayit's LuachData.kt and its test): desktop's names, given Android's own times of the Shabbat
// and the festivals (data/ZmanimEngine.kt, the port of that file's).
package io.github.kdroidfilter.seforimapp.features.home.widgets.zmanim

import io.github.kdroidfilter.seforimapp.earthwidget.EarthWidgetLocation
import io.github.kdroidfilter.seforimapp.earthwidget.ZmanimOpinion
import java.time.LocalDate
import java.util.Date

/** Candle lighting on [eve], the day before a Shabbat or Yom Tov, as [opinion]'s luach prints it: Android's own. */
internal fun candleLightingTime(
    eve: LocalDate,
    location: EarthWidgetLocation,
    opinion: ZmanimOpinion,
    cityLabel: String?,
    inIsrael: Boolean,
): Date? = io.github.kdroidfilter.seforimapp.android.data.candleLightingTime(eve, location, opinion, cityLabel, inIsrael)

/** The end of the Shabbat or Yom Tov of [day], as [opinion]'s luach prints it: Android's own. */
internal fun havdalahTime(
    day: LocalDate,
    location: EarthWidgetLocation,
    opinion: ZmanimOpinion,
    inIsrael: Boolean,
    cityLabel: String? = null,
): Date? = io.github.kdroidfilter.seforimapp.android.data.havdalahTime(day, location, opinion, inIsrael, cityLabel)
