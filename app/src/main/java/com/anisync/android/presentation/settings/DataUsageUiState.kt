package com.anisync.android.presentation.settings

import com.anisync.android.data.network.LedgerState
import com.anisync.android.data.network.RateLimitStats
import com.anisync.android.data.network.RateLimitWindow
import com.anisync.android.domain.NotificationIntervals
import com.anisync.android.domain.RefreshMode

data class DataUsageUiState(
    val refreshMode: RefreshMode = RefreshMode.Automatic,
    /** Android's Data Saver restricts the app, which makes Automatic refresh like Data saver. */
    val androidDataSaver: Boolean = false,
    val notificationsEnabled: Boolean = false,
    val notificationMinutes: Int = NotificationIntervals.DEFAULT,
    val widgetsUpdateInBackground: Boolean = true,
    val userLinkPreviews: Boolean = false,
    /** False while the system will not show a notification from the app, whatever the switch says. */
    val canPostNotifications: Boolean = true,
) {
    /** The cadence the check really runs at, null while it is switched off or the system blocks it. */
    val checkMinutes: Int? get() = notificationMinutes.takeIf { notificationsEnabled && canPostNotifications }

    /** The switch is on but the system blocks notifications, so the check stands down. */
    val notificationsBlocked: Boolean get() = notificationsEnabled && !canPostNotifications
}

sealed interface DataUsageAction {
    /** The screen is back in front, so what the system allows may have changed since it was last read. */
    data object Resumed : DataUsageAction
    data class SetRefreshMode(val mode: RefreshMode) : DataUsageAction
    data class SetNotificationMinutes(val minutes: Int) : DataUsageAction
    data class SetNotificationsEnabled(val enabled: Boolean) : DataUsageAction
    data class SetWidgetsUpdate(val enabled: Boolean) : DataUsageAction
    data class SetUserLinkPreviews(val enabled: Boolean) : DataUsageAction
}

/**
 * The request budget as the card shows it. The times are what is left at the moment it was read,
 * so a screen that reads it every second sees them count down.
 */
data class RequestBudget(
    /** Units AniList has counted in the current minute. */
    val used: Int = 0,
    val limit: Int = RateLimitWindow.DEFAULT_LIMIT,
    val resetsInMs: Long = 0,
    /** Greater than zero while nothing may be sent. */
    val blockedForMs: Long = 0,
    /** AniList answered 403 lately and background work is off for a few minutes. */
    val apiPaused: Boolean = false,
    val unitsToday: Int = 0,
    val blockedToday: Int = 0,
    /** About what others on the same network address spent in the last minute. */
    val sharedUnits: Int = 0,
) {
    val blocked: Boolean get() = blockedForMs > 0

    /** The shared line is only worth showing once the estimate is clear of its noise. */
    val sharedShown: Boolean get() = sharedUnits >= SHARED_SHOWN_FROM

    companion object {
        const val SHARED_SHOWN_FROM = 5
    }
}

/** Reads the gate and the ledger at [nowMs], on the clock the gate publishes with. */
fun budgetOf(stats: RateLimitStats, ledger: LedgerState, nowMs: Long): RequestBudget {
    val age = if (stats.atMs == 0L) 0L else (nowMs - stats.atMs).coerceAtLeast(0)
    val resetsIn = if (stats.atMs == 0L) 0L else (stats.windowResetsInMs - age).coerceAtLeast(0)
    val limit = stats.limit.takeIf { it > 0 } ?: RateLimitWindow.DEFAULT_LIMIT
    return RequestBudget(
        // A window that has run out holds nothing, whatever it held when it was published.
        used = if (resetsIn > 0) stats.usedUnits.coerceIn(0, limit) else 0,
        limit = limit,
        resetsInMs = resetsIn,
        blockedForMs = if (stats.atMs == 0L) 0L else (stats.blockedForMs - age).coerceAtLeast(0),
        apiPaused = stats.atMs != 0L && stats.apiPausedForMs - age > 0,
        unitsToday = ledger.today?.units ?: 0,
        blockedToday = ledger.today?.rateLimited ?: 0,
        // The estimate describes the minute it was taken in, so it ends with the window it belongs to.
        sharedUnits = if (resetsIn > 0) ledger.unexplainedUnits else 0,
    )
}
