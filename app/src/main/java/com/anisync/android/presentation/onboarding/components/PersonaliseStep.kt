package com.anisync.android.presentation.onboarding.components

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.anisync.android.R
import com.anisync.android.data.DisplaySize
import com.anisync.android.data.NavBarStyle
import com.anisync.android.data.ThemeMode
import com.anisync.android.data.TitleLanguage
import com.anisync.android.domain.LibraryEntry
import com.anisync.android.presentation.library.components.LibraryQueueRow
import com.anisync.android.presentation.onboarding.PersonaliseState
import com.anisync.android.presentation.settings.components.ColorSchemeSelector
import com.anisync.android.presentation.settings.components.DisplaySizeChoices
import com.anisync.android.presentation.settings.components.NavBarStyleChoices
import com.anisync.android.presentation.settings.components.ThemeModeChoices
import com.anisync.android.type.MediaType
import com.anisync.android.ui.theme.PresetPalettes
import com.materialkolor.PaletteStyle
import kotlin.math.abs

/**
 * The first numbered step: four choices about how the app looks, made with the same controls Look
 * and Feel uses and saved to the same preferences. The library row under the accent is the real
 * component the Library renders, not a mock-up, so the accent is shown doing its actual job.
 */
@Composable
fun PersonaliseStep(
    personalise: PersonaliseState,
    isDarkMode: Boolean,
    paletteStyle: PaletteStyle,
    previewEntry: LibraryEntry?,
    titleLanguage: TitleLanguage,
    onPaletteSelected: (String) -> Unit,
    onThemeModeSelected: (ThemeMode) -> Unit,
    onDisplaySizeSelected: (DisplaySize) -> Unit,
    onNavBarStyleSelected: (NavBarStyle) -> Unit,
    onContinue: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()
    val sizeAnchor = remember(scrollState) { DisplaySizeAnchor(scrollState) }
    val density = LocalDensity.current
    LaunchedEffect(density) { sizeAnchor.settle() }

    OnboardingStepScaffold(
        headline = stringResource(R.string.onboarding_personalise_headline),
        body = stringResource(R.string.onboarding_personalise_body),
        note = stringResource(R.string.onboarding_personalise_note),
        onContinue = onContinue,
        modifier = modifier,
        contentScrollState = scrollState
    ) { edge, firstIndex ->
        OnboardingChoice(label = stringResource(R.string.onboarding_personalise_accent), index = firstIndex, edge = edge) {
            ColorSchemeSelector(
                palettes = PresetPalettes.all,
                selectedPaletteId = personalise.paletteId,
                isDarkMode = isDarkMode,
                paletteStyle = paletteStyle,
                onPaletteSelected = { onPaletteSelected(it.id) },
                modifier = Modifier.padding(horizontal = edge - OnboardingControlInset)
            )
        }

        if (previewEntry != null) {
            LibraryQueueRow(
                entry = previewEntry,
                mediaType = MediaType.ANIME,
                titleLanguage = titleLanguage,
                onClick = {},
                onIncrement = {},
                modifier = Modifier
                    .onboardingCascade(firstIndex + 1)
                    .padding(top = 16.dp)
                    .fillMaxWidth()
                    .padding(horizontal = edge)
            )
        }

        OnboardingChoice(
            label = stringResource(R.string.onboarding_personalise_theme),
            index = firstIndex + 2,
            edge = edge,
            modifier = Modifier.padding(top = OnboardingChoiceGap)
        ) {
            ThemeModeChoices(
                selected = personalise.themeMode,
                onSelect = onThemeModeSelected,
                modifier = Modifier.padding(horizontal = edge)
            )
        }

        OnboardingChoice(
            label = stringResource(R.string.onboarding_personalise_display_size),
            index = firstIndex + 3,
            edge = edge,
            modifier = Modifier.padding(top = OnboardingChoiceGap)
        ) {
            DisplaySizeChoices(
                selected = personalise.displaySize,
                onSelect = { size ->
                    if (size != personalise.displaySize) {
                        sizeAnchor.hold()
                        onDisplaySizeSelected(size)
                    }
                },
                modifier = Modifier
                    .padding(horizontal = edge)
                    .onGloballyPositioned { sizeAnchor.tilesY = it.positionInRoot().y }
            )
        }

        OnboardingChoice(
            label = stringResource(R.string.onboarding_personalise_bottom_bar),
            index = firstIndex + 4,
            edge = edge,
            modifier = Modifier.padding(top = OnboardingChoiceGap)
        ) {
            NavBarStyleChoices(
                selected = personalise.navBarStyle,
                onSelect = onNavBarStyleSelected,
                modifier = Modifier.padding(horizontal = edge)
            )
        }
    }
}

/**
 * A new display size lays the whole step out again, which would move the tiles out from under the
 * finger. Where they sat before the tap is kept, and the step scrolls them back while the new size
 * settles, the way Look and Feel keeps its own tiles in place.
 */
private class DisplaySizeAnchor(private val scrollState: ScrollState) {
    var tilesY = 0f
    private var anchorY: Float? = null

    fun hold() {
        anchorY = tilesY
    }

    suspend fun settle() {
        val anchor = anchorY ?: return
        anchorY = null
        repeat(SETTLE_FRAMES) {
            withFrameNanos { }
            val drift = tilesY - anchor
            if (abs(drift) >= 1f) scrollState.scrollBy(drift)
        }
    }

    private companion object {
        const val SETTLE_FRAMES = 12
    }
}
