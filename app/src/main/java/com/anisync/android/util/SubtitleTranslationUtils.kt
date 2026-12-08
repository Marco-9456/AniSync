package com.anisync.android.util

import android.content.Context
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.Executors
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Downloads an English SRT/WebVTT subtitle, translates each cue through the app's existing
 * Indonesian translator, and writes a timed subtitle file into the app cache.
 * Cue identifiers, timestamps, positioning/settings and blank-line structure are preserved.
 */
object SubtitleTranslationUtils {
    fun translateEnglishSubtitle(
        context: Context,
        url: String,
        headers: Map<String, String>,
        httpClient: OkHttpClient?,
        onProgress: (Int) -> Unit
    ): File? {
        val client = httpClient ?: OkHttpClient()
        val request = Request.Builder().url(url).apply {
            headers.forEach { (name, value) -> header(name, value) }
            header("User-Agent", "AniSync/1.0")
        }.get().build()

        val source = client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            response.body?.string()?.takeIf(String::isNotBlank) ?: return null
        }.removePrefix("\uFEFF").replace("\r\n", "\n").replace("\r", "\n")

        val extension = if (url.substringBefore('?').lowercase().endsWith(".vtt") ||
            source.trimStart().startsWith("WEBVTT", ignoreCase = true)
        ) "vtt" else "srt"
        val outputDir = File(context.cacheDir, "translated_subtitles_v2").apply { mkdirs() }
        val output = File(outputDir, "${sha256(url)}.$extension")
        if (output.isFile && output.length() > 0L) {
            onProgress(100)
            return output
        }

        val blocks = source.split(Regex("\n[ \t]*\n")).toMutableList()
        val cueIndices = blocks.indices.filter { index ->
            blocks[index].lineSequence().any { it.contains("-->") } &&
                blocks[index].lineSequence().dropWhile { !it.contains("-->") }.drop(1).any { it.isNotBlank() }
        }
        if (cueIndices.isEmpty()) return null

        // Translate neighboring cues together so the service can use local dialogue context.
        val cueBatches = mutableListOf<List<Int>>()
        var currentBatch = mutableListOf<Int>()
        var currentLength = 0
        cueIndices.forEach { index ->
            val lines = blocks[index].split('\n')
            val timeIndex = lines.indexOfFirst { it.contains("-->") }
            val cueText = lines.drop(timeIndex + 1).joinToString("\n").trim()
            if (currentBatch.isNotEmpty() &&
                (currentBatch.size >= 6 || currentLength + cueText.length > 1800)
            ) {
                cueBatches += currentBatch
                currentBatch = mutableListOf()
                currentLength = 0
            }
            currentBatch += index
            currentLength += cueText.length
        }
        if (currentBatch.isNotEmpty()) cueBatches += currentBatch

        val executor = Executors.newFixedThreadPool(3)
        try {
            val futures = cueBatches.map { batch ->
                executor.submit<List<String?>> {
                    val texts = batch.map { index ->
                        val lines = blocks[index].split('\n')
                        val timeIndex = lines.indexOfFirst { it.contains("-->") }
                        lines.drop(timeIndex + 1).joinToString("\n").trim()
                    }
                    TranslateUtils.translateSubtitleCues(context, texts)
                }
            }
            var completed = 0
            cueBatches.forEachIndexed { batchIndex, batch ->
                val translations = runCatching { futures[batchIndex].get() }.getOrNull()
                batch.forEachIndexed { cuePosition, index ->
                    val lines = blocks[index].split('\n')
                    val timeIndex = lines.indexOfFirst { it.contains("-->") }
                    val translated = translations?.getOrNull(cuePosition)
                    if (!translated.isNullOrBlank()) {
                        blocks[index] = (lines.take(timeIndex + 1) + translated.split('\n')).joinToString("\n")
                    }
                    completed++
                    onProgress((completed * 100 / cueIndices.size).coerceIn(0, 100))
                }
            }
        } finally {
            executor.shutdownNow()
        }

        val translatedContent = blocks.joinToString("\n\n").trim() + "\n"
        if (translatedContent.isBlank()) return null
        val temporary = File(outputDir, output.name + ".tmp")
        temporary.writeText(translatedContent, Charsets.UTF_8)
        if (output.exists()) output.delete()
        if (!temporary.renameTo(output)) {
            temporary.copyTo(output, overwrite = true)
            temporary.delete()
        }
        return output.takeIf { it.isFile && it.length() > 0L }
    }

    private fun sha256(value: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }
}
