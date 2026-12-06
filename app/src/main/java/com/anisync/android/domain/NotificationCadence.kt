package com.anisync.android.domain

import kotlin.time.Duration.Companion.days

/** How often the app asks AniList for new notifications, the choices Settings offers. */
object NotificationIntervals {
    /** Minutes. WorkManager never runs a periodic job more often than every 15. */
    val CHOICES = listOf(15, 30, 60, 180)

    const val DEFAULT = 15

    /** A stored value that is not one of the choices, from an older build or a hand edit, becomes the nearest slower one. */
    fun coerce(minutes: Int): Int = CHOICES.firstOrNull { it >= minutes } ?: CHOICES.last()
}

/**
 * Slows the poll for an install nobody opens and stops it for one left alone for a month, so a
 * forgotten install stops spending AniList's budget and the phone's battery. Opening the app, or
 * tapping one of its notifications, puts the chosen cadence back.
 */
object Dormancy {
    private val SLOW_AFTER = 3.days
    private val SLOWER_AFTER = 14.days
    private val PAUSE_AFTER = 30.days

    private const val SLOW_MINUTES = 60
    private const val SLOWER_MINUTES = 180

    /**
     * The minutes between two polls once dormancy is applied to [chosen], or null when the poll
     * should stop. A time since the last open that is negative means the clock went backwards, and
     * counts as just opened.
     */
    fun effectiveMinutes(chosen: Int, sinceOpenedMs: Long): Int? = when {
        sinceOpenedMs < SLOW_AFTER.inWholeMilliseconds -> chosen
        sinceOpenedMs < SLOWER_AFTER.inWholeMilliseconds -> maxOf(chosen, SLOW_MINUTES)
        sinceOpenedMs < PAUSE_AFTER.inWholeMilliseconds -> maxOf(chosen, SLOWER_MINUTES)
        else -> null
    }
}

/**
 * The minutes between two polls, or null when nothing should poll. The master switch, a signed in
 * account and the system's leave to post all have to hold, or the requests go out for notifications
 * that are never shown. The poll asks this itself, so a run that starts as the switch goes off finds
 * nothing to schedule instead of putting the poll back.
 */
fun pollMinutes(
    switchedOn: Boolean,
    signedIn: Boolean,
    mayPost: Boolean,
    chosen: Int,
    sinceOpenedMs: Long,
): Int? = if (switchedOn && signedIn && mayPost) Dormancy.effectiveMinutes(chosen, sinceOpenedMs) else null

/** What to do with the periodic poll to make it match what [Dormancy] and the setting ask for. */
enum class ScheduleAction {
    /** Nothing should poll. */
    Cancel,

    /** The poll is already at the right cadence, make sure it exists and leave its timing alone. */
    Keep,

    /** The cadence changed, replace the poll. */
    Update,
}

fun scheduleAction(effectiveMinutes: Int?, scheduledMinutes: Int): ScheduleAction = when {
    effectiveMinutes == null -> ScheduleAction.Cancel
    effectiveMinutes == scheduledMinutes -> ScheduleAction.Keep
    else -> ScheduleAction.Update
}
