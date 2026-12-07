package com.anisync.android.presentation.onboarding.components

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.anisync.android.R
import com.anisync.android.presentation.components.verticalScrollFades

/**
 * The layout every numbered step shares. On a phone the headline, the body and the step's own
 * content scroll as one column, with the note and the action docked beneath. On a wide window the
 * headline, the body, the note and the action move to a context pane on the left, where the action
 * stays put from step to step, and the content gets the pane on the right.
 *
 * [summary] is an optional line under the body. [content] is handed the edge its sections line up
 * on and the cascade index they start from, and scrolls with [contentScrollState].
 */
@Composable
fun OnboardingStepScaffold(
    headline: String,
    body: String,
    note: String,
    onContinue: () -> Unit,
    modifier: Modifier = Modifier,
    summary: (@Composable (Modifier) -> Unit)? = null,
    contentScrollState: ScrollState = rememberScrollState(),
    content: @Composable ColumnScope.(edge: Dp, firstIndex: Int) -> Unit
) {
    val firstIndex = if (summary == null) 2 else 3

    if (isWideOnboarding()) {
        Row(
            modifier = modifier
                .fillMaxSize()
                .padding(horizontal = OnboardingWidePadding)
                .padding(bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(OnboardingPaneGap)
        ) {
            OnboardingContextPane(
                modifier = Modifier
                    .weight(OnboardingContextPaneWeight)
                    .fillMaxHeight(),
                action = {
                    OnboardingNote(text = note, modifier = Modifier.onboardingCascade(firstIndex))
                    Spacer(modifier = Modifier.height(16.dp))
                    OnboardingPrimaryButton(text = stringResource(R.string.onboarding_continue), onClick = onContinue)
                }
            ) {
                OnboardingHeadline(headline)
                Spacer(modifier = Modifier.height(12.dp))
                OnboardingBody(text = body, modifier = Modifier.onboardingCascade(1))
                if (summary != null) {
                    Spacer(modifier = Modifier.height(22.dp))
                    summary(Modifier.onboardingCascade(2))
                }
                Spacer(modifier = Modifier.height(28.dp))
            }

            OnboardingCentredScroll(
                modifier = Modifier
                    .weight(OnboardingContentPaneWeight)
                    .fillMaxHeight(),
                scrollState = contentScrollState
            ) {
                content(WidePaneEdge, firstIndex)
            }
        }
        return
    }

    val margin = onboardingMargin()
    Column(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScrollFades(contentScrollState, OnboardingScrollFade)
                .verticalScroll(contentScrollState)
                .onboardingColumn(OnboardingStepMaxWidth)
        ) {
            Spacer(modifier = Modifier.height(20.dp))
            OnboardingHeadline(text = headline, modifier = Modifier.padding(horizontal = margin))
            Spacer(modifier = Modifier.height(12.dp))
            OnboardingBody(
                text = body,
                modifier = Modifier
                    .onboardingCascade(1)
                    .padding(horizontal = margin)
            )
            if (summary != null) {
                Spacer(modifier = Modifier.height(22.dp))
                summary(
                    Modifier
                        .onboardingCascade(2)
                        .padding(horizontal = margin)
                )
            }
            Spacer(modifier = Modifier.height(24.dp))
            content(margin, firstIndex)
            Spacer(modifier = Modifier.height(20.dp))
        }

        OnboardingNote(
            text = note,
            modifier = Modifier
                .onboardingCascade(1)
                .onboardingColumn(OnboardingStepMaxWidth)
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
 * One labelled choice: the small uppercase label over its control, cascading in together at
 * [index]. The control sets its own horizontal padding, since only some controls carry an inset.
 */
@Composable
fun OnboardingChoice(
    label: String,
    index: Int,
    edge: Dp,
    modifier: Modifier = Modifier,
    control: @Composable () -> Unit
) {
    Column(modifier = modifier.onboardingCascade(index)) {
        OnboardingSectionLabel(text = label, modifier = Modifier.padding(horizontal = edge))
        Spacer(modifier = Modifier.height(10.dp))
        control()
    }
}

/** The space between two labelled choices. */
val OnboardingChoiceGap = 22.dp

/**
 * Where the right pane's sections line up on a wide window: in by the inset the scrolling controls
 * carry, so labels, tiles and cards share one edge with them.
 */
private val WidePaneEdge = 16.dp

/** The horizontal inset a scrolling SegmentedTabGroup and the ColorSchemeSelector apply themselves. */
val OnboardingControlInset = 16.dp
