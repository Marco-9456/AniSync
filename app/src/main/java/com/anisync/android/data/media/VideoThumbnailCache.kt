package com.anisync.android.data.media

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaDataSource
import android.media.MediaMetadataRetriever
import android.os.Build
import android.util.LruCache
import com.anisync.android.util.onMeteredNetwork
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.min

/** A first frame of a posted video, decoded once and kept on disk, with the clip's length when known. */
data class VideoThumbnailInfo(
    val imageFile: File,
    val durationMs: Long?,
)

/**
 * First frames of videos posted in activities and comments, so a notification about a clip shows
 * the clip.
 *
 * Frames come over [MediaHttp.videoClient] through a byte-capped [MediaDataSource] of HTTP range
 * requests, so hosts that turn away Android's default user agent (catbox, imgur, Discord) still
 * serve the header and first keyframe without the whole file. On a metered connection nothing is
 * downloaded and only frames already on disk show.
 */
@Singleton
class VideoThumbnailCache @Inject constructor(@ApplicationContext private val context: Context) {

    private sealed interface CacheEntry {
        data class Found(val info: VideoThumbnailInfo) : CacheEntry
        data object Missing : CacheEntry
    }

    private val dir = File(context.cacheDir, DIR)
    private val memory = LruCache<String, CacheEntry>(MAX_MEM_ENTRIES)
    private val inFlight = ConcurrentHashMap<String, CompletableDeferred<VideoThumbnailInfo?>>()
    private val probes = Semaphore(MAX_CONCURRENT_PROBES)

    /** Synchronous memory lookup so scrolling reuses decoded thumbnails on frame zero. */
    fun peek(url: String): VideoThumbnailInfo? =
        (memory[url] as? CacheEntry.Found)?.info?.takeIf { it.imageFile.isFile }

    /** False on a metered connection, where a tile keeps to the frames already on disk. */
    fun mayDownload(): Boolean = !context.onMeteredNetwork()

    /**
     * The frame of [url] from memory or disk, else decoded from the start of the clip when
     * [download] allows. Null when there is none, or the clip cannot be decoded within the byte and
     * time budgets.
     */
    suspend fun load(url: String, download: Boolean): VideoThumbnailInfo? {
        if (url.isBlank()) return null

        when (val cached = memory[url]) {
            is CacheEntry.Found -> if (cached.info.imageFile.isFile) return cached.info
            CacheEntry.Missing -> return null
            null -> Unit
        }
        if (!download) {
            return withContext(Dispatchers.IO) { readDiskCache(url) }
                ?.also { memory.put(url, CacheEntry.Found(it)) }
        }

        val existing = inFlight[url]
        if (existing != null) return existing.await()

        val deferred = CompletableDeferred<VideoThumbnailInfo?>()
        val raced = inFlight.putIfAbsent(url, deferred)
        if (raced != null) return raced.await()

        return try {
            val info = withContext(Dispatchers.IO) {
                readDiskCache(url) ?: probes.withPermit { readDiskCache(url) ?: fetchAndSave(url) }
            }
            memory.put(url, if (info != null) CacheEntry.Found(info) else CacheEntry.Missing)
            deferred.complete(info)
            info
        } catch (t: Throwable) {
            deferred.complete(null)
            if (t is kotlinx.coroutines.CancellationException) throw t
            null
        } finally {
            inFlight.remove(url, deferred)
        }
    }

    /** Bytes on disk. */
    fun bytes(): Long = dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }

    /** Forgets every frame, in memory and on disk. */
    fun clear() {
        memory.evictAll()
        dir.deleteRecursively()
    }

    private fun readDiskCache(url: String): VideoThumbnailInfo? {
        val key = sha256Hex(url)
        val imageFile = File(dir, "$key.jpg")
        if (!imageFile.isFile || imageFile.length() == 0L) return null
        val metaFile = File(dir, "$key.meta")
        val durationMs = if (metaFile.isFile) {
            runCatching { metaFile.readText().trim().toLongOrNull() }.getOrNull()?.takeIf { it > 0L }
        } else {
            null
        }
        return VideoThumbnailInfo(imageFile = imageFile, durationMs = durationMs)
    }

    private suspend fun fetchAndSave(url: String): VideoThumbnailInfo? = coroutineScope {
        val dataSource = HttpRangeMediaDataSource(url, MediaHttp.videoClient)
        // The retriever blocks in native code, where a coroutine timeout cannot reach it, so the
        // deadline (or the caller leaving) closes the source and every pending read fails at once.
        val deadline = launch {
            try {
                delay(FETCH_TIMEOUT_MS)
            } finally {
                dataSource.close()
            }
        }
        try {
            decodeAndSave(url, dataSource)
        } finally {
            deadline.cancel()
        }
    }

    private fun decodeAndSave(url: String, dataSource: MediaDataSource): VideoThumbnailInfo? {
        val retriever = MediaMetadataRetriever()
        var bitmap: Bitmap? = null
        return try {
            retriever.setDataSource(dataSource)
            val durationMs = retriever
                .extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()
                ?.takeIf { it > 0L }

            bitmap = extractThumbnailBitmap(retriever) ?: return null

            if (!dir.exists()) dir.mkdirs()
            val key = sha256Hex(url)
            val targetFile = File(dir, "$key.jpg")
            val tmpFile = File(dir, "$key.jpg.tmp")
            tmpFile.outputStream().use { out ->
                if (!bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)) {
                    tmpFile.delete()
                    return null
                }
            }
            if (!tmpFile.renameTo(targetFile)) {
                tmpFile.copyTo(targetFile, overwrite = true)
                tmpFile.delete()
            }
            val metaFile = File(dir, "$key.meta")
            if (durationMs != null) {
                runCatching { metaFile.writeText(durationMs.toString()) }
            } else if (metaFile.exists()) {
                metaFile.delete()
            }
            trimDiskCache()
            VideoThumbnailInfo(imageFile = targetFile, durationMs = durationMs)
        } catch (_: Throwable) {
            null
        } finally {
            bitmap?.let { if (!it.isRecycled) it.recycle() }
            runCatching { retriever.release() }
            runCatching { dataSource.close() }
        }
    }

    private fun extractThumbnailBitmap(retriever: MediaMetadataRetriever): Bitmap? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            val first = runCatching {
                retriever.getScaledFrameAtTime(
                    0L,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    THUMB_MAX_PX,
                    THUMB_MAX_PX
                )
            }.getOrNull()
            if (first != null) return first
            return runCatching {
                retriever.getScaledFrameAtTime(
                    -1L,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    THUMB_MAX_PX,
                    THUMB_MAX_PX
                )
            }.getOrNull()
        }
        val raw = runCatching {
            retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
        }.getOrNull() ?: runCatching {
            retriever.getFrameAtTime(-1L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
        }.getOrNull() ?: return null

        val maxSide = maxOf(raw.width, raw.height)
        if (maxSide <= THUMB_MAX_PX || maxSide <= 0) return raw
        val scale = THUMB_MAX_PX.toFloat() / maxSide.toFloat()
        val scaled = Bitmap.createScaledBitmap(
            raw,
            (raw.width * scale).toInt().coerceAtLeast(1),
            (raw.height * scale).toInt().coerceAtLeast(1),
            true
        )
        if (scaled !== raw) raw.recycle()
        return scaled
    }

    private fun trimDiskCache() {
        val jpgs = dir.listFiles { f -> f.isFile && f.name.endsWith(".jpg") } ?: return
        if (jpgs.size <= MAX_DISK_THUMBS) return
        val toDelete = jpgs.sortedBy { it.lastModified() }.take(jpgs.size - MAX_DISK_THUMBS)
        for (file in toDelete) {
            val base = file.name.removeSuffix(".jpg")
            file.delete()
            File(dir, "$base.meta").delete()
        }
    }

    private fun sha256Hex(value: String): String =
        MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8)).toHexString()

    companion object {
        /** The folder under the cache directory the frames are kept in. */
        const val DIR = "video_thumbs"

        private const val THUMB_MAX_PX = 256
        private const val JPEG_QUALITY = 82
        private const val FETCH_TIMEOUT_MS = 8_000L
        private const val MAX_MEM_ENTRIES = 128
        private const val MAX_DISK_THUMBS = 100
        private const val MAX_CONCURRENT_PROBES = 2
    }
}

/** Formats a positive clip duration in milliseconds as `m:ss` or `h:mm:ss`. */
fun formatVideoDuration(durationMs: Long): String {
    val totalSeconds = ((durationMs + 500L) / 1000L).coerceAtLeast(1L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%d:%02d", minutes, seconds)
    }
}

/**
 * Byte-capped HTTP range [MediaDataSource] backed by [MediaHttp.videoClient].
 *
 * Opens with a single 64 KB range probe so container headers and the first keyframe arrive in one
 * round trip, and caps total downloaded bytes per clip so unindexed remote videos never burn data.
 */
private class HttpRangeMediaDataSource(
    private val url: String,
    private val client: OkHttpClient,
) : MediaDataSource() {

    private val lock = Any()
    private val blockCache = HashMap<Long, ByteArray>()
    private var initialized = false
    private var failed = false
    private var totalSize: Long = -1L
    private var initialChunk: ByteArray? = null
    private var nonRangePrefix: ByteArray? = null
    private var totalDownloadedBytes: Int = 0

    @Volatile
    private var closed = false

    @Volatile
    private var activeCall: Call? = null

    override fun getSize(): Long {
        ensureInitialized()
        return if (failed) -1L else totalSize
    }

    override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
        if (size == 0) return 0
        if (closed || position < 0L) return -1
        ensureInitialized()
        if (closed || failed) return -1
        if (totalSize >= 0L && position >= totalSize) return -1

        nonRangePrefix?.let { prefix ->
            if (position >= prefix.size) return -1
            val start = position.toInt()
            val toCopy = min(size, prefix.size - start)
            System.arraycopy(prefix, start, buffer, offset, toCopy)
            return toCopy
        }

        initialChunk?.let { head ->
            if (position < head.size) {
                val start = position.toInt()
                val toCopy = min(size, head.size - start)
                System.arraycopy(head, start, buffer, offset, toCopy)
                return toCopy
            }
        }

        val blockIndex = position / BLOCK_SIZE
        val block = synchronized(lock) { blockCache[blockIndex] } ?: fetchBlock(blockIndex) ?: return -1
        val offsetInBlock = (position - blockIndex * BLOCK_SIZE).toInt()
        if (offsetInBlock >= block.size) return -1
        val toCopy = min(size, block.size - offsetInBlock)
        System.arraycopy(block, offsetInBlock, buffer, offset, toCopy)
        return toCopy
    }

    override fun close() {
        closed = true
        activeCall?.cancel()
        activeCall = null
        synchronized(lock) {
            blockCache.clear()
            initialChunk = null
            nonRangePrefix = null
        }
    }

    private fun ensureInitialized() {
        if (initialized || closed) return
        synchronized(lock) {
            if (initialized || closed) return
            initialized = true
            try {
                val req = Request.Builder()
                    .url(url)
                    .header("Range", "bytes=0-${INITIAL_PROBE_BYTES - 1}")
                    .build()
                val call = client.newCall(req)
                activeCall = call
                call.execute().use { resp ->
                    if (closed || !resp.isSuccessful) {
                        failed = true
                        return
                    }
                    if (resp.code == 206) {
                        val contentRange = resp.header("Content-Range")
                        totalSize = parseTotalFromContentRange(contentRange)
                            ?: resp.body.contentLength().takeIf { it > 0L }
                            ?: -1L
                        val bytes = readCapped(resp.body.byteStream(), INITIAL_PROBE_BYTES)
                        totalDownloadedBytes += bytes.size
                        initialChunk = bytes
                    } else {
                        // Server ignored Range: read only up to the hard cap then abort the stream.
                        val bytes = readCapped(resp.body.byteStream(), MAX_TOTAL_BYTES)
                        call.cancel()
                        totalDownloadedBytes += bytes.size
                        nonRangePrefix = bytes
                        totalSize = resp.body.contentLength().takeIf { it > 0L } ?: bytes.size.toLong()
                    }
                }
            } catch (_: Throwable) {
                failed = true
            } finally {
                activeCall = null
            }
        }
    }

    private fun fetchBlock(blockIndex: Long): ByteArray? {
        if (closed || failed) return null
        val start = blockIndex * BLOCK_SIZE
        if (totalSize >= 0L && start >= totalSize) return null
        val endExclusive = if (totalSize >= 0L) min(start + BLOCK_SIZE, totalSize) else start + BLOCK_SIZE
        val requestLen = (endExclusive - start).toInt()
        if (requestLen <= 0) return null

        synchronized(lock) {
            blockCache[blockIndex]?.let { return it }
            if (totalDownloadedBytes + requestLen > MAX_TOTAL_BYTES) return null
        }

        return try {
            val req = Request.Builder()
                .url(url)
                .header("Range", "bytes=$start-${endExclusive - 1}")
                .build()
            val call = client.newCall(req)
            activeCall = call
            call.execute().use { resp ->
                if (closed || resp.code != 206) return null
                val bytes = readCapped(resp.body.byteStream(), requestLen)
                if (bytes.isEmpty()) return null
                synchronized(lock) {
                    totalDownloadedBytes += bytes.size
                    blockCache[blockIndex] = bytes
                }
                bytes
            }
        } catch (_: Throwable) {
            null
        } finally {
            activeCall = null
        }
    }

    private fun readCapped(stream: java.io.InputStream, maxBytes: Int): ByteArray {
        val out = ByteArrayOutputStream(min(maxBytes, 65_536))
        val chunk = ByteArray(16_384)
        var remaining = maxBytes
        while (remaining > 0 && !closed) {
            val read = stream.read(chunk, 0, min(chunk.size, remaining))
            if (read <= 0) break
            out.write(chunk, 0, read)
            remaining -= read
        }
        return out.toByteArray()
    }

    private fun parseTotalFromContentRange(header: String?): Long? {
        if (header.isNullOrBlank()) return null
        val slash = header.lastIndexOf('/')
        if (slash < 0 || slash == header.lastIndex) return null
        return header.substring(slash + 1).trim().toLongOrNull()?.takeIf { it > 0L }
    }

    private companion object {
        const val INITIAL_PROBE_BYTES = 65_536
        const val BLOCK_SIZE = 131_072L
        const val MAX_TOTAL_BYTES = 2 * 1024 * 1024
    }
}
