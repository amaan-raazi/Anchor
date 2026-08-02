package dev.amaan.anchor.widget

import android.content.Context
import dev.amaan.anchor.data.WidgetColour

object WidgetPreferences {
    private const val NAME = "anchor_widgets"

    fun get(context: Context, appWidgetId: Int): WidgetColour {
        val stored = preferences(context).getString(key(appWidgetId), null)
        return WidgetColour.entries.firstOrNull { it.name == stored } ?: WidgetColour.PURPLE
    }

    fun set(context: Context, appWidgetId: Int, colour: WidgetColour) {
        preferences(context).edit().putString(key(appWidgetId), colour.name).apply()
    }

    fun remove(context: Context, appWidgetId: Int) {
        preferences(context).edit().remove(key(appWidgetId)).apply()
    }

    private fun preferences(context: Context) =
        context.getSharedPreferences(NAME, Context.MODE_PRIVATE)

    private fun key(appWidgetId: Int) = "colour_$appWidgetId"
}
