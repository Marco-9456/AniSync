package com.anisync.android.data

import com.anisync.android.domain.MalAnimeStats
import com.anisync.android.domain.MalMediaStatusDistribution
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.Request
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

/**
 * Reads public MAL community counters through Jikan.
 * Anime and manga use separate cache keys; values are cached in memory for 24 hours.
 */
@javax.inject.Singleton
class MalAnimeStatsProvider @javax.inject.Inject constructor() {

    // Jikan is a JSON API, not a media CDN. Keep it off MediaHttp.imageClient,
    // whose Encrypted ClientHello configuration is intended for third-party media hosts.
    private val jikanClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .callTimeout(30, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    private data class Cached(val stats: MalAnimeStats, val fetchedAt: Long)
    private val cache = ConcurrentHashMap<String, Cached>()
    // Jikan applies a strict per-IP request limit. Serialize calls from the header and Stats tab.
    private val requestMutex = Mutex()
    // First request can go out immediately. Only subsequent calls are spaced to respect Jikan.
    private var lastRequestAt = 0L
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
                    .header("User-Agent", "AniSync/1.0 (Android; Jikan API client)")
                    .get()
                    .build()

                executeJikan(request) { response ->
                    if (!response.isSuccessful) return@executeJikan null
                    val root = JSONObject(response.body?.string().orEmpty())
                    val data = root.optJSONObject("data") ?: return@executeJikan null
                    val currentKey = if (type == "manga") "reading" else "watching"
                    val planningKey = if (type == "manga") "plan_to_read" else "plan_to_watch"
                    if (!data.has(currentKey) || !data.has("completed") ||
                        !data.has("on_hold") || !data.has("dropped") || !data.has(planningKey)
                    ) return@executeJikan null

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
            } catch (cancelled: CancellationException) {
                throw cancelled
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
                // Use Jikan's full-resource endpoint as the primary source. It returns the
                // community counters in the same response, avoiding a second dependent request.
                // The basic resource is a compatibility fallback for titles whose full endpoint
                // is temporarily unavailable or returns an incomplete payload.
                suspend fun requestStats(path: String): MalAnimeStats? {
                    val url = if (path.isBlank()) {
                        "https://api.jikan.moe/v4/$type/$malId"
                    } else {
                        "https://api.jikan.moe/v4/$type/$malId/$path"
                    }
                    val request = Request.Builder()
                        .url(url)
                        .header("Accept", "application/json")
                        .header("User-Agent", "AniSync/1.0 (Android; Jikan API client)")
                        .get()
                        .build()
                    return executeJikan(request) { response ->
                        if (!response.isSuccessful) return@executeJikan null
                        val data = JSONObject(response.body?.string().orEmpty())
                            .optJSONObject("data") ?: return@executeJikan null
                        fun positiveInt(key: String): Int? = when (val value = data.opt(key)) {
                            is Number -> value.toInt().takeIf { it > 0 }
                            is String -> value.toIntOrNull()?.takeIf { it > 0 }
                            else -> null
                        }
                        val members = positiveInt("members")
                        // MAL's rank is score-based; popularity is a separate ranking.
                        val rank = positiveInt("rank")
                        if (members == null && rank == null) null
                        else MalAnimeStats(members = members, rank = rank)
                    }
                }

                // The basic endpoint already contains members and both MAL ranking fields.
                // Prefer it over /full: the smaller response is enough for this UI and avoids
                // coupling the counters to the larger full-resource endpoint.
                val basicStats = requestStats("")
                val fullStats = if (basicStats?.members == null || basicStats.rank == null) {
                    requestStats("full")
                } else null
                val stats = MalAnimeStats(
                    members = basicStats?.members ?: fullStats?.members,
                    rank = basicStats?.rank ?: fullStats?.rank
                ).takeIf { it.members != null || it.rank != null }
                if (stats != null) cache[key] = Cached(stats, System.currentTimeMillis())
                stats
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
        }



    private suspend fun <T> executeJikan(
        request: Request,
        block: (okhttp3.Response) -> T
    ): T = requestMutex.withLock {
        var attempt = 0
        while (true) {
            // Do not add an artificial delay to the first lookup. Only space later requests.
            val waitMs = (1_100L - (System.currentTimeMillis() - lastRequestAt)).coerceAtLeast(0L)
            if (waitMs > 0L) delay(waitMs)

            val response = try {
                jikanClient.newCall(request).execute()
            } catch (error: java.io.IOException) {
                if (attempt >= 2) throw error
                attempt++
                delay(900L * attempt)
                continue
            }
            lastRequestAt = System.currentTimeMillis()

            // Jikan can temporarily rate-limit or return a gateway error. Retry those responses
            // instead of turning one transient failure into a permanently empty MAL section.
            if ((response.code == 429 || response.code == 408 || response.code in 500..599) && attempt < 2) {
                val retryAfterMs = response.header("Retry-After")
                    ?.toLongOrNull()
                    ?.times(1_000L)
                    ?: (1_200L * (attempt + 1))
                response.close()
                attempt++
                delay(retryAfterMs.coerceIn(1_000L, 8_000L))
                continue
            }

            return@withLock response.use(block)
        }
        @Suppress("UNREACHABLE_CODE")
        null as T
    }

    private companion object {
        const val CACHE_TTL_MS = 24L * 60L * 60L * 1000L
    }
}
