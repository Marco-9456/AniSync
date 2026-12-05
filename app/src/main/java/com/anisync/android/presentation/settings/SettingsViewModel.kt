package com.anisync.android.presentation.settings

import android.content.Context
import android.widget.Toast
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.anisync.android.R
import com.anisync.android.data.AppIconManager
import com.anisync.android.data.AppLocale
import com.anisync.android.data.AppSettings
import com.anisync.android.data.CacheInventory
import com.anisync.android.data.CoverQuality
import com.anisync.android.data.DisplaySize
import com.anisync.android.data.MotionStyle
import com.anisync.android.data.NavBarStyle
import com.anisync.android.data.NotificationPreferences
import com.anisync.android.data.account.AccountManager
import com.anisync.android.data.update.UpdateCheckResult
import com.anisync.android.data.update.UpdateManager
import com.anisync.android.domain.GetProfileUseCase
import com.anisync.android.domain.UserProfile
import android.os.SystemClock
import com.anisync.android.presentation.components.alert.ToastAction
import com.anisync.android.presentation.components.alert.ToastManager
import com.anisync.android.presentation.components.alert.ToastType
import com.anisync.android.presentation.security.AppLockAuthenticator.isAppLockSupported
import com.anisync.android.ui.theme.FontAxisOverrides
import com.anisync.android.util.formatFileSize
import com.anisync.android.worker.NotificationDebugService
import com.anisync.android.worker.NotificationScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

private data class ThemePaletteState(
    val paletteId: String,
    val customColor: androidx.compose.ui.graphics.Color?,
    val style: com.materialkolor.PaletteStyle,
    val coverQuality: CoverQuality,
    val showAdultContent: Boolean
)

private data class UpdatesAndNavBarState(
    val autoUpdate: Boolean,
    val allowPrerelease: Boolean,
    val navBarStyle: NavBarStyle,
    val navBarShowLabels: Boolean,
    val navBarCornerRadius: Float,
    val navBarDoubleTapSearch: Boolean
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val appSettings: AppSettings,
    private val notificationPreferences: NotificationPreferences,
    private val notificationReadStore: com.anisync.android.data.NotificationReadStore,
    private val notificationScheduler: NotificationScheduler,
    private val notificationDebugService: NotificationDebugService,
    private val accountManager: AccountManager,
    private val updateManager: UpdateManager,
    private val cacheInventory: CacheInventory,
    private val appIconManager: AppIconManager,
    getProfileUseCase: GetProfileUseCase,
    private val toastManager: ToastManager,
    private val rateLimitGate: com.anisync.android.data.network.RateLimitGate,
    rateLimitMonitor: com.anisync.android.data.network.RateLimitMonitor,
    private val requestLedger: com.anisync.android.data.network.RequestLedger,
    private val supportPrompt: com.anisync.android.data.SupportPromptStore,
    supportersRepository: com.anisync.android.domain.SupportersRepository,
    @ApplicationContext private val context: Context
) : ViewModel() {

    /** Live request budget readout for the developer screen. */
    val rateLimitStats = rateLimitMonitor.stats

    /** Who spent the budget, for the developer screen. */
    val requestLedgerState = requestLedger.state

    val appIcon = appIconManager.current

    /** How many people have left a tip, for the Support AniSync row. */
    val supporterCount: StateFlow<Int> = supportersRepository.observeSupporters()
        .map { it.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    /**
     * The pinned budget, or null when the gate is using AniList's real one.
     *
     * Seeded from the gate, which owns it for the life of the process. Starting at null meant
     * leaving the developer screen and coming back showed the pin as off while the whole app was
     * still throttled to it.
     */
    private val _simulatedRateLimit = MutableStateFlow(rateLimitGate.simulatedLimit)
    val simulatedRateLimit: StateFlow<Int?> = _simulatedRateLimit.asStateFlow()

    private val _cacheSize = MutableStateFlow("0 B")
    private val _isCacheCleared = MutableStateFlow(false)
    private val _isCacheLoading = MutableStateFlow(false)
    private val _isCacheClearing = MutableStateFlow(false)

    /** Exposed so the UI can observe download/check state from [UpdateManager]. */
    val updateState = updateManager.updateState

    init {
        refreshCacheSize()
    }

    private val coreUiState: Flow<SettingsUiState> = combine(
        combine(
            combine(
                appSettings.themeMode,
                appSettings.titleLanguage,
                appSettings.hapticEnabled,
                appSettings.preferredStreamingService,
                appSettings.appLocale
            ) { theme, title, haptic, streaming, locale ->
                SettingsUiState(
                    themeMode = theme,
                    titleLanguage = title,
                    hapticEnabled = haptic,
                    preferredStreamingService = streaming,
                    appLocale = locale
                )
            },
            appSettings.avatarShape,
            appSettings.avatarBackgroundEnabled,
            appSettings.disableAvatarShapeProfile,
            appSettings.respectUserProfileColors
        ) { state, avatarShape, bgEnabled, disableProfile, respectColors ->
            state.copy(
                avatarShape = avatarShape,
                avatarBackgroundEnabled = bgEnabled,
                disableAvatarShapeProfile = disableProfile,
                respectUserProfileColors = respectColors
            )
        },
        combine(
            appSettings.selectedPaletteId,
            appSettings.customSeedColor,
            appSettings.paletteStyle,
            appSettings.coverQuality,
            appSettings.showAdultContent
        ) { paletteId, customColor, style, coverQuality, showAdult ->
            ThemePaletteState(paletteId, customColor, style, coverQuality, showAdult)
        },
        combine(
            combine(
                appSettings.notificationsEnabled,
                notificationPreferences.watchingEnabled,
                notificationPreferences.planningEnabled,
                notificationPreferences.upcomingEnabled,
                notificationPreferences.streamingDelayMinutes
            ) { enabled, watching, planning, upcoming, delay ->
                listOf<Any>(enabled, watching, planning, upcoming, delay)
            },
            combine(
                notificationPreferences.threadCommentReplyEnabled,
                notificationPreferences.threadSubscribedEnabled,
                notificationPreferences.threadCommentMentionEnabled,
                notificationPreferences.threadLikeEnabled,
                notificationPreferences.threadCommentLikeEnabled
            ) { commentReply, subscribed, commentMention, threadLike, commentLike ->
                listOf<Any>(commentReply, subscribed, commentMention, threadLike, commentLike)
            },
            combine(
                notificationPreferences.activityReplyEnabled,
                notificationPreferences.activityMentionEnabled,
                notificationPreferences.activityLikeEnabled,
                notificationPreferences.activityMessageEnabled,
                notificationPreferences.followsEnabled
            ) { reply, mention, like, message, follows ->
                listOf<Any>(reply, mention, like, message, follows)
            },
            combine(
                notificationPreferences.inboxReadTrackingEnabled,
                notificationPreferences.inboxMarkReadOnOpen,
                notificationPreferences.mediaUpdatesEnabled,
                notificationPreferences.submissionUpdatesEnabled,
                notificationPreferences.followRequestsEnabled
            ) { readTracking, markOnOpen, mediaUpdates, submissionUpdates, followRequests ->
                listOf<Any>(readTracking, markOnOpen, mediaUpdates, submissionUpdates, followRequests)
            }
        ) { airing, forum, activity, inbox ->
            airing + forum + activity + inbox
        },
        combine(
            appSettings.autoUpdateEnabled,
            appSettings.allowPrerelease,
            appSettings.navBarStyle,
            appSettings.navBarShowLabels,
            // Paired so the block stays inside combine's five-argument overload.
            combine(
                appSettings.navBarCornerRadius,
                appSettings.navBarDoubleTapSearch
            ) { radius, doubleTap -> radius to doubleTap }
        ) { autoUpdate, prerelease, navStyle, navLabels, (navRadius, doubleTapSearch) ->
            UpdatesAndNavBarState(
                autoUpdate, prerelease, navStyle, navLabels, navRadius, doubleTapSearch
            )
        },
        combine(
            _cacheSize,
            _isCacheCleared,
            _isCacheLoading,
            _isCacheClearing,
            getProfileUseCase()
        ) { size, cleared, loading, clearing, profile ->
            listOf(size, cleared, loading, clearing, profile)
        }
    ) { lookAndFeel, themePalette, notifications, updatesAndNav, storageAndProfile ->
        val (cacheSize, isCleared, isLoading, isClearing, profile) = storageAndProfile

        lookAndFeel.copy(
            selectedPaletteId = themePalette.paletteId,
            customSeedColor = themePalette.customColor,
            paletteStyle = themePalette.style,
            coverQuality = themePalette.coverQuality,
            showAdultContent = themePalette.showAdultContent,
            isNotificationsEnabled = notifications[0] as Boolean,
            watchingNotificationsEnabled = notifications[1] as Boolean,
            planningNotificationsEnabled = notifications[2] as Boolean,
            upcomingNotificationsEnabled = notifications[3] as Boolean,
            streamingDelayMinutes = notifications[4] as Int,
            threadCommentReplyEnabled = notifications[5] as Boolean,
            threadSubscribedEnabled = notifications[6] as Boolean,
            threadCommentMentionEnabled = notifications[7] as Boolean,
            threadLikeEnabled = notifications[8] as Boolean,
            threadCommentLikeEnabled = notifications[9] as Boolean,
            activityReplyEnabled = notifications[10] as Boolean,
            activityMentionEnabled = notifications[11] as Boolean,
            activityLikeEnabled = notifications[12] as Boolean,
            activityMessageEnabled = notifications[13] as Boolean,
            followsEnabled = notifications[14] as Boolean,
            inboxReadTrackingEnabled = notifications[15] as Boolean,
            inboxMarkReadOnOpen = notifications[16] as Boolean,
            mediaUpdatesEnabled = notifications[17] as Boolean,
            submissionUpdatesEnabled = notifications[18] as Boolean,
            followRequestsEnabled = notifications[19] as Boolean,
            isAutoUpdateEnabled = updatesAndNav.autoUpdate,
            isPrereleaseAllowed = updatesAndNav.allowPrerelease,
            navBarStyle = updatesAndNav.navBarStyle,
            navBarShowLabels = updatesAndNav.navBarShowLabels,
            navBarCornerRadius = updatesAndNav.navBarCornerRadius,
            navBarDoubleTapSearch = updatesAndNav.navBarDoubleTapSearch,
            cacheSize = cacheSize as String,
            isCacheCleared = isCleared as Boolean,
            isCacheLoading = isLoading as Boolean,
            isCacheClearing = isClearing as Boolean,
            userProfile = profile as UserProfile?,
            isLoaded = true
        )
    }

    // Per-category font playground overrides. Its own flow because the main combine above is
    // already at the 5-argument limit of the typed combine() overload.
    private val fontPlaygroundFlow: Flow<FontPlaygroundUiState> =
        appSettings.typographyOverrides.map { FontPlaygroundUiState(it) }

    val uiState: StateFlow<SettingsUiState> = combine(
        coreUiState,
        fontPlaygroundFlow,
        appSettings.amoledEnabled,
        appSettings.appLockEnabled,
        combine(
            appSettings.mediaArtworkTheming,
            appSettings.scoreOnComplete,
            appSettings.displaySize,
            appSettings.motionStyle,
            ::DisplayChoices
        ),
    ) { core, fontPlayground, amoled, appLock, choices ->
        core.copy(
            fontPlayground = fontPlayground,
            amoledEnabled = amoled,
            appLockEnabled = appLock,
            mediaArtworkTheming = choices.mediaArtworkTheming,
            scoreOnComplete = choices.scoreOnComplete,
            displaySize = choices.displaySize,
            motionStyle = choices.motionStyle
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        // The combine lands a frame or more after the first composition. Seeded with what Look and
        // feel draws, so that page does not build every swatch for the defaults and then again.
        initialValue = SettingsUiState(
            themeMode = appSettings.themeMode.value,
            amoledEnabled = appSettings.amoledEnabled.value,
            displaySize = appSettings.displaySize.value,
            motionStyle = appSettings.motionStyle.value,
            navBarStyle = appSettings.navBarStyle.value,
            navBarShowLabels = appSettings.navBarShowLabels.value,
            navBarCornerRadius = appSettings.navBarCornerRadius.value,
            avatarShape = appSettings.avatarShape.value,
            avatarBackgroundEnabled = appSettings.avatarBackgroundEnabled.value,
            respectUserProfileColors = appSettings.respectUserProfileColors.value,
            mediaArtworkTheming = appSettings.mediaArtworkTheming.value,
            selectedPaletteId = appSettings.selectedPaletteId.value,
            customSeedColor = appSettings.customSeedColor.value,
            paletteStyle = appSettings.paletteStyle.value
        )
    )

    fun onAction(action: SettingsAction) {
        when (action) {
            is SettingsAction.SetThemeMode -> appSettings.setThemeMode(action.mode)
            is SettingsAction.SetAmoledEnabled -> appSettings.setAmoledEnabled(action.enabled)
            is SettingsAction.SetDisplaySize -> appSettings.setDisplaySize(action.size)
            is SettingsAction.SetMotionStyle -> appSettings.setMotionStyle(action.style)
            is SettingsAction.SetTitleLanguage -> appSettings.setTitleLanguage(action.language)
            is SettingsAction.SetCoverQuality -> appSettings.setCoverQuality(action.quality)
            is SettingsAction.SetHapticEnabled -> appSettings.setHapticEnabled(action.enabled)
            is SettingsAction.SetScoreOnComplete -> appSettings.setScoreOnComplete(action.enabled)
            is SettingsAction.SetAppLockEnabled -> setAppLockEnabled(action.enabled)
            is SettingsAction.SetNavBarStyle -> appSettings.setNavBarStyle(action.style)
            is SettingsAction.SetStartScreen -> appSettings.setStartScreen(action.screen)
            is SettingsAction.SetAppIcon -> appIconManager.setIcon(action.icon)
            is SettingsAction.SetNavBarShowLabels -> appSettings.setNavBarShowLabels(action.show)
            is SettingsAction.SetNavBarDoubleTapSearch ->
                appSettings.setNavBarDoubleTapSearch(action.enabled)
            is SettingsAction.SetBackTrailEnabled -> appSettings.setBackTrailEnabled(action.enabled)
            is SettingsAction.SetSearchHistoryEnabled -> appSettings.setSearchHistoryEnabled(action.enabled)
            is SettingsAction.SetNavBarCornerRadius -> appSettings.setNavBarCornerRadius(action.radius)
            is SettingsAction.SetAvatarShape -> appSettings.setAvatarShape(action.shape)
            is SettingsAction.SetAvatarBackgroundEnabled -> appSettings.setAvatarBackgroundEnabled(action.enabled)
            is SettingsAction.SetDisableAvatarShapeProfile -> appSettings.setDisableAvatarShapeProfile(action.disabled)
            is SettingsAction.SetRespectUserProfileColors -> appSettings.setRespectUserProfileColors(action.enabled)
            is SettingsAction.SetMediaArtworkTheming -> appSettings.setMediaArtworkTheming(action.enabled)
            is SettingsAction.SetShowAdultContent -> appSettings.setShowAdultContent(action.enabled)
            is SettingsAction.SetPreferredStreamingService -> appSettings.setPreferredStreamingService(
                action.service
            )

            is SettingsAction.SetAppLocale -> setAppLocale(action.locale)
            is SettingsAction.SetSelectedPalette -> appSettings.setSelectedPalette(action.paletteId)
            is SettingsAction.SetCustomSeedColor -> appSettings.setCustomSeedColor(action.color)
            is SettingsAction.SetPaletteStyle -> appSettings.setPaletteStyle(action.style)

            is SettingsAction.ToggleNotifications -> toggleNotifications(action.enabled)
            is SettingsAction.SetWatchingNotificationsEnabled -> notificationPreferences.setWatchingEnabled(
                action.enabled
            )

            is SettingsAction.SetPlanningNotificationsEnabled -> notificationPreferences.setPlanningEnabled(
                action.enabled
            )

            is SettingsAction.SetUpcomingNotificationsEnabled -> notificationPreferences.setUpcomingEnabled(
                action.enabled
            )

            is SettingsAction.SetThreadCommentReplyEnabled -> notificationPreferences.setThreadCommentReplyEnabled(
                action.enabled
            )

            is SettingsAction.SetThreadSubscribedEnabled -> notificationPreferences.setThreadSubscribedEnabled(
                action.enabled
            )

            is SettingsAction.SetThreadCommentMentionEnabled -> notificationPreferences.setThreadCommentMentionEnabled(
                action.enabled
            )

            is SettingsAction.SetThreadLikeEnabled -> notificationPreferences.setThreadLikeEnabled(
                action.enabled
            )

            is SettingsAction.SetThreadCommentLikeEnabled -> notificationPreferences.setThreadCommentLikeEnabled(
                action.enabled
            )

            is SettingsAction.SetActivityReplyEnabled -> notificationPreferences.setActivityReplyEnabled(
                action.enabled
            )

            is SettingsAction.SetActivityMentionEnabled -> notificationPreferences.setActivityMentionEnabled(
                action.enabled
            )

            is SettingsAction.SetActivityLikeEnabled -> notificationPreferences.setActivityLikeEnabled(
                action.enabled
            )

            is SettingsAction.SetActivityMessageEnabled -> notificationPreferences.setActivityMessageEnabled(
                action.enabled
            )

            is SettingsAction.SetFollowsEnabled -> notificationPreferences.setFollowsEnabled(
                action.enabled
            )

            is SettingsAction.SetFollowRequestsEnabled ->
                notificationPreferences.setFollowRequestsEnabled(action.enabled)

            is SettingsAction.SetMediaUpdatesEnabled ->
                notificationPreferences.setMediaUpdatesEnabled(action.enabled)

            is SettingsAction.SetSubmissionUpdatesEnabled ->
                notificationPreferences.setSubmissionUpdatesEnabled(action.enabled)

            is SettingsAction.SetInboxReadTrackingEnabled -> {
                notificationPreferences.setInboxReadTrackingEnabled(action.enabled)
                // Switching it off drops the record it kept, so switching it back on starts from
                // AniList's own unread count instead of a watermark left behind weeks ago.
                if (!action.enabled) notificationReadStore.forget()
            }

            is SettingsAction.SetInboxMarkReadOnOpen -> notificationPreferences.setInboxMarkReadOnOpen(
                action.enabled
            )

            is SettingsAction.SetStreamingDelayMinutes -> notificationPreferences.setStreamingDelayMinutes(
                action.minutes
            )

            is SettingsAction.SetAutoUpdateEnabled -> appSettings.setAutoUpdateEnabled(action.enabled)
            is SettingsAction.SetPrereleaseAllowed -> appSettings.setAllowPrerelease(action.allowed)

            // Update operations
            is SettingsAction.CheckForUpdate -> checkForUpdate()
            is SettingsAction.StartDownload -> updateManager.startDownload(
                release = action.release,
                onError = {
                    Toast.makeText(context, R.string.app_update_failed, Toast.LENGTH_SHORT).show()
                }
            )
            is SettingsAction.CancelDownload -> updateManager.cancelDownload()
            is SettingsAction.InstallUpdate -> updateManager.installApk()
            is SettingsAction.DismissUpdate -> updateManager.dismissUpdate()

            SettingsAction.RefreshCacheSize -> refreshCacheSize()
            SettingsAction.ClearCache -> clearCache()
            SettingsAction.ResetCacheCleared -> _isCacheCleared.value = false

            SettingsAction.SendTestWatchingNotification -> notificationDebugService.sendTestWatchingNotification()
            SettingsAction.SendTestPlanningNotification -> notificationDebugService.sendTestPlanningNotification()
            SettingsAction.SendTestAdvanceNotification -> notificationDebugService.sendTestAdvanceNotification()
            SettingsAction.SendTestImminentNotification -> notificationDebugService.sendTestImminentNotification()
            SettingsAction.BumpInboxBadge -> notificationDebugService.bumpInboxBadge()
            SettingsAction.ClearAllNotifications -> notificationDebugService.clearAllNotifications()
            is SettingsAction.ShowTestToast -> showSampleToast(action.type, action.shared)
            is SettingsAction.SetSimulatedRateLimit -> {
                rateLimitGate.simulatedLimit = action.limit
                _simulatedRateLimit.value = action.limit
            }
            SettingsAction.ClearRequestLedger -> requestLedger.reset()

            SettingsAction.FetchLatestRelease -> fetchLatestRelease()
            SettingsAction.ShowSupportCard -> supportPrompt.show()
            SettingsAction.ArmSupportCard -> supportPrompt.arm()

            is SettingsAction.SetFontAxis -> appSettings.updateTypographyCategory(action.category) {
                it.withAxis(action.axis, action.value)
            }
            is SettingsAction.SetFontAxisAll -> appSettings.updateTypographyAll {
                it.withAxis(action.axis, action.value)
            }
            SettingsAction.ResetFontAxes -> appSettings.resetTypography()
        }
    }


    /**
     * Previews one toast kind.
     *
     * A device is the only place the countdown, the wavy pacing mark and the swipe actually move, so
     * the samples carry the parts that cannot be seen in a preview: a real deadline, more than one
     * field message, and an action.
     */
    private fun showSampleToast(type: ToastType, shared: Boolean = false) {
        when (type) {
            ToastType.PACING -> toastManager.showThrottleNotice()

            // The real string, so the preview shows the copy the app would actually raise.
            ToastType.DEFERRED -> toastManager.showToast(
                type = type,
                message = com.anisync.android.data.util.AppLocale.wrap(context)
                    .getString(R.string.alert_deferred_notice),
            )

            ToastType.RATE_LIMITED -> toastManager.showRateLimit(
                retryAtElapsedMs = SystemClock.elapsedRealtime() + SAMPLE_BLOCK_MS,
                totalSeconds = SAMPLE_BLOCK_MS / 1_000,
                key = "rate-limit:preview:" + SystemClock.elapsedRealtime(),
                shared = shared,
            )

            ToastType.VALIDATION_ERROR -> toastManager.showToast(
                type = type,
                title = toastManager.titleFor(type),
                message = "",
                details = listOf(
                    "The score may not be greater than 100.",
                    "Progress must be a whole number.",
                ),
                overflow = 1,
            )

            ToastType.SESSION_EXPIRED -> toastManager.showToast(
                type = type,
                title = toastManager.titleFor(type),
                message = "AniList no longer accepts this session.",
                action = ToastAction("Sign in", filled = true) { toastManager.clearToast() },
                secondaryAction = ToastAction("Later") { toastManager.dismissToast() },
            )

            ToastType.OFFLINE, ToastType.TIMEOUT, ToastType.SERVER_ERROR -> toastManager.showToast(
                type = type,
                title = toastManager.titleFor(type),
                message = "Sample body for " + type.name.lowercase().replace('_', ' ') + ".",
                action = ToastAction("Retry") { toastManager.clearToast() },
            )

            else -> toastManager.showToast(
                type = type,
                title = toastManager.titleFor(type),
                message = "Sample body for " + type.name.lowercase().replace('_', ' ') + ".",
            )
        }
    }
    private fun checkForUpdate() {
        val allowPrerelease = uiState.value.isPrereleaseAllowed
        viewModelScope.launch {
            when (val result = updateManager.checkForUpdate(allowPrerelease)) {
                is UpdateCheckResult.UpToDate -> {
                    Toast.makeText(context, context.getString(R.string.update_is_up_to_date, context.getString(R.string.app_name)), Toast.LENGTH_SHORT)
                        .show()
                }
                is UpdateCheckResult.Error -> {
                    Toast.makeText(context, R.string.app_update_failed, Toast.LENGTH_SHORT).show()
                }
                is UpdateCheckResult.Available -> {
                    // State is already updated in UpdateManager; dialog will react
                }
            }
        }
    }

    private fun fetchLatestRelease() {
        val allowPrerelease = uiState.value.isPrereleaseAllowed
        viewModelScope.launch {
            when (val result = updateManager.fetchLatestRelease(allowPrerelease)) {
                is UpdateCheckResult.UpToDate -> {
                    Toast.makeText(context, context.getString(R.string.update_is_up_to_date, context.getString(R.string.app_name)), Toast.LENGTH_SHORT)
                        .show()
                }
                is UpdateCheckResult.Error -> {
                    Toast.makeText(context, R.string.app_update_failed, Toast.LENGTH_SHORT).show()
                }
                is UpdateCheckResult.Available -> {
                    // State is already updated in UpdateManager; dialog will react
                }
            }
        }
    }

    private fun setAppLocale(locale: AppLocale) {
        appSettings.setAppLocale(locale)
        val localeList = if (locale == AppLocale.SYSTEM) {
            LocaleListCompat.getEmptyLocaleList()
        } else {
            LocaleListCompat.forLanguageTags(locale.tag)
        }
        AppCompatDelegate.setApplicationLocales(localeList)
    }

    /**
     * Turns the app lock on/off. Refuses to enable it when the device has no usable screen lock —
     * without one there'd be no way to authenticate, which would lock the user out of their own app.
     */
    private fun setAppLockEnabled(enabled: Boolean) {
        if (enabled && !context.isAppLockSupported()) {
            Toast.makeText(context, R.string.app_lock_unavailable, Toast.LENGTH_LONG).show()
            return
        }
        appSettings.setAppLockEnabled(enabled)
    }

    private fun toggleNotifications(enabled: Boolean) {
        viewModelScope.launch {
            appSettings.setNotificationsEnabled(enabled)
            if (enabled) {
                notificationScheduler.schedule()
            } else {
                notificationScheduler.cancel()
            }
        }
    }

    private fun refreshCacheSize() {
        viewModelScope.launch {
            _isCacheLoading.value = true
            _cacheSize.value = calculateCacheSizeAsync()
            _isCacheLoading.value = false
        }
    }

    private fun clearCache() {
        viewModelScope.launch {
            _isCacheClearing.value = true
            try {
                cacheInventory.clearAll()
                _cacheSize.value = formatFileSize(context, cacheInventory.totalBytes())
                _isCacheCleared.value = true
                toastManager.showToast(ToastType.SUCCESS, R.string.settings_cache_cleared)
            } catch (e: Exception) {
                // Silently fail - cache might be in use
            } finally {
                _isCacheClearing.value = false
            }
        }
    }

    private suspend fun calculateCacheSizeAsync(): String =
        formatFileSize(context, cacheInventory.totalBytes())

    fun logout(onComplete: () -> Unit) {
        viewModelScope.launch {
            accountManager.logoutActive()
            onComplete()
        }
    }

    private companion object {
        /** A whole AniList window, so the sample countdown and bar have somewhere to travel. */
        const val SAMPLE_BLOCK_MS = 60_000L
    }
}

/** Sets a single variable-font axis on a [FontAxisOverrides], keyed by [FontPlaygroundAxis]. */
private fun FontAxisOverrides.withAxis(axis: FontPlaygroundAxis, value: Float): FontAxisOverrides =
    when (axis) {
        FontPlaygroundAxis.WEIGHT -> copy(weight = value)
        FontPlaygroundAxis.WIDTH -> copy(width = value)
        FontPlaygroundAxis.OPTICAL_SIZE -> copy(opticalSize = value)
        FontPlaygroundAxis.SLANT -> copy(slant = value)
        FontPlaygroundAxis.ROUNDNESS -> copy(roundness = value)
    }

/** The overflow of the settings combine, which is already at the five flows its typed overload takes. */
private data class DisplayChoices(
    val mediaArtworkTheming: Boolean,
    val scoreOnComplete: Boolean,
    val displaySize: DisplaySize,
    val motionStyle: MotionStyle,
)
