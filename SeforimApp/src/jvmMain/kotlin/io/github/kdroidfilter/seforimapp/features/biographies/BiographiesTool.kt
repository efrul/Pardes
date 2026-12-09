package io.github.kdroidfilter.seforimapp.features.biographies

import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kdroidfilter.seforimapp.features.home.widgets.CellSpan
import io.github.kdroidfilter.seforimapp.features.home.widgets.HomeWidget
import io.github.kdroidfilter.seforimapp.features.home.widgets.HomeWidgetsState
import io.github.kdroidfilter.seforimapp.features.home.widgets.HoverBox
import io.github.kdroidfilter.seforimapp.features.home.widgets.PanelCard
import io.github.kdroidfilter.seforimapp.features.home.widgets.WIDGET_LOADING_TAG
import io.github.kdroidfilter.seforimapp.features.home.widgets.rememberAccentColor
import io.github.kdroidfilter.seforimapp.features.sefaria.ChipFlow
import io.github.kdroidfilter.seforimapp.features.sefaria.SefariaChip
import io.github.kdroidfilter.seforimapp.features.sefaria.SefariaHint
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.jewel.foundation.theme.JewelTheme
import org.jetbrains.jewel.ui.component.CircularProgressIndicator
import org.jetbrains.jewel.ui.component.Icon
import org.jetbrains.jewel.ui.component.Text
import org.jetbrains.jewel.ui.component.TextField
import org.jetbrains.jewel.ui.icons.AllIconsKeys
import seforimapp.seforimapp.generated.resources.Res
import seforimapp.seforimapp.generated.resources.biographies_all
import seforimapp.seforimapp.generated.resources.biographies_credit
import seforimapp.seforimapp.generated.resources.biographies_none_found
import seforimapp.seforimapp.generated.resources.biographies_search_hint
import seforimapp.seforimapp.generated.resources.home_widget_name_biographies

/**
 * Pardes (the user's request of 2026-12-09): abaye's biographies of the sages (Biographies.kt), from the Tanakh's to our
 * time's: an index of them by era, in their order, or found by name, and a sage's card (BiographyCard.kt), where each
 * place it is mentioned opens in the reader, each teacher, student or relative with a card of its own opens it, and each
 * of its works the library has opens its book. A Home card and a tool window, as Sefaria's persons' (SagesTool); his
 * credit on both, as his licence asks.
 */
internal object BiographiesTool : HomeWidget {
    override val id = "biographies"
    override val title = Res.string.home_widget_name_biographies
    override val defaultSpan = CellSpan(6, 5)
    override val minSpan = CellSpan(4, 4)
    override val maxSpan = CellSpan(10, 10)
    override val toolWindowSize = DpSize(560.dp, 720.dp)
    override val toolWindowMinSize = DpSize(400.dp, 440.dp)
    override val toolSymbol = "person.text.rectangle"

    @Composable
    override fun Content(
        state: HomeWidgetsState,
        modifier: Modifier,
    ) {
        val read = rememberBiographies()
        var trail by remember { mutableStateOf(emptyList<String>()) }
        val accent = rememberAccentColor(JewelTheme.isDark)
        PanelCard(modifier) {
            // Still loading, as the other widgets' loading card: its tag is what the size test waits for
            if (read == null) return@PanelCard CircularProgressIndicator(Modifier.align(Alignment.Center).testTag(WIDGET_LOADING_TAG))
            val loaded = read.value ?: return@PanelCard BiographiesPackHint(Modifier.align(Alignment.Center))
            Column(Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val page = trail.lastOrNull()?.let(loaded.byId::get)
                when {
                    page != null ->
                        BiographyPage(
                            loaded,
                            page,
                            accent,
                            onBack = { trail = trail.dropLast(1) },
                            onPerson = { trail = trail + it },
                            onOpen = { state.openTab(it) },
                        )
                    else -> BiographiesIndex(loaded, accent) { trail = listOf(it) }
                }
            }
        }
    }
}

/** The sages of an era picked (all at first), in their order, or those whose name holds what is typed. */
@Composable
private fun ColumnScope.BiographiesIndex(
    biographies: Biographies,
    accent: Color,
    onPerson: (String) -> Unit,
) {
    val query = rememberTextFieldState()
    var era by remember { mutableStateOf<String?>(null) }
    // The title, as the widgets' (WidgetTitle), and abaye's credit at its end, on a line of its own when both don't fit
    FlowRow(
        Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(Res.string.home_widget_name_biographies), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        Text(stringResource(Res.string.biographies_credit), fontSize = 11.sp, color = JewelTheme.globalColors.text.info)
    }
    TextField(
        state = query,
        placeholder = { Text(stringResource(Res.string.biographies_search_hint)) },
        leadingIcon = { Icon(AllIconsKeys.Actions.Find, null, Modifier.padding(end = 6.dp)) },
        textStyle = TextStyle(fontSize = 14.sp),
        modifier = Modifier.fillMaxWidth(),
    )
    val typed = query.text.toString()
    if (typed.isBlank()) {
        ChipFlow {
            SefariaChip(stringResource(Res.string.biographies_all), biographies.bundle.entries.size, era == null, accent) { era = null }
            biographies.eras.forEach { (shown, cards) ->
                SefariaChip(shown.label, cards.size, era == shown.key, accent) { era = shown.key }
            }
        }
    }
    val found =
        remember(biographies, typed, era) {
            when {
                typed.isNotBlank() -> biographies.search(typed, MAX_FOUND)
                era != null ->
                    biographies.eras
                        .firstOrNull { it.first.key == era }
                        ?.second
                        .orEmpty()
                else -> biographies.bundle.entries
            }
        }
    if (found.isEmpty()) return SefariaHint(stringResource(Res.string.biographies_none_found))
    LazyColumn(Modifier.fillMaxSize()) {
        items(found, key = { it.id }) { card -> BiographyRow(card, biographies) { onPerson(card.id) } }
    }
}

// A sage of the index: its name, underlined under the pointer as a link, its era and generation, and its years
@Composable
private fun BiographyRow(
    card: Biography,
    biographies: Biographies,
    onClick: () -> Unit,
) {
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    HoverBox(onClick = onClick, modifier = Modifier.fillMaxWidth().hoverable(hover)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                Biographies.values(card.name).first,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                textDecoration = if (hovered) TextDecoration.Underline else null,
            )
            Text(
                listOfNotNull(biographies.eraLabel(card.era), card.generation, card.died?.hebrew ?: card.born?.hebrew).joinToString(" · "),
                fontSize = 11.sp,
                color = JewelTheme.globalColors.text.info,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

private const val MAX_FOUND = 300
