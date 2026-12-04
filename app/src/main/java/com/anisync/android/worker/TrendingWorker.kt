package com.anisync.android.worker

import com.anisync.android.data.network.RequestPriority
import com.anisync.android.data.network.withRequestPriority
import android.content.Context
import android.util.Log
import androidx.hilt.work.HiltWorker
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.anisync.android.GetTrendingQuery
import com.anisync.android.data.AppSettings
import com.anisync.android.data.freshness.FreshnessKey
import com.anisync.android.data.freshness.FreshnessStore
import com.anisync.android.data.freshness.Lifetimes
import com.anisync.android.data.local.dao.TrendingDao
import com.anisync.android.data.local.entity.TrendingEntity
import com.anisync.android.data.util.ApiError
import com.anisync.android.domain.RefreshMode
import com.anisync.android.domain.seasonOfMonth
import com.anisync.android.widget.core.WidgetRefresh
import com.anisync.android.widget.core.WidgetUse
import com.anisync.android.widget.TrendingWidgetProvider
import com.apollographql.apollo.ApolloClient
import com.apollographql.apollo.api.Optional
import com.apollographql.cache.normalized.FetchPolicy
import com.apollographql.cache.normalized.doNotStore
import com.apollographql.cache.normalized.fetchPolicy
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.util.Calendar

@HiltWorker
class TrendingWorker @AssistedInject constructor(
    @Assisted val appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val apolloClient: ApolloClient,
    private val trendingDao: TrendingDao,
    private val appSettings: AppSettings,
    private val freshness: FreshnessStore,
) : CoroutineWorker(appContext, workerParams) {

    companion object {
        private const val INITIAL_WORK_NAME = "TrendingWorkerInitial"

        /** A sync now, for a widget just placed or the setting just switched on. KEEP, so a running one is not restarted. */
        fun enqueueImmediate(context: Context) {
            val request = OneTimeWorkRequestBuilder<TrendingWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context.applicationContext)
                .enqueueUniqueWork(INITIAL_WORK_NAME, ExistingWorkPolicy.KEEP, request)
        }

        fun cancelImmediate(context: Context) {
            WorkManager.getInstance(context.applicationContext).cancelUniqueWork(INITIAL_WORK_NAME)
        }
    }

    override suspend fun doWork(): Result {
        // Only the trending widget reads this list.
        if (!appSettings.widgetsUpdateInBackground.value || !WidgetUse.trending(appContext)) return Result.success()
        if (Lifetimes.current == RefreshMode.DataSaver &&
            freshness.isFresh(FreshnessKey.TRENDING, Lifetimes.TRENDING)
        ) {
            return Result.success()
        }
        // Every request this run makes yields to whatever the user is doing. When the
        // budget is short the gate refuses instead of waiting, and WorkManager reruns us.
        return withRequestPriority(RequestPriority.Background, source = "worker.trending") { syncTrending() }
    }

    private suspend fun syncTrending(): Result {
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
                // This worker's whole job is refreshing trending; the implicit
                // CacheFirst default made every run re-serve the first response.
                .fetchPolicy(FetchPolicy.NetworkOnly)
                .doNotStore(true)
                .execute()

            if (response.hasErrors()) {
                Log.e("TrendingWorker", "API Error: ${response.errors?.firstOrNull()?.message}")
                return Result.retry()
            }

            val mediaList = response.data?.Page?.media?.filterNotNull() ?: emptyList()
            
            val entities = mediaList.mapIndexedNotNull { index, media ->
                 val mId = media.id ?: return@mapIndexedNotNull null
                 
                 TrendingEntity(
                    id = mId,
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
            WidgetRefresh.refresh(appContext, TrendingWidgetProvider::class.java)

            Result.success()
        } catch (e: ApiError.RateLimited) {
            Log.w("TrendingWorker", "Rate limited, will retry. Wait: ${e.retryAfterSeconds}s")
            Result.retry()
        } catch (e: ApiError.Deferred) {
            Log.i("TrendingWorker", "Deferred for ${e.retryAfterSeconds}s, will retry")
            Result.retry()
        } catch (e: ApiError.SessionExpired) {
            Log.w("TrendingWorker", "Session expired, skipping")
            Result.failure()
        } catch (e: ApiError.ServerError) {
            Log.e("TrendingWorker", "Server error ${e.statusCode}, will retry")
            Result.retry()
        } catch (e: java.io.IOException) {
            Log.w("TrendingWorker", "Network error, will retry", e)
            Result.retry()
        } catch (e: Exception) {
            Log.e("TrendingWorker", "Unexpected error", e)
            Result.failure()
        }
    }
}
