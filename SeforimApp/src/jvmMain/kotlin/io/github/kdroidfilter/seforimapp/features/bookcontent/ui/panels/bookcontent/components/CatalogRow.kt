package io.github.kdroidfilter.seforimapp.features.bookcontent.ui.panels.bookcontent.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.kdroidfilter.seforimapp.catalog.CatalogPresets
import io.github.kdroidfilter.seforimapp.catalog.DropdownSpec
import io.github.kdroidfilter.seforimapp.core.presentation.components.CatalogDropdown
import io.github.kdroidfilter.seforimapp.features.bookcontent.BookContentEvent
import org.jetbrains.compose.resources.StringResource
import seforimapp.seforimapp.generated.resources.Res
import seforimapp.seforimapp.generated.resources.catalog_shortcut_bavli
import seforimapp.seforimapp.generated.resources.catalog_shortcut_mishna
import seforimapp.seforimapp.generated.resources.catalog_shortcut_mishne_torah
import seforimapp.seforimapp.generated.resources.catalog_shortcut_shulchan_aruch
import seforimapp.seforimapp.generated.resources.catalog_shortcut_tanakh
import seforimapp.seforimapp.generated.resources.catalog_shortcut_tur
import seforimapp.seforimapp.generated.resources.catalog_shortcut_yerushalmi

/** A shortcut of [CatalogRow]: its [key], saved as hidden when the Home's user hides it, its [name] and its dropdown. */
class CatalogShortcut(
    val key: String,
    val name: StringResource,
    val spec: DropdownSpec,
    val popupWidthMultiplier: Float? = null,
    val maxPopupHeight: Dp? = null,
)

/** The shortcuts of [CatalogRow], in order. */
val CATALOG_SHORTCUTS: List<CatalogShortcut> =
    listOf(
        CatalogShortcut("tanakh", Res.string.catalog_shortcut_tanakh, CatalogPresets.Dropdowns.TANAKH, popupWidthMultiplier = 1.50f),
        CatalogShortcut("mishna", Res.string.catalog_shortcut_mishna, CatalogPresets.Dropdowns.MISHNA),
        CatalogShortcut("bavli", Res.string.catalog_shortcut_bavli, CatalogPresets.Dropdowns.BAVLI, popupWidthMultiplier = 1.1f),
        CatalogShortcut(
            "yerushalmi",
            Res.string.catalog_shortcut_yerushalmi,
            CatalogPresets.Dropdowns.YERUSHALMI,
            popupWidthMultiplier = 1.1f,
        ),
        CatalogShortcut(
            "mishne_torah",
            Res.string.catalog_shortcut_mishne_torah,
            CatalogPresets.Dropdowns.MISHNE_TORAH,
            popupWidthMultiplier = 1.5f,
        ),
        CatalogShortcut("tur", Res.string.catalog_shortcut_tur, CatalogPresets.Dropdowns.TUR_QUICK_LINKS, maxPopupHeight = 130.dp),
        CatalogShortcut(
            "shulchan_aruch",
            Res.string.catalog_shortcut_shulchan_aruch,
            CatalogPresets.Dropdowns.SHULCHAN_ARUCH,
            maxPopupHeight = 130.dp,
        ),
    )

/** [hidden]: the keys (of [CATALOG_SHORTCUTS]) of the shortcuts left out. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CatalogRow(
    onEvent: (BookContentEvent) -> Unit,
    modifier: Modifier = Modifier,
    spacing: Dp = 8.dp,
    hidden: Set<String> = emptySet(),
) {
    val outerPadding = 12.dp
    Box(
        modifier =
            modifier
                .fillMaxWidth()
                // Its own clipped layer: a button's hover then repaints this row only. Unclipped, its damage
                // fell back to the home page's whole viewport, a full-window repaint per hover change.
                // The padding stays inside the clip, so the buttons' focus outlines are not cut.
                .graphicsLayer { clip = true }
                .padding(outerPadding),
        contentAlignment = Alignment.TopStart,
    ) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(spacing, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(spacing),
        ) {
            val buttonModifier = Modifier.widthIn(max = 130.dp)

            CATALOG_SHORTCUTS.filter { it.key !in hidden }.forEach { shortcut ->
                key(shortcut.key) {
                    CatalogDropdown(
                        spec = shortcut.spec,
                        onEvent = onEvent,
                        modifier = buttonModifier,
                        popupWidthMultiplier = shortcut.popupWidthMultiplier,
                        maxPopupHeight = shortcut.maxPopupHeight,
                    )
                }
            }
        }
    }
}
