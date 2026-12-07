package com.messages.shatheitguy.data

import java.util.Calendar
import java.util.TimeZone

/**
 * How a conversation is laid out, like iOS: a time header when an hour has passed (or the day changed),
 * bubbles from the same person close together, and a tail only on the last bubble of each run.
 */
object Grouping {
    const val HEADER_GAP_MS = 60 * 60 * 1000L
    const val RUN_GAP_MS = 5 * 60 * 1000L

    data class Key(val date: Long, val outgoing: Boolean, val sender: String?)

    data class Layout(
        /** Show a time header above this bubble. */
        val header: Boolean,
        /** First bubble of a run (gets a little more space above it and the sender's name in groups). */
        val first: Boolean,
        /** Last bubble of a run: draws the tail (and the avatar in groups). */
        val tail: Boolean,
    )

    fun layout(items: List<Key>, tz: TimeZone = TimeZone.getDefault()): List<Layout> {
        val out = ArrayList<Layout>(items.size)
        for (i in items.indices) {
            val cur = items[i]
            val prev = items.getOrNull(i - 1)
            val next = items.getOrNull(i + 1)
            val header = prev == null || cur.date - prev.date > HEADER_GAP_MS || !sameDay(prev.date, cur.date, tz)
            val nextHeader = next != null && (next.date - cur.date > HEADER_GAP_MS || !sameDay(cur.date, next.date, tz))
            val first = header || prev == null || !sameRun(prev, cur)
            val tail = next == null || nextHeader || !sameRun(cur, next)
            out += Layout(header, first, tail)
        }
        return out
    }

    private fun sameRun(a: Key, b: Key): Boolean =
        a.outgoing == b.outgoing && (a.outgoing || a.sender == b.sender) && b.date - a.date <= RUN_GAP_MS

    fun sameDay(a: Long, b: Long, tz: TimeZone = TimeZone.getDefault()): Boolean {
        val x = Calendar.getInstance(tz).apply { timeInMillis = a }
        val y = Calendar.getInstance(tz).apply { timeInMillis = b }
        return x.get(Calendar.YEAR) == y.get(Calendar.YEAR) && x.get(Calendar.DAY_OF_YEAR) == y.get(Calendar.DAY_OF_YEAR)
    }
}
