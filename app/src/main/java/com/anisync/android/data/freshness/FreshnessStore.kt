package com.anisync.android.data.freshness

import kotlin.time.Duration
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Remembers when each resource was last fetched, per account, across process death.
 *
 * The question it answers is "is this still inside its lifetime", so a start, a resume or a revisit
 * can skip a request whose answer is already on the device. It stores a time and nothing else: the
 * data itself stays in Room, in the Apollo cache or in a memory the caller keeps.
 *
 * A time is only recorded for the account that asked. A fetch that finishes after an account switch
 * calls [markFetched] with the owner it started under, or it would mark the new account's resource
 * fresh with the old account's answer.
 */
class FreshnessStore(
    private val persistence: FreshnessPersistence,
    private val ownerId: () -> Int,
    private val wallClock: () -> Long = System::currentTimeMillis,
) {

    private val changes = MutableStateFlow(0)

    /**
     * Moves on whenever a record is written or dropped, so a screen that says how old its data is
     * learns of a refresh it did not run itself, such as a background sync finishing under it.
     */
    val version: StateFlow<Int> = changes.asStateFlow()

    /** The account a fetch started now belongs to. Capture it before awaiting the network. */
    fun owner(): Int = ownerId()

    /** Milliseconds since [key] was fetched, or null when it never was or the clock went backwards. */
    fun ageMs(key: String, owner: Int = owner()): Long? {
        val fetchedAt = persistence.read(storageKey(owner, key)) ?: return null
        return (wallClock() - fetchedAt).takeIf { it >= 0 }
    }

    /** When [key] was last fetched, as wall clock milliseconds, or null when it never was or the clock went backwards. */
    fun fetchedAt(key: String, owner: Int = owner()): Long? {
        val at = persistence.read(storageKey(owner, key)) ?: return null
        return at.takeIf { it <= wallClock() }
    }

    fun isFresh(key: String, lifetime: Duration, owner: Int = owner()): Boolean {
        val age = ageMs(key, owner) ?: return false
        return age < lifetime.inWholeMilliseconds
    }

    fun markFetched(key: String, owner: Int = owner()) {
        persistence.write(storageKey(owner, key), wallClock())
        changes.update { it + 1 }
    }

    /**
     * Records [key] as fetched when an answer came over the network. A cache hit says nothing about
     * how old the data is, so it leaves the time alone.
     */
    fun recordAnswer(key: String, fromCache: Boolean, owner: Int = owner()) {
        if (!fromCache) markFetched(key, owner)
    }

    /** Makes [key] stale at once, for a change the app knows has outdated it. */
    fun forget(key: String, owner: Int = owner()) {
        persistence.remove(storageKey(owner, key))
        changes.update { it + 1 }
    }

    /** Makes every key that starts with [prefix] stale at once, for a change that outdates a whole kind of page. */
    fun forgetPrefix(prefix: String, owner: Int = owner()) {
        persistence.removeWithPrefix(storageKey(owner, prefix))
        changes.update { it + 1 }
    }

    /** Drops everything recorded for an account that was removed. */
    fun forgetOwner(owner: Int) {
        persistence.removeWithPrefix("$owner/")
        changes.update { it + 1 }
    }

    /** Drops every record, for when the data they vouched for is gone. */
    fun forgetAll() {
        persistence.removeWithPrefix("")
        changes.update { it + 1 }
    }

    private fun storageKey(owner: Int, key: String) = "$owner/$key"
}

interface FreshnessPersistence {
    fun read(key: String): Long?
    fun write(key: String, atMs: Long)
    fun remove(key: String)
    fun removeWithPrefix(prefix: String)

    /** For tests and for any build that would rather not keep the state. */
    object None : FreshnessPersistence {
        override fun read(key: String): Long? = null
        override fun write(key: String, atMs: Long) = Unit
        override fun remove(key: String) = Unit
        override fun removeWithPrefix(prefix: String) = Unit
    }
}
