package dev.amaan.anchor.ui

import android.app.Application
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.amaan.anchor.core.AnchorConfig
import dev.amaan.anchor.core.AnchorShift
import dev.amaan.anchor.core.DayState
import dev.amaan.anchor.core.phaseAt
import dev.amaan.anchor.data.AnchorStore
import dev.amaan.anchor.data.Pause
import dev.amaan.anchor.data.FocusSession
import dev.amaan.anchor.focus.FocusService
import dev.amaan.anchor.notify.DrainNotifier
import dev.amaan.anchor.reminder.ReminderReceiver
import dev.amaan.anchor.reminder.ReminderScheduler
import dev.amaan.anchor.tick.TickScheduler
import dev.amaan.anchor.widget.AnchorWidgetProvider
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime

data class AnchorUiState(
    val config: AnchorConfig = AnchorConfig.DEFAULT,
    val day: DayState = phaseAt(LocalDateTime.now().let { it.hour * 60 + it.minute }),
    val session: FocusSession? = null,
    val wakeLog: Map<LocalDate, Int> = emptyMap(),
    val anchorDate: LocalDate = LocalDate.now(),
    val nowMinutes: Int = LocalDateTime.now().let { it.hour * 60 + it.minute },
    val pause: Pause? = null,
    val pausedDays: Set<LocalDate> = emptySet(),
    val targetWake: Int? = null,
    val shiftProgress: AnchorShift.Progress? = null,
) {
    val isPaused: Boolean get() = pause != null
    val isShifting: Boolean get() = targetWake != null && targetWake != config.wakeMinutes

    val streak: Int
        get() {
            var count = 0
            var date = anchorDate
            var index = 0
            while (index < 400) {
                if (date in pausedDays || pause?.covers(date) == true) {
                    date = date.minusDays(1); index++; continue
                }
                val logged = wakeLog[date]
                if (logged == null) {
                    if (index == 0) { date = date.minusDays(1); index++; continue }
                    break
                }
                if (AnchorShift.isHit(config.wakeMinutes, logged)) count++ else break
                date = date.minusDays(1)
                index++
            }
            return count
        }

    val recentWakes: List<Int?>
        get() = (6 downTo 0).map { wakeLog[anchorDate.minusDays(it.toLong())] }

    val loggedToday: Boolean get() = wakeLog.containsKey(anchorDate)
}

class AnchorViewModel(app: Application) : AndroidViewModel(app) {

    private val appContext: Context = app.applicationContext

    private val store = AnchorStore(appContext)
    private val ticker = MutableStateFlow(LocalDateTime.now().let { it.hour * 60 + it.minute })

    private val supportingState = combine(
        store.pause, store.pausedDays, store.targetWake, store.lastShift,
    ) { pause, pausedDays, target, lastShift ->
        Extras(pause, pausedDays, target, lastShift)
    }

    val state: StateFlow<AnchorUiState> = combine(
        combine(store.config, store.session, store.wakeLog, ticker) { c, s, w, n ->
            BaseState(c, s, w, n)
        },
        supportingState,
    ) { base, supporting ->
        AnchorUiState(
            config = base.config,
            day = phaseAt(base.now, base.config),
            session = base.session,
            wakeLog = base.wakeLog,
            anchorDate = ReminderScheduler.closestAnchorDate(base.config.wakeMinutes),
            nowMinutes = base.now,
            pause = supporting.pause,
            pausedDays = supporting.pausedDays,
            targetWake = supporting.target,
            shiftProgress = supporting.target?.let {
                AnchorShift.progress(
                    wakeLog = base.wakeLog,
                    anchorMinutes = base.config.wakeMinutes,
                    targetMinutes = it,
                    today = LocalDate.now(),
                    lastShift = supporting.lastShift,
                    pausedDays = supporting.pausedDays,
                )
            },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AnchorUiState())

    init {
        viewModelScope.launch {
            while (isActive) {
                ticker.value = LocalDateTime.now().let { it.hour * 60 + it.minute }
                delay(10_000)
            }
        }
        viewModelScope.launch {
            store.clearRetiredData()
            if (store.pause.first() != null) return@launch
            evaluateShift()
            ReminderScheduler.schedule(appContext, store.config.first())
            TickScheduler.start(appContext)
        }
    }

    fun startSession(task: String) {
        if (task.isBlank()) return
        viewModelScope.launch {
            store.startSession(task.trim())
            AnchorWidgetProvider.refreshNow(appContext)
            ContextCompat.startForegroundService(
                appContext,
                Intent(appContext, FocusService::class.java).setAction(FocusService.ACTION_START),
            )
        }
    }

    fun endSession() {
        viewModelScope.launch {
            store.endSession()
            val serviceIntent = Intent(appContext, FocusService::class.java)
            appContext.stopService(serviceIntent)
            DrainNotifier.refresh(appContext)
            AnchorWidgetProvider.refreshNow(appContext)
        }
    }

    fun logWakeNow() {
        val now = LocalDateTime.now()
        viewModelScope.launch {
            val config = store.config.first()
            val anchorDate = ReminderScheduler.closestAnchorDate(config.wakeMinutes)
            store.logWake(anchorDate, now.hour * 60 + now.minute)
            NotificationManagerCompat.from(appContext)
                .cancel(ReminderReceiver.OUT_OF_BED_NOTIFICATION_ID)
        }
    }

    fun pauseUntil(until: LocalDate) {
        viewModelScope.launch {
            store.endSession()
            store.pauseUntil(until)
            ReminderScheduler.cancel(appContext)
            TickScheduler.stop(appContext)
            DrainNotifier.clear(appContext)
            val focusIntent = Intent(appContext, FocusService::class.java)
            appContext.stopService(focusIntent)
            AnchorWidgetProvider.refreshNow(appContext)
        }
    }

    fun resume() {
        viewModelScope.launch {
            store.resume()
            ReminderScheduler.schedule(appContext, store.config.first())
            TickScheduler.start(appContext)
            AnchorWidgetProvider.refreshNow(appContext)
        }
    }

    private suspend fun evaluateShift() {
        if (store.pause.first() != null) return
        val target = store.targetWake.first() ?: return
        val config = store.config.first()
        val next = AnchorShift.nextAnchor(
            wakeLog = store.wakeLog.first(),
            anchorMinutes = config.wakeMinutes,
            targetMinutes = target,
            today = LocalDate.now(),
            lastShift = store.lastShift.first(),
            pausedDays = store.pausedDays.first(),
        ) ?: return

        store.applyShift(next)
    }

    fun setTargetWake(minutes: Int?) {
        viewModelScope.launch { store.setTargetWake(minutes) }
    }

    fun updateConfig(config: AnchorConfig) {
        viewModelScope.launch {
            store.setConfig(config)
            ReminderScheduler.schedule(appContext, config)
        }
    }
}

private data class BaseState(
    val config: dev.amaan.anchor.core.AnchorConfig,
    val session: dev.amaan.anchor.data.FocusSession?,
    val wakeLog: Map<java.time.LocalDate, Int>,
    val now: Int,
)

private data class Extras(
    val pause: dev.amaan.anchor.data.Pause?,
    val pausedDays: Set<java.time.LocalDate>,
    val target: Int?,
    val lastShift: java.time.LocalDate?,
)
