package com.anisync.android.presentation.settings

import android.content.Context
import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.anisync.android.BuildConfig
import com.anisync.android.data.AppSettings
import com.anisync.android.data.RefreshPolicy
import com.anisync.android.data.account.AccountManager
import com.anisync.android.data.network.RateLimitMonitor
import com.anisync.android.data.network.RequestLedger
import com.anisync.android.data.network.UsageReport
import com.anisync.android.data.util.Clock
import com.anisync.android.util.NotificationPermissionHelper
import com.anisync.android.widget.core.WidgetUse
import com.anisync.android.worker.NotificationScheduler
import com.anisync.android.worker.WidgetSync
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class DataUsageViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val appSettings: AppSettings,
    private val refreshPolicy: RefreshPolicy,
    private val notificationScheduler: NotificationScheduler,
    private val widgetSync: WidgetSync,
    private val accountManager: AccountManager,
    rateLimitMonitor: RateLimitMonitor,
    private val requestLedger: RequestLedger,
) : ViewModel() {

    /** What the system lets the app post, read again whenever the screen comes back to the front. */
    private val canPost = MutableStateFlow(NotificationPermissionHelper.hasNotificationPermission(context))

    val uiState: StateFlow<DataUsageUiState> = combine(
        appSettings.refreshMode,
        refreshPolicy.androidDataSaverOn,
        appSettings.notificationsEnabled,
        appSettings.notificationIntervalMinutes,
        appSettings.widgetsUpdateInBackground,
    ) { mode, androidSaver, notifications, minutes, widgets ->
        DataUsageUiState(mode, androidSaver, notifications, minutes, widgets)
    }.combine(appSettings.userLinkPreviews) { state, users ->
        state.copy(userLinkPreviews = users)
    }.combine(canPost) { state, can ->
        state.copy(canPostNotifications = can)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        DataUsageUiState(
            refreshMode = appSettings.refreshMode.value,
            androidDataSaver = refreshPolicy.androidDataSaverOn.value,
            notificationsEnabled = appSettings.notificationsEnabled.value,
            notificationMinutes = appSettings.notificationIntervalMinutes.value,
            widgetsUpdateInBackground = appSettings.widgetsUpdateInBackground.value,
            userLinkPreviews = appSettings.userLinkPreviews.value,
            canPostNotifications = canPost.value,
        ),
    )

    /** Read once a second while the screen is up, so the countdowns move. Apart from [uiState] so only the card redraws. */
    val budget: StateFlow<RequestBudget> = combine(
        rateLimitMonitor.stats,
        requestLedger.state,
        flow {
            while (true) {
                emit(Clock.System.nowMs())
                delay(1_000)
            }
        },
    ) { stats, ledger, now -> budgetOf(stats, ledger, now) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RequestBudget())

    fun onAction(action: DataUsageAction) {
        when (action) {
            DataUsageAction.Resumed -> canPost.value = NotificationPermissionHelper.hasNotificationPermission(context)
            is DataUsageAction.SetRefreshMode -> appSettings.setRefreshMode(action.mode)
            is DataUsageAction.SetNotificationMinutes -> setNotificationMinutes(action.minutes)
            is DataUsageAction.SetNotificationsEnabled -> setNotificationsEnabled(action.enabled)
            is DataUsageAction.SetWidgetsUpdate -> {
                appSettings.setWidgetsUpdateInBackground(action.enabled)
                widgetSync.reconcile()
            }
            is DataUsageAction.SetUserLinkPreviews -> appSettings.setUserLinkPreviews(action.enabled)
        }
    }

    /** The text for the Copy usage report row, read from the values as they are when it is asked for. */
    fun usageReport(): String {
        val check = DataUsageUiState(
            notificationsEnabled = appSettings.notificationsEnabled.value,
            notificationMinutes = appSettings.notificationIntervalMinutes.value,
            canPostNotifications = NotificationPermissionHelper.hasNotificationPermission(context),
        )
        return UsageReport.format(
            UsageReport.Input(
                appVersion = BuildConfig.VERSION_NAME,
                android = "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
                refreshMode = appSettings.refreshMode.value,
                androidDataSaver = refreshPolicy.androidDataSaverOn.value,
                notificationMinutes = check.checkMinutes,
                notificationsBlocked = check.notificationsBlocked,
                widgetsUpdateInBackground = appSettings.widgetsUpdateInBackground.value,
                widgets = UsageReport.Widgets(airing = WidgetUse.airing(context), trending = WidgetUse.trending(context)),
                userLinkPreviews = appSettings.userLinkPreviews.value,
                accounts = accountManager.accounts.value.size,
                days = requestLedger.state.value.days,
            ),
        )
    }

    private fun setNotificationMinutes(minutes: Int) {
        appSettings.setNotificationIntervalMinutes(minutes)
        // The poll is moved now, a switched off one stays off and takes the new cadence when it is switched on.
        if (appSettings.notificationsEnabled.value) viewModelScope.launch { notificationScheduler.schedule() }
    }

    private fun setNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            appSettings.setNotificationsEnabled(enabled)
            if (enabled) notificationScheduler.schedule() else notificationScheduler.cancel()
        }
    }
}
