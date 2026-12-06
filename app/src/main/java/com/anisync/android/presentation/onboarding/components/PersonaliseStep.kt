package com.anisync.android.presentation.onboarding.components

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.anisync.android.R
import com.anisync.android.data.ThemeMode
import com.anisync.android.data.TitleLanguage
import com.anisync.android.domain.LibraryEntry
import com.anisync.android.presentation.components.SegmentedTabGroup
import com.anisync.android.presentation.library.components.LibraryQueueRow
import com.anisync.android.presentation.onboarding.PersonaliseState
import com.anisync.android.presentation.settings.components.ColorSchemeSelector
import com.anisync.android.type.MediaType
import com.anisync.android.ui.theme.PresetPalettes
import com.materialkolor.PaletteStyle

/**
 * The first numbered step: the four choices worth making before the first screen loads. Each writes
 * straight through to the same preference Look and Feel edits, and the row underneath is the real
 * component the Library renders, not a mock-up, so the accent is shown doing its actual job.
 *
 * On a wide window the choices and the preview share the pane beside the headline, so changing an
 * accent shows its effect without scrolling.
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
    onContinue: () -> Unit,
    modifier: Modifier = Modifier
) {
    OnboardingStepScaffold(
        headline = stringResource(R.string.onboarding_personalise_headline),
        body = stringResource(R.string.onboarding_personalise_body),
        note = stringResource(R.string.onboarding_personalise_note),
        onContinue = onContinue,
        modifier = modifier
    ) { edge, firstIndex ->
        var index = firstIndex

        OnboardingChoice(label = stringResource(R.string.onboarding_personalise_accent), index = index++, edge = edge) {
            ColorSchemeSelector(
                palettes = PresetPalettes.all,
                selectedPaletteId = personalise.paletteId,
                isDarkMode = isDarkMode,
                paletteStyle = paletteStyle,
                onPaletteSelected = { onPaletteSelected(it.id) },
                modifier = Modifier.padding(horizontal = edge - OnboardingControlInset)
            )
        }

        Spacer(modifier = Modifier.height(OnboardingChoiceGap))

        OnboardingChoice(label = stringResource(R.string.onboarding_personalise_theme), index = index++, edge = edge) {
            SegmentedTabGroup(
                options = listOf(ThemeMode.SYSTEM, ThemeMode.LIGHT, ThemeMode.DARK),
                selected = personalise.themeMode,
                onSelect = onThemeModeSelected,
                label = { mode ->
                    stringResource(
                        when (mode) {
                            ThemeMode.SYSTEM -> R.string.theme_system
                            ThemeMode.LIGHT -> R.string.theme_light
                            ThemeMode.DARK -> R.string.theme_dark
                        }
                    )
                },
                fillEqually = true,
                modifier = Modifier.padding(horizontal = edge)
            )
        }

        if (previewEntry != null) {
            Spacer(modifier = Modifier.height(24.dp))
            LibraryQueueRow(
                entry = previewEntry,
                mediaType = MediaType.ANIME,
                titleLanguage = titleLanguage,
                onClick = {},
                onIncrement = {},
                modifier = Modifier
                    .onboardingCascade(index)
                    .fillMaxWidth()
                    .padding(horizontal = edge)
            )
        }
    }
}
