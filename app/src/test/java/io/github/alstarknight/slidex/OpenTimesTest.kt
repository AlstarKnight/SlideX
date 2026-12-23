package io.github.alstarknight.slidex

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OpenTimesTest {
    @Test
    fun nothingToTellBeforeTheFirstOpening() {
        assertNull(summarizeOpenTimes(emptyList()))
    }

    @Test
    fun theFirstOpeningIsKeptApart() {
        assertEquals(
            OpenTimesSummary(first = 900, later = 0, median = 900, slowest = 900),
            summarizeOpenTimes(listOf(900)),
        )
        assertEquals(
            OpenTimesSummary(first = 900, later = 3, median = 80, slowest = 200),
            summarizeOpenTimes(listOf(900, 200, 60, 80)),
        )
    }
}
