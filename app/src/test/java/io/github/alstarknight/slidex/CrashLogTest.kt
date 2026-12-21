package io.github.alstarknight.slidex

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CrashLogTest {

    private fun entry(time: String, trace: String = "java.lang.IllegalStateException: boom\n\tat x.y(Z.kt:1)\n") =
        crashEntry(time, "0.1.0 (57) · abc1234", "Xiaomi 23127PN0CC, Android 15 (API 35)", "main", trace)

    @Test
    fun entryStartsWithTheTimeAndEndsWithTheTrace() {
        val text = entry("2026-12-21 10:00:00")
        assertTrue(text.startsWith("===== 2026-12-21 10:00:00\n0.1.0 (57) · abc1234\n"))
        assertTrue(text.endsWith("at x.y(Z.kt:1)\n"))
    }

    @Test
    fun entriesAreSplitAndTheLastTimeIsRead() {
        val log = entry("2026-12-20 09:00:00") + entry("2026-12-21 10:00:00")
        assertEquals(2, crashEntries(log).size)
        assertEquals("2026-12-21 10:00:00", lastCrashTime(log))
        assertTrue(crashEntries("").isEmpty())
        assertNull(lastCrashTime(""))
    }

    @Test
    fun oldestCrashesGoWhenTheLogIsTooLong() {
        val first = entry("2026-12-19 08:00:00")
        val second = entry("2026-12-20 09:00:00")
        val third = entry("2026-12-21 10:00:00")
        val kept = keepNewest(first + second, third, second.length + third.length)
        assertEquals(second + third, kept)
    }

    @Test
    fun newestCrashStaysEvenWhenItAloneIsTooLong() {
        val big = entry("2026-12-21 10:00:00", "x".repeat(500))
        val kept = keepNewest(entry("2026-12-20 09:00:00"), big, 100)
        assertEquals(100, kept.length)
        assertTrue(kept.startsWith("===== 2026-12-21 10:00:00"))
    }
}
