package dev.amaan.anchor.reminder

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import dev.amaan.anchor.AnchorApp
import dev.amaan.anchor.MainActivity
import dev.amaan.anchor.R
import dev.amaan.anchor.core.formatClock
import dev.amaan.anchor.data.AnchorStore
import dev.amaan.anchor.notify.canPostNotifications
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDate

class ReminderReceiver : BroadcastReceiver() {

    companion object {
        const val OUT_OF_BED_NOTIFICATION_ID = 4101
        private const val WIND_DOWN_NOTIFICATION_ID = 4100
    }

    private val acceptedActions = setOf(
        ReminderScheduler.ACTION_WIND_DOWN,
        ReminderScheduler.ACTION_OUT_20,
        ReminderScheduler.ACTION_OUT_40,
        ReminderScheduler.ACTION_OUT_60,
    )

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in acceptedActions) return
        val pending = goAsync()
        val app = context.applicationContext

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val store = AnchorStore(app)
                if (store.pause.first() != null) return@launch
                val config = store.config.first()

                if (intent.action == ReminderScheduler.ACTION_WIND_DOWN) {
                    postWindDown(app, config.bedMinutes)
                } else {
                    val anchorDate = intent.getStringExtra(ReminderScheduler.EXTRA_ANCHOR_DATE)
                        ?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                        ?: return@launch
                    if (anchorDate !in store.wakeLog.first()) {
                        postOutOfBed(
                            app,
                            anchorDate,
                            intent.getIntExtra(ReminderScheduler.EXTRA_OFFSET, 20),
                        )
                    }
                }

                ReminderScheduler.schedule(app, config)
            } finally {
                pending.finish()
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun postWindDown(context: Context, bedMinutes: Int) {
        if (!context.canPostNotifications()) return
        val notification = NotificationCompat.Builder(context, AnchorApp.CHANNEL_WIND_DOWN)
            .setSmallIcon(R.drawable.ic_stat_anchor)
            .setContentTitle("wind-down")
            .setContentText("phone away. bed at ${formatClock(bedMinutes)}.")
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        NotificationManagerCompat.from(context).notify(WIND_DOWN_NOTIFICATION_ID, notification)
    }

    @SuppressLint("MissingPermission")
    private fun postOutOfBed(context: Context, anchorDate: LocalDate, offsetMinutes: Int) {
        if (!context.canPostNotifications()) return
        val confirm = PendingIntent.getBroadcast(
            context,
            4200,
            Intent(context, OutOfBedReceiver::class.java)
                .setAction(OutOfBedReceiver.ACTION_CONFIRM)
                .putExtra(ReminderScheduler.EXTRA_ANCHOR_DATE, anchorDate.toString()),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(context, AnchorApp.CHANNEL_MORNING)
            .setSmallIcon(R.drawable.ic_stat_anchor)
            .setContentTitle("out of bed?")
            .setContentText("$offsetMinutes minutes past your anchor.")
            .setContentIntent(openApp(context, 4101))
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .addAction(0, "i'm out", confirm)
            .build()
        NotificationManagerCompat.from(context).notify(OUT_OF_BED_NOTIFICATION_ID, notification)
    }

    private fun openApp(context: Context, requestCode: Int): PendingIntent = PendingIntent.getActivity(
        context,
        requestCode,
        Intent(context, MainActivity::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}
