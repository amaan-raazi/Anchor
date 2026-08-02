package dev.amaan.anchor.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import androidx.core.graphics.toColorInt
import dev.amaan.anchor.MainActivity
import dev.amaan.anchor.R
import dev.amaan.anchor.core.Phase
import dev.amaan.anchor.core.formatDuration
import dev.amaan.anchor.core.forward
import dev.amaan.anchor.core.phaseAt
import dev.amaan.anchor.data.AnchorStore
import dev.amaan.anchor.data.WidgetColour
import dev.amaan.anchor.tick.TickScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDateTime

class AnchorWidgetProvider : AppWidgetProvider() {

    companion object {
        private val purple = "#966FD6".toColorInt()

        fun refresh(context: Context, onDone: () -> Unit = {}) {
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    refreshNow(context)
                } finally {
                    onDone()
                }
            }
        }

        suspend fun refreshNow(context: Context) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val ids = manager.getAppWidgetIds(
                ComponentName(context, AnchorWidgetProvider::class.java)
            )
            if (ids.isNotEmpty()) render(context, manager, ids)
        }

        suspend fun refreshWidget(context: Context, appWidgetId: Int) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            render(context, manager, intArrayOf(appWidgetId))
        }

        private suspend fun render(context: Context, manager: AppWidgetManager, ids: IntArray) {
            val store = AnchorStore(context)
            val paused = store.pause.first()
            val session = store.session.first()
            val config = store.config.first()
            val nowMinutes = LocalDateTime.now().let { it.hour * 60 + it.minute }
            val day = phaseAt(nowMinutes, config)

            val big: String
            val small: String
            val fraction: Float
            val detail: String?

            if (paused != null) {
                big = "—"
                small = "paused"
                fraction = 1f
                detail = null
            } else {
                when (day.phase) {
                    Phase.NIGHT -> {
                        big = formatDuration(day.minutesToWake)
                        small = "${day.percentGone}% of day gone"
                    }
                    Phase.WIND_DOWN -> {
                        big = formatDuration(day.minutesToBed)
                        small = "${day.percentGone}% of day gone"
                    }
                    Phase.DAY -> {
                        big = formatDuration(day.sinceWake)
                        small = "${day.percentGone}% of day gone"
                    }
                }
                fraction = day.fractionRemaining
                detail = session?.task?.let { "focus: $it" }
            }

            val windFraction = if (paused != null || day.phase == Phase.NIGHT) -1f
            else forward(config.wakeMinutes, config.windStartMinutes).toFloat() /
                config.wakingMinutes.coerceAtLeast(1)

            val open = PendingIntent.getActivity(
                context,
                0,
                Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )

            ids.forEach { appWidgetId ->
                val bitmap = RingBitmap.render(
                    fraction = fraction,
                    ringColor = purple,
                    textColor = WidgetPreferences.get(context, appWidgetId).toArgb(),
                    big = big,
                    small = small,
                    detail = detail,
                    windDownFraction = windFraction,
                    dimmed = paused != null,
                )
                val views = RemoteViews(context.packageName, R.layout.widget_anchor).apply {
                    setImageViewBitmap(R.id.widget_ring, bitmap)
                    setOnClickPendingIntent(R.id.widget_root, open)
                }
                runCatching { manager.updateAppWidget(appWidgetId, views) }
            }
        }
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                render(context, appWidgetManager, appWidgetIds)
            } finally {
                pending.finish()
            }
        }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        appWidgetIds.forEach { WidgetPreferences.remove(context, it) }
    }

    override fun onEnabled(context: Context) {
        TickScheduler.start(context)
    }

    override fun onDisabled(context: Context) {
    }
}

private fun WidgetColour.toArgb(): Int = when (this) {
    WidgetColour.PURPLE -> "#966FD6".toColorInt()
    WidgetColour.WHITE -> "#ECEAE7".toColorInt()
    WidgetColour.BLACK -> "#0B0A0D".toColorInt()
}
