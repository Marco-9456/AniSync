package com.anisync.android.presentation.components

import com.anisync.android.domain.LinkPreview
import com.anisync.android.domain.parser.LinkPreviewKey
import com.anisync.android.domain.parser.ParsedRichText
import com.anisync.android.domain.parser.ParserConfig
import com.anisync.android.domain.parser.RichTextBlock
import com.anisync.android.domain.parser.RichTextParser

/**
 * Process-wide LRU cache (keyed by raw HTML) of parsed rich text. A status or message body re-enters
 * composition every time its card is recycled back into view in a lazy list. Without caching, each
 * re-entry re-parses the HTML and flashes the change from the estimated height to the content
 * height, which the card's animateContentSize then replays as a "settling" wiggle on every
 * scroll-back. Seeding from here lets a revisited body render at full height on the first frame, so
 * nothing animates, and skips the repeat parse. Bounded to 200 entries. android.util.LruCache is
 * internally synchronized.
 */
internal object RichTextParseCache {
    private val cache = android.util.LruCache<String, ParsedRichText>(200)
    fun get(html: String): ParsedRichText? = cache.get(html)
    fun put(html: String, parsed: ParsedRichText) {
        cache.put(html, parsed)
    }

    /** The parse of [html], taken from the cache when a body already had it and kept for the next one. */
    suspend fun parsed(html: String): ParsedRichText =
        get(html) ?: RichTextParser.parse(html, ParserConfig()).also { put(html, it) }
}

/**
 * Resolved AniList link previews, so inline cards re-entering composition after a back navigation
 * render their cover and height on the first frame for morphs, and so a body asks only for the links
 * nobody has resolved yet. A Feed page fills it for all of its posts before they scroll in.
 *
 * Least recently used goes first once [capacity] is passed. Safe to call from any thread.
 */
class LinkPreviewMemory(private val capacity: Int = 300) {
    private val entries = object : LinkedHashMap<LinkPreviewKey, LinkPreview>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<LinkPreviewKey, LinkPreview>) =
            size > capacity
    }

    @Synchronized
    fun get(key: LinkPreviewKey): LinkPreview? = entries[key]

    @Synchronized
    fun putAll(answers: Map<LinkPreviewKey, LinkPreview>) {
        entries.putAll(answers)
    }

    /** The links nothing has resolved yet. */
    @Synchronized
    fun missing(links: List<RichTextBlock.AnilistLink>): List<RichTextBlock.AnilistLink> =
        links.filter { it.previewKey !in entries }
}

internal val LinkPreviewMemoryCache = LinkPreviewMemory()
