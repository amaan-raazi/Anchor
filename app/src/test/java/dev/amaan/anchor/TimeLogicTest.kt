package dev.amaan.anchor

import dev.amaan.anchor.core.AnchorConfig
import dev.amaan.anchor.core.MINUTES_PER_DAY
import dev.amaan.anchor.core.Phase
import dev.amaan.anchor.core.formatClock
import dev.amaan.anchor.core.formatDuration
import dev.amaan.anchor.core.forward
import dev.amaan.anchor.core.phaseAt
import dev.amaan.anchor.core.wrap
import dev.amaan.anchor.data.Pause
import dev.amaan.anchor.reminder.ReminderScheduler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime

class TimeLogicTest {

    private val config = AnchorConfig(wakeMinutes = 9 * 60, sleepMinutes = 8 * 60, windDownMinutes = 30)
    private val london = ZoneId.of("Europe/London")

    @Test
    fun `derived times and phase boundaries are exact`() {
        assertEquals(60, config.bedMinutes)
        assertEquals(30, config.windStartMinutes)
        assertEquals(Phase.NIGHT, phaseAt(8 * 60 + 59, config).phase)
        assertEquals(Phase.DAY, phaseAt(9 * 60, config).phase)
        assertEquals(Phase.WIND_DOWN, phaseAt(30, config).phase)
        assertEquals(Phase.NIGHT, phaseAt(60, config).phase)
    }

    @Test
    fun `phases partition the day and ring values stay bounded`() {
        val configs = listOf(
            config,
            AnchorConfig(0, 8 * 60, 30),
            AnchorConfig(23 * 60 + 30, 9 * 60, 60),
        )
        configs.forEach { candidate ->
            val counts = mutableMapOf(Phase.DAY to 0, Phase.WIND_DOWN to 0, Phase.NIGHT to 0)
            repeat(MINUTES_PER_DAY) { minute ->
                val state = phaseAt(minute, candidate)
                counts[state.phase] = counts.getValue(state.phase) + 1
                assertTrue(state.fractionRemaining in 0f..1f)
            }
            assertEquals(MINUTES_PER_DAY, counts.values.sum())
            assertEquals(candidate.windDownMinutes, counts[Phase.WIND_DOWN])
            assertEquals(candidate.sleepMinutes, counts[Phase.NIGHT])
        }
    }

    @Test
    fun `clock helpers wrap and format safely`() {
        assertEquals(1380, wrap(-60))
        assertEquals(300, forward(4 * 60, 9 * 60))
        assertEquals("23:00", formatClock(-60))
        assertEquals("1h 01m", formatDuration(61))
        assertEquals("0m", formatDuration(-1))
    }

    @Test
    fun `reminders use the next local occurrence in every zone`() {
        val now = LocalDateTime.of(2026, 8, 2, 9, 30)
        val zones = listOf(london, ZoneId.of("Asia/Kolkata"), ZoneId.of("America/New_York"))
        zones.forEach { zone ->
            val next = ReminderScheduler.nextOccurrence(config.wakeMinutes, now, zone)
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

        val autumnNow = ZonedDateTime.ofLocal(
            LocalDateTime.of(2026, 10, 25, 1, 15),
            london,
            ZoneOffset.UTC,
        )
        val autumn = Instant.ofEpochMilli(ReminderScheduler.nextOccurrence(90, autumnNow)).atZone(london)
        assertEquals(1, autumn.hour)
        assertEquals(30, autumn.minute)
        assertEquals(ZoneOffset.UTC, autumn.offset)
    }

    @Test
    fun `anchor dates and pause ranges cross midnight safely`() {
        val afterMidnight = ZonedDateTime.of(2026, 8, 2, 0, 10, 0, 0, london)
        assertEquals(
            LocalDate.of(2026, 8, 1),
            ReminderScheduler.closestAnchorDate(23 * 60 + 50, afterMidnight),
        )

        val pause = Pause(LocalDate.of(2026, 8, 2), LocalDate.of(2026, 8, 8))
        assertTrue(pause.covers(LocalDate.of(2026, 8, 2)))
        assertTrue(pause.covers(LocalDate.of(2026, 8, 8)))
        assertFalse(pause.covers(LocalDate.of(2026, 8, 9)))
        assertTrue(pause.isOver(LocalDate.of(2026, 8, 9)))
    }
}
