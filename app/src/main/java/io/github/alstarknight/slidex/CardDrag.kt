package io.github.alstarknight.slidex

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LocalPinnableContainer
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import kotlin.math.abs

/**
 * A card being dragged by its handle in a page's list. While the drag lasts the page shows its cards in [order], and
 * once a frame [settle] moves the dragged card to the place nearest to the finger.
 */
@Stable
class CardDrag(private val list: LazyListState) {
    var cardId by mutableStateOf<String?>(null)
        private set

    /** Card ids in the order shown while dragging. */
    var order by mutableStateOf(emptyList<String>())
        private set

    private var startIndex = 0
    private var startTop = 0
    private var size = 0
    private var moved by mutableFloatStateOf(0f)

    /** Where the top of the dragged card is drawn, in the list's own coordinates. */
    private val top get() = startTop + moved

    /** Where its place in the list is, in the same coordinates; the list tells that only while it is on the screen. */
    private var placeTop by mutableFloatStateOf(0f)

    /** Draws the dragged card under the finger instead of at its place. */
    val underFinger = Modifier
        .onPlaced { placeTop = it.positionInParent().y + list.layoutInfo.viewportStartOffset }
        .graphicsLayer { translationY = top - placeTop }

    fun start(id: String, ids: List<String>) {
        val info = list.layoutInfo.visibleItemsInfo.firstOrNull { it.key == id } ?: return
        startTop = info.offset
        placeTop = info.offset.toFloat()
        size = info.size
        startIndex = ids.indexOf(id)
        cardId = id
        order = ids
        moved = 0f
    }

    fun drag(dy: Float) {
        moved += dy
    }

    /** Moves the dragged card to the place nearest to where it is drawn, among the cards on the screen. */
    fun settle() {
        val id = cardId ?: return
        val info = list.layoutInfo
        // Only the cards have their ids for keys, not what follows them on the page.
        val cards = info.visibleItemsInfo.filter { it.key is String }
        val own = cards.indexOfFirst { it.key == id }
        val others = cards.filter { it.key != id }
        if (others.isEmpty()) return
        // Its places are above each of the others, as they would be without it, and below the last.
        val gap = info.mainAxisItemSpacing
        val tops = others.mapIndexed { i, card -> if (own in 0..i) card.offset - size - gap else card.offset }
        val places = tops + (tops.last() + others.last().size + gap)
        val nearest = places.indices.minBy { abs(places[it] - top) }
        val rest = order - id
        val index = others.getOrNull(nearest)?.let { rest.indexOf(it.key) } ?: (rest.indexOf(others.last().key) + 1)
        val new = order.move(order.indexOf(id), index)
        if (new == order) return
        // Left to itself the list stays with the first card on the screen, and so runs after that card when it moves.
        if (own >= 0) list.requestScrollToItem(list.firstVisibleItemIndex, list.firstVisibleItemScrollOffset)
        order = new
    }

    /** Whether scrolling can take the dragged card any further; what follows the last card on a page is no place. */
    fun canScroll(down: Boolean): Boolean {
        val id = cardId ?: return false
        if (!down || id != order.last()) return true
        val place = list.layoutInfo.visibleItemsInfo.firstOrNull { it.key == id }
        return if (place != null) place.offset > top else list.firstVisibleItemIndex < order.size
    }

    /** Ends the drag; returns the dragged card's id and how many places it moved, or null when nothing was dragged. */
    fun end(): Pair<String, Int>? {
        val id = cardId ?: return null
        settle()
        val result = id to order.indexOf(id) - startIndex
        cancel()
        return result
    }

    fun cancel() {
        cardId = null
        order = emptyList()
    }
}

/** Keeps the list item it is in while its place is off the screen; the drag of a card would end with its item. */
@Composable
fun KeepItem() {
    val item = LocalPinnableContainer.current
    DisposableEffect(item) {
        val pin = item?.pin()
        onDispose { pin?.release() }
    }
}
