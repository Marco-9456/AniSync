package com.anisync.android.worker

import com.anisync.android.data.network.RequestPriority
import com.anisync.android.data.network.withRequestPriority
import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.anisync.android.AiringScheduleQuery
import com.anisync.android.data.AppSettings
import com.anisync.android.data.StreamingService
import com.anisync.android.data.freshness.FreshnessKey
import com.anisync.android.data.freshness.FreshnessStore
import com.anisync.android.data.freshness.Lifetimes
import com.anisync.android.data.local.dao.AiringScheduleDao
import com.anisync.android.data.local.dao.LibraryDao
import com.anisync.android.data.local.entity.AiringScheduleEntity
import com.anisync.android.data.util.ApiError
import com.anisync.android.domain.LibraryStatus
import com.anisync.android.domain.RefreshMode
import com.anisync.android.type.MediaListStatus
import com.anisync.android.widget.AiringTodayWidgetProvider
import com.anisync.android.widget.UpNextWidgetProvider
import com.anisync.android.widget.WeeklyCalendarWidgetProvider
import com.anisync.android.widget.core.WidgetRefresh
import com.anisync.android.widget.core.WidgetUse
import com.apollographql.apollo.ApolloClient
import com.apollographql.apollo.api.Optional
import com.apollographql.cache.normalized.FetchPolicy
import com.apollographql.cache.normalized.doNotStore
import com.apollographql.cache.normalized.fetchPolicy
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

@HiltWorker
class AiringScheduleWorker @AssistedInject constructor(
    @Assisted val appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val apolloClient: ApolloClient,
    private val airingScheduleDao: AiringScheduleDao,
    private val libraryDao: LibraryDao,
    private val accountStore: com.anisync.android.data.account.AccountStore,
    private val appSettings: AppSettings,
    private val freshness: FreshnessStore,
    private val progress: AiringSyncProgress,
) : CoroutineWorker(appContext, workerParams) {

    companion object {
        private const val INITIAL_WORK_NAME = "AiringScheduleWorkerInitial"

        /**
         * Pages of 50 to pull, enough to cover a full week of global airings.
         *
         * The loop still stops early on `hasNextPage`, so quiet weeks cost fewer requests, and the
         * interceptor's token bucket paces whatever is left.
         */
        private const val MAX_PAGES = 10

        /** Rows dropped per statement, under the 999 variables SQLite allows on older Android. */
        private const val DELETE_CHUNK = 500

        /**
         * Asks for one sync now. KEEP, so an app start does not cancel a sync that is already
         * running or waiting to retry, which used to restart it from the first page.
         */
        /** Takes back a sync asked for with [enqueueImmediate] that has not run yet. */
        fun cancelImmediate(context: Context) {
            WorkManager.getInstance(context.applicationContext).cancelUniqueWork(INITIAL_WORK_NAME)
        }

        fun enqueueImmediate(context: Context) {
            val request = OneTimeWorkRequestBuilder<AiringScheduleWorker>()
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build()
                )
                .build()

            WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                INITIAL_WORK_NAME,
                ExistingWorkPolicy.KEEP,
                request
            )
        }
    }

    override suspend fun doWork(): Result {
        // Only widgets read this table. A run queued before the last widget went, or before the
        // setting went off, has nothing to do.
        if (!appSettings.widgetsUpdateInBackground.value || !WidgetUse.airing(appContext)) return Result.success()
        // Data saver halves the cadence, six hourly runs against a twelve hour lifetime.
        if (Lifetimes.current == RefreshMode.DataSaver &&
            freshness.isFresh(FreshnessKey.AIRING_SCHEDULE, Lifetimes.AIRING_SCHEDULE)
        ) {
            return Result.success()
        }
        // Every request this run makes yields to whatever the user is doing. When the
        // budget is short the gate refuses instead of waiting, and WorkManager reruns us.
        return withRequestPriority(RequestPriority.Background, source = "worker.airing") { syncSchedule() }
    }

    private suspend fun syncSchedule(): Result {
        return try {
            val calendar = java.util.Calendar.getInstance()
            calendar.set(java.util.Calendar.HOUR_OF_DAY, 0)
            calendar.set(java.util.Calendar.MINUTE, 0)
            calendar.set(java.util.Calendar.SECOND, 0)
            calendar.set(java.util.Calendar.MILLISECOND, 0)
            val startOfDaySeconds = calendar.timeInMillis / 1000
            // Fetch 7 days of data for future widget support
            val endOfWeekSeconds = startOfDaySeconds + (7 * 86400)

            val preferredStreamingService = appSettings.getPreferredStreamingServiceDirect()
            // -1 is the signed out owner sentinel the library rows already use.
            val ownerId = accountStore.activeAccount.value?.id ?: -1
            val freshnessOwner = freshness.owner()

            val seenIds = HashSet<Int>()
            // A sync the gate interrupted carries on from its page. The pages before it are already
            // stored, so a resumed run cannot tell which old rows it never saw.
            var page = progress.resumePage(ownerId, startOfDaySeconds)
            val resumed = page > 1
            var hasNextPage = true

            // Sorted by TIME, so a low cap truncates the far end of the week rather than thinning
            // it evenly. Three pages was about 150 airings, roughly the first two days globally,
            // which is why a watchlist spread across the week only partly showed up.
            while (page <= MAX_PAGES && hasNextPage) {
                val response = apolloClient.query(
                    AiringScheduleQuery(
                        page = Optional.present(page),
                        perPage = Optional.present(50),
                        airingAtGreater = Optional.present(startOfDaySeconds.toInt()),
                        airingAtLesser = Optional.present(endOfWeekSeconds.toInt())
                    )
                )
                    // Query variables repeat within a day, so the implicit
                    // CacheFirst default turned intraday refreshes into no-ops
                    // and schedule changes (delays, swaps) were never picked up.
                    .fetchPolicy(FetchPolicy.NetworkOnly)
                    .doNotStore(true)
                    .execute()

                if (response.hasErrors()) {
                    return Result.retry()
                }

                val pageData = response.data?.Page
                val schedules = pageData?.airingSchedules?.filterNotNull() ?: emptyList()

                val pageEntities = schedules.mapNotNull { schedule ->
                    val media = schedule.media ?: return@mapNotNull null

                    // Safely handle nullable ids from GraphQL
                    val sId = schedule.id ?: return@mapNotNull null
                    val mId = media.id ?: return@mapNotNull null

                    // The viewer's own list status comes back with the query, so prefer it over a
                    // local lookup. The local library may not have synced yet, and this worker
                    // clears and rewrites the whole table, so trusting an empty library marked
                    // every row as not-watching and emptied the My List filter.
                    val listStatus = media.mediaListEntry?.status
                    val isWatching = when (listStatus) {
                        MediaListStatus.CURRENT, MediaListStatus.REPEATING -> true
                        null -> libraryDao.getEntry(ownerId, mId)?.status == LibraryStatus.CURRENT
                        else -> false
                    }

                    val streamingSeriesUrl = selectStreamingSeriesUrl(
                        externalLinks = media.externalLinks,
                        preferredService = preferredStreamingService
                    )

                    AiringScheduleEntity(
                        id = sId,
                        ownerId = ownerId,
                        mediaId = mId,
                        airingAt = schedule.airingAt?.toLong() ?: 0L,
                        episode = schedule.episode ?: 0,
                        titleUserPreferred = media.title?.userPreferred ?: "Unknown",
                        titleRomaji = media.title?.romaji,
                        titleEnglish = media.title?.english,
                        titleNative = media.title?.native,
                        coverUrl = media.coverImage?.extraLarge,
                        format = media.format?.rawValue,
                        isWatching = isWatching,
                        streamingSeriesUrl = streamingSeriesUrl
                    )
                }

                // Stored as it lands, so a later page the gate refuses does not cost this one again.
                airingScheduleDao.insertAll(pageEntities)
                progress.pageStored(ownerId, startOfDaySeconds, page)
                pageEntities.mapTo(seenIds) { it.id }
                hasNextPage = pageData?.pageInfo?.hasNextPage == true
                page++
            }

            airingScheduleDao.deleteBefore(ownerId, startOfDaySeconds)
            if (!resumed) {
                // A full run saw every row the schedule still has, so the others were moved or
                // cancelled. This replaces clearing the table first, which left widgets empty
                // for as long as the pages took.
                airingScheduleDao.getIds(ownerId)
                    .filterNot { it in seenIds }
                    .chunked(DELETE_CHUNK)
                    .forEach { airingScheduleDao.deleteByIds(ownerId, it) }
            }
            progress.finished(ownerId)
            freshness.markFetched(FreshnessKey.AIRING_SCHEDULE, freshnessOwner)

            // The three schedule widgets read this table straight from Room.
            WidgetRefresh.refresh(appContext, AiringTodayWidgetProvider::class.java)
            WidgetRefresh.refresh(appContext, UpNextWidgetProvider::class.java)
            WidgetRefresh.refresh(appContext, WeeklyCalendarWidgetProvider::class.java)

            Result.success()
        } catch (e: ApiError.RateLimited) {
            Result.retry()
        } catch (e: ApiError.Deferred) {
            // Refused on purpose to leave the budget for the user. WorkManager owns the retry.
            Result.retry()
        } catch (e: ApiError.SessionExpired) {
            Result.failure()
        } catch (e: ApiError.TokenRejected) {
            Result.failure()
        } catch (e: ApiError.ServerError) {
            Result.retry()
        } catch (e: java.io.IOException) {
            Result.retry()
        } catch (e: Exception) {
            Result.failure()
        }
    }

    private data class StreamingCandidate(
        val site: String?,
        val url: String
    )

    private fun selectStreamingSeriesUrl(
        externalLinks: List<AiringScheduleQuery.ExternalLink?>?,
        preferredService: StreamingService
    ): String? {
        val candidates = externalLinks
            .orEmpty()
            .asSequence()
            .filterNotNull()
            .filter { link -> link.type?.rawValue == "STREAMING" }
            .mapNotNull { link ->
                val validUrl = link.url
                    ?.trim()
                    ?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
                    ?: return@mapNotNull null

                StreamingCandidate(
                    site = link.site?.trim()?.takeIf { it.isNotBlank() },
                    url = validUrl
                )
            }
            .toList()

        if (candidates.isEmpty()) {
            return null
        }

        if (preferredService != StreamingService.NONE) {
            val preferredName = preferredService.displayName.trim()
            val preferredCandidate = candidates.firstOrNull { candidate ->
                val site = candidate.site ?: return@firstOrNull false
                site.equals(preferredName, ignoreCase = true) ||
                    site.contains(preferredName, ignoreCase = true) ||
                    preferredName.contains(site, ignoreCase = true)
            }
            if (preferredCandidate != null) {
                return preferredCandidate.url
            }
        }

        return candidates.first().url
    }
}
