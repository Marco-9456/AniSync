package com.anisync.android.data.network

import android.content.Context
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Per day request totals in their own preferences file, one short string per day.
 *
 * Holds counts only. No operation names, no account, nothing that identifies who made the requests,
 * and it never leaves the device.
 */
@Singleton
class SharedPreferencesLedgerPersistence @Inject constructor(
    @ApplicationContext context: Context,
) : LedgerPersistence {

    private val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    override fun readDays(): List<DayTotals> = prefs.all.mapNotNull { (key, value) ->
        if (!key.startsWith(PREFIX) || value !is String) return@mapNotNull null
        decode(key.removePrefix(PREFIX), value)
    }

    override fun writeDay(totals: DayTotals) {
        prefs.edit { putString(PREFIX + totals.day, encode(totals)) }
    }

    override fun keepOnly(days: Set<String>) {
        val stale = prefs.all.keys.filter { it.startsWith(PREFIX) && it.removePrefix(PREFIX) !in days }
        if (stale.isNotEmpty()) prefs.edit { stale.forEach(::remove) }
    }

    internal companion object {
        private const val FILE = "request_ledger"
        private const val PREFIX = "day."

        fun encode(t: DayTotals): String = listOf(
            t.requests, t.units, t.interactiveUnits, t.prefetchUnits, t.backgroundUnits, t.rateLimited, t.deferred,
        ).joinToString(",")

        fun decode(day: String, value: String): DayTotals? {
            val n = value.split(',').map { it.toIntOrNull() ?: return null }
            if (n.size != 7) return null
            return DayTotals(day, n[0], n[1], n[2], n[3], n[4], n[5], n[6])
        }
    }
}
