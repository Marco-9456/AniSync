package com.anisync.android.presentation.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.anisync.android.data.AppSettings
import com.anisync.android.data.RefreshPolicy
import com.anisync.android.data.network.RateLimitMonitor
import com.anisync.android.data.network.RequestLedger
import com.anisync.android.data.util.Clock
import com.anisync.android.worker.NotificationScheduler
import com.anisync.android.worker.WidgetSync
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class DataUsageViewModel @Inject constructor(
    private val appSettings: AppSettings,
    refreshPolicy: RefreshPolicy,
    private val notificationScheduler: NotificationScheduler,
    private val widgetSync: WidgetSync,
    rateLimitMonitor: RateLimitMonitor,
    requestLedger: RequestLedger,
) : ViewModel() {

    val uiState: StateFlow<DataUsageUiState> = combine(
        appSettings.refreshMode,
        refreshPolicy.androidDataSaverOn,
        appSettings.notificationsEnabled,
        appSettings.notificationIntervalMinutes,
        appSettings.widgetsUpdateInBackground,
    ) { mode, androidSaver, notifications, minutes, widgets ->
        DataUsageUiState(mode, androidSaver, notifications, minutes, widgets)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        DataUsageUiState(
            refreshMode = appSettings.refreshMode.value,
            androidDataSaver = refreshPolicy.androidDataSaverOn.value,
            notificationsEnabled = appSettings.notificationsEnabled.value,
            notificationMinutes = appSettings.notificationIntervalMinutes.value,
            widgetsUpdateInBackground = appSettings.widgetsUpdateInBackground.value,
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
            is DataUsageAction.SetRefreshMode -> appSettings.setRefreshMode(action.mode)
            is DataUsageAction.SetNotificationMinutes -> setNotificationMinutes(action.minutes)
            is DataUsageAction.SetNotificationsEnabled -> setNotificationsEnabled(action.enabled)
            is DataUsageAction.SetWidgetsUpdate -> {
                appSettings.setWidgetsUpdateInBackground(action.enabled)
                widgetSync.reconcile()
            }
        }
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
