package com.anisync.android.presentation.feed

import com.anisync.android.domain.ActivityType
import com.anisync.android.domain.LinkPreviewProvider
import com.anisync.android.domain.UserActivity
import com.anisync.android.domain.parser.LinkPreviewKey
import com.anisync.android.domain.parser.ParsedRichText
import com.anisync.android.domain.parser.RichTextBlock
import com.anisync.android.domain.parser.collectAnilistLinks
import com.anisync.android.presentation.components.LinkPreviewMemory
import com.anisync.android.presentation.components.LinkPreviewMemoryCache
import com.anisync.android.presentation.components.RichTextParseCache
import kotlinx.coroutines.CancellationException

/**
 * Looks up the link cards of a whole page of Feed posts when the page arrives, before its posts
 * scroll in.
 *
 * A post used to ask for its own links once it had composed and parsed. In a fling those asks come
 * a few hundred milliseconds apart, too far for the lookup's batch window to merge, so every post
 * that linked a title cost a request of its own while the page it sat on cost one for 25 or 50 posts.
 * Here the page goes together, one request for each 25 titles, characters and staff and, while user
 * previews are on, one for each user. The answers go to [memory], where a post finds them and asks
 * for nothing. A post that composes while the lookup is still out shares it through the provider's
 * batch.
 *
 * Bodies are parsed through [RichTextParseCache], so the post's own render does not parse them again.
 */
internal class FeedLinkLookup(
    private val previews: LinkPreviewProvider,
    private val memory: LinkPreviewMemory = LinkPreviewMemoryCache,
    private val parse: suspend (String) -> ParsedRichText = RichTextParseCache::parsed
) {
    suspend fun lookUp(activities: List<UserActivity>) {
        val links = LinkedHashMap<LinkPreviewKey, RichTextBlock.AnilistLink>()
        for (activity in activities) {
            if (activity.type != ActivityType.TEXT && activity.type != ActivityType.MESSAGE) continue
            val html = activity.text?.takeIf { it.isNotBlank() } ?: continue
            for (link in collectAnilistLinks(parse(html).blocks)) links.putIfAbsent(link.previewKey, link)
        }
        val wanted = memory.missing(links.values.toList())
        if (wanted.isEmpty()) return
        try {
            memory.putAll(previews.getPreviews(wanted))
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // The posts ask for their own links as they compose.
        }
    }
}
