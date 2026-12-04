package com.anisync.android

import android.app.Application
import android.content.ComponentCallbacks2
import android.os.Build
import android.os.Process
import android.util.Log
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.hilt.work.HiltWorkerFactory
import com.anisync.android.data.AppLocale
import com.anisync.android.data.AppSettings
import com.anisync.android.presentation.components.ExoPlayerCache
import androidx.work.Configuration
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import dagger.Lazy
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import kotlin.system.exitProcess
import kotlin.system.measureTimeMillis

@HiltAndroidApp
class AniSyncApplication : Application(), Configuration.Provider,
    SingletonImageLoader.Factory {

    @Inject
    lateinit var workerFactory: Lazy<HiltWorkerFactory>

    @Inject
    lateinit var imageLoader: Lazy<ImageLoader>

    @Inject
    lateinit var userOptionsSyncManager: Lazy<com.anisync.android.data.UserOptionsSyncManager>

    @Inject
    lateinit var appLockManager: com.anisync.android.data.security.AppLockManager

    @Inject
    lateinit var appIconManager: com.anisync.android.data.AppIconManager

    @Inject
    lateinit var updateManager: Lazy<com.anisync.android.data.update.UpdateManager>

    @Inject
    lateinit var appSettings: Lazy<AppSettings>

    @Inject
    lateinit var freshness: Lazy<com.anisync.android.data.freshness.FreshnessStore>

    @Inject
    lateinit var refreshPolicy: Lazy<com.anisync.android.data.RefreshPolicy>

    /**
     * Injected only so it exists before the first API call. It publishes itself as the resolver
     * that turns an ApiError into localised text for `safeApiCall`, which is a free function with
     * nowhere to inject a Context.
     */
    @Inject
    lateinit var apiErrorMessages: com.anisync.android.data.network.ApiErrorMessages

    @Volatile
    private var imageLoaderCreated = false

    private val deferredInitStarted = AtomicBoolean(false)

    private val applicationScope = CoroutineScope(
        SupervisorJob() + CoroutineExceptionHandler { _, throwable ->
            Log.e("AniSyncApp", "Unhandled coroutine exception", throwable)
        } + Dispatchers.Default
    )

    private val workMetrics by lazy {
        if (BuildConfig.DEBUG) com.anisync.android.worker.WorkMetricsLog.start(this, applicationScope) else null
    }

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory.get())
            .apply {
                workMetrics?.let {
                    setScheduleEventListener(it)
                    setExecutionEventListener(it)
                }
            }
            .build()

    override fun newImageLoader(context: PlatformContext): ImageLoader {
        imageLoaderCreated = true
        return imageLoader.get()
    }

    override fun onCreate() {
        super.onCreate()

        if (currentProcessName().endsWith(":crash")) return

        // Apply the saved light/dark choice to the resource configuration up front (before any window
        // is drawn) so the cold-start splash + window background follow the in-app theme, not only the
        // system setting. Read directly from prefs here — Hilt-injected AppSettings isn't needed this
        // early, and this keeps it off the critical path of building the graph. See issue #84.
        AppCompatDelegate.setDefaultNightMode(AppSettings.persistedNightMode(this))

        // Below Android 13 AppCompat keeps the app's language in memory only. Set here, before any
        // activity exists, the first activity is created in it. Set from the activity, it recreated
        // the activity on every cold start, so the phone's language showed first and the app
        // started twice.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            val locale = AppSettings.persistedLocale(this)
            if (locale != AppLocale.SYSTEM) {
                AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(locale.tag))
            }
        }

        installCrashHandler()

        // The first screen already asks "is this fresh" by the saved refresh mode. Android's Data
        // Saver is folded in once the policy starts, with the other deferred work.
        com.anisync.android.data.freshness.Lifetimes.use(AppSettings.persistedRefreshMode(this))

        // App lock: observe app-level background/foreground so the lock re-arms when AniSync is sent
        // to the background. Registered here (main thread, once) rather than per-activity.
        appLockManager.bindTo(androidx.lifecycle.ProcessLifecycleOwner.get().lifecycle)

        // A new launcher icon is applied once the app is backgrounded, never while it is on screen.
        appIconManager.bindTo(androidx.lifecycle.ProcessLifecycleOwner.get().lifecycle)

        val mainThreadTime = measureTimeMillis {
            com.anisync.android.worker.NotificationChannels.createChannels(this)
        }
        Log.d("PerfMetrics", "Main thread AppInit took $mainThreadTime ms")

        // Defer WorkManager scheduling, download cleanup, and options sync until MainActivity
        // reports fully drawn so they do not contend with frame 1 on big CPU cores. A short
        // fallback ensures non-UI cold wakes (widgets, notifications, workers) still run them.
        applicationScope.launch {
            delay(DEFERRED_INIT_FALLBACK_MS)
            runDeferredInit()
        }
    }

    /** Triggers non-critical startup work once the first screen is drawn (idempotent). */
    fun runDeferredInit() {
        if (!deferredInitStarted.compareAndSet(false, true)) return
        applicationScope.launch {
            refreshPolicy.get().start(applicationScope)

            val backgroundInitTime = measureTimeMillis {
                scheduleWorkersBackground()
            }
            Log.d("PerfMetrics", "Background Worker scheduling took $backgroundInitTime ms")

            // An update APK is only wanted between its download finishing and the install tap,
            // and the app is not restarted in between. Anything still here is dead weight.
            updateManager.get().cleanUpDownloads()

            // Keep AniList account options (adult-content, languages, score format, etc.) in sync
            // with the web so the app respects them. Built off the cold-start critical path.
            userOptionsSyncManager.get().start(applicationScope)
        }
    }

    private companion object {
        private const val DEFERRED_INIT_FALLBACK_MS = 2_000L
    }

    private fun currentProcessName(): String = try {
        java.io.File("/proc/self/cmdline").readText().trim('\u0000').trim()
    } catch (_: Throwable) {
        ""
    }

    private fun installCrashHandler() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            if (throwable is OutOfMemoryError) {
                Log.e("AniSyncCrash", "Out of memory — skipping crash report UI")
                previous?.uncaughtException(thread, throwable)
                Process.killProcess(Process.myPid())
                exitProcess(10)
                return@setDefaultUncaughtExceptionHandler
            }
            try {
                Log.e("AniSyncCrash", "Uncaught exception on ${thread.name}", throwable)
                val intent = CrashReportActivity.newIntent(this, throwable)
                startActivity(intent)
            } catch (t: Throwable) {
                Log.e("AniSyncCrash", "Failed to launch CrashReportActivity", t)
                previous?.uncaughtException(thread, throwable)
            } finally {
                Process.killProcess(Process.myPid())
                exitProcess(10)
            }
        }
    }

    private fun scheduleWorkersBackground() {
        val networkConstraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val workManager = WorkManager.getInstance(this@AniSyncApplication)

        // Schedule Airing Updates
        // Six hourly, not hourly. The query window is bucketed to the start of the day, so an
        // hourly run refetched three pages of near-identical data twenty four times over, and the
        // countdown users actually see is computed locally from each episode's airingAt. Episode
        // notifications do not read this table, they fetch their own.
        val airingRequest =
            PeriodicWorkRequestBuilder<com.anisync.android.worker.AiringScheduleWorker>(
                6, TimeUnit.HOURS
            )
                .setConstraints(networkConstraints)
                .build()

        workManager.enqueueUniquePeriodicWork(
            "AiringScheduleWorker",
            ExistingPeriodicWorkPolicy.KEEP,
            airingRequest
        )

        // A sync that came down inside its lifetime is not asked for again just because the process
        // started. The periodic request above keeps it current.
        val airingFresh = freshness.get().isFresh(
            com.anisync.android.data.freshness.FreshnessKey.AIRING_SCHEDULE,
            com.anisync.android.data.freshness.Lifetimes.AIRING_SCHEDULE,
        )
        if (!airingFresh) {
            com.anisync.android.worker.AiringScheduleWorker.enqueueImmediate(this@AniSyncApplication)
        }

        // Schedule Trending Worker
        val trendingRequest = PeriodicWorkRequestBuilder<com.anisync.android.worker.TrendingWorker>(
            12, TimeUnit.HOURS
        )
            .setConstraints(networkConstraints)
            .build()

        workManager.enqueueUniquePeriodicWork(
            "TrendingWorker",
            ExistingPeriodicWorkPolicy.KEEP,
            trendingRequest
        )

        // Schedule Widget Refresh
        com.anisync.android.worker.WidgetRefreshWorker.schedule(this@AniSyncApplication)

        // Schedule periodic update check (every 6 hours, requires network).
        // The worker itself checks whether auto-update is enabled, so the work
        // is always enqueued but becomes a no-op when the feature is off.
        val updateCheckRequest =
            PeriodicWorkRequestBuilder<com.anisync.android.worker.UpdateCheckWorker>(
                6, TimeUnit.HOURS
            )
                .setConstraints(networkConstraints)
                .build()

        workManager.enqueueUniquePeriodicWork(
            "UpdateCheckWorker",
            ExistingPeriodicWorkPolicy.KEEP,
            updateCheckRequest
        )

        // Nothing evicts the normalized cache on its own.
        com.anisync.android.worker.CacheMaintenanceWorker.schedule(this@AniSyncApplication)

        // Recaps are built on the 1st. A queued run is kept, the worker queues the one after it.
        com.anisync.android.worker.RecapWorker.schedule(this@AniSyncApplication, appSettings.get().recapTime.value)
    }

    /**
     * Hands memory back when the system asks for it. Nothing used to listen, so the two largest
     * in-memory holdings, decoded bitmaps and prepared players, survived every trim until the
     * process was killed outright.
     *
     * Bitmaps go first because they are pure cache and cost only a re-decode. Players are only
     * released once the app is off screen or the pressure is severe, since dropping them mid-scroll
     * would restart playback the user is watching.
     */
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)

        // Matched on the documented states rather than compared numerically, because the
        // constants are not ordered by severity: BACKGROUND is 40 while RUNNING_CRITICAL is 15.
        when (level) {
            ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW -> {
                if (imageLoaderCreated) imageLoader.get().memoryCache?.clear()
            }

            ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL,
            ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN,
            ComponentCallbacks2.TRIM_MEMORY_BACKGROUND,
            ComponentCallbacks2.TRIM_MEMORY_MODERATE,
            ComponentCallbacks2.TRIM_MEMORY_COMPLETE -> {
                if (imageLoaderCreated) imageLoader.get().memoryCache?.clear()
                ExoPlayerCache.releaseAllCaches()
            }
        }
    }
}
