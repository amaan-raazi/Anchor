package dev.amaan.anchor.focus

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dev.amaan.anchor.data.AnchorStore
import dev.amaan.anchor.notify.DrainNotifier
import dev.amaan.anchor.widget.AnchorWidgetProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class FocusActionReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_DONE = "dev.amaan.anchor.FOCUS_DONE"
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_DONE) return
        val pending = goAsync()
        val app = context.applicationContext

        CoroutineScope(Dispatchers.IO).launch {
            try {
                AnchorStore(app).endSession()
                app.stopService(Intent(app, FocusService::class.java))
                DrainNotifier.refresh(app)
                AnchorWidgetProvider.refreshNow(app)
            } finally {
                pending.finish()
            }
        }
    }
}
