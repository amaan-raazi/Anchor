package dev.amaan.anchor.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.amaan.anchor.block.ActiveBlock
import dev.amaan.anchor.block.BlockBudget
import dev.amaan.anchor.block.BlockDefaults
import dev.amaan.anchor.block.BlockPolicy
import dev.amaan.anchor.block.BlockStore
import dev.amaan.anchor.block.BudgetUsage
import dev.amaan.anchor.core.AnchorConfig
import dev.amaan.anchor.core.AnchorShift
import dev.amaan.anchor.core.RecoveryPolicy
import dev.amaan.anchor.data.AnchorStore
import dev.amaan.anchor.data.Pause
import dev.amaan.anchor.data.RecoveryPlan
import androidx.health.connect.client.HealthConnectClient
import dev.amaan.anchor.health.HealthConnectAvailability
import dev.amaan.anchor.health.HealthConnectSleepDataSource
import dev.amaan.anchor.health.HealthSleepStatus
import dev.amaan.anchor.health.HealthSync
import dev.amaan.anchor.notify.StatusNotifier
import dev.amaan.anchor.notify.canPostNotifications
import dev.amaan.anchor.reminder.ReminderScheduler
import dev.amaan.anchor.routine.DayStart
import dev.amaan.anchor.routine.RecoveryEngine
import dev.amaan.anchor.tick.TickScheduler
import dev.amaan.anchor.usage.UsageSnapshot
import dev.amaan.anchor.usage.UsageSnapshotStore
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.LocalDate

/** Things checked against the device rather than read from a store. */
data class DeviceState(
    val notifications: Boolean = true,
    val exactAlarm: Boolean = true,
    val serviceEnabled: Boolean = true,
    val usageAccess: Boolean = true,
    val healthAvailable: Boolean = false,
    val healthGranted: Boolean = false,
    val busy: Boolean = false,
) {
    val needsSetup: Boolean get() = !notifications || !exactAlarm || !serviceEnabled || !usageAccess || (healthAvailable && !healthGranted)
}

data class AnchorUiState(
    val config: AnchorConfig = AnchorConfig.DEFAULT,
    val wakeLog: Map<LocalDate, Int> = emptyMap(),
    val wakeTargetLog: Map<LocalDate, Int> = emptyMap(),
    val recoveryPlan: RecoveryPlan? = null,
    val recoverySnoozedUntil: LocalDate? = null,
    val recoveryFinishedDate: LocalDate? = null,
    val anchorDate: LocalDate = LocalDate.now(),
    val nowMillis: Long = System.currentTimeMillis(),
    val pause: Pause? = null,
    val pausedDays: Set<LocalDate> = emptySet(),
    val blockDefaults: BlockDefaults = BlockDefaults(),
    val activeBlock: ActiveBlock? = null,
    val budgetUsage: BudgetUsage = BudgetUsage(),
    val usageSnapshots: List<UsageSnapshot> = emptyList(),
    val health: HealthSleepStatus? = null,
    val device: DeviceState = DeviceState(),
) {
    val isPaused: Boolean get() = pause != null
    val effectiveConfig: AnchorConfig get() = ReminderScheduler.effectiveConfig(config, recoveryPlan)
    val effectiveWake: Int get() = effectiveConfig.wakeMinutes
    val todayWake: Int? get() = wakeLog[anchorDate]
    val todayLate: Boolean
        get() = todayWake?.let { AnchorShift.wakeStatus(wakeTargetLog[anchorDate] ?: effectiveWake, it) == AnchorShift.WakeStatus.LATE } == true

    val blockActive: Boolean get() = BlockBudget.isActive(activeBlock, nowMillis)
    val blockSummary: String? get() = BlockBudget.summary(activeBlock, budgetUsage, nowMillis)

    val recoveryProposed: Boolean
        get() = recoveryPlan == null && !isPaused &&
            recoverySnoozedUntil?.isAfter(LocalDate.now()) != true &&
            RecoveryPolicy.shouldPropose(wakeLog, wakeTargetLog, anchorDate, pausedDays, config.wakeMinutes)

    /** Where a plan would start: today's wake, or the last logged one. */
    val recoveryStartWake: Int?
        get() = (todayWake ?: (1..RecoveryPolicy.LOOKBACK_DAYS.toLong()).firstNotNullOfOrNull { wakeLog[anchorDate.minusDays(it)] })
            ?.let(RecoveryPolicy::roundDown15)

    fun ladder(step: Int): List<Int> {
        val plan = recoveryPlan
        return if (plan != null) RecoveryPolicy.ladder(plan.temporaryWake, plan.desiredWake, plan.stepMinutes)
        else recoveryStartWake?.let { RecoveryPolicy.ladder(it, config.wakeMinutes, step) } ?: emptyList()
    }

    val recoveryFinishedToday: Boolean get() = recoveryFinishedDate == anchorDate

    val screenTimeToday: Long get() = usageSnapshots.filter { it.date == LocalDate.now() }.sumOf { it.minutes }
    val topAppsToday: List<UsageSnapshot> get() = usageSnapshots.filter { it.date == LocalDate.now() }.take(3)
}

class AnchorViewModel(app: Application) : AndroidViewModel(app) {

    private val appContext: Context = app.applicationContext

    private val store = AnchorStore(appContext)
    private val blockStore = BlockStore(appContext)
    private val usageStore = UsageSnapshotStore(appContext)
    private val ticker = MutableStateFlow(System.currentTimeMillis())
    private val health = MutableStateFlow<HealthSleepStatus?>(null)
    private val device = MutableStateFlow(DeviceState())

    private data class Logs(val config: AnchorConfig, val wakeLog: Map<LocalDate, Int>, val wakeTargetLog: Map<LocalDate, Int>, val recovery: RecoveryPlan?, val snoozed: LocalDate?)
    private data class Extras(val finished: LocalDate?, val pause: Pause?, val pausedDays: Set<LocalDate>)
    private data class Blocks(val defaults: BlockDefaults, val active: ActiveBlock?, val usage: BudgetUsage, val snapshots: List<UsageSnapshot>)

    val state: StateFlow<AnchorUiState> = combine(
        combine(store.config, store.wakeLog, store.wakeTargetLog, store.recoveryPlan, store.recoverySnoozedUntil, ::Logs),
        combine(store.recoveryFinishedDate, store.pause, store.pausedDays, ::Extras),
        combine(blockStore.defaults, blockStore.active, blockStore.usage, usageStore.snapshots, ::Blocks),
        combine(health, device, ticker) { h, d, t -> Triple(h, d, t) },
    ) { logs, extras, blocks, local ->
        val effectiveWake = logs.recovery?.temporaryWake ?: logs.config.wakeMinutes
        AnchorUiState(
            config = logs.config,
            wakeLog = logs.wakeLog,
            wakeTargetLog = logs.wakeTargetLog,
            recoveryPlan = logs.recovery,
            recoverySnoozedUntil = logs.snoozed,
            recoveryFinishedDate = extras.finished,
            anchorDate = ReminderScheduler.closestAnchorDate(effectiveWake),
            nowMillis = local.third,
            pause = extras.pause,
            pausedDays = extras.pausedDays,
            blockDefaults = blocks.defaults,
            activeBlock = blocks.active,
            budgetUsage = blocks.usage,
            usageSnapshots = blocks.snapshots,
            health = local.first,
            device = local.second,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AnchorUiState())

    init {
        viewModelScope.launch {
            while (isActive) {
                ticker.value = System.currentTimeMillis()
                delay(15_000)
            }
        }
    }

    /** Start-up housekeeping; every refresh waits for it so stale state cannot race a fresh read. */
    private val housekeeping = viewModelScope.launch {
        store.clearRetiredData()
        blockStore.clearRetiredData()
        blockStore.clearExpired()
        usageStore.recordToday()
        if (store.pause.first() != null) return@launch
        ReminderScheduler.schedule(appContext, ReminderScheduler.effectiveConfig(store.config.first(), store.recoveryPlan.first()))
        TickScheduler.start(appContext)
        StatusNotifier.refreshNow(appContext)
    }

    fun notificationsGranted(): Boolean = appContext.canPostNotifications()

    fun refreshDeviceState() {
        val available = HealthConnectSleepDataSource(appContext).availability() == HealthConnectAvailability.AVAILABLE
        device.value = device.value.copy(
            notifications = notificationsGranted(),
            exactAlarm = ReminderScheduler.exactAllowed(appContext),
            serviceEnabled = BlockPolicy.serviceEnabled(appContext),
            usageAccess = usageStore.hasAccess(),
            healthAvailable = available,
        )
        if (!available) return
        viewModelScope.launch {
            val granted = runCatching {
                HealthConnectClient.getOrCreate(appContext).permissionController.getGrantedPermissions()
                    .containsAll(HealthConnectSleepDataSource(appContext).readPermissions)
            }.getOrDefault(false)
            device.value = device.value.copy(healthGranted = granted)
        }
    }

    /** Start today's budget by hand, for a day the alarm or the band did not. */
    fun startBlock() {
        viewModelScope.launch {
            val config = state.value.effectiveConfig
            blockStore.start(state.value.anchorDate, ReminderScheduler.nextOccurrence(config.wakeMinutes))
            refreshSurfaces()
        }
    }

    fun endBlock() {
        viewModelScope.launch {
            blockStore.clear()
            refreshSurfaces()
        }
    }

    fun updateConfig(config: AnchorConfig) {
        viewModelScope.launch {
            store.setConfig(config)
            ReminderScheduler.schedule(appContext, ReminderScheduler.effectiveConfig(config, store.recoveryPlan.first()))
            refreshSurfaces()
        }
    }

    fun startRecovery(step: Int) {
        viewModelScope.launch {
            val current = state.value
            val start = current.recoveryStartWake ?: return@launch
            store.startRecovery(current.config.wakeMinutes, start, step, current.anchorDate)
            ReminderScheduler.schedule(appContext, current.config.copy(wakeMinutes = start))
            refreshSurfaces()
        }
    }

    fun snoozeRecovery() {
        viewModelScope.launch {
            store.snoozeRecovery(LocalDate.now().plusDays(RecoveryPolicy.SNOOZE_DAYS))
            refreshSurfaces()
        }
    }

    fun clearRecovery() {
        viewModelScope.launch {
            store.clearRecovery()
            ReminderScheduler.schedule(appContext, store.config.first())
            refreshSurfaces()
        }
    }

    fun pauseUntil(until: LocalDate) {
        viewModelScope.launch {
            store.pauseUntil(until)
            blockStore.clear()
            ReminderScheduler.cancel(appContext)
            TickScheduler.stop(appContext)
            StatusNotifier.clear(appContext)
        }
    }

    fun resume() {
        viewModelScope.launch {
            store.resume()
            ReminderScheduler.schedule(appContext, ReminderScheduler.effectiveConfig(store.config.first(), store.recoveryPlan.first()))
            TickScheduler.start(appContext)
            refreshSurfaces()
        }
    }

    fun saveBlockDefaults(defaults: BlockDefaults) {
        viewModelScope.launch { blockStore.saveDefaults(defaults) }
    }

    /** Fill wakes from the tracker (throttled), then judge the recovery ladder with last night's sleep. */
    fun refreshHealth(force: Boolean = false) {
        viewModelScope.launch {
            housekeeping.join()
            val latest = runCatching { HealthSync.fill(appContext, if (force) 0L else HealthSync.FOREGROUND_GAP_MINUTES) }.getOrNull()
            if (latest != null) health.value = latest
            RecoveryEngine.evaluate(appContext, latest?.sleepMinutes)
            refreshSurfaces()
        }
    }

    fun refreshSchedule() {
        viewModelScope.launch {
            housekeeping.join()
            if (store.pause.first() != null) return@launch
            blockStore.clearExpired()
            DayStart.ensureBlock(appContext)
            RecoveryEngine.evaluate(appContext)
            ReminderScheduler.schedule(appContext, ReminderScheduler.effectiveConfig(store.config.first(), store.recoveryPlan.first()))
        }
    }

    fun refreshUsage() {
        viewModelScope.launch {
            usageStore.recordToday()
            refreshSurfaces()
        }
    }

    private suspend fun refreshSurfaces() {
        StatusNotifier.refreshNow(appContext)
    }
}
