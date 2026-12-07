package com.anisync.android

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.view.KeyEvent
import android.view.KeyboardShortcutGroup
import android.view.KeyboardShortcutInfo
import android.view.Menu
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.core.os.LocaleListCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.anisync.android.R
import com.anisync.android.data.AppLocale
import com.anisync.android.data.AppSettings
import com.anisync.android.data.AuthRepository
import com.anisync.android.data.account.AccountManager
import com.anisync.android.data.update.UpdateManager
import com.anisync.android.data.update.UpdateState
import com.anisync.android.domain.LinkPreviewProvider
import com.anisync.android.presentation.MainScreen
import com.anisync.android.presentation.components.AppAlertDialog
import com.anisync.android.presentation.components.AppCircularProgressIndicator
import com.anisync.android.presentation.components.WebViewWarmer
import com.anisync.android.presentation.components.menu.MenuHost
import com.anisync.android.presentation.login.LoginScreen
import com.anisync.android.presentation.onboarding.OnboardingScreen
import com.anisync.android.presentation.settings.UpdateDialog
import com.anisync.android.presentation.util.LocalAdaptiveInfo
import com.anisync.android.presentation.util.LocalAppSettings
import com.anisync.android.presentation.util.LocalGridColumnCount
import com.anisync.android.presentation.util.LocalGridColumnsAuto
import com.anisync.android.presentation.util.LocalLinkPreviewProvider
import com.anisync.android.presentation.util.LocalSearchShortcut
import com.anisync.android.presentation.util.SearchShortcut
import com.anisync.android.presentation.util.rememberAdaptiveInfo
import com.anisync.android.type.MediaType
import com.anisync.android.ui.theme.AppTheme
import com.anisync.android.ui.theme.PresetPalettes
import com.anisync.android.ui.theme.ProvideDisplaySize
import com.anisync.android.ui.theme.applySystemBarAppearance
import com.anisync.android.ui.theme.resolveDarkTheme
import com.anisync.android.worker.LibrarySyncWorker
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import dagger.Lazy
import javax.inject.Inject
import kotlin.system.measureTimeMillis

/** A notification deep link to be handled by the MainScreen built at [epoch] (post-account-switch). */
data class PendingDeepLink(val intent: Intent, val epoch: Int)

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {
    private val searchShortcut = SearchShortcut()

    @Inject
    lateinit var authRepository: AuthRepository

    @Inject
    lateinit var accountManager: AccountManager

    @Inject
    lateinit var appSettings: AppSettings

    @Inject
    lateinit var whatsNewStore: com.anisync.android.data.WhatsNewStore

    @Inject
    lateinit var notificationScheduler: Lazy<com.anisync.android.worker.NotificationScheduler>

    @Inject
    lateinit var updateManager: Lazy<UpdateManager>

    @Inject
    lateinit var linkPreviewProvider: LinkPreviewProvider

    @Inject
    lateinit var libraryRepository: com.anisync.android.domain.LibraryRepository

    @Inject
    lateinit var userOptionsRepository: Lazy<com.anisync.android.domain.UserOptionsRepository>

    @Inject
    lateinit var appLockManager: com.anisync.android.data.security.AppLockManager

    private val _newIntents = MutableSharedFlow<Intent>(extraBufferCapacity = 4)
    val newIntents: SharedFlow<Intent> = _newIntents.asSharedFlow()

    private val accountDeepLinks: AccountDeepLinkViewModel by viewModels()

    /**
     * Cross-account notification deep link, delivered after the switch settles and tagged with the
     * **session epoch** of the rebuilt MainScreen that should handle it. Retained (StateFlow) so it
     * survives the switch's subtree rebuild; the epoch tag ensures the pre-switch MainScreen (older
     * epoch) doesn't consume it first.
     */
    val pendingDeepLink: StateFlow<PendingDeepLink?> get() = accountDeepLinks.pending

    fun consumePendingDeepLink() = accountDeepLinks.consume()

    private val _tabLinks = MutableStateFlow<String?>(null)

    /** A tab a link asked for, by its key. [MainScreen] opens it the way a tap on the bar does. */
    val tabLinks: StateFlow<String?> = _tabLinks.asStateFlow()

    fun consumeTabLink() {
        _tabLinks.value = null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Install the androidx splash screen before super.onCreate so the branded launch window
        // (theme-aware background + icon) shows through cold start, then hands off to Theme.AniSync.
        val splashScreen = installSplashScreen()
        splashScreen.setOnExitAnimationListener { splashProvider ->
            // On Android 12 (API 31-32), core-splashscreen runs applyAppSystemUiTheme() right
            // before invoking this listener, which can restore decorFitsSystemWindows and rewrite
            // bar icon appearance from the theme. Re-assert edge-to-edge and the app's own bar
            // icon polarity before the exit animation draws.
            WindowCompat.setDecorFitsSystemWindows(window, false)
            applySystemBarAppearance(
                window,
                appSettings.themeMode.value
                    .resolveDarkTheme(applicationContext.resources.configuration)
            )
            val splashView = splashProvider.view
            val fade = ObjectAnimator.ofFloat(splashView, View.ALPHA, splashView.alpha, 0f)
            val rise = ObjectAnimator.ofFloat(
                splashView, View.TRANSLATION_Y, 0f, -splashView.height * 0.04f
            )
            AnimatorSet().apply {
                playTogether(fade, rise)
                duration = 260L
                interpolator = DecelerateInterpolator()
                addListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) {
                        splashProvider.remove()
                        // Both the hand-over and remove() rewrite the window's bar appearance from
                        // the activity theme. Theme.AniSync now declares the right values, but the
                        // theme only tracks the night qualifier — the app's own theme mode is the
                        // authority, so it gets the last word here.
                        applySystemBarAppearance(
                            window,
                            appSettings.themeMode.value
                                .resolveDarkTheme(applicationContext.resources.configuration)
                        )
                    }
                })
                start()
            }
        }

        val onCreateTime = measureTimeMillis {
            super.onCreate(savedInstanceState)

            // Device-theme styling only. The app's own light/dark setting drives the bar
            // icons through WindowInsetsControllerCompat in AppTheme, which is the
            // mechanism the edge-to-edge guide documents for an in-app theme.
            enableEdgeToEdge()

            // Android 13 and later keep the language themselves, this only mends a store that
            // drifted from the setting. Earlier versions get it in AniSyncApplication.
            val savedLocale = appSettings.appLocale.value
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && savedLocale != AppLocale.SYSTEM) {
                AppCompatDelegate.setApplicationLocales(
                    LocaleListCompat.forLanguageTags(savedLocale.tag)
                )
            }

            keepActivityForLink(intent)
            handleAuthRedirect(intent)
            routeAccountDeepLink(intent)
            takeTabLink(intent)

            // Upgraders already have an account, so the first-run flow has nothing to tell them.
            // Backfilling here (not from a default) keeps the flag meaning "has been through it"
            // rather than "was installed after the flag existed". Anyone who has already opened the
            // flow is excluded: they signed in through it, and a crash or a swipe-away mid-run must
            // resume the remaining steps rather than silently count as finished.
            if (!appSettings.onboardingCompleted.value &&
                !appSettings.onboardingStarted &&
                accountManager.activeAccount.value != null
            ) {
                appSettings.completeOnboarding()
            }

            accountManager.restoreSignedInAccount()

            // App lock: on Android 13+ keep AniSync's content out of the recents/app-switcher preview
            // while the lock is on, without FLAG_SECURE, so in-app screenshots still work. Older
            // versions can't do both, so they keep screenshots and don't hide the recents preview.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                lifecycleScope.launch {
                    appLockManager.enabled.collect { lockEnabled ->
                        setRecentsScreenshotEnabled(!lockEnabled)
                    }
                }
            }

            setContent {
                // StateFlows: no initialValue, so the first frame shows the persisted value
                // instead of flashing the defaults.
                val themeMode by appSettings.themeMode.collectAsStateWithLifecycle()
                val amoledEnabled by appSettings.amoledEnabled.collectAsStateWithLifecycle()
                val motionStyle by appSettings.motionStyle.collectAsStateWithLifecycle()
                val selectedPaletteId by appSettings.selectedPaletteId.collectAsStateWithLifecycle()
                val customSeedColor by appSettings.customSeedColor.collectAsStateWithLifecycle()
                val paletteStyle by appSettings.paletteStyle.collectAsStateWithLifecycle()
                val coverQuality by appSettings.coverQuality.collectAsStateWithLifecycle()
                val titleLanguage by appSettings.titleLanguage.collectAsStateWithLifecycle()
                val gridColumnsAuto by appSettings.gridColumnsAuto.collectAsStateWithLifecycle()
                val gridColumnCount by appSettings.gridColumnCount.collectAsStateWithLifecycle()
                val typographyOverrides by appSettings.typographyOverrides.collectAsStateWithLifecycle()
                val avatarShape by appSettings.avatarShape.collectAsStateWithLifecycle()
                val avatarBackgroundEnabled by appSettings.avatarBackgroundEnabled.collectAsStateWithLifecycle()
                val disableAvatarShapeProfile by appSettings.disableAvatarShapeProfile.collectAsStateWithLifecycle()
                val displaySize by appSettings.displaySize.collectAsStateWithLifecycle()

                val useDarkTheme = themeMode.resolveDarkTheme()

                val seedColor = remember(selectedPaletteId, customSeedColor) {
                    when (selectedPaletteId) {
                        "dynamic" -> null
                        "custom" -> customSeedColor
                        else -> PresetPalettes.findById(selectedPaletteId)?.seedColor
                    }
                }

                val useDynamicColor = remember(selectedPaletteId) {
                    selectedPaletteId == "dynamic"
                }

                ProvideDisplaySize(displaySize) {
                    LibraryStatusesProvider(libraryRepository = libraryRepository) {
                        CompositionLocalProvider(
                            LocalAdaptiveInfo provides rememberAdaptiveInfo(),
                            LocalGridColumnsAuto provides gridColumnsAuto,
                            LocalGridColumnCount provides gridColumnCount,
                            LocalAppSettings provides appSettings,
                            LocalSearchShortcut provides searchShortcut,
                            com.anisync.android.presentation.components.LocalWhatsNew provides whatsNewStore,
                            LocalLinkPreviewProvider provides linkPreviewProvider,
                            com.anisync.android.domain.LocalCoverQuality provides coverQuality,
                            com.anisync.android.presentation.util.LocalTitleLanguage provides titleLanguage,
                            com.anisync.android.ui.theme.LocalAvatarShape provides avatarShape.toComposeShape(),
                            com.anisync.android.ui.theme.LocalAvatarShapeId provides avatarShape,
                            com.anisync.android.ui.theme.LocalAvatarBackgroundEnabled provides avatarBackgroundEnabled,
                            com.anisync.android.ui.theme.LocalDisableAvatarShapeProfile provides disableAvatarShapeProfile
                        ) {
                            AppTheme(
                                darkTheme = useDarkTheme,
                                dynamicColor = useDynamicColor,
                                amoled = amoledEnabled,
                                seedColor = seedColor,
                                paletteStyle = paletteStyle,
                                typographyOverrides = typographyOverrides,
                                motionStyle = motionStyle
                            ) {
                                Surface(
                                    // Test tags as view ids, for the macrobenchmarks.
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .semantics { testTagsAsResourceId = true },
                                    color = MaterialTheme.colorScheme.background
                                ) {
                                    // Edge-to-edge: nothing padded or consumed here, so each screen sees the
                                    // real insets and protects the bars with its own chrome.
                                    val onboardingCompleted by appSettings.onboardingCompleted
                                        .collectAsStateWithLifecycle()
                                    val onboardingReplay by appSettings.onboardingReplay
                                        .collectAsStateWithLifecycle()
                                    val onboardingActive = !onboardingCompleted || onboardingReplay
                                    Box(modifier = Modifier.fillMaxSize()) {
                                        // Cold Flow, seed from the account store so a logged-in cold start
                                        // doesn't flash LoginScreen for a frame.
                                        val loggedInSeed = remember { accountManager.activeAccount.value != null }
                                        val isLoggedIn by authRepository.isLoggedIn.collectAsStateWithLifecycle(
                                            initialValue = loggedInSeed
                                        )

                                        // Session expired dialog
                                        var sessionExpiry by remember {
                                            mutableStateOf<com.anisync.android.data.account.SessionExpiry?>(null)
                                        }

                                        LaunchedEffect(Unit) {
                                            authRepository.sessionExpired.collect { sessionExpiry = it }
                                        }

                                        sessionExpiry?.let { expiry ->
                                            AppAlertDialog(
                                                onDismissRequest = { sessionExpiry = null },
                                                icon = {
                                                    Icon(
                                                        imageVector = Icons.Outlined.Lock,
                                                        contentDescription = null
                                                    )
                                                },
                                                title = { Text(stringResource(R.string.session_expired_title)) },
                                                text = {
                                                    Text(
                                                        expiry.switchedTo?.let {
                                                            stringResource(R.string.session_expired_switched, expiry.expired, it)
                                                        } ?: stringResource(R.string.session_expired_message)
                                                    )
                                                },
                                                confirmButton = {
                                                    TextButton(onClick = { sessionExpiry = null }) {
                                                        Text(stringResource(R.string.ok))
                                                    }
                                                }
                                            )
                                        }

                                        // Keyed on the account session epoch: switching accounts bumps the
                                        // epoch, which tears down and rebuilds the entire MainScreen subtree
                                        // (fresh NavController + ViewModels) so screens refetch the new account.
                                        val sessionEpoch by accountManager.sessionEpoch.collectAsStateWithLifecycle()
                                        // A fresh NavController handles the activity's intent again, which
                                        // reopened the last link instead of the new account's start screen.
                                        val launchEpoch = remember { sessionEpoch }
                                        val builtAtEpoch = remember(sessionEpoch) {
                                            if (sessionEpoch != launchEpoch) intent = Intent(intent).setData(null)
                                            sessionEpoch
                                        }

                                        // Both libraries have to exist locally for the list indicators to be
                                        // truthful on the browsing screens, and only the anime one is fetched
                                        // by opening the Library tab. They also have to catch up with what was
                                        // watched elsewhere while the app sat in the background.
                                        LaunchedEffect(sessionEpoch, isLoggedIn) {
                                            if (isLoggedIn) syncLibrariesIfStale()
                                        }
                                        LifecycleEventEffect(Lifecycle.Event.ON_START) {
                                            if (isLoggedIn) syncLibrariesIfStale()
                                        }

                                        // Signing out later returns to the plain LoginScreen, onboarding is
                                        // a one-time introduction, not a login gate.
                                        if (onboardingActive) {
                                            MenuHost { OnboardingScreen() }
                                        } else if (isLoggedIn) {
                                            key(builtAtEpoch) {
                                                MenuHost { MainScreen(builtAtEpoch = builtAtEpoch) }
                                            }
                                        } else {
                                            LoginScreen()
                                        }

                                        // Defer background-only dialog listeners past frame 1 so their
                                        // Hilt singletons stay off the first-frame critical path.
                                        var postFirstFrame by remember { mutableStateOf(false) }
                                        LaunchedEffect(Unit) { postFirstFrame = true }
                                        if (postFirstFrame) {
                                            AppUpdateHandler(updateManager = updateManager.get())

                                            // App-wide options sync-conflict prompt (surfaces right after launch,
                                            // not only on the AniList Settings screen).
                                            if (isLoggedIn) {
                                                com.anisync.android.presentation.settings.UserOptionsConflictHandler(
                                                    repository = userOptionsRepository.get(),
                                                )
                                            }
                                        }

                                        // Blocking loader while an account add/switch/remove is in flight.
                                        val isAccountBusy by accountManager.isBusy.collectAsStateWithLifecycle()
                                        if (isAccountBusy) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    // Taps would otherwise reach the account being left.
                                                    .pointerInput(Unit) {}
                                                    .background(
                                                        MaterialTheme.colorScheme.scrim.copy(alpha = 0.4f)
                                                    ),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                AppCircularProgressIndicator()
                                            }
                                        }

                                        // Drawn above everything so nothing shows while locked.
                                        com.anisync.android.presentation.security.AppLockGate(appLockManager)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        Log.d("PerfMetrics", "MainActivity onCreate completed in ${onCreateTime}ms")

        // Defer background startup work and WebView warm-up until the first screen is complete so
        // frame 1 and initial covers get full CPU bandwidth without contention.
        fullyDrawnReporter.addOnReportDrawnListener {
            (application as? AniSyncApplication)?.runDeferredInit()

            // Resolve a migrated legacy login and claim pre-ownerId rows off the startup path.
            lifecycleScope.launch(Dispatchers.IO) {
                accountManager.reconcileActiveAccount()
            }

            lifecycleScope.launch(Dispatchers.IO) {
                combine(
                    appSettings.notificationsEnabled,
                    authRepository.isLoggedIn
                ) { enabled, loggedIn ->
                    enabled && loggedIn
                }
                    .distinctUntilChanged()
                    .collect { shouldSchedule ->
                        if (shouldSchedule) {
                            val scheduleTime = measureTimeMillis {
                                notificationScheduler.get().schedule()
                            }
                            Log.d(
                                "PerfMetrics",
                                "Notification scheduled in ${scheduleTime}ms via IO Thread"
                            )
                        } else {
                            notificationScheduler.get().cancel()
                        }
                    }
            }

            if (appSettings.autoUpdateEnabled.value) {
                lifecycleScope.launch(Dispatchers.IO) {
                    val allowPrerelease = appSettings.allowPrerelease.value
                    val updateCheckTime = measureTimeMillis {
                        updateManager.get().checkForUpdate(allowPrerelease)
                    }
                    Log.d(
                        "PerfMetrics",
                        "Update check completed in ${updateCheckTime}ms via IO Thread"
                    )
                }
            }

            Looper.myQueue().addIdleHandler {
                WebViewWarmer.warmUp(applicationContext)
                false
            }
        }
    }

    // Ctrl+F from a hardware keyboard opens the search of the screen on top, when it has one.
    override fun onKeyShortcut(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode == KeyEvent.KEYCODE_F && event.isCtrlPressed && searchShortcut.open()) return true
        return super.onKeyShortcut(keyCode, event)
    }

    override fun onProvideKeyboardShortcuts(
        data: MutableList<KeyboardShortcutGroup>,
        menu: Menu?,
        deviceId: Int
    ) {
        super.onProvideKeyboardShortcuts(data, menu, deviceId)
        data += KeyboardShortcutGroup(
            getString(R.string.app_name),
            listOf(
                KeyboardShortcutInfo(
                    getString(R.string.keyboard_shortcut_search),
                    KeyEvent.KEYCODE_F,
                    KeyEvent.META_CTRL_ON
                )
            )
        )
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        keepActivityForLink(intent)
        handleAuthRedirect(intent)
        if (!routeAccountDeepLink(intent) && !takeTabLink(intent)) {
            _newIntents.tryEmit(intent)
        }
    }

    /**
     * Takes a link to a whole tab out of [intent], such as the Trending widget's way into Discover.
     * Navigation opened one on top of the start tab as if it were a page of it, and the bar then
     * restored it whenever the start tab was tapped, so the start tab could not be reached again.
     */
    private fun takeTabLink(intent: Intent?): Boolean {
        val data = intent?.data ?: return false
        if (data.scheme != "anisync" || data.host != "discover" || !data.path.isNullOrEmpty()) return false
        intent.data = null
        _tabLinks.value = "discover"
        return true
    }

    /**
     * A link from a notification, a widget or another app arrives with NEW_TASK, and Navigation
     * answers that by restarting the task, which builds this activity a second time before the link
     * opens. With CLEAR_TASK as well it builds the same back stack inside the running activity.
     */
    private fun keepActivityForLink(intent: Intent?) {
        if (intent?.data == null) return
        if (intent.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0) intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK)
    }

    override fun onStart() {
        super.onStart()
        // Opening the app ends any slowdown of the notification poll. The time is written before
        // the deferred start schedules the poll, so that schedule reads this open and not the last.
        val scheduler = notificationScheduler.get()
        scheduler.markOpened()
        if (appSettings.notificationsEnabled.value && accountManager.activeAccount.value != null) {
            lifecycleScope.launch(Dispatchers.IO) { scheduler.adjust() }
        }
    }

    private fun syncLibrariesIfStale() {
        listOf(MediaType.ANIME, MediaType.MANGA).forEach { type ->
            LibrarySyncWorker.enqueueIfStale(this, type)
        }
    }

    /**
     * Handles a notification deep link tagged with an `account` query param.
     *
     * Only **diverts** when a different account must become active first: in that case it switches,
     * waits for the switch to settle, then replays the cleaned link into the rebuilt [MainScreen] via
     * [pendingDeepLink], and returns true (consumed).
     *
     * When the target account is already active (or unknown), it just strips the `account` param and
     * returns false, leaving the cleaned `intent.data` for the proven native paths — Compose's
     * cold-start auto-handle and [onNewIntent]'s `newIntents` — so same-account taps land on the
     * exact target reliably.
     */
    private fun routeAccountDeepLink(intent: Intent?): Boolean {
        val data = intent?.data ?: return false
        if (data.scheme != "anisync" || data.host == "auth") return false
        val target = (data.getQueryParameter("account") ?: return false).toIntOrNull()

        val cleanedUri = stripAccountParam(data)
        val known = target != null && accountManager.accounts.value.any { it.id == target }
        val active = accountManager.activeAccount.value?.id

        if (!known || target == active) {
            // Right account already active — let the native deep-link handlers take the cleaned link.
            intent.data = cleanedUri
            return false
        }

        // Cross-account: don't auto-handle in the wrong account; switch, then replay once the
        // subtree has rebuilt — tagged with the new epoch so only the post-switch MainScreen handles it.
        intent.data = null
        accountDeepLinks.switchThenOpen(target!!, cleanedUri)
        return true
    }

    private fun stripAccountParam(uri: Uri): Uri {
        val builder = uri.buildUpon().clearQuery()
        for (name in uri.queryParameterNames) {
            if (name == "account") continue
            for (value in uri.getQueryParameters(name)) builder.appendQueryParameter(name, value)
        }
        return builder.build()
    }

    private fun handleAuthRedirect(intent: Intent?) {
        val uri = intent?.data ?: return
        if (uri.scheme != "anisync" || uri.host != "auth") return

        val fragment = uri.fragment ?: return
        val params = parseFragment(fragment)
        val accessToken = params["access_token"] ?: return
        val expiresIn = params["expires_in"]?.toLongOrNull() ?: 0L

        // addAccount activates the new account and bumps the session epoch; the keyed MainScreen
        // subtree rebuilds itself, so no activity recreate is needed here.
        lifecycleScope.launch {
            when (accountManager.addAccount(accessToken, expiresIn)) {
                is AccountManager.AddResult.Success -> Unit
                AccountManager.AddResult.Failed -> {
                    Toast.makeText(
                        this@MainActivity,
                        getString(R.string.account_sign_in_failed),
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    /** Parses an OAuth implicit-grant URL fragment (`a=1&b=2`) into a key→value map. */
    private fun parseFragment(fragment: String): Map<String, String> =
        fragment.split('&').mapNotNull { part ->
            val eq = part.indexOf('=')
            if (eq <= 0) null else part.substring(0, eq) to Uri.decode(part.substring(eq + 1))
        }.toMap()
}

@Composable
private fun LibraryStatusesProvider(
    libraryRepository: com.anisync.android.domain.LibraryRepository,
    content: @Composable () -> Unit,
) {
    val listStatusFlow = remember(libraryRepository) { libraryRepository.observeListStatuses() }
    val libraryStatuses by listStatusFlow.collectAsStateWithLifecycle(initialValue = emptyMap())
    CompositionLocalProvider(
        com.anisync.android.presentation.util.LocalLibraryStatuses provides libraryStatuses,
        content = content,
    )
}

@Composable
private fun AppUpdateHandler(updateManager: UpdateManager) {
    val context = LocalContext.current
    val installSettingsLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            updateManager.installApk()
        }

    val updateState by updateManager.updateState.collectAsStateWithLifecycle()

    val dialogRelease = when (val state = updateState) {
        is UpdateState.UpdateAvailable -> state.release
        is UpdateState.Downloading -> state.release
        is UpdateState.ReadyToInstall -> state.release
        else -> null
    }

    if (dialogRelease != null) {
        UpdateDialog(
            updateState = updateState,
            release = dialogRelease,
            onDismiss = { updateManager.dismissUpdate() },
            onDownload = {
                updateManager.startDownload(dialogRelease)
            },
            onCancel = { updateManager.cancelDownload() },
            onInstall = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    if (context.packageManager.canRequestPackageInstalls()) {
                        updateManager.installApk()
                    } else {
                        installSettingsLauncher.launch(
                            Intent(
                                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                Uri.parse("package:${context.packageName}")
                            )
                        )
                    }
                } else {
                    updateManager.installApk()
                }
            }
        )
    }
}