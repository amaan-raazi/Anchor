package dev.amaan.anchor

import dev.amaan.anchor.block.ActiveBlock
import dev.amaan.anchor.block.BlockBudget
import dev.amaan.anchor.block.BlockPolicy
import dev.amaan.anchor.block.BudgetMode
import dev.amaan.anchor.block.BudgetUsage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime

class BlockBudgetTest {

    private val utc: ZoneId = ZoneOffset.UTC
    private val india: ZoneId = ZoneId.of("Asia/Kolkata")
    private val date = LocalDate.of(2026, 9, 8)
    private val minute = 60_000L
    private val start = ZonedDateTime.of(2026, 9, 8, 9, 0, 0, 0, utc).toInstant().toEpochMilli()
    private val hourly = ActiveBlock(date, start + 10 * 60 * minute, setOf("a"), BudgetMode.HOURLY, 10)
    private val daily = hourly.copy(mode = BudgetMode.DAILY, minutes = 30)

    @Test
    fun `an expired or missing block allows everything`() {
        assertNull(BlockBudget.allowanceMillis(hourly, BudgetUsage(), hourly.untilMillis, utc))
        assertNull(BlockBudget.allowanceMillis(null, BudgetUsage(), start, utc))
        assertFalse(BlockBudget.isActive(hourly, hourly.untilMillis))
        assertTrue(BlockBudget.isActive(hourly, start))
    }

    @Test
    fun `hourly allowance resets on the next clock hour`() {
        assertEquals(10 * minute, BlockBudget.allowanceMillis(hourly, BudgetUsage(), start, utc))
        val used = BlockBudget.accumulate(hourly, BudgetUsage(), 10 * minute, start + 30 * minute, utc)
        assertEquals(0L, BlockBudget.allowanceMillis(hourly, used, start + 31 * minute, utc))
        assertEquals(10 * minute, BlockBudget.allowanceMillis(hourly, used, start + 61 * minute, utc))
        assertEquals(2 * minute, BlockBudget.allowanceMillis(hourly, BudgetUsage(), hourly.untilMillis - 2 * minute, utc))
    }

    @Test
    fun `daily allowance ignores the hour and only ends with the block`() {
        val used = BlockBudget.accumulate(daily, BudgetUsage(), 20 * minute, start + 30 * minute, utc)
        assertEquals(10 * minute, BlockBudget.allowanceMillis(daily, used, start + 61 * minute, utc))
        val spent = BlockBudget.accumulate(daily, used, 10 * minute, start + 90 * minute, utc)
        assertEquals(0L, BlockBudget.allowanceMillis(daily, spent, start + 5 * 60 * minute, utc))
        assertEquals(daily.untilMillis, BlockBudget.nextAllowanceAt(daily, start + 91 * minute, utc))
    }

    @Test
    fun `hour boundaries follow the local clock in half-hour zones`() {
        // 09:00 UTC is 14:30 in India. The next Indian hour starts at 15:00 local = 09:30 UTC.
        val used = BlockBudget.accumulate(hourly, BudgetUsage(), 10 * minute, start + 10 * minute, india)
        assertEquals(0L, BlockBudget.allowanceMillis(hourly, used, start + 29 * minute, india))
        assertEquals(10 * minute, BlockBudget.allowanceMillis(hourly, used, start + 30 * minute, india))
        assertEquals(start + 30 * minute, BlockBudget.nextAllowanceAt(hourly, start + 10 * minute, india))
        assertEquals(start + 60 * minute, BlockBudget.nextAllowanceAt(hourly, start + 10 * minute, utc))
    }

    @Test
    fun `usage from another block date does not carry over`() {
        val stale = BudgetUsage(date.minusDays(1), 30 * minute, 0L, 0L)
        assertEquals(30 * minute, BlockBudget.allowanceMillis(daily, stale, start, utc))
    }

    @Test
    fun `summary reads as one line`() {
        val used = BlockBudget.accumulate(hourly, BudgetUsage(), 4 * minute, start, utc)
        assertEquals("4/10m this hour", BlockBudget.summary(hourly, used, start, utc))
        assertEquals("4/30m today", BlockBudget.summary(daily, used, start, utc))
        assertNull(BlockBudget.summary(hourly, used, hourly.untilMillis, utc))
        val spent = BlockBudget.accumulate(hourly, BudgetUsage(), 12 * minute, start + 12 * minute, utc)
        assertEquals("10/10m this hour · back 10:00", BlockBudget.summary(hourly, spent, start + 12 * minute, utc))
        val daySpent = BlockBudget.accumulate(daily, BudgetUsage(), 30 * minute, start + 30 * minute, utc)
        assertEquals("30/30m today · back 19:00", BlockBudget.summary(daily, daySpent, start + 30 * minute, utc))
    }

    @Test
    fun `system and home packages are never blocked`() {
        assertTrue(BlockPolicy.isProtected("com.android.settings", "dev.amaan.anchor"))
        assertTrue(BlockPolicy.isProtected("dev.amaan.anchor", "dev.amaan.anchor"))
        assertTrue(BlockPolicy.isProtected("com.launcher", "dev.amaan.anchor", "com.launcher"))
        assertTrue(BlockPolicy.isProtected("  ", "dev.amaan.anchor"))
        assertFalse(BlockPolicy.isProtected("com.instagram.android", "dev.amaan.anchor", "com.launcher"))
    }
}
