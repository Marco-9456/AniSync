package com.anisync.android.presentation.onboarding.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.anisync.android.R
import com.anisync.android.data.StartScreen
import com.anisync.android.data.TitleLanguage
import com.anisync.android.domain.LibraryEntry
import com.anisync.android.domain.ScoreFormat
import com.anisync.android.presentation.components.SegmentedTabGroup
import com.anisync.android.presentation.library.components.LibraryQueueRow
import com.anisync.android.presentation.onboarding.TrackingState
import com.anisync.android.type.MediaType

/**
 * The second numbered step: how titles read, how scores are given and where the app opens. Titles
 * and scoring are AniList account options and are saved there, Open on stays on this device. The
 * scoring row waits for the account's options, since AniList is the only place it is kept, and the
 * library row underneath follows the title language.
 */
@Composable
fun TrackingStep(
    tracking: TrackingState,
    previewEntry: LibraryEntry?,
    onTitleLanguageSelected: (TitleLanguage) -> Unit,
    onScoreFormatSelected: (ScoreFormat) -> Unit,
    onStartScreenSelected: (StartScreen) -> Unit,
    onContinue: () -> Unit,
    modifier: Modifier = Modifier
) {
    OnboardingStepScaffold(
        headline = stringResource(R.string.onboarding_tracking_headline),
        body = stringResource(R.string.onboarding_tracking_body),
        note = stringResource(R.string.onboarding_tracking_note),
        onContinue = onContinue,
        modifier = modifier
    ) { edge, firstIndex ->
        val controlEdge = edge - OnboardingControlInset

        OnboardingChoice(label = stringResource(R.string.onboarding_personalise_titles), index = firstIndex, edge = edge) {
            SegmentedTabGroup(
                options = listOf(TitleLanguage.ROMAJI, TitleLanguage.ENGLISH, TitleLanguage.NATIVE),
                selected = tracking.titleLanguage,
                onSelect = onTitleLanguageSelected,
                label = { stringResource(it.labelRes()) },
                icon = { if (it == tracking.titleLanguage) Icons.Filled.Check else null },
                modifier = Modifier.padding(horizontal = controlEdge)
            )
        }

        AnimatedVisibility(
            visible = tracking.scoreFormat != null,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            val scoreFormat = tracking.scoreFormat ?: return@AnimatedVisibility
            OnboardingChoice(
                label = stringResource(R.string.onboarding_tracking_scoring),
                index = firstIndex + 1,
                edge = edge,
                modifier = Modifier.padding(top = OnboardingChoiceGap)
            ) {
                SegmentedTabGroup(
                    options = ScoreFormat.entries,
                    selected = scoreFormat,
                    onSelect = onScoreFormatSelected,
                    label = { stringResource(it.labelRes()) },
                    icon = { if (it == scoreFormat) Icons.Filled.Check else null },
                    modifier = Modifier.padding(horizontal = controlEdge)
                )
            }
        }

        OnboardingChoice(
            label = stringResource(R.string.onboarding_personalise_open_on),
            index = firstIndex + 2,
            edge = edge,
            modifier = Modifier.padding(top = OnboardingChoiceGap)
        ) {
            SegmentedTabGroup(
                options = StartScreen.entries,
                selected = tracking.startScreen,
                onSelect = onStartScreenSelected,
                label = { stringResource(it.labelRes()) },
                icon = { if (it == tracking.startScreen) Icons.Filled.Check else null },
                modifier = Modifier.padding(horizontal = controlEdge)
            )
        }

        if (previewEntry != null) {
            Spacer(modifier = Modifier.height(24.dp))
            LibraryQueueRow(
                entry = previewEntry,
                mediaType = MediaType.ANIME,
                titleLanguage = tracking.titleLanguage,
                onClick = {},
                onIncrement = {},
                modifier = Modifier
                    .onboardingCascade(firstIndex + 3)
                    .fillMaxWidth()
                    .padding(horizontal = edge)
            )
        }
    }
}


private fun TitleLanguage.labelRes(): Int = when (this) {
    TitleLanguage.ROMAJI -> R.string.title_language_romaji
    TitleLanguage.ENGLISH -> R.string.title_language_english
    TitleLanguage.NATIVE -> R.string.title_language_native
}

private fun ScoreFormat.labelRes(): Int = when (this) {
    ScoreFormat.POINT_100 -> R.string.onboarding_score_point_100
    ScoreFormat.POINT_10_DECIMAL -> R.string.onboarding_score_point_10_decimal
    ScoreFormat.POINT_10 -> R.string.onboarding_score_point_10
    ScoreFormat.POINT_5 -> R.string.onboarding_score_point_5
    ScoreFormat.POINT_3 -> R.string.onboarding_score_point_3
}

private fun StartScreen.labelRes(): Int = when (this) {
    StartScreen.LAST_VISITED -> R.string.start_screen_last_visited
    StartScreen.LIBRARY -> R.string.nav_library
    StartScreen.DISCOVER -> R.string.nav_discover
    StartScreen.FEED -> R.string.nav_feed
    StartScreen.FORUM -> R.string.nav_forum
    StartScreen.PROFILE -> R.string.nav_profile
}
