package com.anisync.android.data

import android.content.Context
import androidx.core.content.edit
import com.anisync.android.domain.PremiereCodec
import com.anisync.android.domain.PremiereSnapshot
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The last look at when a signed in account's Planning titles premiere, one line of text per
 * account in its own preferences file. The notification worker reads it every poll and only asks
 * AniList when it is old, see [com.anisync.android.domain.PlanningAlerts].
 */
@Singleton
class PlanningPremiereStore @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun read(owner: Int): PremiereSnapshot? = PremiereCodec.decode(prefs.getString(key(owner), null))

    fun write(owner: Int, snapshot: PremiereSnapshot) {
        prefs.edit { putString(key(owner), PremiereCodec.encode(snapshot)) }
    }

    fun forget(owner: Int) {
        prefs.edit { remove(key(owner)) }
    }

    private fun key(owner: Int) = owner.toString()

    private companion object {
        const val FILE = "planning_premieres"
    }
}
