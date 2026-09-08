package dev.amaan.anchor.block

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

/**
 * The stop screen, drawn as an accessibility overlay so it appears over the blocked app on every
 * device without needing to start an activity from the background. Plain views; Compose needs a
 * lifecycle a service window does not have.
 */
class StopOverlay(private val context: Context, private val onDismiss: () -> Unit) {

    private val windowManager = context.getSystemService(WindowManager::class.java)
    private var view: View? = null

    val isShowing: Boolean get() = view != null

    fun show(label: String, back: String?, summary: String?) {
        if (view != null) return
        val root = object : FrameLayout(context) {
            override fun dispatchKeyEvent(event: KeyEvent): Boolean {
                if (event.keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) { onDismiss(); return true }
                return super.dispatchKeyEvent(event)
            }
        }.apply {
            setBackgroundColor(BG)
            isClickable = true
        }
        val column = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(32), 0, dp(32), 0)
        }
        column.addView(text("anchor", 10f, DIMMER).apply { letterSpacing = 0.14f })
        column.addView(space(18))
        column.addView(text(label.lowercase(), 30f, FG, Typeface.create("sans-serif-light", Typeface.NORMAL)))
        column.addView(space(6))
        column.addView(text("budget used", 14f, DIM))
        back?.let { column.addView(space(2)); column.addView(text("back $it", 14f, DIM)) }
        summary?.let { column.addView(space(10)); column.addView(text(it, 12f, DIMMER)) }
        column.addView(space(36))
        column.addView(
            TextView(context).apply {
                text = "ok"
                setTextColor(BG)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                gravity = Gravity.CENTER
                background = GradientDrawable().apply { setColor(ACCENT); cornerRadius = dp(11).toFloat() }
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(50))
                setOnClickListener { onDismiss() }
            },
        )
        root.addView(column, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER))

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.OPAQUE,
        )
        runCatching { windowManager.addView(root, params); view = root }
    }

    fun hide() {
        view?.let { runCatching { windowManager.removeView(it) } }
        view = null
    }

    private fun text(value: String, sp: Float, colour: Int, face: Typeface? = null) = TextView(context).apply {
        text = value
        setTextColor(colour)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        gravity = Gravity.CENTER
        face?.let { typeface = it }
    }

    private fun space(dps: Int) = View(context).apply { layoutParams = LinearLayout.LayoutParams(0, dp(dps)) }

    private fun dp(value: Int): Int = (value * context.resources.displayMetrics.density).toInt()

    private companion object {
        val BG = Color.parseColor("#0D0A14")
        val FG = Color.parseColor("#EFEAF7")
        val DIM = Color.parseColor("#9F92BD")
        val DIMMER = Color.parseColor("#5E5078")
        val ACCENT = Color.parseColor("#9B72E0")
    }
}
