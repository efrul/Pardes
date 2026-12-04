package io.github.kdroidfilter.seforimapp.features.settings.hints

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.Modifier
import io.github.kdroidfilter.seforimapp.core.settings.Setting
import io.github.kdroidfilter.seforimapp.core.settings.SettingsGroup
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

// Pardes (request 109 of docs/DESKTOP_STAGE3_PLAN.md: "שיוכלו לסגור הערות כמו שיש בכתיבת הארה או כאשר לא נבחרו מפרשים
// וגם לבחור שלא יציג עוד בכלל"): a hint of the app's, which its ✕ closes until the next start and "אל תציג עוד" hides
// for good, as the line under the search from anywhere hides (SearchAnywhereSettings); Settings › כללי shows them again.

/** The hints the reader can hide for good, each shown while its setting is true. */
object HintSettings : SettingsGroup("hints") {
    /** The notes pane's: a note can be written on some words of the line alone (NotesPanel). */
    val notesWordLevel by boolean(true)

    /** A book's own pages with no commentator chosen: where to choose them (BookDafView). */
    val bookDafNoCommentators by boolean(true)

    internal val hints = listOf(notesWordLevel, bookDafNoCommentators)
}

// The hints whose ✕ was clicked since the app started, by their setting's key
private val closed = mutableStateListOf<String>()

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
    if (!shown || hint.key in closed) return
    val hide = stringResource(Res.string.hint_hide)
    val close = stringResource(Res.string.hint_close)
    InlineInformationBanner(
        text = text,
        modifier = modifier,
        linkActions = { action(hide) { appSettings[hint] = false } },
        iconActions = { iconAction(AllIconsKeys.Actions.Close, close, close) { closed += hint.key } },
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
            if (show) closed.clear()
        },
    )
}
