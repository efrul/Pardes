package io.github.kdroidfilter.seforimapp.android.ui.search

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.kdroidfilter.seforimapp.android.ZayitApplication
import io.github.kdroidfilter.seforimapp.android.ui.onboarding.DesktopStrings
import io.github.kdroidfilter.seforimapp.android.ui.theme.Zayit
import io.github.kdroidfilter.seforimapp.features.search.domain.SearchMode
import io.github.kdroidfilter.seforimapp.features.search.domain.defaultSearchMode
import io.github.kdroidfilter.seforimapp.icons.MaterialSymbolsMagicButton

// Port of Pardes desktop's features/search/SearchModeSwitch.kt (2a07d54e, e3ecf7a5, cd1be955): a search by its words
// alone or by meaning too, the in-book find's own toggle of its smart find, at the search bar's end, drawn as the field's
// clear button. Desktop's tooltip shows on a long press here.

/**
 * The search by meaning turned on or off ([selected], hybrid or general) as the in-book find turns its smart find: its
 * icon, lit when on, its label the same; [onSelect] is given the mode chosen. Without the search by meaning installed
 * ([meaning]), it is off and disabled, and its label says where it is installed.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchModeSwitch(
    selected: SearchMode,
    meaning: Boolean,
    onSelect: (SearchMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = Zayit.colors
    val on = meaning && selected == SearchMode.HYBRID
    val label = if (meaning) FIND_SMART_MODE else SEARCH_MODE_HYBRID_MISSING
    TooltipBox(
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Below),
        tooltip = { PlainTooltip { Text(label) } },
        state = rememberTooltipState(),
        modifier = modifier,
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier =
                Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .toggleable(
                        value = on,
                        enabled = meaning,
                        role = Role.Switch,
                        onValueChange = { onSelect(if (it) SearchMode.HYBRID else SearchMode.GENERAL) },
                    ).semantics { contentDescription = label },
        ) {
            Icon(
                MaterialSymbolsMagicButton,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint =
                    when {
                        on -> c.accent
                        meaning -> c.textSecondary
                        else -> c.textDisabled
                    },
            )
        }
    }
}

/**
 * The mode the next searches take (desktop NextSearchModeSwitch, Android's AppPrefs.searchModeLast), chosen before a
 * search: the home page's bar. Whether the search by meaning is installed is read once off the UI thread.
 */
@Composable
fun NextSearchModeSwitch(modifier: Modifier = Modifier) {
    val app = LocalContext.current.applicationContext as ZayitApplication
    val last by app.prefs.searchModeLast.collectAsState()
    val meaning by produceState(false) { value = app.search.meaningInstalled() }
    SearchModeSwitch(
        selected = last ?: app.prefs.defaultSearchMode(meaning),
        meaning = meaning,
        onSelect = app.prefs::setSearchModeLast,
        modifier = modifier,
    )
}

// Desktop's strings (find_smart_mode, search_mode_hybrid_missing)
private const val FIND_SMART_MODE = DesktopStrings.findSmartMode
private const val SEARCH_MODE_HYBRID_MISSING = DesktopStrings.searchModeHybridMissing
