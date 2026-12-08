package io.github.kdroidfilter.seforimapp.features.settings.display

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import io.github.kdroidfilter.seforimapp.features.home.widgets.LogoWidget
import io.github.kdroidfilter.seforimapp.features.home.widgets.decodeHomeLayout
import io.github.kdroidfilter.seforimapp.features.home.widgets.showHomeLogo
import io.github.kdroidfilter.seforimapp.features.settings.ui.SettingCard
import io.github.kdroidfilter.seforimapp.framework.di.LocalAppGraph
import seforimapp.seforimapp.generated.resources.Res
import seforimapp.seforimapp.generated.resources.settings_show_home_logo
import seforimapp.seforimapp.generated.resources.settings_show_home_logo_description

// Pardes (request 67 of docs/DESKTOP_STAGE3_PLAN.md): "אפשרות בהגדרות תצוגה להסתיר את הכיתוב הגדול של פרדס בדף הבית".

/** Settings › תצוגה: the Home's big name shown or hidden, after the wallpaper's card, its sibling. */
@Composable
internal fun HomeLogoCard() {
    val appSettings = LocalAppGraph.current.appSettings
    val layoutRaw by appSettings.homeWidgetsLayoutFlow.collectAsState()
    val logoSetting by appSettings.flow(HomeLogoSettings.shown).collectAsState()
    // On while the Home's layout holds the name: removed from the page itself, it is off here too
    val shown = remember(layoutRaw, logoSetting) { decodeHomeLayout(layoutRaw, logoSetting).any { it.widget.id == LogoWidget.id } }
    SettingCard(
        title = Res.string.settings_show_home_logo,
        description = Res.string.settings_show_home_logo_description,
        checked = shown,
        onCheckedChange = { appSettings.showHomeLogo(it) },
    )
}
