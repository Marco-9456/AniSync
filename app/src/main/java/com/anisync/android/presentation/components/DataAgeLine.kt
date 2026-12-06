package com.anisync.android.presentation.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Update
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.unit.dp
import com.anisync.android.R
import com.anisync.android.data.freshness.Lifetimes
import com.anisync.android.domain.DataAge
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay

/**
 * The text for the line that says how old a screen's data is, or null while there is nothing to say.
 *
 * [DataAge] decides whether the data is old enough to mention. [hold] keeps the line away while a
 * refresh is running, because that refresh is about to replace what the line would describe. The
 * label moves on once a minute while the screen is composed and costs nothing otherwise.
 */
@Composable
fun rememberDataAgeLabel(
    fetchedAtMs: Long?,
    lifetime: () -> Duration,
    hold: Boolean = false,
): String? {
    val resources = LocalResources.current
    var tick by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(fetchedAtMs) {
        tick = System.currentTimeMillis()
        while (true) {
            delay(60.seconds)
            tick = System.currentTimeMillis()
        }
    }
    val label by remember(fetchedAtMs, hold, resources) {
        derivedStateOf {
            val now = tick
            if (hold || fetchedAtMs == null || !DataAge.shows(fetchedAtMs, now, lifetime(), Lifetimes.current)) {
                null
            } else {
                resources.getString(R.string.data_age_updated, formatRelativeTimeSeconds(resources, fetchedAtMs / 1000L))
            }
        }
    }
    return label
}

private val DataAgeRowPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 8.dp)

/**
 * The line itself. The Library pins it under its header so it stays in view however far the list
 * below has scrolled, the profile keeps it in the header that scrolls away. It grows into place and
 * shrinks away when [label] comes and goes, and keeps the last words it showed while it leaves.
 * [contentPadding] lines it up with whatever sits above it.
 */
@Composable
fun DataAgeRow(
    label: String?,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = DataAgeRowPadding,
) {
    var shown by remember { mutableStateOf("") }
    if (label != null) shown = label
    val motion = MaterialTheme.motionScheme
    AnimatedVisibility(
        visible = label != null,
        modifier = modifier,
        enter = expandVertically(motion.defaultSpatialSpec()) + fadeIn(motion.defaultEffectsSpec()),
        exit = shrinkVertically(motion.defaultSpatialSpec()) + fadeOut(motion.defaultEffectsSpec()),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(contentPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.Update,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = shown,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
