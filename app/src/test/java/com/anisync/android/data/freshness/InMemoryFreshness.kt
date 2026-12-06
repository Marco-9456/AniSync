package com.anisync.android.data.freshness

internal class InMemoryFreshness : FreshnessPersistence {
    private val values = mutableMapOf<String, Long>()
    override fun read(key: String) = values[key]
    override fun write(key: String, atMs: Long) { values[key] = atMs }
    override fun remove(key: String) { values.remove(key) }
    override fun removeWithPrefix(prefix: String) { values.keys.removeAll { it.startsWith(prefix) } }
}
