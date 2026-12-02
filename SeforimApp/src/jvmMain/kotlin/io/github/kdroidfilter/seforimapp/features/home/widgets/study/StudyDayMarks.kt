package io.github.kdroidfilter.seforimapp.features.home.widgets.study

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.kdroidfilter.seforimapp.core.study.DayReport
import io.github.kdroidfilter.seforimapp.features.home.widgets.rememberAccentColor
import org.jetbrains.jewel.foundation.theme.JewelTheme
import org.jetbrains.jewel.ui.component.Icon
import org.jetbrains.jewel.ui.icons.AllIconsKeys

// Pardes: what a day shows as, drawn, with no words: the small square that is the card's box, empty, ticked or with a dash.

/**
 * A day's mark, the card's box as it was but going round: ticked (done), a dash (partly), empty (not done); a click goes to the
 * next ([nextReport]). No more room than the box it replaces.
 */
@Composable
internal fun DayMark(
    state: DayReport,
    modifier: Modifier = Modifier,
    size: Dp = 18.dp,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
) {
    val accent = rememberAccentColor(JewelTheme.isDark)
    val shape = RoundedCornerShape(4.dp)
    val line = if (state == DayReport.NOT_DONE) JewelTheme.globalColors.borders.normal else accent
    Box(
        modifier
            .size(size)
            .clip(shape)
            .background(if (state == DayReport.DONE) accent else Color.Transparent)
            .border(1.5.dp, line, shape)
            .then(if (onClick != null && enabled) Modifier.handClickable(onClick) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        when (state) {
            DayReport.DONE -> Icon(AllIconsKeys.Actions.Checked, null, tint = Color.White, modifier = Modifier.size(size * 0.7f))
            DayReport.PARTIAL -> Box(Modifier.size(size * 0.45f, 2.dp).background(accent))
            DayReport.NOT_DONE -> Unit
        }
    }
}

/** Clickable, with the hand over it. */
internal fun Modifier.handClickable(onClick: () -> Unit): Modifier = pointerHoverIcon(PointerIcon.Hand).clickable(onClick = onClick)
