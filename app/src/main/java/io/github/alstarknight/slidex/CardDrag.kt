package io.github.alstarknight.slidex

import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LocalPinnableContainer
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * A card being dragged by its handle, on its page and over to the pages beside it. While the drag lasts the pages show
 * their cards as in [preview], and once a frame [settle] moves the dragged card to the place nearest to the finger.
 */
@Stable
class CardDrag(
    private val store: ConfigStore,
    private val pager: PagerState,
    private val edges: EdgeScroll,
    private val scope: CoroutineScope,
) {
    var cardId by mutableStateOf<String?>(null)
        private set

    /** The page the card is on now, and the ids of the cards there in the order shown. */
    private var page by mutableIntStateOf(0)
    private var order by mutableStateOf(emptyList<String>())
    private val list get() = edges.list(page)

    private var size = 0

    /** How far from the top of the card the finger holds it. */
    private var grip = 0f

    /** Where the top of the dragged card is drawn, in the list's own coordinates, which are the same on every page. */
    private val top get() = edges.finger.y - grip

    /** Where its place in the list is, in the same coordinates; the list tells that only while it is on the screen. */
    private var placeTop by mutableFloatStateOf(0f)

    /** Draws the dragged card under the finger instead of at its place. */
    val underFinger = Modifier
        .onPlaced { placeTop = it.positionInParent().y + list.layoutInfo.viewportStartOffset }
        .graphicsLayer { translationY = top - placeTop }

    /**
     * Goes on what holds the pages. A card that is picked up is followed here to where it is let go, since its handle
     * goes away with the page it was on.
     */
    val followFinger = Modifier.pointerInput(this) {
        awaitPointerEventScope {
            while (true) {
                val changes = awaitPointerEvent(PointerEventPass.Initial).changes
                if (cardId == null) continue
                // Nothing takes a touch before this, but one that Android takes back comes already taken.
                val cancelled = changes.any { it.isConsumed }
                changes.forEach { it.consume() }
                if (changes.none { it.id == edges.pointer && it.pressed }) {
                    if (!cancelled) drop()
                    cardId = null
                }
            }
        }
    }

    private fun cardsOn(page: Int) = store.config.value.pages[page].cards.map { it.id }

    /** Picks up the card [id] on the page at [pageIndex] with the finger where it is. */
    fun start(id: String, pageIndex: Int) {
        val info = edges.list(pageIndex).layoutInfo.visibleItemsInfo.firstOrNull { it.key == id } ?: return
        page = pageIndex
        order = cardsOn(pageIndex)
        size = info.size
        grip = edges.finger.y - info.offset
        placeTop = info.offset.toFloat()
        cardId = id
    }

    /** Runs while a card is dragged. */
    suspend fun run() = edges.whileDragging(::canScroll, ::goToPage) { settle() }

    /** [config] with the dragged card where it would be if it was let go now. */
    fun preview(config: PanelConfig): PanelConfig = cardId?.let { config.moveCard(it, page, order.indexOf(it)) } ?: config

    private fun drop() {
        settle()
        store.update(::preview)
    }

    /** Takes the card to the page on the left (-1) or right (1), if there is one. */
    private fun goToPage(side: Int) {
        val id = cardId ?: return
        if (page + side !in store.config.value.pages.indices) return
        page += side
        // It starts out in sight there, and from there it goes to where the finger is.
        val others = cardsOn(page) - id
        val index = list.firstVisibleItemIndex.coerceAtMost(others.size)
        list.requestScrollToItem(index)
        order = others.toMutableList().apply { add(index, id) }
        scope.launch { pager.animateScrollToPage(page) }
    }

    /** Moves the dragged card to the place nearest to where it is drawn, among the cards on the screen. */
    private fun settle() {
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
    private fun canScroll(down: Boolean): Boolean {
        val id = cardId ?: return false
        if (!down || id != order.last()) return true
        val place = list.layoutInfo.visibleItemsInfo.firstOrNull { it.key == id }
        return if (place != null) place.offset > top else list.firstVisibleItemIndex < order.size
    }
}

/** Keeps the list item it is in while its place is off the screen; a dragged card would go away with its item. */
@Composable
fun KeepItem() {
    val item = LocalPinnableContainer.current
    DisposableEffect(item) {
        val pin = item?.pin()
        onDispose { pin?.release() }
    }
}
