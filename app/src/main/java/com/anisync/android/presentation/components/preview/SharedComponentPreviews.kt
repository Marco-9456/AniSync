package com.anisync.android.presentation.components.preview

import android.content.res.Configuration
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.SearchBarValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberContainedSearchBarState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import androidx.compose.ui.unit.dp
import com.anisync.android.R
import com.anisync.android.data.DisplaySize
import com.anisync.android.presentation.components.CollapsingTopBarScaffold
import com.anisync.android.presentation.components.ConnectedToggleDefaults
import com.anisync.android.presentation.components.ConnectedToggleSegment
import com.anisync.android.presentation.components.EmbeddedFullScreenSearchBar
import com.anisync.android.presentation.components.EmptyState
import com.anisync.android.presentation.components.OnSearchSurface
import com.anisync.android.presentation.components.RecentSearches
import com.anisync.android.ui.theme.PresetPalettes
import com.anisync.android.ui.theme.PreviewTheme
import com.anisync.android.ui.theme.ProvideDisplaySize

/*
 * The shared components swept over what they have to hold up in, so a change to one can be
 * reviewed in the IDE without the emulator: light and dark, a large font, an expanded width and
 * right to left from the device side, and pure black and the largest display size from the app's
 * own settings.
 */

@Preview(name = "Light", widthDp = 412, showBackground = true)
@Preview(name = "Dark", widthDp = 412, showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Preview(name = "Font 1.3", widthDp = 412, showBackground = true, fontScale = 1.3f)
@Preview(name = "Expanded", widthDp = 840, showBackground = true)
@Preview(name = "Right to left", widthDp = 412, showBackground = true, locale = "ar")
internal annotation class SharedComponentPreviews

/** The app settings a device configuration cannot express. */
private enum class AppVariant(val amoled: Boolean, val displaySize: DisplaySize) {
    Default(amoled = false, displaySize = DisplaySize.DEFAULT),
    PureBlack(amoled = true, displaySize = DisplaySize.DEFAULT),
    Larger(amoled = false, displaySize = DisplaySize.LARGER),
}

private class AppVariants : PreviewParameterProvider<AppVariant> {
    override val values = AppVariant.entries.asSequence()
}

@Composable
private fun Matrix(variant: AppVariant, content: @Composable () -> Unit) {
    PreviewTheme(
        seedColor = PresetPalettes.all.first { !it.isDynamic }.seedColor,
        isDark = isSystemInDarkTheme(),
        amoled = variant.amoled
    ) {
        ProvideDisplaySize(variant.displaySize) {
            Surface(color = MaterialTheme.colorScheme.background, content = content)
        }
    }
}

@SharedComponentPreviews
@Composable
private fun CollapsingTopBarPreview(@PreviewParameter(AppVariants::class) variant: AppVariant) {
    Matrix(variant) {
        CollapsingTopBarScaffold(
            title = "Look and feel",
            onBackClick = null,
            modifier = Modifier.height(420.dp)
        ) { topContentPadding ->
            Column(
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = topContentPadding + 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                repeat(3) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth().height(64.dp),
                        content = {}
                    )
                }
            }
        }
    }
}

@SharedComponentPreviews
@Composable
private fun ContainedSearchPreview(@PreviewParameter(AppVariants::class) variant: AppVariant) {
    Matrix(variant) {
        Box(modifier = Modifier.height(420.dp)) {
            val state = rememberContainedSearchBarState(initialValue = SearchBarValue.Expanded)
            val text = rememberTextFieldState()
            EmbeddedFullScreenSearchBar(
                state = state,
                anchor = null,
                inputField = {
                    SearchBarDefaults.InputField(
                        textFieldState = text,
                        searchBarState = state,
                        onSearch = {},
                        placeholder = { Text(stringResource(R.string.discover_search_placeholder_anime)) },
                        leadingIcon = { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null) }
                    )
                }
            ) {
                OnSearchSurface {
                    RecentSearches(
                        searches = listOf("frieren", "the apothecary diaries", "dandadan"),
                        onSearch = {},
                        onRemove = {},
                        onClearAll = {}
                    )
                }
            }
        }
    }
}

@SharedComponentPreviews
@Composable
private fun ConnectedTogglePreview(@PreviewParameter(AppVariants::class) variant: AppVariant) {
    Matrix(variant) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(ConnectedToggleDefaults.Spacing),
            modifier = Modifier.padding(16.dp)
        ) {
            ConnectedToggleSegment(icon = Icons.Default.Tv, label = "Anime", selected = true, leading = true, onClick = {})
            ConnectedToggleSegment(
                icon = Icons.AutoMirrored.Filled.MenuBook,
                label = "Manga",
                selected = false,
                leading = false,
                onClick = {}
            )
        }
    }
}

@SharedComponentPreviews
@Composable
private fun EmptyStatePreview(@PreviewParameter(AppVariants::class) variant: AppVariant) {
    Matrix(variant) {
        EmptyState(
            icon = Icons.Default.Search,
            title = "No matches",
            description = "Nothing matched that search. Try fewer words."
        )
    }
}
