package com.anisync.android.presentation.onboarding.components

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.anisync.android.R
import com.anisync.android.data.StartScreen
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
    onPaletteSelected: (String) -> Unit,
    onThemeModeSelected: (ThemeMode) -> Unit,
    onTitleLanguageSelected: (TitleLanguage) -> Unit,
    onStartScreenSelected: (StartScreen) -> Unit,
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
        Choices(
            personalise = personalise,
            isDarkMode = isDarkMode,
            paletteStyle = paletteStyle,
            edge = edge,
            firstIndex = firstIndex,
            onPaletteSelected = onPaletteSelected,
            onThemeModeSelected = onThemeModeSelected,
            onTitleLanguageSelected = onTitleLanguageSelected,
            onStartScreenSelected = onStartScreenSelected
        )

        if (previewEntry != null) {
            Spacer(modifier = Modifier.height(24.dp))
            LibraryQueueRow(
                entry = previewEntry,
                mediaType = MediaType.ANIME,
                titleLanguage = personalise.titleLanguage,
                onClick = {},
                onIncrement = {},
                modifier = Modifier
                    .onboardingCascade(firstIndex + 4)
                    .fillMaxWidth()
                    .padding(horizontal = edge)
            )
        }
    }
}

/**
 * The four labelled choices, cascading in from [firstIndex]. Labels and full-width controls sit on
 * [edge], and the controls that scroll start inside it by their own inset, so all of them land on
 * the same line whichever layout hosts them.
 */
@Composable
private fun ColumnScope.Choices(
    personalise: PersonaliseState,
    isDarkMode: Boolean,
    paletteStyle: PaletteStyle,
    edge: Dp,
    firstIndex: Int,
    onPaletteSelected: (String) -> Unit,
    onThemeModeSelected: (ThemeMode) -> Unit,
    onTitleLanguageSelected: (TitleLanguage) -> Unit,
    onStartScreenSelected: (StartScreen) -> Unit
) {
    OnboardingSectionLabel(
        text = stringResource(R.string.onboarding_personalise_accent),
        modifier = Modifier
            .onboardingCascade(firstIndex)
            .padding(horizontal = edge)
    )
    Spacer(modifier = Modifier.height(10.dp))
    ColorSchemeSelector(
        palettes = PresetPalettes.all,
        selectedPaletteId = personalise.paletteId,
        isDarkMode = isDarkMode,
        paletteStyle = paletteStyle,
        onPaletteSelected = { onPaletteSelected(it.id) },
        modifier = Modifier
            .onboardingCascade(firstIndex)
            .padding(horizontal = edge - OnboardingControlInset)
    )

    Spacer(modifier = Modifier.height(22.dp))

    OnboardingSectionLabel(
        text = stringResource(R.string.onboarding_personalise_theme),
        modifier = Modifier
            .onboardingCascade(firstIndex + 1)
            .padding(horizontal = edge)
    )
    Spacer(modifier = Modifier.height(10.dp))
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
        modifier = Modifier
            .onboardingCascade(firstIndex + 1)
            .padding(horizontal = edge)
    )

    Spacer(modifier = Modifier.height(22.dp))

    OnboardingSectionLabel(
        text = stringResource(R.string.onboarding_personalise_titles),
        modifier = Modifier
            .onboardingCascade(firstIndex + 2)
            .padding(horizontal = edge)
    )
    Spacer(modifier = Modifier.height(10.dp))
    SegmentedTabGroup(
        options = listOf(TitleLanguage.ROMAJI, TitleLanguage.ENGLISH, TitleLanguage.NATIVE),
        selected = personalise.titleLanguage,
        onSelect = onTitleLanguageSelected,
        label = { language ->
            stringResource(
                when (language) {
                    TitleLanguage.ROMAJI -> R.string.title_language_romaji
                    TitleLanguage.ENGLISH -> R.string.title_language_english
                    TitleLanguage.NATIVE -> R.string.title_language_native
                }
            )
        },
        icon = { if (it == personalise.titleLanguage) Icons.Filled.Check else null },
        modifier = Modifier
            .onboardingCascade(firstIndex + 2)
            .padding(horizontal = edge - OnboardingControlInset)
    )

    Spacer(modifier = Modifier.height(22.dp))

    OnboardingSectionLabel(
        text = stringResource(R.string.onboarding_personalise_open_on),
        modifier = Modifier
            .onboardingCascade(firstIndex + 3)
            .padding(horizontal = edge)
    )
    Spacer(modifier = Modifier.height(10.dp))
    // "Last visited" leads because it is the app's own default; picking any of the others pins cold
    // launches to that tab, exactly as Look and Feel ▸ Open on does.
    SegmentedTabGroup(
        options = StartScreen.entries.toList(),
        selected = personalise.startScreen,
        onSelect = onStartScreenSelected,
        label = { screen ->
            stringResource(
                when (screen) {
                    StartScreen.LAST_VISITED -> R.string.start_screen_last_visited
                    StartScreen.LIBRARY -> R.string.nav_library
                    StartScreen.DISCOVER -> R.string.nav_discover
                    StartScreen.FEED -> R.string.nav_feed
                    StartScreen.FORUM -> R.string.nav_forum
                    StartScreen.PROFILE -> R.string.nav_profile
                }
            )
        },
        icon = { if (it == personalise.startScreen) Icons.Filled.Check else null },
        modifier = Modifier
            .onboardingCascade(firstIndex + 3)
            .padding(horizontal = edge - OnboardingControlInset)
    )
}
