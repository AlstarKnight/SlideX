package io.github.alstarknight.slidex

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.unit.dp
import kotlin.math.abs

/**
 * Follows the finger while a card or an icon is dragged: at the top or bottom edge of a page it scrolls the page's
 * list to what is off the screen, and it tells when the finger waits at a side.
 */
@Stable
class EdgeScroll(
    private val pager: PagerState,
    /** How much is covered at the bottom of the pages, in pixels. */
    private val covered: () -> Float,
) {
    private val lists = mutableMapOf<Int, LazyListState>()
    private var pages: LayoutCoordinates? = null
    private var width = 0
    private var listTop = 0f
    private var listHeight = 0
    private var edge = 0f
    private var side = 0f
    private var upright = 0f
    private var dragging = false
    private var start = Offset.Zero

    /** Where the finger last went up or down, or had a page turned. */
    private var from = Offset.Zero

    /** The farthest it has been from a side since then. */
    private var farthest = 0f

    /** Whether it is still where it had a page turned. */
    private var staying = false

    /** The finger that is followed. */
    var pointer: PointerId? = null
        private set

    /** Where it is on the pages. */
    var finger by mutableStateOf(Offset.Zero)
        private set

    /** The list of the page at [index]. */
    fun list(index: Int): LazyListState = lists.getOrPut(index) { LazyListState() }

    /** Goes on what holds the pages and follows the finger, without taking anything from the cards and icons. */
    val watchFinger = Modifier
        .onPlaced {
            pages = it
            width = it.size.width
        }
        .pointerInput(this) {
            edge = EDGE.toPx()
            side = SIDE.toPx()
            upright = UPRIGHT.toPx()
            awaitPointerEventScope {
                while (true) {
                    val changes = awaitPointerEvent(PointerEventPass.Initial).changes
                    // The hand may already rest on the screen, and it may touch it while a finger drags something.
                    val down = changes.lastOrNull { it.changedToDown() }?.takeUnless { dragging }
                    if (down != null) {
                        pointer = down.id
                        start = down.position
                    }
                    finger = changes.firstOrNull { it.id == pointer }?.position ?: continue
                    val moved = finger - from
                    if (down != null || abs(moved.y) > maxOf(upright, 2 * abs(moved.x))) {
                        from = finger
                        farthest = 0f
                        staying = false
                    }
                    farthest = maxOf(farthest, toSide())
                }
            }
        }

    /** Goes on every page's list; they are all in the same place. */
    val watchList = Modifier.onPlaced {
        listTop = pages?.localPositionOf(it, Offset.Zero)?.y ?: 0f
        listHeight = it.size.height
    }

    /**
     * Runs while something is dragged: every frame it scrolls if the finger is at the top or bottom and [canScroll]
     * that way, and then calls [onFrame] with how many pixels the page moved up. When the finger has waited at the
     * left (-1) or right (1) side it calls [onSide], and again after every further wait.
     */
    suspend fun whileDragging(
        canScroll: (down: Boolean) -> Boolean,
        onSide: (side: Int) -> Unit = {},
        onFrame: (scrolled: Float) -> Unit,
    ) {
        dragging = true
        try {
            var last = withFrameNanos { it }
            var waitingSince = last
            while (true) {
                withFrameNanos { now ->
                    // After a frame that took long the page goes no further than a finger could follow.
                    val wanted = speed() * (now - last).coerceAtMost(LONGEST_FRAME) / 1_000_000_000
                    last = now
                    val scrolls = wanted != 0f && canScroll(wanted > 0)
                    onFrame(if (scrolls) list(pager.targetPage).dispatchRawDelta(wanted) else 0f)
                    if (!isAtSide() || pager.isScrollInProgress) waitingSince = now
                    if (now - waitingSince > SIDE_WAIT) {
                        waitingSince = now
                        from = finger
                        farthest = 0f
                        staying = true
                        onSide(if (finger.x < width / 2) -1 else 1)
                    }
                }
            }
        } finally {
            dragging = false
        }
    }

    /**
     * Pixels a second: the further the finger is over an edge, the faster. It has to have moved there, so that what is
     * picked up at an edge stays where it is.
     */
    private fun speed(): Float {
        val y = finger.y - listTop
        val moved = finger.y - start.y
        val bottomEdge = listHeight - covered() - edge
        val over = when {
            y < edge -> maxOf(y - edge, moved).coerceAtMost(0f)
            y > bottomEdge -> minOf(y - bottomEdge, moved).coerceAtLeast(0f)
            else -> 0f
        }
        return over * SPEED
    }

    /** How far the finger is from the side nearest to it; a panel that is narrower than the screen can be left. */
    private fun toSide() = minOf(finger.x, width - finger.x).coerceAtLeast(0f)

    /**
     * Whether the finger went to a side. The cards' handles are near one, where a finger that goes up or down gets by
     * itself, so it has to have come at least half of the way sideways.
     */
    private fun isAtSide(): Boolean =
        toSide() < minOf(side, farthest / 2) || staying && (finger - from).getDistance() < upright

    private companion object {
        val EDGE = 72.dp
        const val SPEED = 12f
        const val LONGEST_FRAME = 50_000_000L
        val SIDE = 36.dp
        const val SIDE_WAIT = 500_000_000L

        /** A finger goes up or down when it goes further than this, and at least twice as far as sideways. */
        val UPRIGHT = 24.dp
    }
}
