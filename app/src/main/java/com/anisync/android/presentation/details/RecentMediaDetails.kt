package com.anisync.android.presentation.details

import com.anisync.android.domain.MediaDetails
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The title pages shown last, as they were drawn, so opening one again draws it on the first frame.
 * Room and Apollo only answer from a background thread, a frame or more after the page appears.
 *
 * Kept per account, since a page carries its viewer's list entry.
 */
@Singleton
class RecentMediaDetails @Inject constructor() {

    private class Entry(val ownerId: Int, val details: MediaDetails)

    private val entries = object : LinkedHashMap<Int, Entry>(MAX_ENTRIES, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, Entry>) = size > MAX_ENTRIES
    }

    fun put(ownerId: Int, details: MediaDetails) {
        synchronized(entries) { entries[details.id] = Entry(ownerId, details) }
    }

    fun get(ownerId: Int, mediaId: Int): MediaDetails? =
        synchronized(entries) { entries[mediaId]?.takeIf { it.ownerId == ownerId }?.details }

    private companion object {
        const val MAX_ENTRIES = 24
    }
}
