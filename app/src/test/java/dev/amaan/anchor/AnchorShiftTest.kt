package dev.amaan.anchor

import dev.amaan.anchor.core.AnchorShift
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class AnchorShiftTest {

    private val today = LocalDate.of(2026, 8, 2)

    private fun log(at: Int, days: Int): Map<LocalDate, Int> =
        (1..days).associate { today.minusDays(it.toLong()) to at }

    @Test
    fun `signed distance takes the short route around midnight`() {
        assertEquals(-60, AnchorShift.signedDistance(10 * 60, 9 * 60))
        assertEquals(60, AnchorShift.signedDistance(23 * 60 + 30, 30))
        assertEquals(-60, AnchorShift.signedDistance(30, 23 * 60 + 30))
    }

    @Test
    fun `five held days permit one settled step`() {
        assertNull(AnchorShift.nextAnchor(log(10 * 60, 4), 10 * 60, 8 * 60, today, null))
        assertNull(AnchorShift.nextAnchor(log(10 * 60, 7), 10 * 60, 8 * 60, today, today.minusDays(2)))
        assertEquals(
            9 * 60 + 30,
            AnchorShift.nextAnchor(log(10 * 60, 5), 10 * 60, 8 * 60, today, today.minusDays(7)),
        )
    }

    @Test
    fun `grace and paused days are handled consistently`() {
        assertTrue(AnchorShift.isHit(23 * 60 + 50, 15))
        assertFalse(AnchorShift.isHit(23 * 60 + 50, 21))

        val held = log(10 * 60, 7).toMutableMap()
        val paused = setOf(today.minusDays(2), today.minusDays(3))
        paused.forEach(held::remove)
        assertEquals(5, AnchorShift.hitsInWindow(held, 10 * 60, today, paused))
    }

    @Test
    fun `steps work in either direction without overshooting`() {
        assertEquals(9 * 60, AnchorShift.advanced(9 * 60 + 10, 9 * 60))
        assertEquals(9 * 60 + 30, AnchorShift.advanced(9 * 60, 11 * 60))
        assertEquals(23 * 60 + 40, AnchorShift.advanced(10, 23 * 60 + 40))
    }

    @Test
    fun `progress explains whether the shift is waiting or ready`() {
        val stalled = AnchorShift.progress(log(10 * 60, 2), 10 * 60, 9 * 60, today, null)
        assertTrue(stalled.stalledOnConsistency)
        assertFalse(stalled.eligible)

        val ready = AnchorShift.progress(log(10 * 60, 7), 10 * 60, 9 * 60, today, today.minusDays(9))
        assertTrue(ready.eligible)
    }
}
