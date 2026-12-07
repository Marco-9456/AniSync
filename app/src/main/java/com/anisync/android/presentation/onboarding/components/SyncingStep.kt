package com.anisync.android.presentation.onboarding.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOutCubic
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import com.anisync.android.R
import com.anisync.android.presentation.components.AppCircularProgressIndicator
import com.anisync.android.presentation.components.verticalScrollFades
import com.anisync.android.presentation.onboarding.SyncProgress
import com.anisync.android.presentation.onboarding.TaskState
import com.anisync.android.presentation.profile.components.ProfileAvatarHalfSize
import com.anisync.android.presentation.profile.components.ProfileAvatarSize
import com.anisync.android.presentation.profile.components.ProfileBannerSurface
import com.anisync.android.presentation.profile.components.ProfileHeaderAvatar
import com.anisync.android.presentation.profile.components.profileBackdropHeight
import com.anisync.android.presentation.profile.wideBannerHeight
import com.anisync.android.presentation.settings.SettingsGroup
import com.anisync.android.presentation.util.AppMotion
import com.anisync.android.presentation.util.LocalAdaptiveInfo
import com.anisync.android.presentation.util.TwoPaneDefaults
import com.anisync.android.presentation.util.pluralStringResourceOrDefault
import com.anisync.android.presentation.util.rememberAnimationsEnabled
import kotlin.math.roundToInt

/** Widest the phone composition runs its text and card on a window that is not yet wide. */
private val HeaderMaxWidth = 760.dp

/** The profile puts the avatar's frame this far outside the text edge, so the picture lines up with it. */
private val AvatarFrameInset = 4.dp

/** How far into the wide banner card the avatar sits, as in the profile's wide column. */
private val WideAvatarStart = 16.dp

private val IntroGap = 12.dp

/**
 * The one-time account import, shown while it runs. The account sits on top the way the Profile tab
 * draws it, and every row of the import card reports a real outcome: the entry count is what landed
 * in Room, the airing count is what that library has due this week.
 */
@Composable
fun SyncingStep(
    username: String,
    avatarUrl: String?,
    bannerUrl: String?,
    progress: SyncProgress,
    onContinue: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (isWideOnboarding()) {
        WideSyncing(username, avatarUrl, bannerUrl, progress, onContinue, modifier)
        return
    }

    val margin = onboardingMargin()
    val scrollState = rememberScrollState()
    Column(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScrollFades(scrollState, OnboardingScrollFade)
                .verticalScroll(scrollState)
        ) {
            AccountHeader(username = username, avatarUrl = avatarUrl, bannerUrl = bannerUrl, margin = margin)
            Spacer(modifier = Modifier.height(24.dp))
            ImportCard(
                progress = progress,
                modifier = Modifier
                    .onboardingCascade(1)
                    .onboardingColumn(HeaderMaxWidth)
                    .padding(horizontal = margin)
            )
            Spacer(modifier = Modifier.height(20.dp))
        }

        OnboardingNote(
            text = stringResource(R.string.onboarding_sync_keep_going),
            modifier = Modifier
                .onboardingCascade(2)
                .onboardingColumn(HeaderMaxWidth)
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
 * Wide layout: the account and the action on the left, the import on the right, since the card is
 * the part that changes while you watch.
 */
@Composable
private fun WideSyncing(
    username: String,
    avatarUrl: String?,
    bannerUrl: String?,
    progress: SyncProgress,
    onContinue: () -> Unit,
    modifier: Modifier = Modifier
) {
    val compactHeight = LocalAdaptiveInfo.current.isCompactHeight
    Row(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = OnboardingWidePadding)
            .padding(vertical = if (compactHeight) 12.dp else 24.dp),
        horizontalArrangement = Arrangement.spacedBy(OnboardingPaneGap)
    ) {
        OnboardingContextPane(
            modifier = Modifier
                .weight(OnboardingContextPaneWeight)
                .fillMaxHeight(),
            action = {
                OnboardingNote(
                    text = stringResource(R.string.onboarding_sync_keep_going),
                    modifier = Modifier.onboardingCascade(1)
                )
                Spacer(modifier = Modifier.height(16.dp))
                OnboardingPrimaryButton(
                    text = stringResource(R.string.onboarding_continue),
                    onClick = onContinue
                )
            }
        ) {
            WideAccountHeader(username = username, avatarUrl = avatarUrl, bannerUrl = bannerUrl)
            Spacer(modifier = Modifier.height(if (compactHeight) 20.dp else 28.dp))
        }

        OnboardingCentredScroll(
            modifier = Modifier
                .weight(OnboardingContentPaneWeight)
                .fillMaxHeight()
        ) {
            ImportCard(progress = progress, modifier = Modifier.onboardingCascade(2))
        }
    }
}

/**
 * The account as the Profile tab's header draws it: the banner with the avatar on its lower edge, or
 * the tonal band with the avatar under it when there is no banner. Who is signed in follows below.
 * The backdrop runs the full width while the rest keeps to the column.
 *
 * The banner only comes with the profile, a moment into the import, so the band grows into it and
 * the avatar glides down to its edge rather than the header jumping.
 */
@Composable
private fun AccountHeader(
    username: String,
    avatarUrl: String?,
    bannerUrl: String?,
    margin: Dp,
    modifier: Modifier = Modifier
) {
    val reveal = rememberBannerReveal(bannerUrl)
    val bandHeight = profileBackdropHeight(band = true)
    val bannerHeight = profileBackdropHeight(band = false)
    val backdropHeight = lerp(bandHeight, bannerHeight, reveal)
    val avatarTop = lerp(bandHeight + 8.dp, bannerHeight - ProfileAvatarHalfSize, reveal)

    Box(modifier = modifier.fillMaxWidth()) {
        if (reveal < 1f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(backdropHeight)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            )
        }
        if (bannerUrl != null) {
            ProfileBannerSurface(
                bannerUrl = bannerUrl,
                name = username,
                height = backdropHeight,
                endControl = {},
                modifier = Modifier.graphicsLayer { alpha = reveal.coerceIn(0f, 1f) }
            )
        }

        Box(modifier = Modifier.onboardingColumn(HeaderMaxWidth)) {
            SignedInIntro(
                username = username,
                modifier = Modifier
                    .padding(top = avatarTop + ProfileAvatarSize + IntroGap)
                    .padding(horizontal = margin)
            )
            ProfileHeaderAvatar(
                url = avatarUrl,
                modifier = Modifier
                    .padding(start = margin - AvatarFrameInset)
                    .offset(y = avatarTop)
            )
        }
    }
}

/**
 * The profile's wide identity column in small: the banner card with the avatar on its lower edge. A
 * phone on its side has no height for the card, so there the avatar sits beside the greeting and the
 * action stays on screen.
 */
@Composable
private fun WideAccountHeader(
    username: String,
    avatarUrl: String?,
    bannerUrl: String?,
    modifier: Modifier = Modifier
) {
    if (LocalAdaptiveInfo.current.isCompactHeight) {
        Column(modifier = modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ProfileHeaderAvatar(url = avatarUrl)
                Spacer(modifier = Modifier.width(16.dp))
                SignedInGreeting(username = username, modifier = Modifier.weight(1f))
            }
            Spacer(modifier = Modifier.height(IntroGap))
            OnboardingBody(text = stringResource(R.string.onboarding_sync_lede))
        }
        return
    }

    val reveal = rememberBannerReveal(bannerUrl)
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val fullHeight = wideBannerHeight(maxWidth, compactHeight = false)
        val bannerHeight = lerp(0.dp, fullHeight, reveal)
        val avatarTop = lerp(0.dp, fullHeight - ProfileAvatarHalfSize, reveal)

        if (bannerUrl != null) {
            ProfileBannerSurface(
                bannerUrl = bannerUrl,
                name = username,
                height = bannerHeight.coerceAtLeast(0.dp),
                endControl = {},
                shape = TwoPaneDefaults.PaneShape,
                statusScrim = false,
                modifier = Modifier.graphicsLayer { alpha = reveal.coerceIn(0f, 1f) }
            )
        }
        SignedInIntro(
            username = username,
            modifier = Modifier.padding(top = avatarTop + ProfileAvatarSize + IntroGap)
        )
        ProfileHeaderAvatar(
            url = avatarUrl,
            modifier = Modifier
                .padding(start = lerp(0.dp, WideAvatarStart, reveal).coerceAtLeast(0.dp))
                .offset(y = avatarTop)
        )
    }
}

/**
 * 0 while there is no banner and 1 once there is one. A banner already known on arrival starts at 1,
 * one that lands during the import springs there.
 */
@Composable
private fun rememberBannerReveal(bannerUrl: String?): Float {
    val reveal by animateFloatAsState(
        targetValue = if (bannerUrl == null) 0f else 1f,
        animationSpec = AppMotion.rememberSlowFloatSpatialSpec(),
        label = "BannerReveal"
    )
    return reveal
}

@Composable
private fun SignedInIntro(username: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxWidth()) {
        SignedInGreeting(username = username)
        Spacer(modifier = Modifier.height(8.dp))
        OnboardingBody(text = stringResource(R.string.onboarding_sync_lede))
    }
}

@Composable
private fun SignedInGreeting(username: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(
            text = stringResource(R.string.onboarding_sync_signed_in_with),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary
        )
        Spacer(modifier = Modifier.height(4.dp))
        OnboardingHeadline(
            text = if (username.isBlank()) {
                stringResource(R.string.onboarding_sync_welcome_fallback)
            } else {
                stringResource(R.string.onboarding_sync_welcome, username)
            }
        )
    }
}

/**
 * How far the import has got, then one row per task in the settings group shape. The rows sit two
 * surface steps above the card, as settings rows sit above the page, so they keep that contrast here.
 */
@Composable
private fun ImportCard(progress: SyncProgress, modifier: Modifier = Modifier) {
    val fraction by animateFloatAsState(
        targetValue = progress.fraction,
        animationSpec = AppMotion.rememberSlowEffectsSpec(),
        label = "ImportProgress"
    )

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(24.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.onboarding_sync_card_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                RollingValue(target = progress.doneCount, label = "ImportCount") { done ->
                    Text(
                        text = stringResource(R.string.onboarding_sync_count, done, progress.taskCount),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            LinearWavyProgressIndicator(
                progress = { fraction },
                modifier = Modifier.fillMaxWidth()
            )

            SettingsGroup {
                ImportRow(
                    state = progress.library,
                    label = stringResource(R.string.onboarding_sync_row_library),
                    value = { state ->
                        if (state == TaskState.Done) {
                            val entries = countUp(progress.libraryEntries)
                            pluralStringResourceOrDefault(R.plurals.onboarding_sync_entry_count, entries, entries)
                        } else {
                            stringResource(R.string.onboarding_sync_checking)
                        }
                    }
                )
                ImportRow(
                    state = progress.airing,
                    label = stringResource(R.string.onboarding_sync_row_airing),
                    value = { state ->
                        when (state) {
                            TaskState.Done -> stringResource(R.string.onboarding_sync_this_week, countUp(progress.airingThisWeek))
                            TaskState.Running -> stringResource(R.string.onboarding_sync_checking)
                            TaskState.Pending -> stringResource(R.string.onboarding_sync_waiting)
                        }
                    }
                )
                ImportRow(
                    state = progress.notifications,
                    label = stringResource(R.string.onboarding_sync_row_notifications),
                    value = { state ->
                        when (state) {
                            TaskState.Done -> stringResource(
                                if (progress.notificationsOn) R.string.onboarding_state_on else R.string.onboarding_state_off
                            )
                            TaskState.Running -> stringResource(R.string.onboarding_sync_checking)
                            TaskState.Pending -> stringResource(R.string.onboarding_sync_waiting)
                        }
                    }
                )
                ImportRow(
                    state = progress.widgets,
                    label = stringResource(R.string.onboarding_sync_row_widgets),
                    value = { state ->
                        when (state) {
                            TaskState.Done -> if (progress.widgetsPlaced > 0) {
                                stringResource(R.string.onboarding_sync_widgets_placed, progress.widgetsPlaced)
                            } else {
                                stringResource(R.string.onboarding_sync_widgets_none)
                            }
                            TaskState.Running -> stringResource(R.string.onboarding_sync_checking)
                            TaskState.Pending -> stringResource(R.string.onboarding_sync_waiting)
                        }
                    }
                )
            }
        }
    }
}

/**
 * One import task as a settings row. When its state moves, the icon swaps with a small pop, the value
 * rolls up into place and the label brightens, so each finished task reads as its own moment.
 */
@Composable
private fun ImportRow(state: TaskState, label: String, value: @Composable (TaskState) -> String) {
    val spatial = AppMotion.rememberFloatSpatialSpec()
    val effects = AppMotion.rememberEffectsSpec()
    val fastEffects = AppMotion.rememberFastEffectsSpec()
    val labelColor by animateColorAsState(
        targetValue = if (state == TaskState.Pending) {
            MaterialTheme.colorScheme.onSurfaceVariant
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        animationSpec = AppMotion.rememberColorEffectsSpec(),
        label = "ImportRowLabel"
    )

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AnimatedContent(
                targetState = state,
                transitionSpec = {
                    (fadeIn(effects) + scaleIn(spatial, initialScale = 0.4f))
                        .togetherWith(fadeOut(fastEffects) + scaleOut(spatial, targetScale = 0.4f))
                        .using(SizeTransform(clip = false))
                },
                contentAlignment = Alignment.Center,
                label = "ImportRowIcon"
            ) { TaskStateIcon(it) }
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium,
                color = labelColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            RollingValue(target = state, label = "ImportRowValue") {
                val done = it == TaskState.Done
                Text(
                    text = value(it),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (done) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (done) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
    }
}

/** Rolls to the next [target], the old reading leaving upward as the new one comes up from below. */
@Composable
private fun <T> RollingValue(target: T, label: String, content: @Composable (T) -> Unit) {
    val offset = AppMotion.rememberOffsetSpatialSpec()
    val size = AppMotion.rememberSizeSpatialSpec()
    val effects = AppMotion.rememberEffectsSpec()
    val fastEffects = AppMotion.rememberFastEffectsSpec()
    AnimatedContent(
        targetState = target,
        transitionSpec = {
            (slideInVertically(offset) { it / 2 } + fadeIn(effects))
                .togetherWith(slideOutVertically(offset) { -it / 2 } + fadeOut(fastEffects))
                .using(SizeTransform(clip = false) { _, _ -> size })
        },
        contentAlignment = Alignment.CenterEnd,
        label = label
    ) { content(it) }
}

/** Counts up to [target] once it is known, so a finished count lands rather than appears. */
@Composable
private fun countUp(target: Int): Int {
    val animate = rememberAnimationsEnabled()
    val count = remember { Animatable(if (animate) 0f else target.toFloat()) }
    LaunchedEffect(target) {
        count.animateTo(target.toFloat(), tween(CountUpMillis, easing = EaseOutCubic))
    }
    return count.value.roundToInt()
}

private const val CountUpMillis = 700

/**
 * The three row states share a 24.dp slot. The running one is the app's wavy spinner with its wave
 * geometry scaled to that slot: the component's defaults (48.dp container, 15.dp wavelength, 4.dp
 * strokes and gap) are only coherent at full size, and shrinking the container alone leaves barely
 * one visible wave with an outsized gap.
 */
@Composable
private fun TaskStateIcon(state: TaskState) {
    val outline = MaterialTheme.colorScheme.outline
    when (state) {
        TaskState.Done -> Box(
            modifier = Modifier
                .size(TaskIconSize)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.Check,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(15.dp)
            )
        }

        TaskState.Running -> AppCircularProgressIndicator(
            modifier = Modifier.size(TaskIconSize),
            strokeWidth = 2.dp,
            wavelength = 7.5.dp,
            gapSize = 2.dp
        )

        TaskState.Pending -> Canvas(modifier = Modifier.size(TaskIconSize)) {
            drawCircle(
                color = outline,
                radius = size.minDimension / 2 - 1.dp.toPx(),
                style = Stroke(
                    width = 2.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(
                        floatArrayOf(3.dp.toPx(), 3.dp.toPx())
                    )
                )
            )
        }
    }
}

/** Half the wavy indicator's 48.dp natural container, so its geometry halves cleanly. */
private val TaskIconSize = 24.dp
