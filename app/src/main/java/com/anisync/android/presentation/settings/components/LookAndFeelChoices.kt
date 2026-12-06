package com.anisync.android.presentation.settings.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.anisync.android.R
import com.anisync.android.data.DisplaySize
import com.anisync.android.data.NavBarStyle
import com.anisync.android.data.ThemeMode
import com.anisync.android.presentation.settings.SettingsBlock
import com.anisync.android.presentation.settings.SettingsChoiceTile

/**
 * The tile pickers Look and Feel lists, kept here so onboarding offers the same controls instead of
 * a lookalike. Each is a bare row of [SettingsChoiceTile]s, which Look and Feel sets in a
 * [SettingsBlock] like the rows around it.
 */
@Composable
fun ThemeModeChoices(
    selected: ThemeMode,
    onSelect: (ThemeMode) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(modifier = modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ThemeMode.entries.forEach { mode ->
            ThemeModeTile(mode = mode, selected = selected == mode, onClick = { onSelect(mode) })
        }
    }
}

@Composable
fun DisplaySizeChoices(
    selected: DisplaySize,
    onSelect: (DisplaySize) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(modifier = modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        DisplaySize.entries.forEach { size ->
            DisplaySizeTile(size = size, current = selected, selected = selected == size, onClick = { onSelect(size) })
        }
    }
}

@Composable
fun NavBarStyleChoices(
    selected: NavBarStyle,
    onSelect: (NavBarStyle) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(modifier = modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        NavBarStyle.entries.forEach { style ->
            NavBarStyleTile(style = style, selected = selected == style, onClick = { onSelect(style) })
        }
    }
}

@Composable
private fun RowScope.ThemeModeTile(mode: ThemeMode, selected: Boolean, onClick: () -> Unit) {
    val (icon, label) = when (mode) {
        ThemeMode.LIGHT -> Icons.Default.WbSunny to R.string.theme_light
        ThemeMode.DARK -> Icons.Default.DarkMode to R.string.theme_dark
        ThemeMode.SYSTEM -> Icons.Default.Smartphone to R.string.theme_system
    }
    SettingsChoiceTile(selected = selected, onClick = onClick, modifier = Modifier.weight(1f)) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(vertical = 16.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) LocalContentColor.current else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(text = stringResource(label), style = MaterialTheme.typography.labelLarge)
        }
    }
}

/**
 * "Aa" as it will look at [size]. The page is already drawn at [current], so the sample is sized
 * relative to it and the selected tile always shows text at today's size.
 */
@Composable
private fun RowScope.DisplaySizeTile(
    size: DisplaySize,
    current: DisplaySize,
    selected: Boolean,
    onClick: () -> Unit
) {
    val label = when (size) {
        DisplaySize.SMALL -> R.string.display_size_small
        DisplaySize.DEFAULT -> R.string.display_size_default
        DisplaySize.LARGE -> R.string.display_size_large
        DisplaySize.LARGER -> R.string.display_size_larger
    }
    SettingsChoiceTile(selected = selected, onClick = onClick, modifier = Modifier.weight(1f)) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(vertical = 12.dp)
        ) {
            // Fixed height, so the four tiles stay level while their samples differ in size.
            Box(modifier = Modifier.height(44.dp), contentAlignment = Alignment.Center) {
                Text(
                    text = stringResource(R.string.display_size_sample),
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontSize = (24f * size.scale / current.scale).sp
                    ),
                    maxLines = 1,
                    modifier = Modifier.clearAndSetSemantics { }
                )
            }
            Text(
                text = stringResource(label),
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun RowScope.NavBarStyleTile(style: NavBarStyle, selected: Boolean, onClick: () -> Unit) {
    val label = when (style) {
        NavBarStyle.ANCHORED -> R.string.setting_nav_bar_style_anchored
        NavBarStyle.FLOATING -> R.string.setting_nav_bar_style_floating_short
    }
    SettingsChoiceTile(selected = selected, onClick = onClick, modifier = Modifier.weight(1f)) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(12.dp)
        ) {
            NavBarSketch(style)
            Text(text = stringResource(label), style = MaterialTheme.typography.labelLarge)
        }
    }
}

/** A screen in miniature: two lines of content and the bar in [style], first tab selected. */
@Composable
private fun NavBarSketch(style: NavBarStyle) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(76.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surface)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(Modifier.fillMaxWidth(0.75f).height(8.dp).background(colors.surfaceContainerHighest, CircleShape))
            Box(Modifier.fillMaxWidth(0.5f).height(8.dp).background(colors.surfaceContainerHighest, CircleShape))
        }
        val barModifier = when (style) {
            NavBarStyle.ANCHORED -> Modifier
                .fillMaxWidth()
                .height(26.dp)
                .background(colors.surfaceContainerHigh, RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp))
            NavBarStyle.FLOATING -> Modifier
                .padding(start = 12.dp, end = 12.dp, bottom = 8.dp)
                .fillMaxWidth()
                .height(24.dp)
                .shadow(3.dp, RoundedCornerShape(12.dp))
                .background(colors.surfaceContainerHigh, RoundedCornerShape(12.dp))
        }
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .then(barModifier),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            repeat(5) { index ->
                Box(
                    modifier = Modifier
                        .width(if (index == 0) 20.dp else 8.dp)
                        .height(8.dp)
                        .background(
                            if (index == 0) colors.secondaryContainer
                            else colors.onSurfaceVariant.copy(alpha = 0.5f),
                            CircleShape
                        )
                )
            }
        }
    }
}
