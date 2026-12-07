package com.messages.shatheitguy.data

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.TimeZone

class GroupingTest {
    private val utc = TimeZone.getTimeZone("UTC")
    private val base = 1_700_000_000_000L - (1_700_000_000_000L % 86_400_000L) + 10 * 3_600_000L // 10:00 UTC
    private fun k(minutes: Long, out: Boolean, sender: String? = null) = Grouping.Key(base + minutes * 60_000, out, sender)

    @Test fun runsGetOneTail() {
        val l = Grouping.layout(listOf(k(0, false, "a"), k(1, false, "a"), k(2, true), k(3, true), k(4, false, "a")), utc)
        assertEquals(listOf(true, false, false, false, false), l.map { it.header })
        assertEquals(listOf(true, false, true, false, true), l.map { it.first })
        assertEquals(listOf(false, true, false, true, true), l.map { it.tail })
    }

    @Test fun differentSendersInGroupSplitRuns() {
        val l = Grouping.layout(listOf(k(0, false, "a"), k(0, false, "b")), utc)
        assertEquals(listOf(true, true), l.map { it.tail })
        assertEquals(listOf(true, true), l.map { it.first })
    }

    @Test fun headerAfterAnHourOrNewDay() {
        val l = Grouping.layout(listOf(k(0, true), k(30, true), k(95, true), k(14 * 60 + 5, true)), utc)
        assertEquals(listOf(true, false, true, true), l.map { it.header })
        // A long pause also ends the run.
        assertEquals(listOf(true, true, true, true), l.map { it.tail })
    }
}
