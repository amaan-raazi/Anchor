package dev.amaan.anchor

import dev.amaan.anchor.reminder.ReminderScheduler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime

class ReminderSchedulerTest {

    private val london = ZoneId.of("Europe/London")

    @Test
    fun `the anchor alarm lands on the next local occurrence in every zone`() {
        val now = LocalDateTime.of(2026, 8, 2, 9, 30)
        listOf(london, ZoneId.of("Asia/Kolkata"), ZoneId.of("America/New_York")).forEach { zone ->
            val next = ReminderScheduler.nextOccurrence(9 * 60, now, zone)
            val local = Instant.ofEpochMilli(next).atZone(zone)
            assertTrue(next > now.atZone(zone).toInstant().toEpochMilli())
            assertEquals(LocalDate.of(2026, 8, 3), local.toLocalDate())
            assertEquals(9, local.hour)
            assertEquals(0, local.minute)
        }
    }

    @Test
    fun `daylight saving gaps and repeats choose a valid future instant`() {
        val springNow = ZonedDateTime.of(2026, 3, 29, 0, 30, 0, 0, london)
        val spring = Instant.ofEpochMilli(ReminderScheduler.nextOccurrence(90, springNow)).atZone(london)
        assertEquals(2, spring.hour)

        val autumnNow = ZonedDateTime.ofLocal(LocalDateTime.of(2026, 10, 25, 1, 15), london, ZoneOffset.UTC)
        val autumn = Instant.ofEpochMilli(ReminderScheduler.nextOccurrence(90, autumnNow)).atZone(london)
        assertEquals(1, autumn.hour)
        assertEquals(30, autumn.minute)
        assertEquals(ZoneOffset.UTC, autumn.offset)
    }

    @Test
    fun `anchor dates cross midnight safely`() {
        val afterMidnight = ZonedDateTime.of(2026, 8, 2, 0, 10, 0, 0, london)
        assertEquals(LocalDate.of(2026, 8, 1), ReminderScheduler.closestAnchorDate(23 * 60 + 50, afterMidnight))
        assertEquals(LocalDate.of(2026, 8, 2), ReminderScheduler.closestAnchorDate(9 * 60, afterMidnight))
        assertEquals(LocalDate.of(2026, 8, 3), ReminderScheduler.nextOccurrenceDate(9 * 60, LocalDateTime.of(2026, 8, 2, 23, 0)))
        assertEquals(LocalDate.of(2026, 8, 2), ReminderScheduler.nextOccurrenceDate(9 * 60, LocalDateTime.of(2026, 8, 2, 1, 0)))
    }

    @Test
    fun `occurrence on a date resolves through a gap`() {
        val at = ReminderScheduler.occurrenceOn(LocalDate.of(2026, 3, 29), 90, london)
        assertEquals(2, at.hour)
        assertEquals(LocalDate.of(2026, 3, 29), at.toLocalDate())
    }
}
