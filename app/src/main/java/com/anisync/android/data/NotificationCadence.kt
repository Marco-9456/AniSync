package com.anisync.android.data

import android.content.Context
import androidx.core.content.edit
import com.anisync.android.data.account.AccountStore
import com.anisync.android.domain.pollMinutes
import com.anisync.android.util.NotificationPermissionHelper
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * What the notification poll needs to know that the setting alone does not say: when the app was
 * last opened, which decides how far [com.anisync.android.domain.Dormancy] slows it, whether the
 * poll has anyone to ask for and anywhere to post, and the cadence it is scheduled at now.
 */
@Singleton
class NotificationCadence @Inject constructor(
    @ApplicationContext private val context: Context,
    private val appSettings: AppSettings,
    private val accountStore: AccountStore,
) {
    private val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    /**
     * An install that never recorded an open, one that updated to this build, counts as opened
     * now, so the update does not slow anyone's notifications on the day it arrives.
     */
    private fun sinceOpenedMs(): Long {
        val openedAt = prefs.getLong(KEY_LAST_OPENED, 0L)
        if (openedAt == 0L) {
            markOpened()
            return 0L
        }
        return (System.currentTimeMillis() - openedAt).coerceAtLeast(0L)
    }

    /**
     * Minutes between polls right now, or null when the poll should be paused: the switch is off,
     * nobody is signed in, the system will not show a notification, or the install went dormant.
     */
    fun effectiveMinutes(): Int? = pollMinutes(
        switchedOn = appSettings.notificationsEnabled.value,
        signedIn = accountStore.activeAccount.value != null,
        mayPost = NotificationPermissionHelper.hasNotificationPermission(context),
        chosen = appSettings.notificationIntervalMinutes.value,
        sinceOpenedMs = sinceOpenedMs(),
    )

    fun markOpened() {
        prefs.edit { putLong(KEY_LAST_OPENED, System.currentTimeMillis()) }
    }

    /** The cadence the periodic work was last scheduled at, 0 when it is not scheduled. */
    fun scheduledMinutes(): Int = prefs.getInt(KEY_SCHEDULED_MINUTES, 0)

    fun setScheduledMinutes(minutes: Int) {
        prefs.edit { putInt(KEY_SCHEDULED_MINUTES, minutes) }
    }

    private companion object {
        const val FILE = "notification_cadence"
        const val KEY_LAST_OPENED = "last_opened_at"
        const val KEY_SCHEDULED_MINUTES = "scheduled_minutes"
    }
}
