package com.anisync.android.presentation.details

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.anisync.android.cloudstream.CloudStreamRuntime
import com.anisync.android.presentation.components.VideoPlayer
import com.anisync.android.presentation.components.rememberAutoTranslatedText
import com.anisync.android.presentation.components.FullscreenVideoHost
import com.anisync.android.presentation.components.FullscreenVideoBridge
import com.anisync.android.presentation.components.PlayerPreferences
import com.anisync.android.presentation.details.components.SheetLabel
import com.anisync.android.presentation.details.components.ThemeSheet
import com.anisync.android.presentation.details.components.ThemeSheetIdentity
import com.anisync.android.presentation.details.components.SourceChip
import com.anisync.android.presentation.library.components.SortIcon
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Semaphore
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.Normalizer
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.Locale

private fun formatEpisodeReleaseDate(value: String?): String {
    val raw = value?.trim().orEmpty()
    if (raw.isBlank()) return "Tanggal rilis belum tersedia"
    return try {
        val datePart = raw.take(10)
        LocalDate.parse(datePart).format(DateTimeFormatter.ofPattern("dd MMM yyyy", Locale("id", "ID")))
    } catch (_: DateTimeParseException) {
        raw
    }
}

private data class ResolveHit(val provider: String, val item: Map<String, Any?>, val score: Int)
private data class AniZipEpisode(val title: String?, val summary: String?, val image: String?, val releaseDate: String? = null)
private object CloudStreamWatchCache { val anime = mutableMapOf<Int, Triple<ResolveHit, Map<String, Any?>, List<Map<String, Any?>>>>(); val streams = mutableMapOf<String, Pair<List<Map<String, Any?>>, List<Map<String, Any?>>>>() }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CloudStreamWatchContent(
    mediaId: Int,
    mediaTitle: String,
    romajiTitle: String?,
    englishTitle: String?,
    synonyms: List<String>,
    malId: Int?,
    trackedProgress: Int? = null,
    onEpisodeCountChange: (Int) -> Unit = {},
    modifier: Modifier = Modifier,
    panelViewportModifier: Modifier = Modifier,
    panelViewportTopInWindow: Float = 0f,
) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val currentOrientation by rememberUpdatedState(configuration.orientation)
    val scope = rememberCoroutineScope()
    val prefs = remember(context) { context.getSharedPreferences("anisync_auto_resolve", 0) }
    val playbackStatePrefs = remember(context) { context.getSharedPreferences("anisync_playback_state", 0) }
    fun playbackKey(item: Map<String, Any?>): String {
        val episodeId = item["data"]?.toString()?.takeIf(String::isNotBlank)
            ?: item["episode"]?.toString()?.takeIf(String::isNotBlank)
            ?: item["name"]?.toString().orEmpty()
        return "media_${mediaId}_episode_${episodeId.hashCode()}"
    }
    fun savedPlaybackPosition(item: Map<String, Any?>): Long = playbackStatePrefs.getLong("${playbackKey(item)}_position", 0L).coerceAtLeast(0L)
    fun savedPlaybackProgress(item: Map<String, Any?>): Float = playbackStatePrefs.getFloat("${playbackKey(item)}_progress", 0f).coerceIn(0f, 1f)
    fun savedPlaybackServer(item: Map<String, Any?>): String? = playbackStatePrefs.getString("${playbackKey(item)}_server", null)
    fun savedPlaybackQuality(item: Map<String, Any?>): Int? = playbackStatePrefs.getInt("${playbackKey(item)}_quality", 0).takeIf { it > 0 }
    val providerPriorityPrefs = remember(context) { context.getSharedPreferences("cloudstream_provider_priority", 0) }
    val aliases = remember(mediaTitle, romajiTitle, englishTitle, synonyms) {
        (listOfNotNull(romajiTitle, englishTitle, mediaTitle) + synonyms)
            .map(String::trim).filter(String::isNotBlank).distinctBy(::normalizeTitle).take(8)
    }
    var providers by remember { mutableStateOf<List<Map<String, Any?>>>(emptyList()) }
    var hits by remember { mutableStateOf<List<ResolveHit>>(emptyList()) }
    var selected by remember { mutableStateOf<ResolveHit?>(null) }
    var anime by remember { mutableStateOf<Map<String, Any?>?>(null) }
    var episodes by remember { mutableStateOf<List<Map<String, Any?>>>(emptyList()) }
    LaunchedEffect(episodes.size) { onEpisodeCountChange(episodes.size) }
    var metadata by remember { mutableStateOf<Map<Int, AniZipEpisode>>(emptyMap()) }
    var episode by remember { mutableStateOf<Map<String, Any?>?>(null) }
    var streams by remember { mutableStateOf<List<Map<String, Any?>>>(emptyList()) }
    var subtitles by remember { mutableStateOf<List<Map<String, Any?>>>(emptyList()) }
    var selectedStream by remember { mutableStateOf<Map<String, Any?>?>(null) }
    var activePlaybackPosition by remember { mutableLongStateOf(0L) }
    var activePlaybackQuality by remember { mutableIntStateOf(0) }
    var preloadStream by remember { mutableStateOf<Map<String, Any?>?>(null) }
    var preloadRequestId by remember { mutableIntStateOf(0) }
    var episodeResolveRequestId by remember { mutableIntStateOf(0) }
    var resolving by remember { mutableStateOf(false) }
    var sourceLoadRequestId by remember { mutableIntStateOf(0) }
    var titleResolveRequestId by remember { mutableIntStateOf(0) }
    var manualSearchRequestId by remember { mutableIntStateOf(0) }
    var manualSearching by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("Menyiapkan Auto Resolve…") }
    var error by remember { mutableStateOf<String?>(null) }
    var correction by remember { mutableStateOf(false) }
    var sheet by rememberSaveable(mediaId) { mutableStateOf(false) }
    // Keep the normal animated modal sheet, while ignoring transient dismissals caused by rotation.
    var lastSheetOrientation by remember { mutableIntStateOf(configuration.orientation) }
    var orientationChangeInProgress by remember { mutableStateOf(false) }
    var rotationGuardUntilMs by remember { mutableLongStateOf(0L) }
    var manualSheetDismissRequested by remember { mutableStateOf(false) }
    val episodeSheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        confirmValueChange = { target ->
            if (target != SheetValue.Hidden) true else {
                val acceptedAsManualClose =
                    !orientationChangeInProgress &&
                    android.os.SystemClock.elapsedRealtime() >= rotationGuardUntilMs &&
                    currentOrientation == lastSheetOrientation
                if (acceptedAsManualClose) manualSheetDismissRequested = true
                acceptedAsManualClose
            }
        },
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)
    )
    LaunchedEffect(configuration.orientation) {
        if (lastSheetOrientation != configuration.orientation) {
            lastSheetOrientation = configuration.orientation
            orientationChangeInProgress = true
            rotationGuardUntilMs = android.os.SystemClock.elapsedRealtime() + 2_500L
            if (sheet) episodeSheetState.expand()
            delay(2_500L)
            orientationChangeInProgress = false
        }
    }
    var autoNextEnabled by remember { mutableStateOf(PlayerPreferences.autoNext(context)) }
    var autoNextHandledEpisode by remember { mutableStateOf<String?>(null) }
    var autoNextFullscreen by remember { mutableStateOf(false) }
    var fullscreenSessionActive by remember { mutableStateOf(false) }
    var episodeFullscreenActive by remember { mutableStateOf(false) }
    var episodePopupVisible by remember { mutableStateOf(false) }
    var manualQuery by remember(mediaTitle) { mutableStateOf(mediaTitle) }
    LaunchedEffect(episode, selectedStream) {
        val item = episode
        val streamName = selectedStream?.get("name")?.toString()?.takeIf(String::isNotBlank)
        if (item != null && streamName != null && PlayerPreferences.rememberPlaybackState(context)) {
            playbackStatePrefs.edit().putString("${playbackKey(item)}_server", streamName).apply()
        }
    }

    fun loadHit(hit: ResolveHit, allowFallback: Boolean = true) {
        val requestId = ++sourceLoadRequestId
        episodeResolveRequestId++
        selected = hit

        // Switching provider must detach every piece of episode/player state from the old source.
        anime = null
        episodes = emptyList()
        episode = null
        sheet = false
        streams = emptyList()
        subtitles = emptyList()
        selectedStream = null
        preloadStream = null
        preloadRequestId++
        FullscreenVideoBridge.episodeLabel.value = null
        error = null

        val cachedAnime = CloudStreamWatchCache.anime[mediaId]
        if (cachedAnime != null &&
            cachedAnime.first.provider == hit.provider &&
            cachedAnime.first.item["url"] == hit.item["url"]
        ) {
            anime = cachedAnime.second
            episodes = cachedAnime.third
            resolving = false
            return
        }

        resolving = true
        status = "Memuat ulang episode dari ${hit.provider}…"
        scope.launch {
            try {
                val candidates = if (allowFallback) listOf(hit) + hits.filter { it != hit } else listOf(hit)
                var chosen: ResolveHit? = null
                var detail: Map<String, Any?>? = null
                var episodeList = emptyList<Map<String, Any?>>()
                for (candidate in candidates) {
                    val loaded = withContext(Dispatchers.IO) {
                        CloudStreamRuntime.loadAnime(candidate.provider, candidate.item["url"]?.toString().orEmpty())
                    }
                    val loadedEpisodes = (loaded?.get("episodes") as? List<*>)?.filterIsInstance<Map<String, Any?>>().orEmpty()
                    if (loadedEpisodes.isNotEmpty()) {
                        chosen = candidate
                        detail = loaded
                        episodeList = loadedEpisodes
                        break
                    }
                    if (requestId != sourceLoadRequestId) return@launch
                }
                if (requestId != sourceLoadRequestId) return@launch
                if (chosen != null) {
                    selected = chosen
                    anime = detail
                    episodes = episodeList
                    CloudStreamWatchCache.anime[mediaId] = Triple(chosen, detail!!, episodeList)
                    prefs.edit().putString("match_$mediaId", chosen.provider + "|" + chosen.item["url"].toString()).apply()
                } else {
                    error = if (allowFallback) {
                        "Provider yang cocok tidak menyediakan daftar episode."
                    } else {
                        "Provider ${hit.provider} tidak menyediakan daftar episode untuk judul ini."
                    }
                }
            } catch (t: Throwable) {
                if (requestId == sourceLoadRequestId) error = t.message ?: "Gagal memuat episode dari ${hit.provider}."
            } finally {
                if (requestId == sourceLoadRequestId) resolving = false
            }
        }
    }

    fun resolveTitle() {
        if (resolving) return
        val requestId = ++titleResolveRequestId
        resolving = true
        status = "Mencocokkan judul ke ${providers.size} provider…"
        error = null
        hits = emptyList()
        scope.launch {
            try {
                val found = withContext(Dispatchers.IO) {
                    coroutineScope {
                        val gate = Semaphore(3)
                        providers.map { provider -> async {
                            gate.acquire()
                            try {
                                val name = provider["name"]?.toString().orEmpty()
                                val local = mutableListOf<ResolveHit>()
                                for (query in aliases) {
                                    CloudStreamRuntime.search(name, query).forEach { item ->
                                        val score = matchScore(item["name"]?.toString().orEmpty(), aliases)
                                        if (score >= 60) local += ResolveHit(name, item, score)
                                    }
                                    if (local.any { it.score >= 96 }) break
                                }
                                local.maxByOrNull { it.score }
                            } catch (_: Throwable) { null }
                            finally { gate.release() }
                        } }.awaitAll().filterNotNull()
                    }
                }
                if (requestId != titleResolveRequestId) return@launch
                val rawOrder = providerPriorityPrefs.getString("order", "").orEmpty()
                val savedOrder = when {
                    rawOrder.contains('\u001F') -> rawOrder.split('\u001F')
                    rawOrder.contains("\\u001F") -> rawOrder.split("\\u001F")
                    rawOrder.isBlank() -> emptyList()
                    else -> listOf(rawOrder)
                }.filter(String::isNotBlank)
                val providerRanks = savedOrder.withIndex().associate { it.value to it.index }
                val ranked = found.distinctBy { it.provider + "|" + it.item["url"] }
                    .sortedWith(compareBy<ResolveHit> { providerRanks[it.provider] ?: Int.MAX_VALUE }.thenByDescending { it.score })
                if (requestId != titleResolveRequestId) return@launch
                hits = ranked
                if (ranked.isEmpty()) error = "Anime tidak ditemukan di provider yang terpasang."
                else {
                    loadHit(ranked.first())
                }
            } catch (t: Throwable) {
                if (requestId == titleResolveRequestId) {
                    error = t.message ?: "Auto Resolve gagal."
                    resolving = false
                }
            }
        }
    }

    LaunchedEffect(mediaId) {
        providers = withContext(Dispatchers.IO) {
            CloudStreamRuntime.providers().filter { p ->
                (p["types"] as? List<*>)?.any { it?.toString() in setOf("Anime", "AnimeMovie", "OVA") } == true
            }
        }
        if (providers.isEmpty()) {
            error = "Belum ada provider anime. Tambahkan repository di Pengaturan → Provider."
        } else {
            // Reuse the exact provider + anime URL chosen previously. This preference survives
            // leaving the detail screen and process/app restarts, so reopening does not auto-search.
            val savedMatch = prefs.getString("match_$mediaId", null)
            val savedProvider = savedMatch?.substringBefore("|")?.takeIf(String::isNotBlank)
            val savedUrl = savedMatch?.substringAfter("|", "")?.takeIf(String::isNotBlank)
            val savedProviderInstalled = providers.any { it["name"]?.toString() == savedProvider }
            if (savedProviderInstalled && savedUrl != null) {
                val cached = CloudStreamWatchCache.anime[mediaId]
                val savedHit = ResolveHit(savedProvider!!, mapOf("url" to savedUrl, "name" to mediaTitle), 100)
                if (cached != null &&
                    cached.first.provider == savedProvider &&
                    cached.first.item["url"] == savedUrl
                ) {
                    selected = cached.first
                    anime = cached.second
                    episodes = cached.third
                    hits = listOf(cached.first)
                } else {
                    hits = listOf(savedHit)
                    loadHit(savedHit, allowFallback = false)
                }
            } else {
                // The previously selected provider is no longer available (or no saved match):
                // only then fall back to the normal automatic title resolution.
                resolveTitle()
            }
        }
    }
    LaunchedEffect(malId) {
        if (malId != null && malId > 0) metadata = withContext(Dispatchers.IO) { loadAniZip(malId) }
    }

    fun sameServer(source: Map<String, Any?>, preferredName: String?): Boolean {
        if (preferredName.isNullOrBlank()) return false
        val candidate = source["name"]?.toString()?.trim().orEmpty()
        return candidate.equals(preferredName.trim(), ignoreCase = true)
    }

    // Provider episode arrays are not guaranteed to arrive in playback order, and some
    // extensions expose the episode number as text rather than a Number. Normalize both forms
    // before selecting the next chronological episode.
    fun episodeNumber(item: Map<String, Any?>): Double? = when (val raw = item["episode"]) {
        is Number -> raw.toDouble()
        is String -> Regex("""\d+(?:\.\d+)?""").find(raw)?.value?.toDoubleOrNull()
        else -> null
    }

    fun nextEpisodeAfter(chosen: Map<String, Any?>): Map<String, Any?>? {
        val ordered = episodes.sortedWith(
            compareBy<Map<String, Any?>> { episodeNumber(it) ?: Double.POSITIVE_INFINITY }
                .thenBy { it["name"]?.toString().orEmpty() }
        )
        val currentNumber = episodeNumber(chosen)
        if (currentNumber != null) {
            return ordered.firstOrNull { item ->
                val number = episodeNumber(item)
                number != null && number > currentNumber
            }
        }
        val currentIndex = ordered.indexOfFirst { item -> item === chosen || item == chosen }
        return ordered.getOrNull(currentIndex + 1)
    }

    suspend fun resolvePreloadSource(
        chosen: Map<String, Any?>,
        preferredServerName: String? = selectedStream?.get("name")?.toString()
    ): Map<String, Any?>? {
        val hit = selected ?: return null
        val number = episodeNumber(chosen)?.toInt()
        val detail = anime ?: return null
        val eps = (detail["episodes"] as? List<*>)?.filterIsInstance<Map<String, Any?>>().orEmpty()
        val match = eps.firstOrNull { item ->
            val candidateNumber = episodeNumber(item)
            val targetNumber = episodeNumber(chosen)
            if (candidateNumber != null && targetNumber != null) {
                candidateNumber == targetNumber
            } else {
                item["name"]?.toString() == chosen["name"]?.toString()
            }
        } ?: return null
        val data = match["data"]?.toString().orEmpty()
        if (data.isBlank()) return null
        return try {
            val first = withContext(Dispatchers.IO) { CloudStreamRuntime.resolve(hit.provider, data, true) }
            var links = (first["sources"] as? List<*>)?.filterIsInstance<Map<String, Any?>>().orEmpty()
            var done = first["done"] == true
            val started = System.currentTimeMillis()
            while (!done && System.currentTimeMillis() - started < 28_000L) {
                delay(650)
                val next = withContext(Dispatchers.IO) { CloudStreamRuntime.pollLinks(hit.provider, data) }
                links = (next["sources"] as? List<*>)?.filterIsInstance<Map<String, Any?>>().orEmpty()
                done = next["done"] == true
                if (links.any { sameServer(it, preferredServerName) }) break
            }
            val playable = links.filter { !it["url"]?.toString().isNullOrBlank() }
            playable.firstOrNull { sameServer(it, preferredServerName) } ?: playable.firstOrNull()
        } catch (_: Throwable) {
            null
        }
    }

    // A preload belongs to one exact episode + selected server. Invalidate older requests
    // immediately when the user changes server so a late result from the previous server can
    // never be consumed by Auto Next.
    fun scheduleNextPreload(nextEpisode: Map<String, Any?>, source: Map<String, Any?>) {
        val requestId = ++preloadRequestId
        val activeEpisodeKey = episode?.get("data")?.toString()
            ?: episode?.get("episode")?.toString()
        val sourceName = source["name"]?.toString()
        preloadStream = null
        scope.launch {
            val resolved = resolvePreloadSource(nextEpisode, sourceName)
            val currentEpisodeKey = episode?.get("data")?.toString()
                ?: episode?.get("episode")?.toString()
            if (requestId == preloadRequestId &&
                selectedStream == source &&
                currentEpisodeKey == activeEpisodeKey
            ) {
                preloadStream = resolved
            }
        }
    }

    fun playEpisode(
        chosen: Map<String, Any?>,
        preferredServerName: String? = null,
        preloadedSource: Map<String, Any?>? = null,
        keepCurrentPlayer: Boolean = false
    ) {
        preloadRequestId++
        val resolveRequestId = ++episodeResolveRequestId
        preloadStream = null
        episode = chosen
        activePlaybackPosition = if (PlayerPreferences.rememberPlaybackState(context)) savedPlaybackPosition(chosen) else 0L
        activePlaybackQuality = if (PlayerPreferences.rememberPlaybackState(context)) savedPlaybackQuality(chosen) ?: 0 else 0
        val restoreServer = if (PlayerPreferences.rememberPlaybackState(context)) savedPlaybackServer(chosen) else null
        sheet = true
        error = null

        // Auto Next already resolved this source in the background. Reuse it immediately and
        // keep the existing episode panel/player composed instead of showing the first-open loader.
        if (preloadedSource != null && !preloadedSource["url"]?.toString().isNullOrBlank()) {
            val previousStreams = streams
            streams = (previousStreams.filterNot { sameServer(it, preloadedSource["name"]?.toString()) } + preloadedSource)
            selectedStream = preloadedSource
            subtitles = emptyList()
            preloadStream = null
            resolving = false
            status = "Memutar episode berikutnya…"
            // The next episode is resolved only after the current episode's buffer is full.
            return
        }

        streams = emptyList()
        subtitles = emptyList()
        if (!keepCurrentPlayer) selectedStream = null
        preloadStream = null
        resolving = true
        status = "Mencari sumber video…"
        val serverToRestore = preferredServerName ?: restoreServer
        scope.launch {
            val number = episodeNumber(chosen)?.toInt()
            val activeHit = selected
            val cacheKey = "${activeHit?.provider}:${activeHit?.item?.get("url")}:$mediaId:${number ?: chosen["data"] ?: chosen["name"]}"
            val cachedStreams = CloudStreamWatchCache.streams[cacheKey]
            if (resolveRequestId != episodeResolveRequestId) return@launch
            if (cachedStreams != null) {
                streams = cachedStreams.first
                subtitles = cachedStreams.second
                selectedStream = cachedStreams.first.firstOrNull { sameServer(it, preferredServerName) }
                    ?: cachedStreams.first.firstOrNull()
                resolving = false
                return@launch
            }
            // Episodes were loaded from the selected provider; never resolve their data
            // against another provider, or the player can silently mix episode sources.
            val candidates = listOfNotNull(selected)
            var success = false
            for (hit in candidates) {
                try {
                    val detail = if (hit == selected) anime else withContext(Dispatchers.IO) {
                        CloudStreamRuntime.loadAnime(hit.provider, hit.item["url"]?.toString().orEmpty())
                    }
                    // A slow detail lookup from an earlier episode must not continue resolving
                    // links after the user has selected another episode or provider.
                    if (resolveRequestId != episodeResolveRequestId) return@launch
                    val eps = (detail?.get("episodes") as? List<*>)?.filterIsInstance<Map<String, Any?>>().orEmpty()
                    val match = eps.firstOrNull { e ->
                        val candidateNumber = episodeNumber(e)
                        val targetNumber = episodeNumber(chosen)
                        if (candidateNumber != null && targetNumber != null) {
                            candidateNumber == targetNumber
                        } else {
                            e["name"]?.toString() == chosen["name"]?.toString()
                        }
                    } ?: continue
                    val data = match["data"]?.toString().orEmpty()
                    if (data.isBlank()) continue
                    val first = withContext(Dispatchers.IO) { CloudStreamRuntime.resolve(hit.provider, data, true) }
                    if (resolveRequestId != episodeResolveRequestId) return@launch
                    var links = (first["sources"] as? List<*>)?.filterIsInstance<Map<String, Any?>>().orEmpty()
                    var subs = (first["subtitles"] as? List<*>)?.filterIsInstance<Map<String, Any?>>().orEmpty()
                    var done = first["done"] == true
                    val started = System.currentTimeMillis()
                    while (!done && System.currentTimeMillis() - started < 28000L) {
                        delay(650)
                        val next = withContext(Dispatchers.IO) { CloudStreamRuntime.pollLinks(hit.provider, data) }
                        if (resolveRequestId != episodeResolveRequestId) return@launch
                        links = (next["sources"] as? List<*>)?.filterIsInstance<Map<String, Any?>>().orEmpty()
                        subs = (next["subtitles"] as? List<*>)?.filterIsInstance<Map<String, Any?>>().orEmpty()
                        done = next["done"] == true
                        if (links.isNotEmpty() &&
                            (preferredServerName.isNullOrBlank() || links.any { sameServer(it, preferredServerName) })
                        ) {
                            streams = links; subtitles = subs
                            selectedStream = links.firstOrNull { sameServer(it, preferredServerName) } ?: links.first(); selected = hit
                            CloudStreamWatchCache.streams[cacheKey] = links to subs
                            success = true
                            break
                        }
                    }
                    if (success) break
                    if (links.isNotEmpty()) {
                        streams = links; subtitles = subs
                        selectedStream = links.firstOrNull { sameServer(it, preferredServerName) } ?: links.first(); selected = hit
                        CloudStreamWatchCache.streams[cacheKey] = links to subs
                        success = true
                        break
                    }
                } catch (_: Throwable) { /* Try the next matching provider. */ }
            }
            if (resolveRequestId != episodeResolveRequestId) return@launch
            if (!success) error = "Tidak ada provider yang berhasil menyediakan video untuk episode ini."
            resolving = false
            // Do not resolve the next episode here; wait for the current video buffer to reach its end.
        }
    }

    fun searchManually(providerName: String? = null) {
        val query = manualQuery.trim()
        if (query.isBlank()) return
        val requestId = ++manualSearchRequestId
        // Manual title correction takes priority over an unfinished automatic title match.
        titleResolveRequestId++
        sourceLoadRequestId++
        resolving = false
        manualSearching = true
        error = null
        status = if (providerName == null) "Mencari \"$query\" di semua provider…" else "Mencari \"$query\" di $providerName…"
        scope.launch {
            try {
                val targetProviders = providers.filter { providerName == null || it["name"]?.toString() == providerName }
                val found = withContext(Dispatchers.IO) {
                    coroutineScope {
                        val gate = Semaphore(3)
                        targetProviders.map { provider -> async {
                            gate.acquire()
                            try {
                                val name = provider["name"]?.toString().orEmpty()
                                CloudStreamRuntime.search(name, query).mapNotNull { item ->
                                    val score = matchScore(item["name"]?.toString().orEmpty(), listOf(query))
                                    if (score > 0) ResolveHit(name, item, score) else null
                                }
                            } catch (_: Throwable) { emptyList() }
                            finally { gate.release() }
                        } }.awaitAll().flatten()
                    }
                }
                if (requestId != manualSearchRequestId) return@launch
                hits = found.distinctBy { it.provider + "|" + it.item["url"] }.sortedByDescending { it.score }
                if (hits.isEmpty()) error = "Tidak ada hasil untuk \"$query\"" + (providerName?.let { " di $it" } ?: "") + ". Coba judul lain."
                else status = "${hits.size} hasil ditemukan. Pilih salah satu secara manual."
            } catch (t: Throwable) {
                if (requestId == manualSearchRequestId) error = t.message ?: "Pencarian manual gagal."
            } finally {
                if (requestId == manualSearchRequestId) manualSearching = false
            }
        }
    }
    Column(modifier.fillMaxWidth().padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Column(Modifier.weight(1f)) {
                Text("Auto Resolve", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                Text(selected?.let { "Sumber: ${it.provider} · relevansi ${it.score}%" } ?: "Pencocokan otomatis judul anime", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            OutlinedButton(onClick = { correction = true }, enabled = providers.isNotEmpty()) { Text("Judul salah/sumber") }
        }
        if (resolving) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            Text(status, style = MaterialTheme.typography.bodySmall)
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        if (anime != null && episodes.isNotEmpty()) {
            var newestFirst by rememberSaveable(mediaId) { mutableStateOf(false) }
            var selectedEpisodeRange by rememberSaveable(mediaId) { mutableIntStateOf(-1) }
            val maxEpisodeNumber = remember(episodes) {
                maxOf(
                    episodes.mapNotNull { episodeNumber(it)?.toInt() }.maxOrNull() ?: 0,
                    episodes.size
                )
            }
            val episodeRanges = remember(maxEpisodeNumber) {
                if (maxEpisodeNumber <= 12) {
                    emptyList()
                } else {
                    buildList {
                        add(0..12)
                        var start = 13
                        while (start <= maxEpisodeNumber) {
                            add(start..minOf(start + 11, maxEpisodeNumber))
                            start += 12
                        }
                    }
                }
            }
            val activeEpisodeRange = episodeRanges.firstOrNull { it.first == selectedEpisodeRange }
            val displayedEpisodes = remember(episodes, newestFirst, activeEpisodeRange) {
                val numberedEpisodes = episodes.mapIndexed { index, item ->
                    item to (episodeNumber(item)?.toInt() ?: index + 1)
                }
                val inRange = numberedEpisodes.filter { (_, number) ->
                    activeEpisodeRange == null || number in activeEpisodeRange
                }
                val ordered = if (newestFirst) {
                    inRange.sortedByDescending { it.second }
                } else {
                    inRange.sortedBy { it.second }
                }
                ordered.map { it.first }
            }
            var displayMenuExpanded by remember { mutableStateOf(false) }
            var episodeDisplayMode by remember {
                mutableIntStateOf(context.getSharedPreferences("anisync_watch_display", 0).getInt("episode_mode", 0).coerceIn(0, 3))
            }
            fun setEpisodeDisplayMode(mode: Int) {
                episodeDisplayMode = mode
                context.getSharedPreferences("anisync_watch_display", 0).edit().putInt("episode_mode", mode).apply()
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text("${episodes.size} episode", style = MaterialTheme.typography.titleMedium)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(onClick = { newestFirst = !newestFirst }, shape = androidx.compose.foundation.shape.CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                        SortIcon(isAscending = !newestFirst, modifier = Modifier.padding(9.dp).size(24.dp))
                    }
                    Box {
                        Surface(onClick = { displayMenuExpanded = true }, shape = androidx.compose.foundation.shape.CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                            Text(when (episodeDisplayMode) { 1 -> "▦"; 2 -> "☷"; 3 -> "▤"; else -> "▤" }, modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp), style = MaterialTheme.typography.titleMedium)
                        }
                        DropdownMenu(expanded = displayMenuExpanded, onDismissRequest = { displayMenuExpanded = false }) {
                            listOf("Tampilan biasa" to 0, "Grid nomor episode" to 1, "Row judul" to 2, "Dua thumbnail" to 3).forEach { (label, mode) ->
                                DropdownMenuItem(text = { Text(label) }, onClick = { setEpisodeDisplayMode(mode); displayMenuExpanded = false }, trailingIcon = { if (episodeDisplayMode == mode) Text("✓", color = MaterialTheme.colorScheme.primary) })
                            }
                        }
                    }
                }
            }
            if (episodeRanges.isNotEmpty()) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(vertical = 2.dp)
                ) {
                    item(key = "all_episodes") {
                        FilterChip(
                            selected = activeEpisodeRange == null,
                            onClick = { selectedEpisodeRange = -1 },
                            label = { Text("Semua") }
                        )
                    }
                    items(episodeRanges, key = { it.first }) { range ->
                        FilterChip(
                            selected = activeEpisodeRange?.first == range.first,
                            onClick = { selectedEpisodeRange = range.first },
                            label = { Text("${range.first}-${range.last}") }
                        )
                    }
                }
            }
            // All four layouts share the detail page scroll container.
            when (episodeDisplayMode) {
                1 -> displayedEpisodes.chunked(4).forEach { rowItems ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        rowItems.forEach { item ->
                            val number = (item["episode"] as? Number)?.toInt() ?: (episodes.indexOf(item) + 1)
                            val isWatched = trackedProgress != null && number <= trackedProgress
                            val watchProgress = if (isWatched) 1f else savedPlaybackProgress(item)
                            Surface(
                                onClick = { playEpisode(item) },
                                modifier = Modifier.weight(1f).aspectRatio(1f),
                                shape = RoundedCornerShape(10.dp),
                                color = if (isWatched) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow
                            ) {
                                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Text(number.toString(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                    if (watchProgress > 0f) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.BottomCenter)
                                                .fillMaxWidth()
                                                .height(3.dp)
                                                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f))
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth(watchProgress.coerceIn(0f, 1f))
                                                    .fillMaxHeight()
                                                    .background(MaterialTheme.colorScheme.primary)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        repeat(4 - rowItems.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
                2 -> displayedEpisodes.forEach { item ->
                    val number = (item["episode"] as? Number)?.toInt() ?: (episodes.indexOf(item) + 1)
                    val rawTitle = (number.let { metadata[it]?.title?.takeIf(String::isNotBlank) } ?: item["name"]?.toString()?.takeIf(String::isNotBlank))?.takeUnless { Regex("\\bepisode\\b", RegexOption.IGNORE_CASE).containsMatchIn(it) }
                    val title = rawTitle?.let { rememberAutoTranslatedText(it) ?: it }
                    Surface(onClick = { playEpisode(item) }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(title?.takeIf(String::isNotBlank) ?: "Episode $number", modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Surface(shape = RoundedCornerShape(7.dp), color = MaterialTheme.colorScheme.surfaceContainerHighest) { Text(number.toString(), modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp), style = MaterialTheme.typography.labelLarge) }
                        }
                    }
                }
                3 -> displayedEpisodes.chunked(2).forEach { rowItems ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        rowItems.forEach { item ->
                            val number = (item["episode"] as? Number)?.toInt() ?: (episodes.indexOf(item) + 1)
                            val meta = metadata[number]
                            val rawTitle = (meta?.title?.takeIf(String::isNotBlank) ?: item["name"]?.toString()?.takeIf(String::isNotBlank))?.takeUnless { Regex("\\bepisode\\b", RegexOption.IGNORE_CASE).containsMatchIn(it) }
                            val title = rawTitle?.let { rememberAutoTranslatedText(it) ?: it }
                            Card(onClick = { playEpisode(item) }, modifier = Modifier.weight(1f), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                                Column(Modifier.fillMaxWidth()) {
                                    AsyncImage(model = meta?.image ?: item["posterUrl"]?.toString(), contentDescription = null, modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(MaterialTheme.colorScheme.surfaceVariant), contentScale = ContentScale.Crop)
                                    Text(title?.takeIf(String::isNotBlank) ?: "Episode $number", modifier = Modifier.padding(horizontal = 9.dp, vertical = 10.dp), style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                        if (rowItems.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
                else -> displayedEpisodes.forEach { item ->
                    val n = (item["episode"] as? Number)?.toInt()
                    val meta = n?.let { metadata[it] }
                    val rawEpisodeTitle = (meta?.title?.takeIf(String::isNotBlank) ?: item["name"]?.toString()?.takeIf(String::isNotBlank))?.takeUnless { Regex("\\bepisode\\b", RegexOption.IGNORE_CASE).containsMatchIn(it) }
                    val title = rawEpisodeTitle?.let { rememberAutoTranslatedText(it) ?: it }
                    val rawEpisodeSummary = meta?.summary?.takeIf(String::isNotBlank)
                    val episodeSummary = rawEpisodeSummary?.let { rememberAutoTranslatedText(it) ?: it }
                    val isWatched = n != null && trackedProgress != null && n <= trackedProgress
                    Card(onClick = { playEpisode(item) }, modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                        val watchProgress = if (isWatched) 1f else savedPlaybackProgress(item)
                        Column(Modifier.fillMaxWidth()) {
                            Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                AsyncImage(model = meta?.image ?: item["posterUrl"]?.toString(), contentDescription = null, modifier = Modifier.size(112.dp, 66.dp).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceVariant), contentScale = ContentScale.Crop)
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text("Episode ${n ?: "?"}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                    if (!title.isNullOrBlank()) Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    if (!episodeSummary.isNullOrBlank()) Text(episodeSummary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    Text(formatEpisodeReleaseDate(meta?.releaseDate), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.68f))
                                }
                            }
                            if (watchProgress > 0f) Box(Modifier.fillMaxWidth().height(2.dp).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f))) { Box(Modifier.fillMaxWidth(watchProgress).height(2.dp).background(MaterialTheme.colorScheme.primary)) }
                        }
                    }
                }
            }
        }
    }

    if (correction) AlertDialog(
        onDismissRequest = { correction = false },
        title = { Text("Judul salah/sumber") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = manualQuery, onValueChange = { manualQuery = it }, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("Cari judul anime") }, placeholder = { Text("Masukkan judul yang ingin dicari") })
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { searchManually() }, enabled = manualQuery.isNotBlank(), modifier = Modifier.weight(1f)) { Text("Cari semua provider") }
                    OutlinedButton(onClick = { correction = false; resolveTitle() }, enabled = !resolving && !manualSearching) { Text("Auto Resolve") }
                }
                Text("Atau cari hanya di provider tertentu:", style = MaterialTheme.typography.labelMedium)
                LazyColumn(Modifier.heightIn(max = 150.dp)) {
                    items(providers, key = { it["name"]?.toString().orEmpty() }) { provider ->
                        val name = provider["name"]?.toString().orEmpty()
                        TextButton(onClick = { searchManually(name) }, enabled = manualQuery.isNotBlank(), modifier = Modifier.fillMaxWidth()) { Text("Cari di $name", modifier = Modifier.fillMaxWidth()) }
                    }
                }
                if (manualSearching) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp); Text(status, style = MaterialTheme.typography.bodySmall) }
                if (hits.isNotEmpty()) {
                    Text("Hasil pencarian — pilih judul yang benar", style = MaterialTheme.typography.titleSmall)
                    LazyColumn(Modifier.heightIn(max = 280.dp)) {
                        items(hits, key = { it.provider + "|" + it.item["url"] }) { hit ->
                            TextButton(onClick = { correction = false; loadHit(hit, allowFallback = false) }, modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.fillMaxWidth()) {
                                    Text(hit.item["name"]?.toString() ?: manualQuery, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    Text("${hit.provider} · ${hit.score}% kecocokan", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                TextButton(onClick = { correction = false }) { Text("Tutup") }
            }
        },
        confirmButton = { TextButton(onClick = { correction = false }) { Text("Tutup") } }
    )

    // Keep fullscreen window in this parent composition, not inside ThemeSheet's dialog.
    FullscreenVideoHost()

    if (sheet && episode != null) {
        val current = episode!!
        val number = (current["episode"] as? Number)?.toInt()
        val currentEpisodeKey = number?.toString()
            ?: current["data"]?.toString()
            ?: current["name"]?.toString()
        LaunchedEffect(currentEpisodeKey) { autoNextHandledEpisode = null }
        val meta = number?.let { metadata[it] }
        val rawPanelEpisodeTitle = meta?.title?.takeIf(String::isNotBlank)
            ?: current["name"]?.toString()?.takeIf(String::isNotBlank)
        val panelEpisodeTitle = rawPanelEpisodeTitle?.let { rememberAutoTranslatedText(it) ?: it }
        val rawPanelEpisodeSummary = meta?.summary?.takeIf(String::isNotBlank)
        val panelEpisodeSummary = rawPanelEpisodeSummary?.let { rememberAutoTranslatedText(it) ?: it }
        LaunchedEffect(number, sheet) {
            val label = if (sheet) number?.let { "Episode $it" } else null
            FullscreenVideoBridge.episodeLabel.value = label
            if (label != null) {
                FullscreenVideoBridge.episodePopupEventId.intValue++
            }
        }
        LaunchedEffect(sheet, number, selectedStream != null) {
            val showForThisEpisode = sheet && number != null && selectedStream != null
            episodePopupVisible = showForThisEpisode
            if (showForThisEpisode) {
                delay(10_000L)
                episodePopupVisible = false
            }
        }
        ThemeSheet(
            sheetState = episodeSheetState,
            onDismiss = {
                val orientationAtDismiss = currentOrientation
                scope.launch {
                    delay(700L)
                    val rotationDismissal =
                        orientationChangeInProgress ||
                        android.os.SystemClock.elapsedRealtime() < rotationGuardUntilMs ||
                        currentOrientation != orientationAtDismiss
                    val wasManualClose = manualSheetDismissRequested
                    manualSheetDismissRequested = false
                    if (rotationDismissal || !wasManualClose) {
                        sheet = true
                        episodeSheetState.expand()
                    } else {
                        sheet = false
                        episode = null
                        FullscreenVideoBridge.episodeLabel.value = null
                    }
                }
            }
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (selectedStream != null) {
                    val stream = selectedStream!!
                    val url = stream["url"]?.toString()
                    if (!url.isNullOrBlank()) {
                        Box(Modifier.fillMaxWidth()) {
                        VideoPlayer(
                            url = url,
                            headers = (stream["headers"] as? Map<*, *>)?.entries?.associate {
                                it.key.toString() to it.value.toString()
                            }.orEmpty(),
                            modifier = Modifier.fillMaxWidth(),
                            playerCache = null,
                            startMuted = false,
                            loop = false,
                            autoPlay = true,
                            useWsolaAudio = true,
                            onAutoNextChange = { autoNextEnabled = it },
                            autoEnterFullscreen = autoNextFullscreen,
                            initialPositionMs = activePlaybackPosition,
                            preferredVideoHeight = activePlaybackQuality.takeIf { it > 0 },
                            onPreferredVideoHeightChange = { height ->
                                activePlaybackQuality = height
                                if (PlayerPreferences.rememberPlaybackState(context)) {
                                    playbackStatePrefs.edit().putInt("${playbackKey(current)}_quality", height).apply()
                                }
                            },
                            onPlaybackPositionChange = { position, duration ->
                                activePlaybackPosition = position
                                if (PlayerPreferences.rememberPlaybackState(context)) {
                                    val edit = playbackStatePrefs.edit().putLong("${playbackKey(current)}_position", position)
                                    if (duration > 0L) {
                                        edit.putFloat("${playbackKey(current)}_progress", (position.toFloat() / duration.toFloat()).coerceIn(0f, 1f))
                                    }
                                    edit.apply()
                                }
                            },
                            onFullscreenEntered = {
                                fullscreenSessionActive = true
                                episodeFullscreenActive = true
                                autoNextFullscreen = false
                                // Request one label when the user enters fullscreen. The event
                                // ID survives a later fullscreen Dialog recreation.
                                if (!FullscreenVideoBridge.episodeLabel.value.isNullOrBlank()) {
                                    FullscreenVideoBridge.episodePopupEventId.intValue++
                                }
                            },
                            onFullscreenExited = {
                                fullscreenSessionActive = false
                                episodeFullscreenActive = false
                                autoNextFullscreen = false
                            },
                            preloadUrl = preloadStream?.get("url")?.toString(),
                            preloadHeaders = (preloadStream?.get("headers") as? Map<*, *>)?.entries?.associate {
                                it.key.toString() to it.value.toString()
                            }.orEmpty(),
                            onBufferComplete = {
                                if (autoNextEnabled) {
                                    val nextEpisode = nextEpisodeAfter(current)
                                    val source = selectedStream
                                    if (nextEpisode != null && source != null && preloadStream == null) {
                                        scheduleNextPreload(nextEpisode, source)
                                    }
                                }
                            },
                            aniskipMalId = malId,
                            aniskipEpisodeNumber = number,
                            onPlaybackEnded = {
                                // Fullscreen and inline playback can both report the end of the
                                // same episode during a surface handoff. Consume it only once.
                                val next = nextEpisodeAfter(current)
                                if (autoNextEnabled && next != null && autoNextHandledEpisode != currentEpisodeKey) {
                                    autoNextHandledEpisode = currentEpisodeKey
                                    val preferredServerName = selectedStream?.get("name")?.toString()
                                    val readyNextSource = preloadStream?.takeIf {
                                        !preferredServerName.isNullOrBlank() &&
                                            it["name"]?.toString().equals(preferredServerName, ignoreCase = true)
                                    }
                                    // Keep the current player mounted while a fallback source is
                                    // resolved; the same fullscreen Activity follows its replacement.
                                    playEpisode(
                                        next,
                                        preferredServerName,
                                        readyNextSource,
                                        keepCurrentPlayer = readyNextSource == null
                                    )
                                }
                            }
                        )
                        // Keep the inline label out of the fullscreen overlay; fullscreen
                        // has its own event-driven popup above the player.
                        if (episodePopupVisible && !fullscreenSessionActive) {
                            Surface(
                                modifier = Modifier.align(Alignment.TopCenter).padding(top = 14.dp),
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                                tonalElevation = 6.dp
                            ) {
                                Text(
                                    "Episode ${number ?: "?"}",
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                        }
                    }
                } else if (resolving) {
                    Box(Modifier.fillMaxWidth().height(180.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }

                ThemeSheetIdentity(
                    badge = "Episode ${number ?: "?"}",
                    title = mediaTitle,
                    subtitle = panelEpisodeTitle
                )

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SheetLabel("Deskripsi")
                    Text(
                        panelEpisodeSummary ?: "Deskripsi belum tersedia dari AniZip.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SheetLabel("Server")
                    androidx.compose.foundation.layout.FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        streams.forEach { source ->
                            val name = source["name"]?.toString() ?: "Server"
                            val quality = source["quality"]?.toString()
                            SourceChip(
                                label = listOfNotNull(name, quality).joinToString(" · "),
                                isSelected = selectedStream === source,
                                onClick = {
                                    // Changing server invalidates any pending preload. The new
                                    // server's next episode will be prepared only at buffer completion.
                                    preloadRequestId++
                                    preloadStream = null
                                    selectedStream = source
                                }
                            )
                        }
                    }
                    if (streams.isEmpty() && !resolving) {
                        Text(
                            "Belum ada server yang tersedia.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (subtitles.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SheetLabel("Subtitle")
                        Text(
                            subtitles.mapNotNull { it["lang"]?.toString() }.distinct().joinToString(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Text(
                    "Data judul dari AniList, metadata episode dari AniZip, dan video dari provider CloudStream.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                )
            }
        }
    }
}

private fun normalizeTitle(value: String): String =
    Normalizer.normalize(value.lowercase(Locale.ROOT), Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "").replace(Regex("[^a-z0-9]+"), " ").trim().replace(Regex("\\s+"), " ")

private fun matchScore(candidate: String, aliases: List<String>): Int {
    val title = normalizeTitle(candidate)
    var best = 0
    aliases.forEach { alias ->
        val target = normalizeTitle(alias)
        if (title.isBlank() || target.isBlank()) return@forEach
        val score = when {
            title == target -> 100
            title.startsWith(target) || target.startsWith(title) -> 92
            title.contains(target) || target.contains(title) -> 86
            else -> {
                val a = title.split(" ").filter { it.length > 1 }.toSet()
                val b = target.split(" ").filter { it.length > 1 }.toSet()
                if (a.isEmpty() || b.isEmpty()) 0 else ((a intersect b).size.toDouble() / maxOf(a.size, b.size) * 82).toInt()
            }
        }
        best = maxOf(best, score)
    }
    return best
}

private fun loadAniZip(malId: Int): Map<Int, AniZipEpisode> {
    val connection = URL("https://api.ani.zip/mappings?mal_id=$malId").openConnection() as HttpURLConnection
    connection.connectTimeout = 6500
    connection.readTimeout = 6500
    return try {
        val json = connection.inputStream.bufferedReader().use { it.readText() }
        val all = JSONObject(json).optJSONObject("episodes") ?: return emptyMap()
        buildMap {
            val keys = all.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val number = key.toIntOrNull() ?: continue
                val row = all.optJSONObject(key) ?: continue
                val rawTitle = row.opt("title")
                val title = if (rawTitle is JSONObject) rawTitle.optString("en").takeIf { it.isNotBlank() && it != "null" }
                    ?: rawTitle.optString("x-jat").takeIf { it.isNotBlank() && it != "null" }
                    else (rawTitle as? String)?.takeIf { it.isNotBlank() && it != "null" }
                val summary = row.optString("summary").takeIf { it.isNotBlank() && it != "null" }
                    ?: row.optString("overview").takeIf { it.isNotBlank() && it != "null" }
                val image = row.optString("image").takeIf { it.startsWith("http") }
                val releaseDate = row.optString("airdate").takeIf { it.isNotBlank() && it != "null" } ?: row.optString("airingAt").takeIf { it.isNotBlank() && it != "null" }
                put(number, AniZipEpisode(title, summary, image, releaseDate))
            }
        }
    } catch (_: Throwable) { emptyMap() }
    finally { connection.disconnect() }
}
