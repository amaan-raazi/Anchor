package dev.amaan.anchor

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class AnchorApp : Application() {

    companion object {
        const val CHANNEL_ONGOING = "anchor.ongoing"

        /** Process-wide scope for refreshes started outside a lifecycle (receivers, widget, blocker). */
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }

    override fun onCreate() {
        super.onCreate()
        val nm = getSystemService(NotificationManager::class.java)
        listOf("anchor.alarm", "anchor.bed", "anchor.bed.nudge", "anchor.checkin", "anchor.wind_down", "anchor.morning").forEach {
            nm.deleteNotificationChannel(it)
        }

        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ONGOING, "screen time", NotificationManager.IMPORTANCE_LOW).apply {
                description = "today's screen time."
                setShowBadge(false)
                setSound(null, null)
            }
        )
    }
}
