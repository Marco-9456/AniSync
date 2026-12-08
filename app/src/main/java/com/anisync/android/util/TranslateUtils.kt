package com.anisync.android.util

import android.content.Context
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.jsoup.Jsoup
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import java.util.concurrent.Executors

/**
 * In-app Indonesian translation backed by Google's keyless web translation endpoint.
 *
 * Successful results are cached locally so opening the same synopsis/review again does not
 * repeatedly request a translation. Network work must be called from a background coroutine.
 */
object TranslateUtils {

    private const val ENDPOINT = "https://translate.googleapis.com/translate_a/single"
    private const val CACHE_NAME = "inline_translation_cache"
    private const val CACHE_PREFIX = "id_v4_"
    private const val MAX_CHUNK_LENGTH = 3500

    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .writeTimeout(8, TimeUnit.SECONDS)
        .callTimeout(20, TimeUnit.SECONDS)
        .build()

    /**
     * Translate visible text nodes while preserving the original HTML/Markdown structure.
     * Formatting tags, links, image URLs and other attributes are never sent to the translator.
     * Call from Dispatchers.IO.
     */
    @Throws(IOException::class)
    fun translateMarkupToIndonesian(context: Context, rawMarkup: String): String? {
        val markup = rawMarkup.trim()
        if (markup.isEmpty()) return null

        val cache = context.applicationContext.getSharedPreferences(CACHE_NAME, Context.MODE_PRIVATE)
        val cacheKey = "id_markup_v2_" + sha256(markup)
        cache.getString(cacheKey, null)?.takeIf(String::isNotBlank)?.let { return it }

        val document = Jsoup.parseBodyFragment(markup)
        document.outputSettings().prettyPrint(false)
        val textNodes = mutableListOf<TextNode>()

        fun collect(node: Node, insideCode: Boolean = false) {
            val tag = (node as? org.jsoup.nodes.Element)?.normalName()
            val skip = insideCode || tag == "code" || tag == "pre" || tag == "script" || tag == "style"
            if (node is TextNode) {
                if (!skip && node.wholeText.trim().isNotEmpty()) textNodes += node
            } else {
                node.childNodes().forEach { collect(it, skip) }
            }
        }

        collect(document.body())
        // Review bodies often contain many separate paragraph/link text nodes. Translating each
        // one serially made the button appear to spin for a very long time. Run a small bounded
        // number of requests concurrently, while applying results in the original DOM order.
        val executor = Executors.newFixedThreadPool(6)
        try {
            val originals = textNodes.map { node ->
                val value = node.wholeText
                val leading = value.takeWhile(Char::isWhitespace)
                val trailing = value.takeLastWhile(Char::isWhitespace)
                val coreEnd = value.length - trailing.length
                Triple(node, leading, value.substring(leading.length, coreEnd) to trailing)
            }
            val futures = originals.map { (_, _, coreAndTrailing) ->
                val core = coreAndTrailing.first
                if (core.isBlank()) null else executor.submit<String?> {
                    translateToIndonesian(context, core)
                }
            }
            var translatedCount = 0
            originals.forEachIndexed { index, (node, leading, coreAndTrailing) ->
                val core = coreAndTrailing.first
                val trailing = coreAndTrailing.second
                if (core.isNotBlank()) {
                    val translated = runCatching { futures[index]?.get() }.getOrNull()
                    if (!translated.isNullOrBlank()) {
                        node.text(leading + translated + trailing)
                        translatedCount++
                    }
                }
            }
            if (translatedCount == 0) return null
        } finally {
            executor.shutdownNow()
        }

        val result = document.body().html().takeIf(String::isNotBlank) ?: return null
        cache.edit().putString(cacheKey, result).apply()
        return result
    }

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

    /**
     * Translate neighboring subtitle cues as a small context window. Cue markers are checked
     * before accepting the batch; if translation changes them, translate cues individually.
     */
    fun translateSubtitleCues(context: Context, cues: List<String>): List<String?> {
        if (cues.isEmpty()) return emptyList()
        val markerPrefix = "ANISYNCCUEBOUNDARY"
        val combined = cues.mapIndexed { index, cue ->
            markerPrefix + index.toString().padStart(4, '0') + "END " + cue
        }.joinToString("\n")
        val translated = runCatching { translateChunk(combined) }.getOrNull()
        if (!translated.isNullOrBlank()) {
            val markerRegex = Regex(markerPrefix + "(\\d{4})END")
            val matches = markerRegex.findAll(translated).toList()
            if (matches.size == cues.size) {
                val mapped = MutableList<String?>(cues.size) { null }
                matches.forEachIndexed { position, match ->
                    val cueIndex = match.groupValues[1].toIntOrNull()
                    if (cueIndex != null && cueIndex in mapped.indices) {
                        val end = matches.getOrNull(position + 1)?.range?.first ?: translated.length
                        mapped[cueIndex] = translated.substring(match.range.last + 1, end)
                            .trim().takeIf(String::isNotBlank)
                    }
                }
                if (mapped.all { !it.isNullOrBlank() }) {
                    return mapped.map { naturalizeIndonesian(it!!) }
                }
            }
        }
        return cues.map { cue ->
            runCatching { translateToIndonesian(context, cue) }.getOrNull()
        }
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

    /**
     * Make machine-translated Indonesian read more naturally without changing its meaning.
     *
     * This is deliberately conservative: subtitle cues often arrive one line at a time, so
     * character personality and wider scene context cannot be inferred reliably here.
     */
    private fun naturalizeIndonesian(value: String): String {
        var result = value

        // Normalize common literal/formal translations into conversational Indonesian.
        val phraseRules = listOf(
            Regex("\\b(?:saya|aku) tidak tahu\\b", RegexOption.IGNORE_CASE) to "aku nggak tahu",
            Regex("\\btidak mengerti\\b", RegexOption.IGNORE_CASE) to "nggak mengerti",
            Regex("\\btidak paham\\b", RegexOption.IGNORE_CASE) to "nggak paham",
            Regex("\\btidak apa[- ]?apa\\b", RegexOption.IGNORE_CASE) to "nggak apa-apa",
            Regex("\\bapa yang sedang kamu lakukan\\b", RegexOption.IGNORE_CASE) to "kamu sedang apa",
            Regex("\\bapa yang kau lakukan\\b", RegexOption.IGNORE_CASE) to "apa yang kamu lakukan",
            Regex("\\bapakah kamu baik[- ]?baik saja\\b", RegexOption.IGNORE_CASE) to "kamu nggak apa-apa",
            Regex("\\baku sangat senang bertemu denganmu\\b", RegexOption.IGNORE_CASE) to "aku senang banget bisa bertemu denganmu",
            Regex("\\bsaya sangat senang bertemu dengan Anda\\b", RegexOption.IGNORE_CASE) to "aku senang banget bisa bertemu kamu",
            Regex("\\bjangan meremehkan aku\\b", RegexOption.IGNORE_CASE) to "jangan anggap remeh aku",
            Regex("\\bitu tidak mungkin\\b", RegexOption.IGNORE_CASE) to "itu nggak mungkin",
            Regex("\\baku tidak akan memaafkanmu\\b", RegexOption.IGNORE_CASE) to "aku nggak akan memaafkanmu",
            Regex("\\baku akan melindungimu\\b", RegexOption.IGNORE_CASE) to "aku bakal melindungimu",
            Regex("\\baku tidak bisa\\b", RegexOption.IGNORE_CASE) to "aku nggak bisa",
            Regex("\\baku tidak mau\\b", RegexOption.IGNORE_CASE) to "aku nggak mau",
            Regex("\\baku tidak ingin\\b", RegexOption.IGNORE_CASE) to "aku nggak ingin",
            Regex("\\baku tidak percaya\\b", RegexOption.IGNORE_CASE) to "aku nggak percaya",
            Regex("\\baku tidak peduli\\b", RegexOption.IGNORE_CASE) to "aku nggak peduli",
            Regex("\\baku tidak punya\\b", RegexOption.IGNORE_CASE) to "aku nggak punya",
            Regex("\\baku tidak ingat\\b", RegexOption.IGNORE_CASE) to "aku nggak ingat",
            Regex("\\baku tidak melihat\\b", RegexOption.IGNORE_CASE) to "aku nggak melihat",
            Regex("\\baku tidak mendengar\\b", RegexOption.IGNORE_CASE) to "aku nggak dengar",
            Regex("\\baku ingin tahu\\b", RegexOption.IGNORE_CASE) to "aku penasaran",
            Regex("\\bapa maksudmu\\b", RegexOption.IGNORE_CASE) to "maksud kamu apa",
            Regex("\\bapa maksud Anda\\b", RegexOption.IGNORE_CASE) to "maksud kamu apa",
            Regex("\\bterima kasih banyak\\b", RegexOption.IGNORE_CASE) to "makasih banyak",
            Regex("\\baku mohon padamu\\b", RegexOption.IGNORE_CASE) to "aku mohon",
            Regex("\\boleh karena itu\\b", RegexOption.IGNORE_CASE) to "jadi",
            Regex("\\bakan tetapi\\b", RegexOption.IGNORE_CASE) to "tapi",
            Regex("\\bnamun\\b", RegexOption.IGNORE_CASE) to "tapi",
            Regex("\\bmeskipun demikian\\b", RegexOption.IGNORE_CASE) to "meski begitu",
            Regex("\\boleh sebab itu\\b", RegexOption.IGNORE_CASE) to "makanya",
            Regex("\\bdapat\\b", RegexOption.IGNORE_CASE) to "bisa",
            Regex("\\btidak\\b", RegexOption.IGNORE_CASE) to "nggak",
            Regex("\\bengkau\\b", RegexOption.IGNORE_CASE) to "kamu",
            Regex("\\bkepadamu\\b", RegexOption.IGNORE_CASE) to "sama kamu",
            Regex("\\bdenganmu\\b", RegexOption.IGNORE_CASE) to "sama kamu",
            Regex("\\bbersamaku\\b", RegexOption.IGNORE_CASE) to "sama aku"
        )

        phraseRules.forEach { (pattern, replacement) ->
            result = pattern.replace(result) { match ->
                preserveInitialCase(match.value, replacement)
            }
        }

        // Consistent everyday pronouns and connectors, applied after phrase-level rules.
        val simpleRules = listOf(
            Regex("\\bsaya\\b", RegexOption.IGNORE_CASE) to "aku",
            Regex("\\bAnda\\b", RegexOption.IGNORE_CASE) to "kamu",
            Regex("\\bengkau\\b", RegexOption.IGNORE_CASE) to "kamu",
            Regex("\\bapakah\\b", RegexOption.IGNORE_CASE) to "apa",
            Regex("\\bmeskipun\\b", RegexOption.IGNORE_CASE) to "meski",
            Regex("\\btidak\\b", RegexOption.IGNORE_CASE) to "nggak"
        )
        simpleRules.forEach { (pattern, replacement) ->
            result = pattern.replace(result) { preserveInitialCase(it.value, replacement) }
        }

        // In conversational Indonesian, "sangat bagus" is usually "bagus banget".
        result = Regex("\\bsangat\\s+([\\p{L}-]+)", RegexOption.IGNORE_CASE).replace(result) { match ->
            "${match.groupValues[1]} banget"
        }

        // Convert separated possessives into the requested -ku form:
        // "rumah aku/saya" -> "rumahku", "ayah saya" -> "ayahku".
        // Exclusions prevent common function words from being accidentally joined.
        val possessivePattern = Regex(
            "\\b(?!apa\\b|siapa\\b|ketika\\b|karena\\b|jika\\b|kalau\\b|bahwa\\b|meski\\b|walau\\b|seperti\\b|saat\\b|sebelum\\b|sesudah\\b|agar\\b|supaya\\b|hingga\\b|sampai\\b|dan\\b|atau\\b|tapi\\b|namun\\b|bukan\\b|adalah\\b|dengan\\b|untuk\\b|kepada\\b|dari\\b|oleh\\b)([\\p{L}][\\p{L}'-]*)\\s+(?:aku|saya)\\b",
            RegexOption.IGNORE_CASE
        )
        result = possessivePattern.replace(result) { match ->
            match.groupValues[1] + "ku"
        }

        // English possessives are commonly translated as "milikku" or "X saya".
        // Normalize only clear possessive constructions, not standalone "aku".
        result = Regex("\\bmilik aku\\b", RegexOption.IGNORE_CASE)
            .replace(result) { preserveInitialCase(it.value, "milikku") }
        result = Regex("\\bpunya aku\\b", RegexOption.IGNORE_CASE)
            .replace(result) { preserveInitialCase(it.value, "punyaku") }

        // Remove a few awkward duplicated fillers often produced by machine translation.
        result = Regex("\\b(ya)(?:\\s+\\1)+\\b", RegexOption.IGNORE_CASE)
            .replace(result) { it.groupValues[1] }
        result = Regex("\\s+([,.!?])").replace(result) { it.groupValues[1] }
        result = Regex("([,.!?])(?=\\S)").replace(result) { it.value + " " }

        return result
    }

    private fun preserveInitialCase(original: String, replacement: String): String {
        return if (original.firstOrNull()?.isUpperCase() == true) {
            replacement.replaceFirstChar { it.uppercase() }
        } else {
            replacement
        }
    }

    private fun sha256(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
