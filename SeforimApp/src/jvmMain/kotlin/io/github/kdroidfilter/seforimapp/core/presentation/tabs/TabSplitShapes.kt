package io.github.kdroidfilter.seforimapp.core.presentation.tabs

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.shape.AbsoluteRoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

// Pardes (request 59 of docs/DESKTOP_STAGE3_PLAN.md): the shapes of a window's two tabs side by side, its halves'
// widths and the two joined in the strip, which Pardes for Android draws too (TabSplitView.kt lays them out here).

/** The left half's width of a window [width] pixels wide with a grip [grip] pixels wide between, its share [ratio]. */
internal fun leftWidth(
    width: Int,
    grip: Int,
    ratio: Float,
): Int = ((width - grip).coerceAtLeast(0) * ratio).roundToInt()

/** The tab's shape in the strip: rounded but on its joint's edge, where it meets its partner. */
internal fun splitShape(
    joint: SplitJoint?,
    radius: Dp,
): Shape =
    when (joint) {
        null -> AbsoluteRoundedCornerShape(radius)
        SplitJoint.LEFT -> AbsoluteRoundedCornerShape(topLeft = 0.dp, topRight = radius, bottomRight = radius, bottomLeft = 0.dp)
        SplitJoint.RIGHT -> AbsoluteRoundedCornerShape(topLeft = radius, topRight = 0.dp, bottomRight = 0.dp, bottomLeft = radius)
    }

/** The tab's padding in the strip ([horizontal] and [vertical]): none on its joint's edge, to meet its partner. */
internal fun Modifier.splitPadding(
    joint: SplitJoint?,
    horizontal: Dp,
    vertical: Dp,
): Modifier =
    absolutePadding(
        left = if (joint == SplitJoint.LEFT) 0.dp else horizontal,
        right = if (joint == SplitJoint.RIGHT) 0.dp else horizontal,
        top = vertical,
        bottom = vertical,
    )

/** A tab of a split in the strip: its [background], tinted a little ([accent]) when it is none, and its outline. */
internal fun Modifier.splitFrame(
    joint: SplitJoint?,
    background: Color,
    accent: Color,
    shape: Shape,
): Modifier =
    if (joint == null) {
        background(background)
    } else {
        background(if (background.alpha == 0f) accent.copy(alpha = SPLIT_TINT) else background)
            .border(1.dp, accent.copy(alpha = SPLIT_OUTLINE), shape)
    }

/** The edge a tab of a split is joined to its partner on, in the strip. */
internal enum class SplitJoint { LEFT, RIGHT }

// A split's tab in the strip: the tint of one not selected, and the outline's
private const val SPLIT_TINT = 0.08f
private const val SPLIT_OUTLINE = 0.45f
