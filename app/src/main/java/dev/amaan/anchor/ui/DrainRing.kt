package dev.amaan.anchor.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun DrainRing(
    fraction: Float,
    color: Color,
    windDownFraction: Float,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val animatedFraction by animateFloatAsState(
        targetValue = fraction.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 900),
        label = "drain",
    )
    val animatedColor by animateColorAsState(
        targetValue = color,
        animationSpec = tween(durationMillis = 800),
        label = "phase",
    )

    Box(
        modifier = modifier
            .fillMaxWidth(0.72f)
            .aspectRatio(1f),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokeWidth = size.minDimension * 0.085f
            val inset = strokeWidth / 2f
            val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
            val topLeft = Offset(inset, inset)

            drawArc(
                color = AnchorLine,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth),
            )

            drawArc(
                color = animatedColor,
                startAngle = -90f,
                sweepAngle = 360f * animatedFraction,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
            )

            if (windDownFraction in 0f..1f) {
                val radius = (size.minDimension - strokeWidth) / 2f
                val angleRad = Math.toRadians((360f * windDownFraction - 90f).toDouble())
                val cx = size.width / 2f
                val cy = size.height / 2f
                val inner = radius - strokeWidth * 0.75f
                val outer = radius + strokeWidth * 0.75f
                drawLine(
                    color = AnchorDimmer,
                    start = Offset(
                        cx + inner * cos(angleRad).toFloat(),
                        cy + inner * sin(angleRad).toFloat(),
                    ),
                    end = Offset(
                        cx + outer * cos(angleRad).toFloat(),
                        cy + outer * sin(angleRad).toFloat(),
                    ),
                    strokeWidth = 2.dp.toPx(),
                )
            }
        }
        content()
    }
}
