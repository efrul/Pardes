package io.github.kdroidfilter.seforimapp.android.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kdroidfilter.seforimapp.android.ZayitApplication
import io.github.kdroidfilter.seforimapp.android.ui.components.InfoBanner
import io.github.kdroidfilter.seforimapp.android.ui.onboarding.DesktopStrings
import io.github.kdroidfilter.seforimapp.android.ui.theme.Zayit
import io.github.kdroidfilter.seforimapp.core.settings.Setting
import io.github.kdroidfilter.seforimapp.features.settings.hints.HintSettings

// Android's drawing of Pardes desktop's features/settings/hints/HintBanner.kt (request 109 of
// docs/DESKTOP_STAGE3_PLAN.md): a hint, which its ✕ closes until the app starts again and "אל תציג עוד" hides for good,
// and the card of Settings › כללי that shows them again. The hints and those closed are desktop's HintSettings.kt, which
// Android compiles as it is (syncDesktopSettings).

/** [text] in the information banner while its [hint] is shown, with its ✕ and the link that hides it for good. */
@Composable
fun HintBanner(hint: Setting<Boolean>, text: String, modifier: Modifier = Modifier) {
    val settings = (LocalContext.current.applicationContext as ZayitApplication).appSettings
    val shown by settings.flow(hint).collectAsState()
    if (!shown || hint.key in HintSettings.closed) return
    val c = Zayit.colors
    InfoBanner(modifier, markAlignment = Alignment.Top) {
        Row(verticalAlignment = Alignment.Top) {
            Text(text, color = c.text, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.weight(1f))
            Icon(
                Icons.Outlined.Close,
                contentDescription = DesktopStrings.hintClose,
                tint = c.textSecondary,
                modifier = Modifier
                    .padding(start = 8.dp)
                    .clip(RoundedCornerShape(50))
                    .clickable(role = Role.Button) { HintSettings.closed += hint.key }
                    .padding(4.dp)
                    .size(18.dp),
            )
        }
        Text(
            DesktopStrings.hintHide,
            color = c.accent,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .padding(top = 4.dp)
                .clip(RoundedCornerShape(4.dp))
                .clickable(role = Role.Button) { settings[hint] = false }
                .padding(vertical = 4.dp),
        )
    }
}

/** Settings › כללי: whether the hints show, ticked while all do; ticked again, those hidden for good show again. */
@Composable
internal fun HintsCard() {
    val settings = (LocalContext.current.applicationContext as ZayitApplication).appSettings
    val shown = HintSettings.hints.map { settings.flow(it).collectAsState().value }
    SettingCheckCard(DesktopStrings.settingsHints, DesktopStrings.settingsHintsDescription, shown.all { it }) { show ->
        HintSettings.hints.forEach { settings[it] = show }
        if (show) HintSettings.closed.clear()
    }
}
