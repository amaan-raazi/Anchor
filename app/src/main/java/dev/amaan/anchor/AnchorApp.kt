package dev.amaan.anchor

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.media.AudioAttributes
import android.media.RingtoneManager

class AnchorApp : Application() {

    companion object {
        const val CHANNEL_ONGOING = "anchor.ongoing"
        const val CHANNEL_WIND_DOWN = "anchor.wind_down"
        const val CHANNEL_MORNING = "anchor.morning"
    }

    override fun onCreate() {
        super.onCreate()
        val nm = getSystemService(NotificationManager::class.java)
        listOf("anchor.alarm", "anchor.bed", "anchor.bed.nudge", "anchor.checkin").forEach {
            nm.deleteNotificationChannel(it)
        }

        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ONGOING, "anchor status", NotificationManager.IMPORTANCE_LOW).apply {
                description = "persistent day remaining and current focus task."
                setShowBadge(false)
                setSound(null, null)
            }
        )

        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_WIND_DOWN, "wind-down", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "one reminder before the configured bedtime."
            }
        )

        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_MORNING, "out-of-bed checks", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "checks at 20, 40 and 60 minutes after the wake anchor."
                enableVibration(true)
                setSound(
                    RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
            }
        )
    }
}
