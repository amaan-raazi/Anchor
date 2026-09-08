package dev.amaan.anchor

import dev.amaan.anchor.health.HealthConnectSleepDataSource
import dev.amaan.anchor.health.SleepStageType
import dev.amaan.anchor.health.SleepSession
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

class HealthConnectSleepTest {
    @Test
    fun unknownStageIsSafeForFutureProviderValues() {
        assertEquals(SleepStageType.UNKNOWN, HealthConnectSleepDataSource.stageType(Int.MAX_VALUE))
    }

    @Test
    fun knownStageValuesAreMapped() {
        assertEquals(SleepStageType.AWAKE, HealthConnectSleepDataSource.stageType(1))
        assertEquals(SleepStageType.SLEEPING, HealthConnectSleepDataSource.stageType(2))
        assertEquals(SleepStageType.OUT_OF_BED, HealthConnectSleepDataSource.stageType(3))
        assertEquals(SleepStageType.LIGHT, HealthConnectSleepDataSource.stageType(4))
        assertEquals(SleepStageType.DEEP, HealthConnectSleepDataSource.stageType(5))
        assertEquals(SleepStageType.REM, HealthConnectSleepDataSource.stageType(6))
        assertEquals(SleepStageType.AWAKE, HealthConnectSleepDataSource.stageType(7))
    }

    @Test
    fun preferredSourceWinsAndDuplicatesAreRemoved() {
        val start = Instant.parse("2026-09-06T22:00:00Z")
        val end = Instant.parse("2026-09-07T06:00:00Z")
        val zepp = SleepSession(start, end, emptyList(), "com.zepp.life")
        val other = SleepSession(start, end, emptyList(), "other.source")

        assertEquals(listOf(zepp), HealthConnectSleepDataSource.selectSource(listOf(other, zepp, zepp), "com.zepp.life"))
    }
}
