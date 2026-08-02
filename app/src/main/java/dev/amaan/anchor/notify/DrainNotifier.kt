package dev.amaan.anchor.notify

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import dev.amaan.anchor.AnchorApp
import dev.amaan.anchor.MainActivity
import dev.amaan.anchor.R
import dev.amaan.anchor.core.Phase
import dev.amaan.anchor.core.formatClock
import dev.amaan.anchor.core.formatDuration
import dev.amaan.anchor.core.phaseAt
import dev.amaan.anchor.data.AnchorStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDateTime

object DrainNotifier {

    const val ID = 5001

    @SuppressLint("MissingPermission")
    fun refresh(context: Context, onDone: () -> Unit = {}) {
        val store = AnchorStore(context)
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val manager = NotificationManagerCompat.from(context)

                if (store.pause.first() != null) {
                    manager.cancel(ID)
                    return@launch
                }

                val session = store.session.first()
                val config = store.config.first()
                val nowMinutes = LocalDateTime.now().let { it.hour * 60 + it.minute }
                val day = phaseAt(nowMinutes, config)
                val title: String
                val body: String
                when (day.phase) {
                    Phase.NIGHT -> {
                        title = "${formatDuration(day.minutesToWake)} until ${formatClock(config.wakeMinutes)}"
                        body = "${day.percentGone}% of day gone"
                    }
                    Phase.WIND_DOWN -> {
                        title = "${formatDuration(day.minutesToBed)} until bed"
                        body = "${day.percentGone}% of day gone"
                    }
                    Phase.DAY -> {
                        title = "${formatDuration(day.sinceWake)} of today gone"
                        body = "${day.percentGone}% of day gone · bed ${formatClock(config.bedMinutes)}"
                    }
                }

                val visibleBody = session?.let { "focus: ${it.task} · $body" } ?: body

                val open = PendingIntent.getActivity(
                    context, 0,
                    Intent(context, MainActivity::class.java),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                )

                val notification = NotificationCompat.Builder(context, AnchorApp.CHANNEL_ONGOING)
                    .setSmallIcon(R.drawable.ic_stat_anchor)
                    .setContentTitle(title)
                    .setContentText(visibleBody)
                    .setContentIntent(open)
                    .setOngoing(true)
                    .setAutoCancel(false)
                    .setOnlyAlertOnce(true)
                    .setSilent(true)
                    .setShowWhen(false)
                    .setPriority(NotificationCompat.PRIORITY_LOW)
                    .setProgress(100, day.percentGone.coerceIn(0, 100), false)
                    .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                    .build()

                if (context.canPostNotifications()) {
                    runCatching { manager.notify(ID, notification) }
                }
            } finally {
                onDone()
            }
        }
    }

    fun clear(context: Context) {
        NotificationManagerCompat.from(context).cancel(ID)
    }
}
