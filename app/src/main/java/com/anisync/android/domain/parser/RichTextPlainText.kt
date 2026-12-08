package com.anisync.android.domain.parser

import org.jsoup.nodes.Element
import org.jsoup.nodes.TextNode

/**
 * Primary non-text attachment extracted from AniList rich text for compact notification previews.
 */
sealed interface RichTextPreviewMedia {
    data class Video(val url: String, val count: Int = 1) : RichTextPreviewMedia
    data class YouTube(val videoId: String, val thumbnailUrl: String, val count: Int = 1) : RichTextPreviewMedia
    data class Image(val url: String, val isGif: Boolean, val count: Int = 1) : RichTextPreviewMedia
    data class Spoiler(val label: String? = null) : RichTextPreviewMedia
}

/**
 * Plain-text excerpt plus the primary visible media attachment (if any) extracted from AniList
 * HTML. Spoilers and anything nested inside them are stripped so hidden content never leaks.
 */
data class RichTextPreview(
    val text: String = "",
    val media: RichTextPreviewMedia? = null,
) {
    val isEmpty: Boolean get() = text.isBlank() && media == null
}

/**
 * Posts flattened to plain text and lightweight media previews. Spoilers go together with what
 * they hide, and fallback strings inside `<video>`, `<audio>` and `<iframe>` tags are stripped so
 * browser notices never leak into previews.
 */
object RichTextPlainText {

    private const val SPOILER_SELECTOR =
        "${RichTextSpoilers.BLOCK_TAG}, ${RichTextSpoilers.INLINE_TAG}, [rel=spoiler], " +
            ".markdown-spoiler, .markdown_spoiler"

    private const val NON_TEXT_MEDIA_SELECTOR = "video, audio, iframe, youtube, .youtube"
    private const val WEBSITE_DEFAULT_SPOILER_LABEL = "Spoiler"

    // asHtml sometimes fences a whole post into <pre><code>, escaped spoilers and all. The renderer
    // re-reads such a block as rich text, so the excerpt does too.
    private val WRAPPED_RICH_TEXT = Regex("""markdown_spoiler|~!|<\s*[a-zA-Z]""")
    private val RAW_WEBM_REGEX = Regex("""webm\((https?://[^)\s]+)\)""", RegexOption.IGNORE_CASE)
    private val RAW_YOUTUBE_REGEX = Regex("""youtube\(([^)\s]+)\)""", RegexOption.IGNORE_CASE)
    private val RAW_IMG_REGEX = Regex("""img\d*%?\((https?://[^)\s]+)\)""", RegexOption.IGNORE_CASE)

    /** The text of AniList HTML with spoilers and media fallback text removed, whitespace collapsed. */
    fun excerpt(html: String): String = preview(html).text

    /**
     * Extracts clean plain text and the primary visible media attachment from AniList HTML.
     *
     * Media nested inside spoilers is discarded along with the spoiler. A spoiler-only post
     * produces [RichTextPreviewMedia.Spoiler] with its custom label (if any) and empty [text].
     */
    fun preview(html: String): RichTextPreview = extractPreview(html, recoverWrapped = true)

    /** Markdown (or AniList HTML) with every spoiler cut out, the rest left as it was. */
    fun withoutSpoilers(text: String): String = RichTextSpoilers.stripSpoilers(text)

    private fun extractPreview(html: String, recoverWrapped: Boolean): RichTextPreview {
        if (html.isBlank()) return RichTextPreview()
        val body = runCatching { parseRichTextBody(html) }.getOrNull() ?: return RichTextPreview()

        val spoilers = body.select(SPOILER_SELECTOR)
        var hasSpoiler = spoilers.isNotEmpty()
        var spoilerLabel = spoilers.firstNotNullOfOrNull { element ->
            element.attr(RichTextSpoilers.LABEL_ATTR)
                .trim()
                .takeIf { it.isNotEmpty() && !it.equals(WEBSITE_DEFAULT_SPOILER_LABEL, ignoreCase = true) }
        }
        spoilers.remove()

        var recoveredMedia: RichTextPreviewMedia? = null
        if (recoverWrapped) {
            for (pre in body.select("pre")) {
                val code = pre.selectFirst("code")
                // The misparse can swallow a spoiler's opener into the language token, so it goes back in front.
                val swallowed = code?.let { swallowedLanguageContent(it.attr("class")) }
                val text = code?.wholeText() ?: pre.wholeText()
                val source = if (swallowed != null) "$swallowed\n$text" else text
                if (swallowed != null || WRAPPED_RICH_TEXT.containsMatchIn(source)) {
                    val inner = extractPreview(source, recoverWrapped = false)
                    if (recoveredMedia == null && inner.media != null && inner.media !is RichTextPreviewMedia.Spoiler) {
                        recoveredMedia = inner.media
                    }
                    if (inner.media is RichTextPreviewMedia.Spoiler) {
                        hasSpoiler = true
                        if (spoilerLabel == null) spoilerLabel = inner.media.label
                    }
                    pre.replaceWith(TextNode(" ${inner.text} "))
                }
            }
        }

        val domMedia = extractVisualMedia(body)
        body.select(NON_TEXT_MEDIA_SELECTOR).remove()

        var plainText = body.text().trim()
        var visualMedia = domMedia ?: recoveredMedia

        if (visualMedia == null && plainText.isNotEmpty()) {
            val (cleaned, rawMedia) = extractRawMarkdownMedia(plainText)
            if (rawMedia != null) {
                visualMedia = rawMedia
                plainText = cleaned
            }
        }

        val finalMedia = when {
            visualMedia != null -> visualMedia
            plainText.isBlank() && hasSpoiler -> RichTextPreviewMedia.Spoiler(label = spoilerLabel)
            else -> null
        }

        return RichTextPreview(
            text = plainText,
            media = finalMedia,
        )
    }

    private fun extractVisualMedia(body: Element): RichTextPreviewMedia? {
        val videos = mutableListOf<String>()
        val youtubes = mutableListOf<String>()
        val images = mutableListOf<String>()
        var firstKind: String? = null

        for (el in body.select("video, youtube, .youtube, iframe, img")) {
            val tag = el.tagName().lowercase()
            when {
                tag == "video" -> {
                    val src = videoSourceUrl(el)
                    if (src != null) {
                        videos += src
                        if (firstKind == null) firstKind = "video"
                    }
                }
                tag == "youtube" || el.hasClass("youtube") -> {
                    val id = extractYouTubeId(el.id().ifBlank { el.attr("src") })
                    if (id.isNotEmpty()) {
                        youtubes += id
                        if (firstKind == null) firstKind = "youtube"
                    }
                }
                tag == "iframe" -> {
                    val src = el.attr("src").trim()
                    if (src.contains("youtube.com", ignoreCase = true) || src.contains("youtu.be", ignoreCase = true)) {
                        val id = extractYouTubeId(src)
                        if (id.isNotEmpty()) {
                            youtubes += id
                            if (firstKind == null) firstKind = "youtube"
                        }
                    }
                }
                tag == "img" -> {
                    val src = el.attr("src").trim()
                    if (src.isNotEmpty()) {
                        images += upgradeImageScheme(src)
                        if (firstKind == null) firstKind = "image"
                    }
                }
            }
        }

        return when (firstKind) {
            "video" -> RichTextPreviewMedia.Video(
                url = videos.first(),
                count = videos.size,
            )
            "youtube" -> {
                val id = youtubes.first()
                RichTextPreviewMedia.YouTube(
                    videoId = id,
                    thumbnailUrl = youtubeThumbnailUrl(id),
                    count = youtubes.size,
                )
            }
            "image" -> {
                val firstUrl = images.first()
                RichTextPreviewMedia.Image(
                    url = firstUrl,
                    isGif = isGifUrl(firstUrl),
                    count = images.size,
                )
            }
            else -> null
        }
    }

    private fun extractRawMarkdownMedia(text: String): Pair<String, RichTextPreviewMedia?> {
        val webmMatches = RAW_WEBM_REGEX.findAll(text).toList()
        if (webmMatches.isNotEmpty()) {
            val cleaned = RAW_WEBM_REGEX.replace(text, " ").replace(Regex("\\s+"), " ").trim()
            return cleaned to RichTextPreviewMedia.Video(
                url = webmMatches.first().groupValues[1].trim(),
                count = webmMatches.size,
            )
        }
        val ytMatches = RAW_YOUTUBE_REGEX.findAll(text).toList()
        if (ytMatches.isNotEmpty()) {
            val id = extractYouTubeId(ytMatches.first().groupValues[1].trim())
            if (id.isNotEmpty()) {
                val cleaned = RAW_YOUTUBE_REGEX.replace(text, " ").replace(Regex("\\s+"), " ").trim()
                return cleaned to RichTextPreviewMedia.YouTube(
                    videoId = id,
                    thumbnailUrl = youtubeThumbnailUrl(id),
                    count = ytMatches.size,
                )
            }
        }
        val imgMatches = RAW_IMG_REGEX.findAll(text).toList()
        if (imgMatches.isNotEmpty()) {
            val firstUrl = upgradeImageScheme(imgMatches.first().groupValues[1].trim())
            val cleaned = RAW_IMG_REGEX.replace(text, " ").replace(Regex("\\s+"), " ").trim()
            return cleaned to RichTextPreviewMedia.Image(
                url = firstUrl,
                isGif = isGifUrl(firstUrl),
                count = imgMatches.size,
            )
        }
        return text to null
    }

    private fun videoSourceUrl(element: Element): String? {
        val direct = element.attr("src").trim()
        if (direct.isNotEmpty()) return direct
        val nested = element.getElementsByTag("source").firstOrNull()?.attr("src")?.trim().orEmpty()
        return nested.ifEmpty { null }
    }

    private fun youtubeThumbnailUrl(videoId: String): String =
        "https://img.youtube.com/vi/$videoId/mqdefault.jpg"

    private fun extractYouTubeId(value: String): String {
        var id = value.trim()
        if (id.isEmpty()) return ""
        while (id.contains("v=") || id.contains("youtu.be/") || id.contains("embed/")) {
            id = when {
                id.contains("v=") -> id.substringAfterLast("v=")
                id.contains("youtu.be/") -> id.substringAfterLast("youtu.be/")
                id.contains("embed/") -> id.substringAfterLast("embed/")
                else -> id
            }
        }
        id = id.substringBefore("&").substringBefore("?")
        val clean = id.replace(Regex("[^a-zA-Z0-9_-]"), "")
        return if (clean.length >= 11) clean.takeLast(11) else clean
    }

    private fun isGifUrl(url: String): Boolean {
        val path = url.substringBefore('?').substringBefore('#').lowercase()
        return path.endsWith(".gif")
    }
}
