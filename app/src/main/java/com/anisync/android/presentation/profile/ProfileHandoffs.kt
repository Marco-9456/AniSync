package com.anisync.android.presentation.profile

/**
 * The avatar a row drew for each user it linked to, so their profile opens on it instead of an empty
 * circle. Keyed by name, which is all a profile route carries.
 */
object ProfileHandoffs {
    private const val MAX_ENTRIES = 32

    private val avatars = object : LinkedHashMap<String, String>(MAX_ENTRIES, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>) = size > MAX_ENTRIES
    }

    /** Remembers [avatarUrl] for [name] and returns the name, so a tap reads `onUserClick(offered(name, url))`. */
    fun offered(name: String, avatarUrl: String?): String {
        if (avatarUrl != null) synchronized(avatars) { avatars[name.lowercase()] = avatarUrl }
        return name
    }

    fun avatarFor(name: String): String? = synchronized(avatars) { avatars[name.lowercase()] }

    fun clear() {
        synchronized(avatars) { avatars.clear() }
    }
}
