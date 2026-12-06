package com.anisync.android.presentation.onboarding

import android.Manifest
import android.content.ComponentName
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.SeekableTransitionState
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.anisync.android.presentation.login.AniListAuth
import com.anisync.android.presentation.onboarding.components.AllSetStep
import com.anisync.android.presentation.onboarding.components.LocalOnboardingMotion
import com.anisync.android.presentation.onboarding.components.OnboardingMotion
import com.anisync.android.presentation.onboarding.components.OnboardingStepMaxWidth
import com.anisync.android.presentation.onboarding.components.OnboardingTopBar
import com.anisync.android.presentation.onboarding.components.OnboardingTopBarHeight
import com.anisync.android.presentation.onboarding.components.OnboardingWidePadding
import com.anisync.android.presentation.onboarding.components.PermissionRow
import com.anisync.android.presentation.onboarding.components.PermissionsStep
import com.anisync.android.presentation.onboarding.components.PersonaliseStep
import com.anisync.android.presentation.onboarding.components.SignInSheet
import com.anisync.android.presentation.onboarding.components.SyncingStep
import com.anisync.android.presentation.onboarding.components.TrackingStep
import com.anisync.android.presentation.onboarding.components.WelcomeStep
import com.anisync.android.presentation.onboarding.components.isWideOnboarding
import com.anisync.android.presentation.onboarding.components.onboardingColumn
import com.anisync.android.presentation.onboarding.components.onboardingMargin
import com.anisync.android.presentation.util.LocalAppSettings
import com.anisync.android.presentation.util.AppMotion
import com.anisync.android.ui.theme.resolveDarkTheme
import com.anisync.android.util.AppLinksUtil
import com.anisync.android.util.BackgroundWorkUtil
import com.anisync.android.util.NotificationPermissionHelper
import com.anisync.android.widget.UpNextWidgetProvider
import com.anisync.android.widget.core.WidgetPin
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private const val ANILIST_REGISTER_URL = "https://anilist.co/signup"

/**
 * Host for the first-run flow. It owns what needs an Activity (the browser handoff, the runtime
 * permission launcher and the system settings screens) and leaves the step order and the account
 * import to [OnboardingViewModel].
 */
@Composable
fun OnboardingScreen(
    modifier: Modifier = Modifier,
    viewModel: OnboardingViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val appSettings = LocalAppSettings.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val paletteStyle by appSettings.paletteStyle.collectAsStateWithLifecycle()

    // All four set-up rows are granted on a system screen, so the answer only arrives on resume.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.onAction(OnboardingAction.RefreshPermissions)
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) viewModel.onAction(OnboardingAction.EnableNotifications)
        viewModel.onAction(OnboardingAction.RefreshPermissions)
    }

    val requestPermission: (PermissionRow) -> Unit = remember(context) {
        { row ->
            when (row) {
                // Two separate gates sit behind this row: Android's POST_NOTIFICATIONS grant and
                // AniSync's own master switch. Whichever is missing is the one the tap addresses,
                // so the row cannot read granted while the app stays silent.
                PermissionRow.Notifications -> when {
                    NotificationPermissionHelper.hasNotificationPermission(context) ->
                        viewModel.onAction(OnboardingAction.EnableNotifications)

                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU ->
                        notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)

                    else -> {
                        runCatching {
                            context.startActivity(
                                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                    .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                    }
                }

                PermissionRow.Battery -> BackgroundWorkUtil.requestIgnoreBatteryOptimizations(context)

                PermissionRow.Links ->
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        AppLinksUtil.openAppLinksSettings(context)
                    }

                PermissionRow.Hibernation -> BackgroundWorkUtil.openHibernationSettings(context)
            }
        }
    }

    val goBack = { viewModel.onAction(OnboardingAction.Back) }
    val skip = { viewModel.onAction(OnboardingAction.Skip) }

    // One transition drives everything that moves between steps: the steps themselves, the header
    // above them and the action they share. It is seekable, so a predictive back drags all of it
    // toward the previous step and lets go exactly where the gesture leaves it.
    val stepState = remember { SeekableTransitionState(uiState.step) }
    LaunchedEffect(uiState.step) {
        if (stepState.currentState != uiState.step || stepState.targetState != uiState.step) {
            stepState.animateTo(uiState.step)
        }
    }
    val transition = rememberTransition(stepState, label = "OnboardingStep")

    val scope = rememberCoroutineScope()
    PredictiveBackHandler(enabled = uiState.step.previous != null) { events ->
        val target = uiState.step.previous ?: return@PredictiveBackHandler
        try {
            events.collect { event ->
                stepState.seekTo(event.progress.coerceIn(0f, 0.99f), targetState = target)
            }
            goBack()
        } catch (e: CancellationException) {
            // The system has already eased the gesture back to nothing by the time it cancels, so
            // the step snaps the last sliver home. Animating there instead would swap the
            // transition's two states and flick the header pills back a whole step first.
            scope.launch { stepState.snapTo(stepState.currentState) }
            throw e
        }
    }
    // Syncing has nothing behind it but the welcome it already left, so back is swallowed there:
    // leaving the flow by accident would drop the user onto a half-configured app.
    BackHandler(enabled = uiState.step != OnboardingStep.WELCOME && uiState.step.previous == null) {}

    val slide = AppMotion.rememberOffsetSpatialSpec()
    val fadeInSpec = AppMotion.rememberEffectsSpec()
    val fadeOutSpec = AppMotion.rememberFastEffectsSpec()
    val slideDistance = with(LocalDensity.current) { StepSlideDistance.roundToPx() }
    val wide = isWideOnboarding()
    val forward = transition.targetState.ordinal >= transition.currentState.ordinal

    SharedTransitionLayout(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            transition.AnimatedContent(
                transitionSpec = { stepTransform(slide, fadeInSpec, fadeOutSpec, slideDistance) },
                modifier = Modifier.fillMaxSize()
            ) { step ->
                CompositionLocalProvider(
                    LocalOnboardingMotion provides OnboardingMotion(this@SharedTransitionLayout, this, forward)
                ) {
                    when (step) {
                        // The welcome step takes no inset padding from here: its artwork bleeds to
                        // every edge and only the copy beside it has to clear the bars.
                        OnboardingStep.WELCOME -> WelcomeStep(
                            covers = uiState.heroCovers,
                            appLocale = uiState.appLocale,
                            onContinue = { viewModel.onAction(OnboardingAction.ContinueWithAniList) },
                            onCreateAccount = {
                                AppLinksUtil.openInBrowser(context, ANILIST_REGISTER_URL)
                            },
                            onAppLocaleSelected = { viewModel.onAction(OnboardingAction.SetAppLocale(it)) }
                        )

                        OnboardingStep.SYNCING -> SyncingStep(
                            username = uiState.username,
                            avatarUrl = uiState.avatarUrl,
                            bannerUrl = uiState.bannerUrl,
                            progress = uiState.sync,
                            onContinue = { viewModel.onAction(OnboardingAction.Next) },
                            modifier = Modifier.navigationBarsPadding()
                        )

                        OnboardingStep.PERMISSIONS -> PermissionsStep(
                            permissions = uiState.permissions,
                            onRequest = requestPermission,
                            onContinue = { viewModel.onAction(OnboardingAction.Next) },
                            modifier = Modifier.underTopBar()
                        )

                        OnboardingStep.PERSONALISE -> PersonaliseStep(
                            personalise = uiState.personalise,
                            isDarkMode = uiState.personalise.themeMode.resolveDarkTheme(),
                            paletteStyle = paletteStyle,
                            previewEntry = uiState.previewEntry,
                            titleLanguage = uiState.tracking.titleLanguage,
                            onPaletteSelected = { viewModel.onAction(OnboardingAction.SetPalette(it)) },
                            onThemeModeSelected = { viewModel.onAction(OnboardingAction.SetThemeMode(it)) },
                            onDisplaySizeSelected = { viewModel.onAction(OnboardingAction.SetDisplaySize(it)) },
                            onNavBarStyleSelected = { viewModel.onAction(OnboardingAction.SetNavBarStyle(it)) },
                            onContinue = { viewModel.onAction(OnboardingAction.Next) },
                            modifier = Modifier.underTopBar()
                        )

                        OnboardingStep.TRACKING -> TrackingStep(
                            tracking = uiState.tracking,
                            previewEntry = uiState.previewEntry,
                            onTitleLanguageSelected = {
                                viewModel.onAction(OnboardingAction.SetTitleLanguage(it))
                            },
                            onScoreFormatSelected = { viewModel.onAction(OnboardingAction.SetScoreFormat(it)) },
                            onStartScreenSelected = {
                                viewModel.onAction(OnboardingAction.SetStartScreen(it))
                            },
                            onContinue = { viewModel.onAction(OnboardingAction.Next) },
                            modifier = Modifier.underTopBar()
                        )

                        OnboardingStep.DONE -> AllSetStep(
                            libraryEntries = uiState.sync.libraryEntries,
                            alertsOn = uiState.permissions.notifications,
                            linksOn = uiState.permissions.linksVerified,
                            widgetPinSupported = uiState.widgetPinSupported,
                            onAddWidget = {
                                WidgetPin.request(context, ComponentName(context, UpNextWidgetProvider::class.java))
                            },
                            onFinish = { viewModel.onAction(OnboardingAction.Finish) },
                            modifier = Modifier.systemBarsPadding()
                        )
                    }
                }
            }

            transition.AnimatedVisibility(
                visible = { it.numberedIndex > 0 },
                enter = fadeIn(fadeInSpec) + slideInVertically(slide) { -it / 2 },
                exit = fadeOut(fadeOutSpec) + slideOutVertically(slide) { -it / 2 },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .background(MaterialTheme.colorScheme.background)
                    .statusBarsPadding()
            ) {
                OnboardingTopBar(
                    state = stepState,
                    transition = transition,
                    total = OnboardingStep.numberedCount,
                    onBack = goBack,
                    onSkip = skip,
                    // The back glyph and the Skip label line up with the step's own margins, the
                    // buttons' touch targets reach past them.
                    modifier = if (wide) {
                        Modifier.padding(start = OnboardingWidePadding - 12.dp, end = OnboardingWidePadding - 8.dp)
                    } else {
                        val margin = onboardingMargin()
                        Modifier
                            .onboardingColumn(OnboardingStepMaxWidth)
                            .padding(start = margin - 12.dp, end = margin - 8.dp)
                    }
                )
            }
        }

        if (uiState.showSignInSheet) {
            SignInSheet(
                onOpenAniList = {
                    runCatching {
                        context.startActivity(
                            Intent(Intent.ACTION_VIEW, AniListAuth.AUTH_URL.toUri())
                        )
                    }
                },
                onDismiss = { viewModel.onAction(OnboardingAction.DismissSignInSheet) }
            )
        }
    }
}

/**
 * Shared axis along the reading direction: forward pushes the old step a short way toward the start
 * as the new one arrives from the end, and back mirrors it. The distance is short on purpose, the
 * fade carries most of the change, and both directions follow the layout direction.
 */
private fun AnimatedContentTransitionScope<OnboardingStep>.stepTransform(
    slide: FiniteAnimationSpec<IntOffset>,
    fadeInSpec: FiniteAnimationSpec<Float>,
    fadeOutSpec: FiniteAnimationSpec<Float>,
    distance: Int
): ContentTransform {
    val towards = if (targetState.ordinal >= initialState.ordinal) SlideDirection.Start else SlideDirection.End
    return (slideIntoContainer(towards, slide) { distance } + fadeIn(fadeInSpec)) togetherWith
        (slideOutOfContainer(towards, slide) { distance } + fadeOut(fadeOutSpec)) using
        SizeTransform(clip = false)
}

private val StepSlideDistance = 40.dp

/** The numbered steps sit below the status bar and the header the host draws over them. */
@Composable
private fun Modifier.underTopBar(): Modifier =
    statusBarsPadding()
        .padding(top = OnboardingTopBarHeight)
        .navigationBarsPadding()
