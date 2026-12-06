package com.anisync.android.data.network

import com.anisync.android.domain.RefreshMode

/**
 * The plain text Data usage puts on the clipboard for a bug report. Counts and settings only, never
 * a name, an id, a title or an address, and always in English so reports from different phones line
 * up whatever language the app runs in.
 */
object UsageReport {

    /** The widgets that sync in the background and are placed. The others cost no request. */
    data class Widgets(val airing: Boolean = false, val trending: Boolean = false)

    data class Input(
        val appVersion: String,
        val android: String,
        val refreshMode: RefreshMode,
        val androidDataSaver: Boolean,
        /** Minutes between notification checks, null while they are off or blocked. */
        val notificationMinutes: Int?,
        /** The switch is on but the system blocks notifications, so no check runs. */
        val notificationsBlocked: Boolean = false,
        val widgetsUpdateInBackground: Boolean,
        val widgets: Widgets,
        val userLinkPreviews: Boolean,
        val accounts: Int,
        /** In any order. The newest [RequestLedger.KEEP_DAYS] are listed. */
        val days: List<DayTotals>,
    )

    fun format(input: Input): String {
        val lines = mutableListOf(
            "AniSync usage report",
            "App version: ${input.appVersion}",
            "Android: ${input.android}",
            "Refresh data: ${input.refreshMode.label()}",
            "Android Data Saver: ${input.androidDataSaver.onOff()}",
            "Check for notifications: ${input.checkLine()}",
            "Update widgets in the background: ${input.widgetsUpdateInBackground.onOff()}",
            "Widgets placed: ${input.widgets.label()}",
            "User previews in links: ${input.userLinkPreviews.onOff()}",
            "Accounts: ${input.accounts}",
            "",
        )
        val days = input.days.sortedByDescending { it.day }.take(RequestLedger.KEEP_DAYS)
        if (days.isEmpty()) {
            lines += NO_DAYS
        } else {
            lines += DAY_HEADER
            days.mapTo(lines) { it.row() }
        }
        return lines.joinToString("\n")
    }

    internal const val DAY_HEADER = "date, requests, units, interactive, prefetch, background, rate limited, deferred"
    internal const val NO_DAYS = "No days recorded yet"

    private fun DayTotals.row() = listOf(
        day, requests, units, interactiveUnits, prefetchUnits, backgroundUnits, rateLimited, deferred,
    ).joinToString(", ")

    private fun RefreshMode.label() = when (this) {
        RefreshMode.Automatic -> "Automatic"
        RefreshMode.DataSaver -> "Data saver"
        RefreshMode.Manual -> "Manual"
    }

    private fun Boolean.onOff() = if (this) "on" else "off"

    private fun Input.checkLine() = when {
        notificationsBlocked -> "off, blocked in system settings"
        notificationMinutes == null -> "off"
        else -> "every $notificationMinutes minutes"
    }

    private fun Widgets.label() = listOfNotNull(
        "airing schedule".takeIf { airing },
        "trending list".takeIf { trending },
    ).ifEmpty { listOf("none") }.joinToString(", ")
}
