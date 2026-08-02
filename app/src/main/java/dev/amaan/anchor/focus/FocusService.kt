package dev.amaan.anchor.focus

import android.annotation.SuppressLint
import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import dev.amaan.anchor.AnchorApp
import dev.amaan.anchor.MainActivity
import dev.amaan.anchor.R
import dev.amaan.anchor.core.formatDuration
import dev.amaan.anchor.core.phaseAt
import dev.amaan.anchor.data.AnchorStore
import dev.amaan.anchor.notify.DrainNotifier
import dev.amaan.anchor.notify.canPostNotifications
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.LocalDateTime

class FocusService : Service() {

    companion object {
        const val ACTION_START = "dev.amaan.anchor.FOCUS_START"
        const val ACTION_STOP = "dev.amaan.anchor.FOCUS_STOP"
        const val ONGOING_ID = DrainNotifier.ID
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private lateinit var store: AnchorStore
    private var tickerJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        store = AnchorStore(applicationContext)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }

        startForeground(ONGOING_ID, buildOngoing("focus starting", "", 0))
        runTicker()
        return START_STICKY
    }

    @SuppressLint("MissingPermission")
    private fun runTicker() {
        tickerJob?.cancel()
        tickerJob = scope.launch {
            while (isActive) {
                val session = store.session.first()
                if (session == null) {
                    stopSelf()
                    return@launch
                }

                val config = store.config.first()
                val now = System.currentTimeMillis()
                val elapsedMinutes = ((now - session.startedAt) / 60_000L).toInt()
                val nowMinutes = LocalDateTime.now().let { it.hour * 60 + it.minute }
                val day = phaseAt(nowMinutes, config)
                if (canPostNotifications()) {
                    NotificationManagerCompat.from(this@FocusService).notify(
                        ONGOING_ID,
                        buildOngoing(
                            title = session.task,
                            body = buildString {
                                append(formatDuration(elapsedMinutes)).append(" in")
                                append(" · ").append(day.percentGone).append("% of day gone")
                            },
                            progress = day.percentGone,
                        ),
                    )
                }

                delay(30_000)
            }
        }
    }

    private fun buildOngoing(title: String, body: String, progress: Int): Notification {
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val done = PendingIntent.getBroadcast(
            this,
            1,
            Intent(this, FocusActionReceiver::class.java).setAction(FocusActionReceiver.ACTION_DONE),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        return NotificationCompat.Builder(this, AnchorApp.CHANNEL_ONGOING)
            .setSmallIcon(R.drawable.ic_stat_anchor)
            .setContentTitle(title)
            .setContentText(body)
            .setContentIntent(open)
            .setOngoing(true)
            .setAutoCancel(false)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setShowWhen(false)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setProgress(100, progress.coerceIn(0, 100), false)
            .addAction(0, "done", done)
            .build()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
        DrainNotifier.refresh(applicationContext)
    }
}
