package com.anisync.android.util

import android.content.Context
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * In-app Indonesian translation backed by Google's keyless web translation endpoint.
 *
 * Successful results are cached locally so opening the same synopsis/review again does not
 * repeatedly request a translation. Network work must be called from a background coroutine.
 */
object TranslateUtils {

    private const val ENDPOINT = "https://translate.googleapis.com/translate_a/single"
    private const val CACHE_NAME = "inline_translation_cache"
    private const val CACHE_PREFIX = "id_v1_"
    private const val MAX_CHUNK_LENGTH = 3500

    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .writeTimeout(8, TimeUnit.SECONDS)
        .callTimeout(20, TimeUnit.SECONDS)
        .build()

    /**
     * Translate plain text to Indonesian. Call from Dispatchers.IO.
     * Returns null for empty input or when the service response cannot be read.
     */
    @Throws(IOException::class)
    fun translateToIndonesian(context: Context, rawText: String): String? {
        val text = rawText.trim()
        if (text.isEmpty()) return null

        val cache = context.applicationContext.getSharedPreferences(CACHE_NAME, Context.MODE_PRIVATE)
        val cacheKey = CACHE_PREFIX + sha256(text)
        cache.getString(cacheKey, null)?.takeIf(String::isNotBlank)?.let { return it }

        val translated = buildString {
            splitIntoChunks(text).forEachIndexed { index, chunk ->
                if (index > 0) append(if (chunk.firstOrNull()?.isWhitespace() == true) "" else " ")
                append(translateChunk(chunk))
            }
        }.trim()

        if (translated.isBlank()) return null

        // Store only successful results. A failed request can be retried next time.
        cache.edit().putString(cacheKey, naturalizeIndonesian(translated)).apply()
        return naturalizeIndonesian(translated)
    }

    private fun translateChunk(text: String): String {
        val url = okhttp3.HttpUrl.Builder()
            .scheme("https")
            .host("translate.googleapis.com")
            .addPathSegments("translate_a/single")
            .addQueryParameter("client", "gtx")
            .addQueryParameter("sl", "auto")
            .addQueryParameter("tl", "id")
            .addQueryParameter("dt", "t")
            .addQueryParameter("q", text)
            .build()

        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "AniSync/1.0")
            .get()
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("Translation service returned HTTP ${response.code}")
            }
            val body = response.body?.string()
                ?: throw IOException("Translation service returned an empty response")
            val segments = JSONArray(body).optJSONArray(0)
                ?: throw IOException("Invalid translation response")

            return buildString {
                for (i in 0 until segments.length()) {
                    val segment = segments.optJSONArray(i) ?: continue
                    val translatedPart = segment.optString(0).takeIf { it != "null" } ?: continue
                    append(translatedPart)
                }
            }.ifBlank { throw IOException("Translation result was empty") }
        }
    }

    /** Keep chunks below the endpoint's practical URL-size limit, preferring paragraph/sentence breaks. */
    private fun splitIntoChunks(text: String): List<String> {
        if (text.length <= MAX_CHUNK_LENGTH) return listOf(text)

        val chunks = mutableListOf<String>()
        var remaining = text
        while (remaining.length > MAX_CHUNK_LENGTH) {
            var cut = remaining.lastIndexOf("\n\n", MAX_CHUNK_LENGTH)
            if (cut < MAX_CHUNK_LENGTH / 2) {
                cut = remaining.lastIndexOf(". ", MAX_CHUNK_LENGTH)
            }
            if (cut < MAX_CHUNK_LENGTH / 2) {
                cut = remaining.lastIndexOf(' ', MAX_CHUNK_LENGTH)
            }
            if (cut < MAX_CHUNK_LENGTH / 2) cut = MAX_CHUNK_LENGTH
            val end = if (remaining.getOrNull(cut) == '\n' || remaining.getOrNull(cut) == '.') cut + 1 else cut
            chunks += remaining.substring(0, end).trim()
            remaining = remaining.substring(end).trimStart()
        }
        if (remaining.isNotBlank()) chunks += remaining
        return chunks
    }

    /** Small phrase-level adjustments to make Indonesian wording less formal. */
    private fun naturalizeIndonesian(value: String): String {
        val replacements = linkedMapOf(
            Regex("\\bsangat\\s+(?:saya|aku)\\s+(?:nantikan|tunggu)\\b", RegexOption.IGNORE_CASE) to "aku tunggu banget",
            Regex("\\bsangat\\s+kutunggu\\b", RegexOption.IGNORE_CASE) to "aku tunggu banget",
            Regex("\\bsangat\\s+dinantikan\\b", RegexOption.IGNORE_CASE) to "paling ditunggu",
            Regex("\\bsaya\\b", RegexOption.IGNORE_CASE) to "aku",
            Regex("\\bAnda\\b", RegexOption.IGNORE_CASE) to "kamu",
            Regex("\\bapakah\\b", RegexOption.IGNORE_CASE) to "apa",
            Regex("\\bakan tetapi\\b", RegexOption.IGNORE_CASE) to "tapi",
            Regex("\\bnamun\\b", RegexOption.IGNORE_CASE) to "tapi",
            Regex("\\boleh karena itu\\b", RegexOption.IGNORE_CASE) to "jadi",
            Regex("\\bdapat\\b", RegexOption.IGNORE_CASE) to "bisa"
        )
        var result = value
        replacements.forEach { (pattern, replacement) ->
            result = pattern.replace(result) { match ->
                if (match.value.firstOrNull()?.isUpperCase() == true) {
                    replacement.replaceFirstChar { it.uppercase() }
                } else replacement
            }
        }
        return result
    }

    private fun sha256(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
