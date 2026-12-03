// Android's side of desktop's features/home/widgets/luach/ShnayimMikraWidget.kt (Zayit's), for the desktop files
// Android compiles as they are (Zayit's LuachData.kt, which reads the week's parsha from it): desktop's name, given
// Android's own week of Shnayim Mikra (data/ShnayimMikra.kt, the port of that file's data).
package io.github.kdroidfilter.seforimapp.features.home.widgets.luach

import io.github.kdroidfilter.seforimapp.android.data.MikraWeek
import java.time.LocalDate

/** The parsha to read by the coming Shabbat, in Israel or abroad: Android's own. */
internal fun mikraWeek(
    date: LocalDate,
    inIsrael: Boolean,
): MikraWeek = io.github.kdroidfilter.seforimapp.android.data.mikraWeek(date, inIsrael)
