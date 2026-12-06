package com.anisync.android.data

import com.anisync.android.data.local.dao.MediaDetailsDao
import com.anisync.android.domain.LinkPreview
import com.anisync.android.domain.LinkPreviewProvider
import com.anisync.android.domain.TitleSet
import com.anisync.android.domain.parser.LinkPreviewKey
import com.anisync.android.domain.parser.RichTextBlock
import com.apollographql.apollo.ApolloClient
import dagger.Lazy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.milliseconds

/**
 * Previews for the AniList links in a rich text body. A title already in Room is answered at once.
 * Everything else goes to the network through [BatchWindow], so the bodies of a thread page that
 * compose together send one lookup for all their links and not one each.
 */
@Singleton
class LinkPreviewProviderImpl @Inject constructor(
    private val mediaDetailsDaoLazy: Lazy<MediaDetailsDao>,
    apolloClientLazy: Lazy<ApolloClient>,
    appSettings: AppSettings
) : LinkPreviewProvider {
    private val mediaDetailsDao: MediaDetailsDao get() = mediaDetailsDaoLazy.get()

    private val network = LinkPreviewNetwork(apolloClientLazy) { appSettings.userLinkPreviews.value }

    private val batch = BatchWindow(
        window = BATCH_WINDOW,
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
        fetch = network::fetch
    )

    override suspend fun getPreviews(
        links: List<RichTextBlock.AnilistLink>
    ): Map<LinkPreviewKey, LinkPreview> {
        if (links.isEmpty()) return emptyMap()

        val result = mutableMapOf<LinkPreviewKey, LinkPreview>()
        val wanted = mutableListOf<LinkPreviewKey>()

        for (link in links.distinctBy { it.previewKey }) {
            when (link.type) {
                "anime", "manga" -> {
                    val cached = cachedMedia(link.id)
                    if (cached != null) result[link.previewKey] = cached else wanted += link.previewKey
                }
                "character", "staff", "user" -> wanted += link.previewKey
            }
        }

        if (wanted.isNotEmpty()) result += batch.get(wanted)
        return result
    }

    private suspend fun cachedMedia(id: Int): LinkPreview? {
        val entity = mediaDetailsDao.getById(id) ?: return null
        // Only served from Room when the cover color is also present. Rows cached before the
        // coverColor column existed (v16) have a null color, and falling through to the network
        // lets those cards pick up their accent tint instead of rendering grey.
        if (entity.coverColor == null) return null
        return LinkPreview(
            title = entity.titleUserPreferred,
            imageUrl = entity.coverUrl,
            titles = TitleSet(entity.titleRomaji, entity.titleEnglish, entity.titleNative, entity.titleUserPreferred),
            coverColor = entity.coverColor,
            subtitle = buildMediaSubtitle(entity.format, entity.seasonYear ?: entity.year),
            bannerUrl = entity.bannerUrl,
            bannerKnown = true
        )
    }

    private companion object {
        /** Long enough for the bodies of one frame to join a batch, short next to the request. */
        val BATCH_WINDOW = 100.milliseconds
    }
}
