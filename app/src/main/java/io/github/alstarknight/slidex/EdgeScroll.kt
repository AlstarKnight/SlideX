package io.github.alstarknight.slidex

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp

/** Scrolls a page's list while a card or an icon is dragged at its top or bottom edge, to what is off the screen. */
@Stable
class EdgeScroll(private val list: LazyListState) {
    private var start = 0f
    private var finger = 0f
    private var height = 0
    private var edge = 0f

    /** Goes on the list and follows the finger, without taking anything from the cards and icons. */
    val watchFinger = Modifier.pointerInput(this) {
        edge = EDGE.toPx()
        awaitPointerEventScope {
            while (true) {
                val change = awaitPointerEvent(PointerEventPass.Initial).changes.first()
                if (change.changedToDown()) start = change.position.y
                finger = change.position.y
                height = size.height
            }
        }
    }

    /**
     * Runs while something is dragged: every frame it scrolls if the finger is at an edge and [canScroll] that way, and
     * then calls [onFrame] with how many pixels the page moved up.
     */
    suspend fun whileDragging(canScroll: (down: Boolean) -> Boolean, onFrame: (scrolled: Float) -> Unit) {
        var last = withFrameNanos { it }
        while (true) {
            withFrameNanos { now ->
                // After a frame that took long the page goes no further than a finger could follow.
                val wanted = speed() * (now - last).coerceAtMost(LONGEST_FRAME) / 1_000_000_000
                last = now
                onFrame(if (wanted != 0f && canScroll(wanted > 0)) list.dispatchRawDelta(wanted) else 0f)
            }
        }
    }

    /**
     * Pixels a second: the further the finger is over an edge, the faster. It has to have moved there, so that what is
     * picked up at an edge stays where it is.
     */
    private fun speed(): Float {
        val moved = finger - start
        val over = when {
            finger < edge -> maxOf(finger - edge, moved).coerceAtMost(0f)
            finger > height - edge -> minOf(finger - (height - edge), moved).coerceAtLeast(0f)
            else -> 0f
        }
        return over * SPEED
    }

    private companion object {
        val EDGE = 72.dp
        const val SPEED = 12f
        const val LONGEST_FRAME = 50_000_000L
    }
}
