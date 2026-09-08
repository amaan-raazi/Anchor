package dev.amaan.anchor.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dev.amaan.anchor.AnchorApp
import dev.amaan.anchor.data.AnchorStore
import dev.amaan.anchor.notify.StatusNotifier
import dev.amaan.anchor.tick.TickScheduler
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class ReminderBootReceiver : BroadcastReceiver() {

    private val acceptedActions = setOf(
        Intent.ACTION_BOOT_COMPLETED,
        Intent.ACTION_MY_PACKAGE_REPLACED,
        Intent.ACTION_TIME_CHANGED,
        Intent.ACTION_TIMEZONE_CHANGED,
    )

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in acceptedActions) return
        val pending = goAsync()
        val app = context.applicationContext

        AnchorApp.scope.launch {
            try {
                val store = AnchorStore(app)
                if (store.pause.first() != null) {
                    ReminderScheduler.cancel(app)
                    TickScheduler.stop(app)
                    StatusNotifier.clear(app)
                } else {
                    ReminderScheduler.schedule(app, ReminderScheduler.effectiveConfig(store.config.first(), store.recoveryPlan.first()))
                    TickScheduler.start(app)
                    StatusNotifier.refreshNow(app)
                }
            } finally {
                pending.finish()
            }
        }
    }
}
