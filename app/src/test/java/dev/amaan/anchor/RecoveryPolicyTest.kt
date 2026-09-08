package dev.amaan.anchor

import dev.amaan.anchor.core.RecoveryPolicy
import dev.amaan.anchor.core.RecoveryPolicy.Outcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class RecoveryPolicyTest {

    private val today = LocalDate.of(2026, 9, 8)
    private val anchor = 9 * 60
    private val plan = RecoveryPolicy.Plan(desiredWake = anchor, temporaryWake = 11 * 60, stepMinutes = 30)

    private fun log(vararg pairs: Pair<Int, Int>): Map<LocalDate, Int> =
        pairs.associate { (daysAgo, wake) -> today.minusDays(daysAgo.toLong()) to wake }

    @Test
    fun `proposal needs three consecutive logged wakes an hour or more late`() {
        assertTrue(RecoveryPolicy.shouldPropose(log(0 to 10 * 60, 1 to 10 * 60 + 5, 2 to 11 * 60), emptyMap(), today, emptySet(), anchor))
        assertFalse(RecoveryPolicy.shouldPropose(log(0 to 10 * 60, 1 to 10 * 60), emptyMap(), today, emptySet(), anchor))
        assertFalse(RecoveryPolicy.shouldPropose(log(0 to 10 * 60, 1 to 9 * 60 + 59, 2 to 11 * 60), emptyMap(), today, emptySet(), anchor))
        assertFalse(RecoveryPolicy.shouldPropose(log(0 to 10 * 60, 1 to 10 * 60, 2 to 9 * 60, 3 to 11 * 60), emptyMap(), today, emptySet(), anchor))
    }

    @Test
    fun `unlogged and paused days are skipped without breaking the run`() {
        assertTrue(RecoveryPolicy.shouldPropose(log(0 to 10 * 60, 2 to 10 * 60, 5 to 11 * 60), emptyMap(), today, emptySet(), anchor))
        val paused = setOf(today.minusDays(1))
        assertTrue(RecoveryPolicy.shouldPropose(log(0 to 10 * 60, 1 to 9 * 60, 2 to 10 * 60, 3 to 11 * 60), emptyMap(), today, paused, anchor))
    }

    @Test
    fun `lateness is judged against the target logged that day`() {
        val targets = mapOf(today to 10 * 60)
        assertFalse(RecoveryPolicy.shouldPropose(log(0 to 10 * 60 + 30, 1 to 10 * 60 + 30, 2 to 10 * 60 + 30), targets, today, emptySet(), anchor))
    }

    @Test
    fun `ladder walks to the anchor without overshooting`() {
        assertEquals(listOf(10 * 60 + 30, 10 * 60, 9 * 60 + 30, 9 * 60), RecoveryPolicy.ladder(11 * 60, 9 * 60, 30))
        assertEquals(listOf(9 * 60), RecoveryPolicy.ladder(9 * 60 + 10, 9 * 60, 60))
        assertEquals(emptyList<Int>(), RecoveryPolicy.ladder(9 * 60, 9 * 60, 15))
        assertEquals(listOf(23 * 60 + 45, 23 * 60 + 30), RecoveryPolicy.ladder(0, 23 * 60 + 30, 15))
        assertEquals(10 * 60 + 45, RecoveryPolicy.roundDown15(10 * 60 + 59))
    }

    @Test
    fun `each morning has one of the outcomes`() {
        assertEquals(Outcome.ADVANCE, RecoveryPolicy.evaluate(plan, 11 * 60 + 20, null, 8 * 60).outcome)
        assertEquals(10 * 60 + 30, RecoveryPolicy.evaluate(plan, 11 * 60 + 20, null, 8 * 60).temporaryWake)
        assertEquals(Outcome.HOLD_LATE, RecoveryPolicy.evaluate(plan, 11 * 60 + 31, null, 8 * 60).outcome)
        assertEquals(Outcome.HOLD_LATE, RecoveryPolicy.evaluate(plan, 12 * 60, null, 8 * 60).outcome)
        assertEquals(Outcome.REBASE, RecoveryPolicy.evaluate(plan, 12 * 60 + 5, null, 8 * 60).outcome)
        assertEquals(12 * 60, RecoveryPolicy.evaluate(plan, 12 * 60 + 5, null, 8 * 60).temporaryWake)
        assertEquals(Outcome.ADVANCE, RecoveryPolicy.evaluate(plan.copy(stepMinutes = 15), 11 * 60 + 20, null, 8 * 60).outcome)
        assertEquals(Outcome.HOLD_UNLOGGED, RecoveryPolicy.evaluate(plan, null, null, 8 * 60).outcome)
        assertEquals(Outcome.HOLD_DEBT, RecoveryPolicy.evaluate(plan, 11 * 60, 6 * 60 + 59, 8 * 60).outcome)
        assertEquals(Outcome.ADVANCE, RecoveryPolicy.evaluate(plan, 11 * 60, 7 * 60, 8 * 60).outcome)
    }

    @Test
    fun `done needs an on-time morning at the anchor itself`() {
        val lastRung = RecoveryPolicy.evaluate(plan.copy(temporaryWake = 9 * 60 + 30), 9 * 60 + 30, null, 8 * 60)
        assertEquals(Outcome.ADVANCE, lastRung.outcome)
        assertEquals(9 * 60, lastRung.temporaryWake)
        val atAnchor = plan.copy(temporaryWake = 9 * 60)
        assertEquals(Outcome.DONE, RecoveryPolicy.evaluate(atAnchor, 9 * 60 + 10, null, 8 * 60).outcome)
        assertEquals(Outcome.DONE, RecoveryPolicy.evaluate(atAnchor, 9 * 60 + 10, 5 * 60, 8 * 60).outcome)
        assertEquals(Outcome.HOLD_LATE, RecoveryPolicy.evaluate(atAnchor, 9 * 60 + 45, null, 8 * 60).outcome)
        assertEquals(Outcome.HOLD_UNLOGGED, RecoveryPolicy.evaluate(atAnchor, null, null, 8 * 60).outcome)
        assertEquals(Outcome.REBASE, RecoveryPolicy.evaluate(atAnchor, 10 * 60 + 5, null, 8 * 60).outcome)
    }
}
