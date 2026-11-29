package com.anisync.android.presentation.components

import androidx.compose.ui.graphics.Color
import com.anisync.android.domain.ScoreFormat
import com.anisync.android.domain.max

private data class ScoreColorStop(val score: Double, val color: Color)

/** Continuous AniList score gradient shared by every score label and star. */
private val scoreColorStops = listOf(
    ScoreColorStop(0.0, Color(0xFF910E23)),
    ScoreColorStop(10.0, Color(0xFFB41423)),
    ScoreColorStop(20.0, Color(0xFFCD1826)),
    ScoreColorStop(30.0, Color(0xFFE11E2A)),
    ScoreColorStop(40.0, Color(0xFFF2262D)),
    ScoreColorStop(50.0, Color(0xFFFF3030)),
    ScoreColorStop(58.0, Color(0xFFFF6416)),
    ScoreColorStop(65.0, Color(0xFFFF960F)),
    ScoreColorStop(70.0, Color(0xFFF0BE0F)),
    ScoreColorStop(75.0, Color(0xFF8BEA24)),
    ScoreColorStop(80.0, Color(0xFF19D438)),
    ScoreColorStop(85.0, Color(0xFF00BE30)),
    ScoreColorStop(90.0, Color(0xFF00BE41)),
    ScoreColorStop(95.0, Color(0xFF00B94C)),
    ScoreColorStop(100.0, Color(0xFF00B455))
)

/** Returns the approved continuously interpolated color for an AniList score (0–100). */
fun communityScoreTint(score: Double): Color {
    val value = score.coerceIn(0.0, 100.0)
    val upperIndex = scoreColorStops.indexOfFirst { it.score >= value }
    if (upperIndex <= 0) return scoreColorStops.first().color
    val lower = scoreColorStops[upperIndex - 1]
    val upper = scoreColorStops[upperIndex]
    val fraction = ((value - lower.score) / (upper.score - lower.score)).toFloat()
    return Color(
        red = lower.color.red + (upper.color.red - lower.color.red) * fraction,
        green = lower.color.green + (upper.color.green - lower.color.green) * fraction,
        blue = lower.color.blue + (upper.color.blue - lower.color.blue) * fraction,
        alpha = lower.color.alpha + (upper.color.alpha - lower.color.alpha) * fraction
    )
}

/** Converts a personal score to the same 0–100 scale used by the gradient and star fill. */
fun personalScoreProgress(score: Double, format: ScoreFormat): Double =
    (score / format.max * 100.0).coerceIn(0.0, 100.0)

/** Applies the shared gradient to a personal score's own scoring format. */
fun personalScoreTint(score: Double, format: ScoreFormat): Color =
    communityScoreTint(personalScoreProgress(score, format))
