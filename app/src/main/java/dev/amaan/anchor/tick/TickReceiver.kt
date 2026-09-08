package dev.amaan.anchor.tick

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dev.amaan.anchor.AnchorApp
import dev.amaan.anchor.block.BlockStore
import dev.amaan.anchor.health.HealthSync
import dev.amaan.anchor.notify.StatusNotifier
import dev.amaan.anchor.routine.RecoveryEngine
import dev.amaan.anchor.usage.UsageSnapshotStore
import kotlinx.coroutines.launch

/** Every 15 minutes: drop an expired block, fill wakes from the tracker, judge recovery, redraw. */
class TickReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_TICK = "dev.amaan.anchor.TICK"
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_TICK) return
        val pending = goAsync()
        val app = context.applicationContext
        AnchorApp.scope.launch {
            try {
                BlockStore(app).clearExpired()
                UsageSnapshotStore(app).recordToday()
                val latest = runCatching { HealthSync.fill(app) }.getOrNull()
                RecoveryEngine.evaluate(app, latest?.sleepMinutes)
                StatusNotifier.refreshNow(app)
            } finally {
                pending.finish()
            }
        }
    }
}
