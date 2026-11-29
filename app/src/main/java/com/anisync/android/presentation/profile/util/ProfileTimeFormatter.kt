package com.anisync.android.presentation.profile.util

import android.text.format.DateUtils

fun formatProfileRelativeTime(timeMillis: Long?): String {
    if (timeMillis == null || timeMillis == 0L) return "Unknown"
    return try {
        val now = System.currentTimeMillis()
        DateUtils.getRelativeTimeSpanString(timeMillis, now, DateUtils.MINUTE_IN_MILLIS).toString()
    } catch (e: Exception) {
        "Unknown"
    }
}


/** Treat a profile as online when its last activity was within the previous 30 minutes. */
fun isProfileOnline(timeMillis: Long?, nowMillis: Long = System.currentTimeMillis()): Boolean {
    if (timeMillis == null || timeMillis <= 0L) return false
    val elapsed = nowMillis - timeMillis
    return elapsed in 0L..(30L * DateUtils.MINUTE_IN_MILLIS)
}
