package dev.amaan.anchor.health

import android.content.Context
import android.os.Build
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import java.time.Instant
import kotlinx.coroutines.CancellationException

/** The availability of the optional Health Connect bridge. */
enum class HealthConnectAvailability {
    AVAILABLE,
    PROVIDER_UPDATE_REQUIRED,
    UNSUPPORTED,
}

enum class SleepStageType { UNKNOWN, AWAKE, SLEEPING, OUT_OF_BED, LIGHT, DEEP, REM }

/** A read-only snapshot. Timestamps and stages are user/device estimates, not medical truth. */
data class SleepStage(
    val start: Instant,
    val end: Instant,
    val type: SleepStageType,
)

data class SleepSession(
    val start: Instant,
    val end: Instant,
    val stages: List<SleepStage>,
    val sourcePackageName: String? = null,
    val isEstimate: Boolean = true,
)

sealed interface HealthConnectSleepRead {
    data class Success(val sessions: List<SleepSession>) : HealthConnectSleepRead
    data object Unsupported : HealthConnectSleepRead
    data object ProviderUpdateRequired : HealthConnectSleepRead
    data object PermissionMissing : HealthConnectSleepRead
    data object Failed : HealthConnectSleepRead
}

/**
 * Optional, read-only Health Connect adapter for sleep sessions.
 *
 * Android versions below 28 deliberately use the manual fallback. Callers should keep
 * their existing manual sleep logging available for every non-Success result.
 */
class HealthConnectSleepDataSource(
    context: Context,
    private val providerPackageName: String = DEFAULT_PROVIDER_PACKAGE_NAME,
    private val preferredSourcePackageName: String? = null,
) {
    private val appContext = context.applicationContext

    val readPermissions: Set<String> = setOf(
        HealthPermission.getReadPermission(SleepSessionRecord::class),
    )

    fun availability(): HealthConnectAvailability {
        if (Build.VERSION.SDK_INT < 28) return HealthConnectAvailability.UNSUPPORTED
        return when (HealthConnectClient.getSdkStatus(appContext, providerPackageName)) {
            HealthConnectClient.SDK_AVAILABLE -> HealthConnectAvailability.AVAILABLE
            HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED ->
                HealthConnectAvailability.PROVIDER_UPDATE_REQUIRED
            else -> HealthConnectAvailability.UNSUPPORTED
        }
    }

    suspend fun readSleep(start: Instant, end: Instant): HealthConnectSleepRead {
        require(start < end) { "Sleep range must have a positive duration" }
        return when (availability()) {
            HealthConnectAvailability.UNSUPPORTED -> HealthConnectSleepRead.Unsupported
            HealthConnectAvailability.PROVIDER_UPDATE_REQUIRED ->
                HealthConnectSleepRead.ProviderUpdateRequired
            HealthConnectAvailability.AVAILABLE -> readAvailable(start, end)
        }
    }

    suspend fun readRecentSleep(reference: Instant = Instant.now()): HealthConnectSleepRead =
        readSleep(reference.minusSeconds(36 * 60 * 60), reference)

    private suspend fun readAvailable(start: Instant, end: Instant): HealthConnectSleepRead {
        return try {
            val client = HealthConnectClient.getOrCreate(appContext, providerPackageName)
            if (!client.permissionController.getGrantedPermissions().containsAll(readPermissions)) {
                return HealthConnectSleepRead.PermissionMissing
            }
            val response = client.readRecords(
                ReadRecordsRequest(
                    recordType = SleepSessionRecord::class,
                    timeRangeFilter = TimeRangeFilter.between(start, end),
                ),
            )
            HealthConnectSleepRead.Success(
                selectSource(response.records.map(::toSleepSession), preferredSourcePackageName),
            )
        } catch (_: SecurityException) {
            HealthConnectSleepRead.PermissionMissing
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // Health Connect is optional. A provider disappearing must leave manual logging usable.
            HealthConnectSleepRead.Failed
        }
    }

    companion object {
        const val DEFAULT_PROVIDER_PACKAGE_NAME = "com.google.android.apps.healthdata"

        fun toSleepSession(record: SleepSessionRecord): SleepSession = SleepSession(
            start = record.startTime,
            end = record.endTime,
            stages = record.stages.map { stage ->
                SleepStage(stage.startTime, stage.endTime, stageType(stage.stage))
            },
            sourcePackageName = record.metadata.dataOrigin.packageName,
        )

        fun stageType(value: Int): SleepStageType = when (value) {
            SleepSessionRecord.STAGE_TYPE_AWAKE -> SleepStageType.AWAKE
            SleepSessionRecord.STAGE_TYPE_AWAKE_IN_BED -> SleepStageType.AWAKE
            SleepSessionRecord.STAGE_TYPE_SLEEPING -> SleepStageType.SLEEPING
            SleepSessionRecord.STAGE_TYPE_OUT_OF_BED -> SleepStageType.OUT_OF_BED
            SleepSessionRecord.STAGE_TYPE_LIGHT -> SleepStageType.LIGHT
            SleepSessionRecord.STAGE_TYPE_DEEP -> SleepStageType.DEEP
            SleepSessionRecord.STAGE_TYPE_REM -> SleepStageType.REM
            else -> SleepStageType.UNKNOWN
        }

        /** Prefer a chosen source (for example Zepp) while retaining fallback data. */
        fun selectSource(sessions: List<SleepSession>, preferredPackageName: String?): List<SleepSession> {
            val unique = sessions.distinctBy { Triple(it.start, it.end, it.sourcePackageName) }
            if (preferredPackageName == null) return unique.sortedByDescending { it.end }
            val preferred = unique.filter { it.sourcePackageName == preferredPackageName }
            return (preferred.ifEmpty { unique }).sortedByDescending { it.end }
        }
    }
}
