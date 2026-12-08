package io.github.kdroidfilter.seforimapp.features.bookcontent.daf

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import kotlinx.coroutines.withTimeoutOrNull

// Pardes: a finger's gestures on an amud (DafPage), first Pardes for Android's, on a touch screen everywhere: a drag
// scrolls the page as any list's, and its words are selected after a long press on them, the drag after it going on
// down their column; a tap is a click, and two taps select a word, three its line, as two and three clicks do. A second
// finger leaves the gesture to the page's pinch.

/** How a finger's press on an amud ends. */
internal enum class TouchGesture { TAP, LONG_PRESS, OTHER }

/**
 * A finger's press ([down]): a tap, lifted before the long press's time without moving; a long press, held that long
 * in place (felt by [haptic]); else a drag or a second finger, left to the page, which scrolls or zooms. Nothing is
 * consumed, so that the page scrolls as soon as the finger moves.
 */
internal suspend fun AwaitPointerEventScope.touchGesture(
    down: PointerInputChange,
    haptic: HapticFeedback,
): TouchGesture {
    val ended =
        withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
            var ended: TouchGesture? = null
            while (ended == null) {
                val event = awaitPointerEvent(PointerEventPass.Main)
                val moved = event.changes.firstOrNull { it.id == down.id }
                ended =
                    when {
                        moved == null || event.changes.count { it.pressed } > 1 -> TouchGesture.OTHER
                        !moved.pressed -> TouchGesture.TAP
                        moved.isConsumed -> TouchGesture.OTHER
                        (moved.position - down.position).getDistance() > viewConfiguration.touchSlop -> TouchGesture.OTHER
                        else -> null
                    }
            }
            ended
        }
    if (ended != null) return ended
    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
    return TouchGesture.LONG_PRESS
}

/** The finger of [down] followed until it is lifted, each move given to [onMove] and kept from the page. */
internal suspend fun AwaitPointerEventScope.followDrag(
    down: PointerInputChange,
    onMove: (Offset) -> Unit,
) {
    while (true) {
        val event = awaitPointerEvent(PointerEventPass.Main)
        val moved = event.changes.firstOrNull { it.id == down.id } ?: return
        if (!moved.pressed) return
        onMove(moved.position)
        moved.consume()
    }
}
