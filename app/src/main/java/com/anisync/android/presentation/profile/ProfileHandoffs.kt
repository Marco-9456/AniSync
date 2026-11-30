package com.anisync.android.presentation.profile

import com.anisync.android.presentation.util.HandoffStore

/**
 * The avatar a row drew for each user it linked to, so their profile opens on it instead of an empty
 * circle. Keyed by name, which is all a profile route carries.
 */
object ProfileHandoffs {
    private val avatars = HandoffStore<String, String>(capacity = 32, lifetimeMillis = HandoffStore.NoExpiry)

    /** Remembers [avatarUrl] for [name] and returns the name, so a tap reads `onUserClick(offered(name, url))`. */
    fun offered(name: String, avatarUrl: String?): String {
        if (avatarUrl != null) avatars.offer(name.lowercase(), avatarUrl)
        return name
    }

    fun avatarFor(name: String): String? = avatars.peek(name.lowercase())
}
