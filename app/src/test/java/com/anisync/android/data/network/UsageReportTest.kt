package com.anisync.android.data.network

import com.anisync.android.domain.RefreshMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UsageReportTest {

    private fun input(
        refreshMode: RefreshMode = RefreshMode.Automatic,
        androidDataSaver: Boolean = false,
        notificationMinutes: Int? = 15,
        notificationsBlocked: Boolean = false,
        widgetsUpdate: Boolean = true,
        widgets: UsageReport.Widgets = UsageReport.Widgets(airing = true, trending = true),
        userLinkPreviews: Boolean = false,
        accounts: Int = 2,
        days: List<DayTotals> = emptyList(),
    ) = UsageReport.Input(
        appVersion = "3.4.0-preview",
        android = "14 (API 34)",
        refreshMode = refreshMode,
        androidDataSaver = androidDataSaver,
        notificationMinutes = notificationMinutes,
        notificationsBlocked = notificationsBlocked,
        widgetsUpdateInBackground = widgetsUpdate,
        widgets = widgets,
        userLinkPreviews = userLinkPreviews,
        accounts = accounts,
        days = days,
    )

    private fun day(day: String, requests: Int = 10) = DayTotals(
        day = day,
        requests = requests,
        units = requests + 2,
        interactiveUnits = 3,
        prefetchUnits = 1,
        backgroundUnits = requests - 2,
        rateLimited = 0,
        deferred = 0,
    )

    @Test
    fun `the whole report reads as one pasteable block`() {
        val text = UsageReport.format(
            input(
                days = listOf(
                    DayTotals("2026-12-03", 131, 142, 38, 4, 100, 0, 0),
                    DayTotals("2026-12-04", 197, 221, 98, 21, 102, 2, 3),
                ),
            ),
        )

        assertEquals(
            """
            AniSync usage report
            App version: 3.4.0-preview
            Android: 14 (API 34)
            Refresh data: Automatic
            Android Data Saver: off
            Check for notifications: every 15 minutes
            Update widgets in the background: on
            Widgets placed: airing schedule, trending list
            User previews in links: off
            Accounts: 2

            date, requests, units, interactive, prefetch, background, rate limited, deferred
            2026-12-04, 197, 221, 98, 21, 102, 2, 3
            2026-12-03, 131, 142, 38, 4, 100, 0, 0
            """.trimIndent(),
            text,
        )
    }

    @Test
    fun `days are listed newest first whatever order they arrive in`() {
        val text = UsageReport.format(input(days = listOf(day("2026-12-01"), day("2026-12-03"), day("2026-12-02"))))

        val rows = text.lines().filter { it.startsWith("2026-") }.map { it.substringBefore(',') }

        assertEquals(listOf("2026-12-03", "2026-12-02", "2026-12-01"), rows)
    }

    @Test
    fun `only the newest days the ledger keeps are listed`() {
        val days = (1..20).map { day("2026-11-%02d".format(it)) }

        val rows = UsageReport.format(input(days = days)).lines().filter { it.startsWith("2026-") }

        assertEquals(RequestLedger.KEEP_DAYS, rows.size)
        assertTrue(rows.first().startsWith("2026-11-20"))
        assertTrue(rows.last().startsWith("2026-11-07"))
    }

    @Test
    fun `an empty ledger says so instead of printing a table with no rows`() {
        val text = UsageReport.format(input(days = emptyList()))

        assertTrue(text.lines().last() == UsageReport.NO_DAYS)
        assertFalse(text.contains(UsageReport.DAY_HEADER))
    }

    @Test
    fun `notification checks that are off read as off`() {
        assertTrue("Check for notifications: off" in UsageReport.format(input(notificationMinutes = null)).lines())
    }

    @Test
    fun `a check the system blocks reads as off with the reason`() {
        val lines = UsageReport.format(input(notificationMinutes = null, notificationsBlocked = true)).lines()

        assertTrue("Check for notifications: off, blocked in system settings" in lines)
    }

    @Test
    fun `a cadence is written out in minutes`() {
        assertTrue("Check for notifications: every 180 minutes" in UsageReport.format(input(notificationMinutes = 180)).lines())
    }

    @Test
    fun `each refresh mode has its own words`() {
        val labels = RefreshMode.entries.map { mode ->
            UsageReport.format(input(refreshMode = mode)).lines().first { it.startsWith("Refresh data:") }
        }

        assertEquals(
            listOf("Refresh data: Automatic", "Refresh data: Data saver", "Refresh data: Manual"),
            labels,
        )
    }

    @Test
    fun `android data saver and the widget switch are reported as they are`() {
        val lines = UsageReport.format(input(androidDataSaver = true, widgetsUpdate = false)).lines()

        assertTrue("Android Data Saver: on" in lines)
        assertTrue("Update widgets in the background: off" in lines)
    }

    @Test
    fun `user previews are reported as they are`() {
        fun line(on: Boolean) = UsageReport.format(input(userLinkPreviews = on))
            .lines().first { it.startsWith("User previews in links:") }

        assertEquals("User previews in links: off", line(on = false))
        assertEquals("User previews in links: on", line(on = true))
    }

    @Test
    fun `placed widgets are named by what they sync`() {
        fun placed(airing: Boolean, trending: Boolean) =
            UsageReport.format(input(widgets = UsageReport.Widgets(airing, trending)))
                .lines().first { it.startsWith("Widgets placed:") }

        assertEquals("Widgets placed: none", placed(airing = false, trending = false))
        assertEquals("Widgets placed: airing schedule", placed(airing = true, trending = false))
        assertEquals("Widgets placed: trending list", placed(airing = false, trending = true))
        assertEquals("Widgets placed: airing schedule, trending list", placed(airing = true, trending = true))
    }

    @Test
    fun `every line is a known label or a day row, so nothing else can slip in`() {
        val labels = listOf(
            "AniSync usage report", "App version: ", "Android: ", "Refresh data: ", "Android Data Saver: ",
            "Check for notifications: ", "Update widgets in the background: ", "Widgets placed: ",
            "User previews in links: ", "Accounts: ",
        )
        val dayRow = Regex("""\d{4}-\d{2}-\d{2}(, \d+){7}""")
        val text = UsageReport.format(input(days = (1..14).map { day("2026-11-%02d".format(it), requests = it * 7) }))

        text.lines().forEach { line ->
            val known = line.isEmpty() || line == UsageReport.DAY_HEADER || labels.any { line.startsWith(it) } || dayRow.matches(line)
            assertTrue("unexpected line: $line", known)
        }
    }
}
