package com.anisync.android.presentation.forum.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

private val ForumCategoryColors = mapOf(
    "general" to Color(0xFF4EA3E6),
    "recommendation" to Color(0xFFB85AC8),
    "recommendations" to Color(0xFFB85AC8),
    "anime" to Color(0xFF00AAFF),
    "manga" to Color(0xFF4CB050),
    "music" to Color(0xFF607D8B),
    "forum games" to Color(0xFFFF9700),
    "release discussion" to Color(0xFF673AB7),
    "site announcement" to Color(0xFFE91E63),
    "site announcements" to Color(0xFFE91E63),
    "event" to Color(0xFFF04FFF),
    "events" to Color(0xFFF04FFF),
    "news" to Color(0xFF009688),
    "gaming" to Color(0xFF2424A9),
    "visual novel" to Color(0xFF4BB3B9),
    "visual novels" to Color(0xFF4BB3B9),
    "light novel" to Color(0xFF4BB3B9),
    "light novels" to Color(0xFF4BB3B9),
    "site feedback" to Color(0xFFFB471E),
    "bug reports" to Color(0xFFEF3051),
    "anilist app" to Color(0xFF2B4C69),
    "anilist apps" to Color(0xFF2B4C69)
)

private val TagShape = RoundedCornerShape(8.dp)

@Composable
fun ForumCategoryTag(name: String, onClick: (() -> Unit)? = null) {
    val color = ForumCategoryColors[name.trim().lowercase()]
        ?: MaterialTheme.colorScheme.primary
    Surface(shape = TagShape, color = color, contentColor = Color.White, modifier = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier) {
        Text(
            text = name,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun parseImageColor(imageColor: String?): Color? {
    val hex = imageColor?.trim()?.removePrefix("#") ?: return null
    if (hex.length != 6) return null
    val rgb = hex.toLongOrNull(16)?.takeIf { it in 0..0xFFFFFF }?.toInt() ?: return null
    return Color(0xFF000000.toInt() or rgb)
}

@Composable
fun ForumMediaCategoryTag(title: String, imageColor: String?, onClick: (() -> Unit)? = null) {
    val color = parseImageColor(imageColor) ?: MaterialTheme.colorScheme.secondary
    val contentColor = if (color.luminance() > 0.55f) Color.Black else Color.White
    Surface(shape = TagShape, color = color, contentColor = contentColor, modifier = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}
