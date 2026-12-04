package com.anisync.android.data

import com.anisync.android.data.media.MediaHttp
import com.anisync.android.domain.MalAnimeStats
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

/**
 * Reads public MAL community counters through Jikan.
 * Anime and manga use separate cache keys; values are cached in memory for 24 hours.
 */
@javax.inject.Singleton
class MalAnimeStatsProvider @javax.inject.Inject constructor() {

    private data class Cached(val stats: MalAnimeStats, val fetchedAt: Long)
    private val cache = ConcurrentHashMap<String, Cached>()

    suspend fun getStats(malId: Int): MalAnimeStats? = fetchStats("anime", malId)

    suspend fun getMangaStats(malId: Int): MalAnimeStats? = fetchStats("manga", malId)

    private suspend fun fetchStats(type: String, malId: Int): MalAnimeStats? =
        withContext(Dispatchers.IO) {
            if (malId <= 0) return@withContext null
            val key = "$type:$malId"
            val now = System.currentTimeMillis()
            cache[key]?.takeIf { now - it.fetchedAt < CACHE_TTL_MS }?.let {
                return@withContext it.stats
            }

            try {
                val request = Request.Builder()
                    .url("https://api.jikan.moe/v4/$type/$malId")
                    .header("Accept", "application/json")
                    .get()
                    .build()

                MediaHttp.imageClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@withContext null
                    val root = JSONObject(response.body?.string().orEmpty())
                    val data = root.optJSONObject("data") ?: return@withContext null
                    val members = data.optInt("members").takeIf { it > 0 }
                    val rank = data.optInt("popularity").takeIf { it > 0 }
                    if (members == null && rank == null) return@withContext null

                    val stats = MalAnimeStats(members = members, popularityRank = rank)
                    cache[key] = Cached(stats, now)
                    stats
                }
            } catch (_: Exception) {
                null
            }
        }

    private companion object {
        const val CACHE_TTL_MS = 24L * 60L * 60L * 1000L
    }
}
