package com.anisync.android.data

import com.anisync.android.AiringScheduleQuery
import com.anisync.android.data.account.AccountStore
import com.anisync.android.data.local.dao.LibraryDao
import com.anisync.android.data.mapper.toCardHeader
import com.anisync.android.data.mapper.toDomainStatus
import com.anisync.android.data.util.dataOrThrow
import com.anisync.android.data.util.safeApiCall
import com.anisync.android.domain.AiringEpisode
import com.anisync.android.domain.CalendarRepository
import com.anisync.android.domain.ListMembership
import com.anisync.android.domain.Result
import com.anisync.android.type.MediaType
import com.apollographql.apollo.ApolloClient
import com.apollographql.apollo.api.Optional
import com.apollographql.cache.normalized.FetchPolicy
import com.apollographql.cache.normalized.doNotStore
import com.apollographql.cache.normalized.fetchPolicy
import javax.inject.Inject

class CalendarRepositoryImpl @Inject constructor(
    private val apolloClient: ApolloClient,
    private val appSettings: AppSettings,
    private val libraryDao: LibraryDao,
    private val accountStore: AccountStore,
    private val memory: AiringWindowMemory,
    private val membership: ListMembership
) : CalendarRepository {

    override suspend fun getWeekSchedule(
        weekStartEpochSec: Long,
        weekEndEpochSec: Long,
        refresh: Boolean
    ): Result<List<AiringEpisode>> =
        window(mine = false, weekStartEpochSec, weekEndEpochSec, refresh) {
            fetch(weekStartEpochSec, weekEndEpochSec, mediaIds = null)
        }

    override suspend fun getViewerSchedule(
        weekStartEpochSec: Long,
        weekEndEpochSec: Long,
        refresh: Boolean
    ): Result<List<AiringEpisode>> =
        window(mine = true, weekStartEpochSec, weekEndEpochSec, refresh) {
            val ids = libraryDao.getMediaIdsByType(currentOwner(), MediaType.ANIME)
            if (ids.isEmpty()) emptyList() else fetch(weekStartEpochSec, weekEndEpochSec, mediaIds = ids)
        }

    override suspend fun hasListedAnime(): Boolean = libraryDao.hasAny(currentOwner(), MediaType.ANIME)

    private fun currentOwner(): Int = accountStore.activeAccount.value?.id ?: NO_OWNER

    private suspend fun window(
        mine: Boolean,
        startSec: Long,
        endSec: Long,
        refresh: Boolean,
        load: suspend () -> List<AiringEpisode>
    ): Result<List<AiringEpisode>> {
        val key = AiringWindowMemory.Key(
            owner = currentOwner(),
            mine = mine,
            showAdult = appSettings.showAdultContent.value,
            startSec = startSec,
            endSec = endSec,
            listChanges = if (mine) membership.count.value else 0L
        )
        return memory.load(key, refresh) { safeApiCall { load() } }
    }

    /**
     * Every page of one window. With [mediaIds] only those titles are asked for, which is the
     * viewer's list. That query is not stored in the Apollo cache, because a list of ids this long
     * would sit in every record key, and it has no cache to fall back on, so a failure is an error.
     * For everything the variable is left out, because AniList answers an explicit null with a 500.
     */
    private suspend fun fetch(
        weekStartEpochSec: Long,
        weekEndEpochSec: Long,
        mediaIds: List<Int>?
    ): List<AiringEpisode> {
        val showAdult = appSettings.showAdultContent.value
        val episodes = mutableListOf<AiringEpisode>()
        var page = 1
        var hasNextPage = true

        // A single week rarely exceeds a couple hundred entries; cap pages as a safety net.
        while (hasNextPage && page <= MAX_PAGES) {
            val response = apolloClient.query(
                AiringScheduleQuery(
                    page = Optional.present(page),
                    perPage = Optional.present(PER_PAGE),
                    airingAtGreater = Optional.present(weekStartEpochSec.toInt()),
                    airingAtLesser = Optional.present(weekEndEpochSec.toInt()),
                    mediaIds = if (mediaIds == null) Optional.absent() else Optional.present(mediaIds)
                )
            )
                .fetchPolicy(if (mediaIds == null) FetchPolicy.NetworkFirst else FetchPolicy.NetworkOnly)
                .doNotStore(mediaIds != null)
                .execute()

            // A window that failed must not come back as an empty one, memory would keep it.
            response.exception?.let { throw it }
            val pageData = (response.data ?: response.dataOrThrow()).Page
            val schedules = pageData?.airingSchedules?.filterNotNull().orEmpty()

            schedules.forEach { schedule ->
                val media = schedule.media ?: return@forEach
                val scheduleId = schedule.id ?: return@forEach
                val mediaId = media.id ?: return@forEach
                val isAdult = media.isAdult == true
                if (isAdult && !showAdult) return@forEach

                episodes += AiringEpisode(
                    id = scheduleId,
                    episode = schedule.episode ?: 0,
                    airingAt = (schedule.airingAt ?: 0).toLong(),
                    mediaId = mediaId,
                    titleRomaji = media.title?.romaji,
                    titleEnglish = media.title?.english,
                    titleNative = media.title?.native,
                    titleUserPreferred = media.title?.userPreferred ?: "Unknown",
                    coverImageUrl = media.coverImage?.extraLarge
                        ?: media.coverImage?.large
                        ?: media.coverImage?.medium,
                    format = media.format?.rawValue,
                    averageScore = media.averageScore,
                    isOnList = media.mediaListEntry != null,
                    listStatus = media.mediaListEntry?.status?.toDomainStatus(),
                    isAdult = isAdult,
                    header = media.mediaHeaderFields.toCardHeader(
                        type = MediaType.ANIME,
                        episodes = media.episodes,
                        chapters = null,
                        averageScore = media.averageScore
                    )
                )
            }

            hasNextPage = pageData?.pageInfo?.hasNextPage == true
            page++
        }

        return episodes.sortedBy { it.airingAt }
    }

    private companion object {
        const val PER_PAGE = 50
        const val MAX_PAGES = 10

        /** The signed out owner every library row without an account carries. */
        const val NO_OWNER = -1
    }
}
