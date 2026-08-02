package dev.amaan.anchor.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.core.graphics.createBitmap

object RingBitmap {

    private const val SIZE = 360
    private const val STROKE = 26f

    fun render(
        fraction: Float,
        ringColor: Int,
        textColor: Int,
        big: String,
        small: String,
        detail: String? = null,
        windDownFraction: Float,
        dimmed: Boolean = false,
    ): Bitmap {
        val bitmap = createBitmap(SIZE, SIZE)
        val canvas = Canvas(bitmap)
        val centre = SIZE / 2f
        val radius = centre - STROKE / 2f - 4f
        val box = RectF(centre - radius, centre - radius, centre + radius, centre + radius)

        val track = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = STROKE
            color = ringColor
            alpha = 45
        }
        canvas.drawArc(box, 0f, 360f, false, track)

        val progress = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = STROKE
            strokeCap = Paint.Cap.ROUND
            color = ringColor
            alpha = if (dimmed) 110 else 255
        }
        canvas.drawArc(box, -90f, 360f * fraction.coerceIn(0f, 1f), false, progress)

        if (windDownFraction in 0f..1f) {
            val tick = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 4f
                color = ringColor
                alpha = 140
            }
            val angle = Math.toRadians((360f * windDownFraction - 90f).toDouble())
            val inner = radius - STROKE * 0.75f
            val outer = radius + STROKE * 0.75f
            canvas.drawLine(
                centre + (inner * Math.cos(angle)).toFloat(),
                centre + (inner * Math.sin(angle)).toFloat(),
                centre + (outer * Math.cos(angle)).toFloat(),
                centre + (outer * Math.sin(angle)).toFloat(),
                tick,
            )
        }

        val bigPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textColor
            alpha = if (dimmed) 110 else 255
            textSize = 74f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
        }
        val smallPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textColor
            alpha = if (dimmed) 100 else 180
            textSize = 30f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
        }
        val detailPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textColor
            alpha = if (dimmed) 100 else 220
            textSize = 24f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }

        val bigOffset = (bigPaint.descent() + bigPaint.ascent()) / 2f
        canvas.drawText(big, centre, centre - bigOffset - 14f, bigPaint)
        canvas.drawText(small, centre, centre + 46f, smallPaint)
        detail?.takeIf { it.isNotBlank() }?.let {
            val label = if (it.length <= 24) it else it.take(23) + "…"
            canvas.drawText(label, centre, centre + 82f, detailPaint)
        }

        return bitmap
    }
}
