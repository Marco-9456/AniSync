package com.anisync.android.data

import com.anisync.android.GetLinkPreviewsQuery
import com.anisync.android.GetUserPreviewQuery
import com.anisync.android.data.network.RequestPriority
import com.anisync.android.data.network.withRequestPriority
import com.anisync.android.domain.LinkPreview
import com.anisync.android.domain.TitleSet
import com.anisync.android.domain.parser.LinkPreviewKey
import com.apollographql.apollo.ApolloClient
import com.apollographql.apollo.api.Optional
import dagger.Lazy
import kotlinx.coroutines.CancellationException

/**
 * The network half of a link preview lookup. Titles, characters and staff share one query and go
 * out as few times as its pages allow, and each user is asked for on their own, since a user can only
 * be looked up by name. Users are left out while [lookUpUsers] says no, which costs nothing and leaves
 * their cards with the name the link was written with.
 *
 * Everything goes out at [RequestPriority.Prefetch]. A card sits beside what the user came for, so a
 * window that is nearly spent leaves it to the page. A request that fails or is held back leaves its
 * keys without an answer. The callers fall back to a title built from the link's slug, and nothing is
 * remembered, so the next composition asks again.
 */
class LinkPreviewNetwork(
    private val apolloClientLazy: Lazy<ApolloClient>,
    private val lookUpUsers: () -> Boolean = { true }
) {
    private val apolloClient: ApolloClient get() = apolloClientLazy.get()

    suspend fun fetch(keys: Set<LinkPreviewKey>): Map<LinkPreviewKey, LinkPreview> =
        withRequestPriority(RequestPriority.Prefetch, source = "links.preview") {
            val result = mutableMapOf<LinkPreviewKey, LinkPreview>()
            fetchPages(keys, result)
            if (lookUpUsers()) fetchUsers(keys, result)
            result
        }

    private suspend fun fetchPages(
        keys: Set<LinkPreviewKey>,
        result: MutableMap<LinkPreviewKey, LinkPreview>
    ) {
        val mediaChunks = keys.filter { it.type == "anime" || it.type == "manga" }.map { it.id }.chunked(PAGE_SIZE)
        val characterChunks = keys.filter { it.type == "character" }.map { it.id }.chunked(PAGE_SIZE)
        val staffChunks = keys.filter { it.type == "staff" }.map { it.id }.chunked(PAGE_SIZE)

        for (round in 0 until maxOf(mediaChunks.size, characterChunks.size, staffChunks.size)) {
            val mediaIds = mediaChunks.getOrNull(round).orEmpty()
            val characterIds = characterChunks.getOrNull(round).orEmpty()
            val staffIds = staffChunks.getOrNull(round).orEmpty()
            try {
                val response = apolloClient.query(
                    GetLinkPreviewsQuery(
                        mediaIds = Optional.presentIfNotNull(mediaIds.takeIf { it.isNotEmpty() }),
                        characterIds = Optional.presentIfNotNull(characterIds.takeIf { it.isNotEmpty() }),
                        staffIds = Optional.presentIfNotNull(staffIds.takeIf { it.isNotEmpty() }),
                        wantMedia = mediaIds.isNotEmpty(),
                        wantCharacters = characterIds.isNotEmpty(),
                        wantStaff = staffIds.isNotEmpty()
                    )
                ).execute()

                response.data?.mediaPage?.media?.filterNotNull()?.forEach { media ->
                    val type = media.type?.name?.lowercase() ?: "anime"
                    result[LinkPreviewKey(type, media.id)] = LinkPreview(
                        title = media.title?.userPreferred ?: return@forEach,
                        imageUrl = media.coverImage?.large,
                        titles = TitleSet(media.title.romaji, media.title.english, media.title.native, media.title.userPreferred),
                        coverColor = media.coverImage?.color,
                        subtitle = buildMediaSubtitle(media.format?.rawValue, media.seasonYear),
                        bannerUrl = media.bannerImage,
                        bannerKnown = true
                    )
                }

                response.data?.characterPage?.characters?.filterNotNull()?.forEach { character ->
                    result[LinkPreviewKey("character", character.id)] = LinkPreview(
                        title = character.name?.userPreferred ?: return@forEach,
                        imageUrl = character.image?.large,
                        fullName = character.name.full,
                        nativeName = character.name.native
                    )
                }

                response.data?.staffPage?.staff?.filterNotNull()?.forEach { staff ->
                    result[LinkPreviewKey("staff", staff.id)] = LinkPreview(
                        title = staff.name?.userPreferred ?: return@forEach,
                        imageUrl = staff.image?.large,
                        fullName = staff.name.full,
                        nativeName = staff.name.native
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Network failure, the callers fall back to titles built from the slug.
            }
        }
    }

    private suspend fun fetchUsers(
        keys: Set<LinkPreviewKey>,
        result: MutableMap<LinkPreviewKey, LinkPreview>
    ) {
        for (name in keys.filter { it.type == "user" }.mapNotNull { it.name }) {
            try {
                val user = apolloClient.query(GetUserPreviewQuery(Optional.present(name)))
                    .execute().data?.user ?: continue
                // Keyed by the URL username, which is what a link's preview key carries, not the
                // canonical name.
                result[LinkPreviewKey("user", 0, name)] = LinkPreview(
                    title = user.name,
                    imageUrl = user.avatar?.large
                )
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Skipped, the caller falls back to a title built from the slug.
            }
        }
    }

    companion object {
        /** What each page of `GetLinkPreviews` asks AniList for, so a longer list needs another round. */
        const val PAGE_SIZE = 25
    }
}

/** Media secondary line, e.g. "TV · 2024". Either part may be missing. */
internal fun buildMediaSubtitle(format: String?, year: Int?): String? {
    val parts = listOfNotNull(format?.let(::prettyFormat), year?.toString())
    return parts.joinToString(" · ").takeIf { it.isNotBlank() }
}

private fun prettyFormat(raw: String): String = when (raw.uppercase()) {
    "TV" -> "TV"
    "TV_SHORT" -> "TV Short"
    "OVA" -> "OVA"
    "ONA" -> "ONA"
    "MOVIE" -> "Movie"
    "SPECIAL" -> "Special"
    "MUSIC" -> "Music"
    "MANGA" -> "Manga"
    "NOVEL" -> "Light Novel"
    "ONE_SHOT" -> "One-shot"
    else -> raw.lowercase().replaceFirstChar { it.uppercase() }
}
