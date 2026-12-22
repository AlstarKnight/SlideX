package io.github.alstarknight.slidex

/**
 * How long the panel took to open since SlideX was started, in milliseconds from the tap or swipe to the panel's first
 * picture on screen. Kept in memory for the About page, since no computer is needed to read it there.
 */
object OpenTimes {
    private const val KEPT = 100
    private val times = ArrayList<Long>()

    fun add(millis: Long) {
        if (times.size < KEPT) times += millis
    }

    val summary: OpenTimesSummary? get() = summarizeOpenTimes(times)
}

/** The [first] opening after the start, and of the [later] ones the [median] and the [slowest]. */
data class OpenTimesSummary(val first: Long, val later: Int, val median: Long, val slowest: Long)

fun summarizeOpenTimes(times: List<Long>): OpenTimesSummary? {
    val first = times.firstOrNull() ?: return null
    val later = times.drop(1).sorted()
    return OpenTimesSummary(first, later.size, later.getOrElse(later.size / 2) { first }, later.lastOrNull() ?: first)
}
