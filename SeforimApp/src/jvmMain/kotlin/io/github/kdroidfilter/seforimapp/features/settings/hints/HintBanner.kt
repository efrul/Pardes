package io.github.kdroidfilter.seforimapp.features.settings.hints

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import io.github.kdroidfilter.seforimapp.core.settings.Setting
import io.github.kdroidfilter.seforimapp.features.settings.ui.SettingCard
import io.github.kdroidfilter.seforimapp.framework.di.LocalAppGraph
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.jewel.ui.component.InlineInformationBanner
import org.jetbrains.jewel.ui.icons.AllIconsKeys
import seforimapp.seforimapp.generated.resources.Res
import seforimapp.seforimapp.generated.resources.hint_close
import seforimapp.seforimapp.generated.resources.hint_hide
import seforimapp.seforimapp.generated.resources.settings_hints
import seforimapp.seforimapp.generated.resources.settings_hints_description

// Pardes (request 109 of docs/DESKTOP_STAGE3_PLAN.md): the banner of a hint (HintSettings.kt) and their card in
// Settings › כללי, in Jewel.

/**
 * [text] in Jewel's information banner while its [hint] is shown, with the ✕ that closes it until the app starts again
 * and the link that hides it for good.
 */
@Composable
fun HintBanner(
    hint: Setting<Boolean>,
    text: String,
    modifier: Modifier = Modifier,
) {
    val appSettings = LocalAppGraph.current.appSettings
    val shown by appSettings.flow(hint).collectAsState()
    if (!shown || hint.key in HintSettings.closed) return
    val hide = stringResource(Res.string.hint_hide)
    val close = stringResource(Res.string.hint_close)
    InlineInformationBanner(
        text = text,
        modifier = modifier,
        linkActions = { action(hide) { appSettings[hint] = false } },
        iconActions = { iconAction(AllIconsKeys.Actions.Close, close, close) { HintSettings.closed += hint.key } },
    )
}

/** Settings › כללי: whether the hints show, ticked while all do; ticked again, those hidden for good show again. */
@Composable
internal fun HintsCard() {
    val appSettings = LocalAppGraph.current.appSettings
    val shown = HintSettings.hints.map { appSettings.flow(it).collectAsState().value }
    SettingCard(
        title = Res.string.settings_hints,
        description = Res.string.settings_hints_description,
        checked = shown.all { it },
        onCheckedChange = { show ->
            HintSettings.hints.forEach { appSettings[it] = show }
            if (show) HintSettings.closed.clear()
        },
    )
}
