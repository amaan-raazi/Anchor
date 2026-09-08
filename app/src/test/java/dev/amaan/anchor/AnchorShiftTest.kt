package dev.amaan.anchor

import dev.amaan.anchor.core.AnchorShift
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AnchorShiftTest {

    @Test
    fun `signed distance takes the short route around midnight`() {
        assertEquals(-60, AnchorShift.signedDistance(10 * 60, 9 * 60))
        assertEquals(60, AnchorShift.signedDistance(23 * 60 + 30, 30))
        assertEquals(-60, AnchorShift.signedDistance(30, 23 * 60 + 30))
    }

    @Test
    fun `grace applies across midnight`() {
        assertTrue(AnchorShift.isHit(23 * 60 + 50, 15))
        assertFalse(AnchorShift.isHit(23 * 60 + 50, 21))
    }

    @Test
    fun `wake status marks only wakes later than thirty minutes as late`() {
        assertEquals(AnchorShift.WakeStatus.ON_TIME, AnchorShift.wakeStatus(9 * 60, 9 * 60 + 30))
        assertEquals(AnchorShift.WakeStatus.LATE, AnchorShift.wakeStatus(9 * 60, 9 * 60 + 31))
        assertEquals(AnchorShift.WakeStatus.ON_TIME, AnchorShift.wakeStatus(23 * 60 + 50, 15))
        assertEquals(AnchorShift.WakeStatus.ON_TIME, AnchorShift.wakeStatus(9 * 60, 7 * 60))
    }
}
