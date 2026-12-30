package com.anisync.android.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.anisync.android.R
import com.anisync.android.presentation.util.communityScoreLabel
import com.anisync.android.ui.theme.StarGold

/** A score on artwork, with its own dark scrim and white text because no surface is behind it. */
@Composable
fun CoverScoreBadge(
    label: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = Icons.Default.Star,
    iconTint: Color = StarGold
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color.Black.copy(alpha = 0.55f))
            .padding(horizontal = 6.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(11.dp)
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

/**
 * AniList's average score for a title, nothing while it has none. On the viewer's own covers the
 * gold star is their score, so there [besideOwnScore] trades it for the people the average is from.
 */
@Composable
fun AverageScoreBadge(
    averageScore: Int?,
    modifier: Modifier = Modifier,
    besideOwnScore: Boolean = false
) {
    val score = communityScoreLabel(averageScore) ?: return
    val description = stringResource(R.string.a11y_average_score, score)
    CoverScoreBadge(
        label = score,
        icon = if (besideOwnScore) Icons.Default.Group else Icons.Default.Star,
        iconTint = if (besideOwnScore) Color.White else StarGold,
        modifier = modifier.clearAndSetSemantics { contentDescription = description }
    )
}
