package com.anisync.android.data.freshness

import android.content.Context
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** One long per account and resource in its own preferences file. Times only, never content. */
@Singleton
class SharedPreferencesFreshnessPersistence @Inject constructor(
    @ApplicationContext context: Context,
) : FreshnessPersistence {

    private val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    override fun read(key: String): Long? = if (prefs.contains(key)) prefs.getLong(key, 0L) else null

    override fun write(key: String, atMs: Long) {
        prefs.edit { putLong(key, atMs) }
    }

    override fun remove(key: String) {
        prefs.edit { remove(key) }
    }

    override fun removeWithPrefix(prefix: String) {
        val keys = prefs.all.keys.filter { it.startsWith(prefix) }
        if (keys.isNotEmpty()) prefs.edit { keys.forEach(::remove) }
    }

    private companion object {
        const val FILE = "freshness"
    }
}
