package dev.amaan.anchor.tick

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dev.amaan.anchor.notify.DrainNotifier
import dev.amaan.anchor.widget.AnchorWidgetProvider

class TickReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_TICK = "dev.amaan.anchor.TICK"

        fun refreshNow(context: Context) {
            context.sendBroadcast(
                Intent(context, TickReceiver::class.java).setAction(ACTION_TICK)
            )
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_TICK) return
        val pending = goAsync()
        val app = context.applicationContext
        DrainNotifier.refresh(app) {
            AnchorWidgetProvider.refresh(app) { pending.finish() }
        }
    }
}
