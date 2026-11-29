package com.anisync.android.presentation.components

import androidx.compose.foundation.Canvas
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * A single outlined star whose left-to-right fill represents a 0–100 score.
 * The full outline remains visible even when the fill is partial or empty.
 */
@androidx.compose.runtime.Composable
fun ScoreStar(
    score: Double,
    tint: Color = communityScoreTint(score),
    modifier: Modifier = Modifier
) {
    val fillFraction = (score.coerceIn(0.0, 100.0) / 100.0).toFloat()
    Canvas(modifier = modifier) {
        val centerX = size.width / 2f
        val centerY = size.height / 2f
        val outerRadius = min(size.width, size.height) * 0.46f
        val innerRadius = outerRadius * 0.46f
        val starPath = Path().apply {
            for (point in 0 until 10) {
                val angle = -PI / 2.0 + point * PI / 5.0
                val radius = if (point % 2 == 0) outerRadius else innerRadius
                val x = centerX + cos(angle).toFloat() * radius
                val y = centerY + sin(angle).toFloat() * radius
                if (point == 0) moveTo(x, y) else lineTo(x, y)
            }
            close()
        }

        clipRect(right = size.width * fillFraction) {
            drawPath(path = starPath, color = tint)
        }
        drawPath(
            path = starPath,
            color = tint,
            style = Stroke(width = min(size.width, size.height) * 0.065f, join = StrokeJoin.Round)
        )
    }
}
