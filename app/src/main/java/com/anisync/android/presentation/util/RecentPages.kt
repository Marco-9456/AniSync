package com.anisync.android.presentation.util

import com.anisync.android.domain.CharacterDetails
import com.anisync.android.domain.MediaDetails
import com.anisync.android.domain.StaffDetails
import com.anisync.android.domain.StudioDetails
import com.anisync.android.domain.UserProfile
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Pages shown last, as they were drawn, so opening one again draws it on the first frame. Room and
 * Apollo only answer from a background thread, a frame or more after the page appears, and the
 * person and studio pages always ask the network.
 *
 * Kept per account, since each page carries the viewer's own state: their list entry, their
 * favourites.
 */
class PageMemory<K : Any, T : Any>(private val capacity: Int) {

    private class Entry<T>(val ownerId: Int, val page: T)

    private val entries = object : LinkedHashMap<K, Entry<T>>(capacity, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<K, Entry<T>>) = size > capacity
    }

    fun put(ownerId: Int, key: K, page: T) {
        synchronized(entries) { entries[key] = Entry(ownerId, page) }
    }

    fun get(ownerId: Int, key: K): T? =
        synchronized(entries) { entries[key]?.takeIf { it.ownerId == ownerId }?.page }

    /** Rewrites the page kept for [key], for a change the viewer made on it, such as a favourite. */
    fun update(ownerId: Int, key: K, transform: (T) -> T) {
        synchronized(entries) {
            val entry = entries[key]?.takeIf { it.ownerId == ownerId } ?: return
            entries[key] = Entry(ownerId, transform(entry.page))
        }
    }

    fun forget(ownerId: Int) {
        synchronized(entries) { entries.values.removeAll { it.ownerId == ownerId } }
    }
}

@Singleton
class RecentPages @Inject constructor() {
    val media = PageMemory<Int, MediaDetails>(capacity = 24)
    val characters = PageMemory<Int, CharacterDetails>(capacity = 16)
    val staff = PageMemory<Int, StaffDetails>(capacity = 16)
    val studios = PageMemory<Int, StudioDetails>(capacity = 16)

    /** Keyed by lowercased user name, with the viewer's own profile under an empty name. */
    val profiles = PageMemory<String, UserProfile>(capacity = 8)

    /** Drops what an account that signed out or was removed left here. */
    fun forget(ownerId: Int) {
        media.forget(ownerId)
        characters.forget(ownerId)
        staff.forget(ownerId)
        studios.forget(ownerId)
        profiles.forget(ownerId)
    }
}
