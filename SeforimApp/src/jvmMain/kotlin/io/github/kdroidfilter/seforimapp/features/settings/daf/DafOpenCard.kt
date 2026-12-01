package io.github.kdroidfilter.seforimapp.features.settings.daf

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kdroidfilter.seforimapp.core.settings.AppSettings
import io.github.kdroidfilter.seforimapp.core.settings.SettingsGroup
import io.github.kdroidfilter.seforimapp.framework.di.LocalAppGraph
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.jewel.foundation.theme.JewelTheme
import org.jetbrains.jewel.ui.component.Text
import seforimapp.seforimapp.generated.resources.Res
import seforimapp.seforimapp.generated.resources.daf_open_always
import seforimapp.seforimapp.generated.resources.daf_open_description
import seforimapp.seforimapp.generated.resources.daf_open_label
import seforimapp.seforimapp.generated.resources.daf_open_last
import seforimapp.seforimapp.generated.resources.daf_open_never
import seforimapp.seforimapp.generated.resources.daf_open_title

/** When a book opened anew opens in its daf, in the order the card offers them. */
enum class DafOpenMode {
    /** When the daf was the view last chosen in a tab: the default. */
    LAST,

    /** Always, whatever the view last chosen. */
    ALWAYS,

    /** Never: a book opens as its text, and the daf is chosen in its tab. */
    NEVER,
}

/** Pardes: when a book opened anew opens in its daf ([DafOpenMode]); none set is [DafOpenMode.LAST]. */
object DafOpenSettings : SettingsGroup("daf_open") {
    val mode by enumOrNull<DafOpenMode>()
}

/**
 * Whether a book opened anew opens in its daf, a tractate's or a book's own pages, as [DafOpenSettings.mode] says: when the
 * daf was the view last chosen in a tab ([AppSettings.isLastViewDaf]), always, or never.
 */
fun opensInDaf(appSettings: AppSettings): Boolean =
    when (appSettings[DafOpenSettings.mode] ?: DafOpenMode.LAST) {
        DafOpenMode.LAST -> appSettings.isLastViewDaf()
        DafOpenMode.ALWAYS -> true
        DafOpenMode.NEVER -> false
    }

/** Settings › צורת הדף: whether a book opened anew opens in the daf as the view last chosen, always, or never. */
@Composable
internal fun DafOpenCard() {
    val appSettings = LocalAppGraph.current.appSettings
    val mode by appSettings.flow(DafOpenSettings.mode).collectAsState()
    val shape = RoundedCornerShape(8.dp)
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .border(1.dp, JewelTheme.globalColors.borders.normal, shape)
                .background(JewelTheme.globalColors.panelBackground)
                .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(text = stringResource(Res.string.daf_open_title), fontSize = 15.sp)
        Text(
            text = stringResource(Res.string.daf_open_description),
            fontSize = 12.sp,
            color = JewelTheme.globalColors.text.info,
        )
        StyleChoice(
            label = stringResource(Res.string.daf_open_label),
            options =
                listOf(
                    stringResource(Res.string.daf_open_last),
                    stringResource(Res.string.daf_open_always),
                    stringResource(Res.string.daf_open_never),
                ),
            selected = (mode ?: DafOpenMode.LAST).ordinal,
            onSelect = { appSettings[DafOpenSettings.mode] = DafOpenMode.entries[it] },
        )
    }
}
