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
import dev.amaan.anchor.core.formatDuration
import dev.amaan.anchor.data.AnchorStore
import dev.amaan.anchor.usage.UsageSnapshotStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDate

/** The persistent line: today's screen time. Nothing else. */
object StatusNotifier {

    const val ID = 5001

    fun refresh(context: Context) {
        AnchorApp.scope.launch { refreshNow(context) }
    }

    @SuppressLint("MissingPermission")
    suspend fun refreshNow(context: Context) {
        val manager = NotificationManagerCompat.from(context)
        if (AnchorStore(context).pause.first() != null) {
            manager.cancel(ID)
            return
        }
        val usageStore = UsageSnapshotStore(context)
        val today = usageStore.snapshots.first().filter { it.date == LocalDate.now() }
        val title = if (usageStore.hasAccess()) "screen time ${formatDuration(today.sumOf { it.minutes })}" else "screen time · allow usage access"

        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(context, AnchorApp.CHANNEL_ONGOING)
            .setSmallIcon(R.drawable.ic_stat_anchor)
            .setContentTitle(title)
            .setContentIntent(open)
            .setOngoing(true)
            .setAutoCancel(false)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setShowWhen(false)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .build()
        if (context.canPostNotifications()) runCatching { manager.notify(ID, notification) }
    }

    fun clear(context: Context) {
        NotificationManagerCompat.from(context).cancel(ID)
    }
}
