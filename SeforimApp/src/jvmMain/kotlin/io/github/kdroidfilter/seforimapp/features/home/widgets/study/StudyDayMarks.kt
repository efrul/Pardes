package io.github.kdroidfilter.seforimapp.features.home.widgets.study

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.kdroidfilter.seforimapp.core.study.DayOutcome
import io.github.kdroidfilter.seforimapp.core.study.DayReport
import io.github.kdroidfilter.seforimapp.features.home.widgets.rememberAccentColor
import org.jetbrains.jewel.foundation.theme.JewelTheme
import org.jetbrains.jewel.ui.component.Icon
import org.jetbrains.jewel.ui.icons.AllIconsKeys

// Pardes (the history's upgrade): what a day shows as, drawn, with no words: the small square that is the card's box and the
// history's, empty, ticked or with a dash; the dots of a day's outcome; and the few icons of the history's window.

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

/**
 * A day of the history as a square coloured by its outcome: filled when done, half as strong when partly, red-edged when not
 * done, faint when never reported, grey when paused, ringed when it is today's; with [content] inside (a date, a tick).
 */
@Composable
internal fun DayDot(
    outcome: DayOutcome,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
    selected: Boolean = false,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit = {},
) {
    val accent = rememberAccentColor(JewelTheme.isDark)
    val info = JewelTheme.globalColors.text.info
    val error = JewelTheme.globalColors.text.error
    val shape = RoundedCornerShape(5.dp)
    val fill =
        when (outcome) {
            DayOutcome.DONE -> accent
            DayOutcome.PARTIAL -> accent.copy(alpha = 0.45f)
            DayOutcome.MISSED -> error.copy(alpha = 0.18f)
            DayOutcome.PAUSED -> info.copy(alpha = 0.25f)
            else -> Color.Transparent
        }
    val edge =
        when (outcome) {
            DayOutcome.MISSED -> error
            DayOutcome.PENDING -> accent
            DayOutcome.UNREPORTED -> info.copy(alpha = 0.4f)
            else -> Color.Transparent
        }
    Box(
        modifier
            .size(size)
            .clip(shape)
            .background(fill)
            .border(if (selected) 2.dp else 1.dp, if (selected) JewelTheme.globalColors.text.normal else edge, shape)
            .then(if (onClick != null) Modifier.handClickable(onClick) else Modifier),
        contentAlignment = Alignment.Center,
    ) { content() }
}

/** The views of a history. */
internal enum class HistoryView { LIST, CALENDAR, BOOKS }

/** The icon of a [HistoryView], drawn: lines for the list, a grid for the calendar, bars for the books. */
@Composable
internal fun ViewIcon(
    view: HistoryView,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier.size(16.dp)) {
        val stroke = 1.6.dp.toPx()
        when (view) {
            HistoryView.LIST ->
                listOf(0.25f, 0.5f, 0.75f).forEach {
                    val y = size.height * it
                    drawLine(tint, Offset(size.width * 0.15f, y), Offset(size.width * 0.85f, y), stroke, StrokeCap.Round)
                }
            HistoryView.CALENDAR -> {
                val cell = Size(size.width * 0.34f, size.height * 0.34f)
                listOf(0.12f, 0.54f).forEach { x ->
                    listOf(0.12f, 0.54f).forEach { y ->
                        drawRoundRect(tint, Offset(size.width * x, size.height * y), cell, CornerRadius(2.dp.toPx()))
                    }
                }
            }
            HistoryView.BOOKS ->
                listOf(0.18f, 0.43f, 0.68f).forEachIndexed { i, x ->
                    val top = size.height * (if (i == 1) 0.1f else 0.2f)
                    val bar = Size(size.width * 0.2f, size.height * 0.9f - top)
                    drawRoundRect(tint, Offset(size.width * x, top), bar, CornerRadius(1.5.dp.toPx()))
                }
        }
    }
}

/** A small cross, drawn: for what lets go of a choice or a report. */
@Composable
internal fun CrossIcon(
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier.size(14.dp)) {
        val stroke = 1.6.dp.toPx()
        val near = size.width * 0.2f
        val far = size.width * 0.8f
        drawLine(tint, Offset(near, near), Offset(far, far), stroke, StrokeCap.Round)
        drawLine(tint, Offset(far, near), Offset(near, far), stroke, StrokeCap.Round)
    }
}

/** A note, drawn: a page with two lines. */
@Composable
internal fun NoteIcon(
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier.size(14.dp)) {
        val stroke = 1.4.dp.toPx()
        val page = Size(size.width * 0.76f, size.height * 0.8f)
        drawRoundRect(tint, Offset(size.width * 0.12f, size.height * 0.1f), page, CornerRadius(2.dp.toPx()), style = Stroke(stroke))
        listOf(0.4f, 0.65f).forEach {
            val y = size.height * it
            drawLine(tint, Offset(size.width * 0.3f, y), Offset(size.width * 0.7f, y), stroke, StrokeCap.Round)
        }
    }
}

/** Clickable, with the hand over it. */
internal fun Modifier.handClickable(onClick: () -> Unit): Modifier = pointerHoverIcon(PointerIcon.Hand).clickable(onClick = onClick)
