package dev.amaan.anchor

import dev.amaan.anchor.core.AnchorConfig
import dev.amaan.anchor.core.formatClock
import dev.amaan.anchor.core.formatDuration
import dev.amaan.anchor.core.forward
import dev.amaan.anchor.core.wrap
import dev.amaan.anchor.data.Pause
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class TimeLogicTest {

    private val config = AnchorConfig(wakeMinutes = 9 * 60, sleepMinutes = 8 * 60)

    @Test
    fun `derived times are exact`() {
        assertEquals(60, config.bedMinutes)
        assertEquals(16 * 60, config.wakingMinutes)
        assertEquals(23 * 60, AnchorConfig(wakeMinutes = 7 * 60, sleepMinutes = 8 * 60).bedMinutes)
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
    fun `pause ranges are inclusive`() {
        val pause = Pause(LocalDate.of(2026, 8, 2), LocalDate.of(2026, 8, 8))
        assertTrue(pause.covers(LocalDate.of(2026, 8, 2)))
        assertTrue(pause.covers(LocalDate.of(2026, 8, 8)))
        assertFalse(pause.covers(LocalDate.of(2026, 8, 9)))
        assertTrue(pause.isOver(LocalDate.of(2026, 8, 9)))
        assertEquals(6L, pause.daysLeft(LocalDate.of(2026, 8, 2)))
    }
}
