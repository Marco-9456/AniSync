package com.anisync.android.data

import com.anisync.android.data.media.MediaHttp
import com.anisync.android.domain.MalAnimeStats
import com.anisync.android.domain.MalMediaStatusDistribution
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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
    // Jikan applies a strict per-IP request limit. Serialize calls from the header and Stats tab.
    private val requestMutex = Mutex()
    private data class CachedStatus(val distribution: MalMediaStatusDistribution, val fetchedAt: Long)
    private val statusCache = ConcurrentHashMap<String, CachedStatus>()

    suspend fun getStats(malId: Int): MalAnimeStats? = fetchStats("anime", malId)

    suspend fun getMangaStats(malId: Int): MalAnimeStats? = fetchStats("manga", malId)

    /** Fetches public per-title MAL list-status counts from Jikan's statistics endpoint. */
    suspend fun getStatusDistribution(malId: Int, isManga: Boolean): MalMediaStatusDistribution? =
        fetchStatusDistribution(if (isManga) "manga" else "anime", malId)

    private suspend fun fetchStatusDistribution(type: String, malId: Int): MalMediaStatusDistribution? =
        withContext(Dispatchers.IO) {
            if (malId <= 0) return@withContext null
            val key = "$type:$malId"
            val now = System.currentTimeMillis()
            statusCache[key]?.takeIf { now - it.fetchedAt < CACHE_TTL_MS }?.let {
                return@withContext it.distribution
            }

            try {
                val request = Request.Builder()
                    .url("https://api.jikan.moe/v4/$type/$malId/statistics")
                    .header("Accept", "application/json")
                    .get()
                    .build()

                executeJikan(request) { response ->
                    if (!response.isSuccessful) return@withContext null
                    val root = JSONObject(response.body?.string().orEmpty())
                    val data = root.optJSONObject("data") ?: return@withContext null
                    val currentKey = if (type == "manga") "reading" else "watching"
                    val planningKey = if (type == "manga") "plan_to_read" else "plan_to_watch"
                    if (!data.has(currentKey) || !data.has("completed") ||
                        !data.has("on_hold") || !data.has("dropped") || !data.has(planningKey)
                    ) return@withContext null

                    val distribution = MalMediaStatusDistribution(
                        current = data.optInt(currentKey).coerceAtLeast(0),
                        completed = data.optInt("completed").coerceAtLeast(0),
                        paused = data.optInt("on_hold").coerceAtLeast(0),
                        dropped = data.optInt("dropped").coerceAtLeast(0),
                        planning = data.optInt(planningKey).coerceAtLeast(0)
                    )
                    statusCache[key] = CachedStatus(distribution, now)
                    distribution
                }
            } catch (_: Exception) {
                null
            }
        }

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


    private suspend fun <T> executeJikan(
        request: Request,
        block: (okhttp3.Response) -> T
    ): T = requestMutex.withLock {
        // Keep requests comfortably below Jikan's public rate limit, including when
        // the header counters and Stats tab are requested at the same time.
        delay(1_100L)
        MediaHttp.imageClient.newCall(request).execute().use(block)
    }

    private companion object {
        const val CACHE_TTL_MS = 24L * 60L * 60L * 1000L
    }
}
