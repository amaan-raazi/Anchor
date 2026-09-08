package dev.amaan.anchor

import dev.amaan.anchor.usage.UsageEventAggregator
import dev.amaan.anchor.usage.UsageEventPoint
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class UsageEventAggregatorTest {
    private val zone = ZoneOffset.UTC
    private val day = LocalDate.of(2026, 9, 8)
    private val start = day.atStartOfDay(zone).toInstant().toEpochMilli()

    @Test fun clipsAtMidnight() {
        val result = UsageEventAggregator.aggregate(listOf(UsageEventPoint(start - 10 * 60_000, "a", true)), zone, day, day)
        assertEquals(24 * 60L, result[day to "a"])
    }

    @Test fun duplicateResumeDoesNotDoubleCount() {
        val result = UsageEventAggregator.aggregate(listOf(
            UsageEventPoint(start, "a", true), UsageEventPoint(start + 10 * 60_000, "a", true),
            UsageEventPoint(start + 20 * 60_000, "a", false),
        ), zone, day, day)
        assertEquals(20L, result[day to "a"])
    }

    @Test fun switchAndScreenOffClosePreviousApp() {
        val result = UsageEventAggregator.aggregate(listOf(
            UsageEventPoint(start, "a", true), UsageEventPoint(start + 5 * 60_000, "b", true),
            UsageEventPoint(start + 9 * 60_000, null, false, true),
        ), zone, day, day)
        assertEquals(5L, result[day to "a"])
        assertEquals(4L, result[day to "b"])
    }

    @Test fun backgroundEventFromAnotherAppDoesNotStealForeground() {
        val result = UsageEventAggregator.aggregate(listOf(
            UsageEventPoint(start, "a", true),
            UsageEventPoint(start + 2 * 60_000, "b", false),
            UsageEventPoint(start + 10 * 60_000, "a", false),
        ), zone, day, day)
        assertEquals(10L, result[day to "a"])
        assertEquals(null, result[day to "b"])
    }

    @Test fun spansTwoDaysWithSeparateTotals() {
        val next = day.plusDays(1)
        val result = UsageEventAggregator.aggregate(listOf(
            UsageEventPoint(start + 23 * 60 * 60_000, "a", true),
            UsageEventPoint(start + 25 * 60 * 60_000, "a", false),
        ), zone, day, next)
        assertEquals(60L, result[day to "a"])
        assertEquals(60L, result[next to "a"])
    }
}
