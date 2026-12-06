package com.anisync.android.presentation.onboarding.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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

/** Widest the step runs: enough for the choices and the live preview side by side. */
private val PersonaliseMaxWidth = 980.dp

/**
 * Step 2 of 2: the four choices worth making before the first screen loads. Each writes straight
 * through to the same preference Look and Feel edits, and the row underneath is a live library
 * row — the real component the Library renders, not a mock-up — so the accent is shown doing its
 * actual job.
 *
 * On a wide window the preview moves alongside the choices instead of below them, so changing an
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
    val wide = isWideOnboarding()
    val margin = onboardingMargin()

    Column(modifier = modifier.fillMaxSize()) {
        if (wide) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = OnboardingWidePadding)
                    .padding(bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(OnboardingPaneGap)
            ) {
                OnboardingCentredScroll(
                    modifier = Modifier
                        .weight(OnboardingContextPaneWeight)
                        .fillMaxHeight()
                ) {
                    OnboardingHeadline(stringResource(R.string.onboarding_personalise_headline))
                    Spacer(modifier = Modifier.height(12.dp))
                    OnboardingBody(
                        text = stringResource(R.string.onboarding_personalise_body),
                        modifier = Modifier.onboardingCascade(1)
                    )
                    Spacer(modifier = Modifier.height(28.dp))
                    OnboardingNote(
                        text = stringResource(R.string.onboarding_personalise_note),
                        modifier = Modifier.onboardingCascade(2)
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    OnboardingPrimaryButton(
                        text = stringResource(R.string.onboarding_continue),
                        onClick = onContinue
                    )
                }

                OnboardingCentredScroll(
                    modifier = Modifier
                        .weight(OnboardingContentPaneWeight)
                        .fillMaxHeight()
                ) {
                    // The controls carry a 16.dp inset of their own, so the pane adds nothing more
                    // and the labels line up with the pills beneath them.
                    Choices(
                        personalise = personalise,
                        isDarkMode = isDarkMode,
                        paletteStyle = paletteStyle,
                        labelPadding = 16.dp,
                        controlPadding = 0.dp,
                        firstIndex = 2,
                        onPaletteSelected = onPaletteSelected,
                        onThemeModeSelected = onThemeModeSelected,
                        onTitleLanguageSelected = onTitleLanguageSelected,
                        onStartScreenSelected = onStartScreenSelected
                    )

                    if (previewEntry != null) {
                        Spacer(modifier = Modifier.height(26.dp))
                        LibraryQueueRow(
                            entry = previewEntry,
                            mediaType = MediaType.ANIME,
                            titleLanguage = personalise.titleLanguage,
                            onClick = {},
                            onIncrement = {},
                            modifier = Modifier
                                .onboardingCascade(6)
                                .fillMaxWidth()
                        )
                    }
                }
            }
            return@Column
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .onboardingColumn(PersonaliseMaxWidth)
        ) {
            Spacer(modifier = Modifier.height(20.dp))

            OnboardingHeadline(
                text = stringResource(R.string.onboarding_personalise_headline),
                modifier = Modifier.padding(horizontal = margin)
            )

            Spacer(modifier = Modifier.height(12.dp))

            OnboardingBody(
                text = stringResource(R.string.onboarding_personalise_body),
                modifier = Modifier
                    .onboardingCascade(1)
                    .padding(horizontal = margin)
            )

            Spacer(modifier = Modifier.height(24.dp))

            Choices(
                personalise = personalise,
                isDarkMode = isDarkMode,
                paletteStyle = paletteStyle,
                labelPadding = OnboardingMargin,
                controlPadding = 4.dp,
                firstIndex = 2,
                onPaletteSelected = onPaletteSelected,
                onThemeModeSelected = onThemeModeSelected,
                onTitleLanguageSelected = onTitleLanguageSelected,
                onStartScreenSelected = onStartScreenSelected
            )

            Spacer(modifier = Modifier.height(24.dp))

            if (previewEntry != null) {
                LibraryQueueRow(
                    entry = previewEntry,
                    mediaType = MediaType.ANIME,
                    titleLanguage = personalise.titleLanguage,
                    onClick = {},
                    onIncrement = {},
                    modifier = Modifier
                        .onboardingCascade(6)
                        .fillMaxWidth()
                        .padding(horizontal = OnboardingMargin)
                )
            }

            Spacer(modifier = Modifier.height(20.dp))
        }

        OnboardingNote(
            text = stringResource(R.string.onboarding_personalise_note),
            modifier = Modifier
                .onboardingCascade(1)
                .onboardingColumn(PersonaliseMaxWidth)
                .padding(horizontal = margin)
        )

        Spacer(modifier = Modifier.height(16.dp))

        OnboardingPrimaryButton(
            text = stringResource(R.string.onboarding_continue),
            onClick = onContinue,
            modifier = Modifier
                .onboardingColumn()
                .padding(horizontal = margin)
                .padding(bottom = 24.dp)
        )
    }
}

/**
 * The four labelled choices, cascading in from [firstIndex]. [labelPadding] positions the section
 * labels and [controlPadding] tops up the 16.dp inset the selector and the segmented groups already
 * apply themselves, so both land on the same left edge whichever layout is hosting them.
 */
@Composable
private fun ColumnScope.Choices(
    personalise: PersonaliseState,
    isDarkMode: Boolean,
    paletteStyle: PaletteStyle,
    labelPadding: Dp,
    controlPadding: Dp,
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
            .padding(horizontal = labelPadding)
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
            .padding(horizontal = controlPadding)
    )

    Spacer(modifier = Modifier.height(22.dp))

    OnboardingSectionLabel(
        text = stringResource(R.string.onboarding_personalise_theme),
        modifier = Modifier
            .onboardingCascade(firstIndex + 1)
            .padding(horizontal = labelPadding)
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
            .padding(horizontal = labelPadding)
    )

    Spacer(modifier = Modifier.height(22.dp))

    OnboardingSectionLabel(
        text = stringResource(R.string.onboarding_personalise_titles),
        modifier = Modifier
            .onboardingCascade(firstIndex + 2)
            .padding(horizontal = labelPadding)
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
            .padding(horizontal = controlPadding)
    )

    Spacer(modifier = Modifier.height(22.dp))

    OnboardingSectionLabel(
        text = stringResource(R.string.onboarding_personalise_open_on),
        modifier = Modifier
            .onboardingCascade(firstIndex + 3)
            .padding(horizontal = labelPadding)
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
            .padding(horizontal = controlPadding)
    )
}
