package dev.amaan.anchor.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import dev.amaan.anchor.data.AnchorStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime

class OutOfBedReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_CONFIRM = "dev.amaan.anchor.CONFIRM_OUT_OF_BED"
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_CONFIRM) return
        val anchorDate = intent.getStringExtra(ReminderScheduler.EXTRA_ANCHOR_DATE)
            ?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            ?: return
        val pending = goAsync()
        val app = context.applicationContext

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val now = LocalDateTime.now()
                AnchorStore(app).logWake(anchorDate, now.hour * 60 + now.minute)
                NotificationManagerCompat.from(app)
                    .cancel(ReminderReceiver.OUT_OF_BED_NOTIFICATION_ID)
            } finally {
                pending.finish()
            }
        }
    }
}
