package com.anisync.android.worker

import android.content.Context
import android.util.Log
import com.anisync.android.GetTrendingQuery
import com.anisync.android.data.freshness.FreshnessKey
import com.anisync.android.data.freshness.FreshnessStore
import com.anisync.android.data.local.dao.TrendingDao
import com.anisync.android.data.local.entity.TrendingEntity
import com.anisync.android.data.util.ApiError
import com.anisync.android.domain.seasonOfMonth
import com.anisync.android.widget.TrendingWidgetProvider
import com.anisync.android.widget.core.WidgetRefresh
import com.apollographql.apollo.ApolloClient
import com.apollographql.apollo.api.Optional
import com.apollographql.cache.normalized.FetchPolicy
import com.apollographql.cache.normalized.doNotStore
import com.apollographql.cache.normalized.fetchPolicy
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Calendar
import javax.inject.Inject
import kotlinx.coroutines.CancellationException

/**
 * The trending list sync that the trending widget reads, one request for the season's ten most
 * trending titles. What runs it, and when, is the job that owns the schedule.
 */
class TrendingSync @Inject constructor(
    @ApplicationContext private val context: Context,
    private val apolloClient: ApolloClient,
    private val trendingDao: TrendingDao,
    private val freshness: FreshnessStore,
) {

    private companion object {
        const val TAG = "TrendingSync"
    }

    suspend fun run(): SyncOutcome {
        return try {
            val calendar = Calendar.getInstance()
            val year = calendar.get(Calendar.YEAR)
            val season = seasonOfMonth(calendar.get(Calendar.MONTH))

            val response = apolloClient.query(
                GetTrendingQuery(
                    season = Optional.present(season),
                    seasonYear = Optional.present(year),
                    perPage = Optional.present(10)
                )
            )
                // This sync's whole job is refreshing trending. The implicit
                // CacheFirst default made every run re-serve the first response.
                .fetchPolicy(FetchPolicy.NetworkOnly)
                .doNotStore(true)
                .execute()

            if (response.hasErrors()) {
                Log.e(TAG, "API Error: ${response.errors?.firstOrNull()?.message}")
                return SyncOutcome.Retry
            }

            val mediaList = response.data?.Page?.media?.filterNotNull() ?: emptyList()

            val entities = mediaList.mapIndexed { index, media ->
                TrendingEntity(
                    id = media.id,
                    titleUserPreferred = media.title?.userPreferred ?: "Unknown",
                    titleRomaji = media.title?.romaji,
                    titleEnglish = media.title?.english,
                    titleNative = media.title?.native,
                    coverUrl = media.coverImage?.extraLarge,
                    averageScore = media.averageScore,
                    rank = index + 1
                )
            }

            trendingDao.clearAll()
            trendingDao.insertAll(entities)
            freshness.markFetched(FreshnessKey.TRENDING, freshness.owner())
            WidgetRefresh.refresh(context, TrendingWidgetProvider::class.java)

            SyncOutcome.Done
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiError.RateLimited) {
            Log.w(TAG, "Rate limited, will retry. Wait: ${e.retryAfterSeconds}s")
            SyncOutcome.Retry
        } catch (e: ApiError.Deferred) {
            Log.i(TAG, "Deferred for ${e.retryAfterSeconds}s, will retry")
            SyncOutcome.Retry
        } catch (e: ApiError.SessionExpired) {
            Log.w(TAG, "Session expired, skipping")
            SyncOutcome.Failed
        } catch (e: ApiError.ServerError) {
            Log.e(TAG, "Server error ${e.statusCode}, will retry")
            SyncOutcome.Retry
        } catch (e: java.io.IOException) {
            Log.w(TAG, "Network error, will retry", e)
            SyncOutcome.Retry
        } catch (e: Exception) {
            Log.e(TAG, "Unexpected error", e)
            SyncOutcome.Failed
        }
    }
}
