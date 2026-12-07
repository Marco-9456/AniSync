package com.anisync.android.worker

import com.anisync.android.data.AuthRepository
import com.anisync.android.data.network.RequestPriority
import com.anisync.android.data.network.withRequestPriority
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.text.format.DateFormat
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import coil3.ImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.anisync.android.MainActivity
import com.anisync.android.R
import com.anisync.android.data.PlanningPremiereStore
import com.anisync.android.data.account.AccountStore
import com.anisync.android.data.local.dao.LibraryDao
import com.anisync.android.data.util.ApiError
import com.anisync.android.domain.ActivityLikeNotification
import com.anisync.android.domain.ActivityMentionNotification
import com.anisync.android.domain.ActivityMessageNotification
import com.anisync.android.domain.ActivityReplyLikeNotification
import com.anisync.android.domain.ActivityReplyNotification
import com.anisync.android.domain.ActivityReplySubscribedNotification
import com.anisync.android.domain.AiringNotification
import com.anisync.android.domain.AiringSchedule
import com.anisync.android.domain.CharacterSubmissionUpdateNotification
import com.anisync.android.domain.FollowRequestAcceptedNotification
import com.anisync.android.domain.FollowRequestNotification
import com.anisync.android.domain.FollowingNotification
import com.anisync.android.domain.MediaDataChangeNotification
import com.anisync.android.domain.MediaDeletionNotification
import com.anisync.android.domain.MediaMergeNotification
import com.anisync.android.domain.MediaSubmissionUpdateNotification
import com.anisync.android.domain.PremiereTier
import com.anisync.android.domain.RelatedMediaAdditionNotification
import com.anisync.android.domain.StaffSubmissionUpdateNotification
import com.anisync.android.domain.parser.RichTextPlainText
import com.anisync.android.domain.LibraryStatus
import com.anisync.android.domain.Notification
import com.anisync.android.domain.NotificationRepository
import com.anisync.android.domain.PlanningAlerts
import com.anisync.android.domain.PremiereSnapshot
import com.anisync.android.domain.PreferencesRepository
import com.anisync.android.domain.ThreadCommentLikeNotification
import com.anisync.android.domain.ThreadCommentMentionNotification
import com.anisync.android.domain.ThreadCommentReplyNotification
import com.anisync.android.domain.ThreadCommentSubscribedNotification
import com.anisync.android.domain.ThreadLikeNotification
import com.anisync.android.domain.User
import com.anisync.android.domain.ActivityKind
import com.anisync.android.type.MediaType
import com.anisync.android.util.getQuantityStringOrDefault
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import com.anisync.android.domain.Result as DomainResult

@HiltWorker
class NotificationWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val notificationRepository: NotificationRepository,
    private val preferencesRepository: PreferencesRepository,
    private val libraryDao: LibraryDao,
    private val imageLoader: ImageLoader,
    private val accountStore: AccountStore,
    private val notificationPreferences: com.anisync.android.data.NotificationPreferences,
    private val premiereStore: PlanningPremiereStore,
    private val scheduler: NotificationScheduler,
    private val authRepository: AuthRepository,
) : CoroutineWorker(appContext, workerParams) {

    /** Per-iteration account context threaded through the checks + notification builders. */
    private data class AcctCtx(
        val id: Int,
        val token: String,
        val name: String,
        val showLabel: Boolean,
    )

    companion object {
        /** Input of the one-time run a Planning timer starts, which checks those alerts and nothing else. */
        const val PLANNING_ONLY = "planning_only"

        /** A timer set for the second a premiere enters a tier fires a little after it, not just before. */
        private const val TIMER_SLACK_MS = 30_000L

        private const val TAG = "NotificationWorker"
        private const val MAX_NOTIFICATION_PAGES = 3
        private const val PAGE_SIZE = 20

        // Two-tier upcoming notification system
        private const val ADVANCE_NOTICE_HOURS = PlanningAlerts.ADVANCE_NOTICE_HOURS // "Episode 1 airs tomorrow at X"
        private const val IMMINENT_NOTICE_HOURS = PlanningAlerts.IMMINENT_NOTICE_HOURS // "Episode 1 airs in 2 hours"

        private const val GROUP_KEY_AIRING = "com.anisync.android.AIRING_GROUP"
        private const val GROUP_KEY_PLANNING = "com.anisync.android.PLANNING_GROUP"
        private const val GROUP_KEY_SOCIAL = "com.anisync.android.SOCIAL_GROUP"

        // Tray slot = (tag "acct_<accountId>_<category>", id stable per target). A newer event for
        // the same target replaces its stale tray entry instead of piling up next to it.
        private const val CATEGORY_AIRING = "airing"
        private const val CATEGORY_PLANNING = "planning"
        private const val CATEGORY_UPCOMING = "upcoming"
        private const val CATEGORY_SOCIAL_SUMMARY = "social"
        private const val CATEGORY_MEDIA = "media"
        private const val SUMMARY_ID = 0
    }

    /** The tray slot a social notification lands in; events sharing a slot collapse to one entry. */
    private data class SocialSlot(val category: String, val id: Int)

    override suspend fun doWork(): androidx.work.ListenableWorker.Result {
        if (inputData.getBoolean(PLANNING_ONLY, false)) {
            if (!scheduler.polling()) return androidx.work.ListenableWorker.Result.success()
            return withRequestPriority(RequestPriority.Background, source = "worker.planning") { planningOnly() }
        }
        // An install nobody opens polls less often, and stops after a month. The poll moves its own
        // schedule before it spends anything, so a paused one costs nothing.
        if (!scheduler.adjust()) return androidx.work.ListenableWorker.Result.success()
        // Every request this run makes yields to whatever the user is doing. When the
        // budget is short the gate refuses instead of waiting, and WorkManager reruns us.
        return withRequestPriority(RequestPriority.Background, source = "worker.notifications") { pollAccounts() }
    }

    /** The Planning alerts for the active account, which a timer asks for when the poll is too slow to be on time. */
    private suspend fun planningOnly(): androidx.work.ListenableWorker.Result {
        val accounts = accountStore.accounts.value.filterNot { it.isExpired }
        val active = accountStore.activeAccount.value?.takeUnless { it.isExpired }
            ?: return androidx.work.ListenableWorker.Result.success()
        val token = accountStore.tokenFor(active.id) ?: return androidx.work.ListenableWorker.Result.success()
        val ctx = AcctCtx(active.id, token, active.name, accounts.size > 1)
        return try {
            // Until the first poll has set its baselines every title would look new.
            if (preferencesRepository.hasNotificationsEverRun(ctx.id)) runPlanningAlerts(ctx)
            androidx.work.ListenableWorker.Result.success()
        } catch (e: Exception) {
            onAccountFailure(e, ctx) ?: androidx.work.ListenableWorker.Result.success()
        }
    }

    private suspend fun pollAccounts(): androidx.work.ListenableWorker.Result {
        // Poll every signed-in account that still has a (non-expired) token.
        val accounts = accountStore.accounts.value.filterNot { it.isExpired }
        if (accounts.isEmpty()) {
            Log.d(TAG, "No usable accounts — skipping notification check")
            return androidx.work.ListenableWorker.Result.success()
        }

        val activeId = accountStore.activeAccount.value?.id
        val showLabel = accounts.size > 1

        val watchingEnabled = notificationPreferences.watchingEnabled.value
        val anySocialEnabled = notificationPreferences.threadCommentReplyEnabled.value ||
            notificationPreferences.threadSubscribedEnabled.value ||
            notificationPreferences.threadCommentMentionEnabled.value ||
            notificationPreferences.threadLikeEnabled.value ||
            notificationPreferences.threadCommentLikeEnabled.value ||
            notificationPreferences.activityReplyEnabled.value ||
            notificationPreferences.activityMentionEnabled.value ||
            notificationPreferences.activityLikeEnabled.value ||
            notificationPreferences.activityMessageEnabled.value ||
            notificationPreferences.followsEnabled.value ||
            notificationPreferences.followRequestsEnabled.value
        val anyMediaEnabled = notificationPreferences.mediaUpdatesEnabled.value ||
            notificationPreferences.submissionUpdatesEnabled.value
        // Media and submission alerts share the social watermark, so they ride the same pass.
        val feedTypesEnabled = anySocialEnabled || anyMediaEnabled

        for (account in accounts) {
            val token = accountStore.tokenFor(account.id) ?: continue
            val ctx = AcctCtx(account.id, token, account.name, showLabel)
            val isActive = account.id == activeId
            try {
                if (!preferencesRepository.hasNotificationsEverRun(ctx.id)) {
                    // First time we see this account — establish baselines silently. Only mark the
                    // baseline done when it fully succeeded, otherwise a failed first fetch would
                    // flood the user with that account's entire history on the next run.
                    if (performBaselineSync(ctx, isActive)) {
                        preferencesRepository.markNotificationsHaveRun(ctx.id)
                        Log.d(TAG, "Baseline sync done for ${ctx.name}")
                    } else {
                        Log.w(TAG, "Baseline sync incomplete for ${ctx.name} — will retry next run")
                    }
                    continue
                }

                // AniList feed (airing + social) — both checks read the same feed, so fetch the
                // pages once per account and share the result.
                if (watchingEnabled || feedTypesEnabled) {
                    val airingWatermark = preferencesRepository.getLastNotifiedId(ctx.id)
                    val socialWatermark = preferencesRepository.getLastSocialNotifiedId(ctx.id)
                    val stopBelowId = minOf(
                        if (watchingEnabled) airingWatermark else Int.MAX_VALUE,
                        if (feedTypesEnabled) socialWatermark else Int.MAX_VALUE
                    )
                    val recent = fetchRecentNotifications(ctx, stopBelowId)

                    if (watchingEnabled) {
                        val planningMediaIds = if (isActive && notificationPreferences.planningEnabled.value) {
                            libraryDao.getByType(ctx.id, MediaType.ANIME)
                                .filter { it.status == LibraryStatus.PLANNING }
                                .map { it.mediaId }
                                .toSet()
                        } else {
                            emptySet()
                        }
                        notifyNewAiring(ctx, recent, airingWatermark, planningMediaIds)
                    }
                    if (feedTypesEnabled) {
                        notifyNewSocial(ctx, recent, socialWatermark)
                    }
                }

                // Planning / upcoming "Episode 1" alerts depend on the locally-cached library,
                // so they only run for the active account.
                if (isActive) runPlanningAlerts(ctx)
            } catch (e: Exception) {
                onAccountFailure(e, ctx)?.let { return it }
            }
        }

        return androidx.work.ListenableWorker.Result.success()
    }

    /**
     * What the worker does about [e] raised while checking [ctx]: a result to hand back now, or null
     * to carry on with the next account.
     */
    private suspend fun onAccountFailure(e: Exception, ctx: AcctCtx): androidx.work.ListenableWorker.Result? = when (e) {
        is ApiError.RateLimited -> {
            // Back off the whole worker. Per-account dedup makes the retry idempotent.
            Log.w(TAG, "Rate limited on ${ctx.name} (wait ${e.retryAfterSeconds}s), retrying worker")
            androidx.work.ListenableWorker.Result.retry()
        }

        is ApiError.Deferred -> {
            // The gate is holding the budget for the user. Nothing was sent, so hand the whole
            // run back to WorkManager instead of waiting it out on a wakelock.
            Log.i(TAG, "Deferred on ${ctx.name} (wait ${e.retryAfterSeconds}s), rescheduling")
            androidx.work.ListenableWorker.Result.retry()
        }

        is ApiError.TokenRejected -> {
            // Flag only this account, and only once AniList keeps refusing it. Keep polling the rest.
            val account = accountStore.accounts.value.firstOrNull { it.id == ctx.id }
            if (account != null && authRepository.refusedForGood(account)) {
                Log.w(TAG, "Token refused for ${ctx.name}, marking account expired")
                accountStore.markExpired(ctx.id)
            } else {
                Log.w(TAG, "Token refused for ${ctx.name} but not on a second look, keeping it")
            }
            null
        }

        // The network layer reported it as it failed, and the session check decides from there.
        is ApiError.SessionExpired -> null

        else -> {
            // One account failing must not abort the others.
            Log.e(TAG, "Notification check failed for ${ctx.name}", e)
            null
        }
    }

    /**
     * safeApiCall folds ApiErrors into Result.Error, so rate-limit/auth conditions never reach
     * doWork() as exceptions on their own — resurface the two it reacts to (retry / mark expired).
     */
    private fun DomainResult.Error.rethrowWorkerSignals() {
        when (val e = exception) {
            is ApiError.RateLimited,
            is ApiError.Deferred,
            is ApiError.TokenRejected,
            is ApiError.SessionExpired,
            -> throw e

            else -> Unit
        }
    }

    /**
     * On an account's first run, fetch current state and set baselines WITHOUT notifying, so the
     * user isn't spammed with that account's historical notifications. Planning/upcoming baseline
     * runs only for the active account (it uses the locally-cached library).
     *
     * @return true when every baseline fetch succeeded.
     */
    private suspend fun performBaselineSync(ctx: AcctCtx, isActive: Boolean): Boolean {
        var complete = true

        when (val repoResult = notificationRepository.getNotifications(1, ctx.token)) {
            is DomainResult.Success -> {
                val allNotifications = repoResult.data
                val latestAiringId = allNotifications
                    .filterIsInstance<AiringNotification>()
                    .maxOfOrNull { it.id } ?: 0
                if (latestAiringId > 0) preferencesRepository.setLastNotifiedId(ctx.id, latestAiringId)
                val latestSocialId = allNotifications
                    .filter { isSocialNotification(it) || isMediaNotification(it) }
                    .maxOfOrNull { it.id } ?: 0
                if (latestSocialId > 0) preferencesRepository.setLastSocialNotifiedId(ctx.id, latestSocialId)
            }
            is DomainResult.Error -> {
                repoResult.rethrowWorkerSignals()
                complete = false
            }
        }

        if (!isActive) return complete

        val planningEntries = libraryDao.getByType(ctx.id, MediaType.ANIME)
            .filter { it.status == LibraryStatus.PLANNING }
        val planningMediaIds = planningEntries.map { it.mediaId }

        when (val airedResult = notificationRepository.getFirstEpisodeAirings(planningMediaIds)) {
            is DomainResult.Success -> {
                for (airing in airedResult.data) {
                    preferencesRepository.markPlanningMediaAsNotified(ctx.id, airing.mediaId)
                }
            }
            is DomainResult.Error -> {
                airedResult.rethrowWorkerSignals()
                complete = false
            }
        }
        when (val upcomingResult = notificationRepository.getUpcomingFirstEpisodes(planningMediaIds, ADVANCE_NOTICE_HOURS)) {
            is DomainResult.Success -> {
                for (airing in upcomingResult.data) {
                    preferencesRepository.markUpcomingAiringNotified(ctx.id, airing.id)
                }
            }
            is DomainResult.Error -> {
                upcomingResult.rethrowWorkerSignals()
                complete = false
            }
        }
        return complete
    }

    /**
     * Pulls the newest notification pages once per account. Stops as soon as a page reaches ids
     * at/below [stopBelowId] (every consumer's watermark is covered), the feed runs short, or the
     * page cap is hit.
     */
    private suspend fun fetchRecentNotifications(ctx: AcctCtx, stopBelowId: Int): List<Notification> {
        val fetched = mutableListOf<Notification>()
        var page = 1
        while (page <= MAX_NOTIFICATION_PAGES) {
            when (val result = notificationRepository.getNotifications(page, ctx.token)) {
                is DomainResult.Success -> {
                    fetched += result.data
                    if (result.data.size < PAGE_SIZE || result.data.any { it.id <= stopBelowId }) {
                        return fetched
                    }
                }
                is DomainResult.Error -> {
                    result.rethrowWorkerSignals()
                    Log.e(TAG, "Failed to fetch notifications page $page for ${ctx.name}: ${result.message}", result.exception)
                    return fetched
                }
            }
            page++
        }
        return fetched
    }

    private suspend fun notifyNewAiring(
        ctx: AcctCtx,
        recent: List<Notification>,
        lastNotifiedId: Int,
        planningMediaIds: Set<Int>
    ) {
        val newAiring = recent
            .filterIsInstance<AiringNotification>()
            .filter { it.id > lastNotifiedId }
            // Skip Episode 1 for Planning items (handled by checkPlanningFirstEpisodes)
            .filterNot { it.episode == 1 && it.media?.id in planningMediaIds }
            .sortedBy { it.id }
        if (newAiring.isEmpty()) return

        // Apply the user-configured streaming delay (defer episodes not yet "due").
        val delaySeconds = notificationPreferences.streamingDelayMinutes.value * 60L
        val nowSeconds = System.currentTimeMillis() / 1000
        val cutoff = if (delaySeconds > 0L) {
            newAiring.firstOrNull { (nowSeconds - it.createdAt) < delaySeconds }?.id
                ?: Int.MAX_VALUE
        } else {
            Int.MAX_VALUE
        }
        val toEmit = newAiring.filter { it.id < cutoff }
        if (toEmit.isEmpty()) return

        for (notification in toEmit) {
            showAiringNotification(notification, ctx)
        }
        if (toEmit.size >= 3) {
            showSummaryNotification(toEmit, ctx)
        }
        preferencesRepository.setLastNotifiedId(ctx.id, toEmit.maxOf { it.id })
    }

    /**
     * Surface new social/forum notifications (thread replies, mentions, likes, subscriptions,
     * messages, follows). Each type is gated behind its own preference toggle; the watermark still
     * advances past disabled types so re-enabling them doesn't replay history. Events aimed at the
     * same target collapse into one tray entry per [SocialSlot].
     */
    private suspend fun notifyNewSocial(ctx: AcctCtx, recent: List<Notification>, lastSocialId: Int) {
        val newSocial = recent
            .filter { it.id > lastSocialId && (isSocialNotification(it) || isMediaNotification(it)) }
            .sortedBy { it.id }
        if (newSocial.isEmpty()) return

        val (media, social) = newSocial.filter { isTypeEnabled(it) }.partition(::isMediaNotification)
        val bySlot = social.groupBy { socialSlot(it) }
        for ((slot, members) in bySlot) {
            if (slot != null) showSocialNotification(slot, members, ctx)
        }
        if (bySlot.isNotEmpty()) maybePostSocialSummary(ctx)

        if (media.isNotEmpty()) {
            val since = notificationPreferences.mediaAlertsSince(System.currentTimeMillis() / 1000L)
            media.filter { it.createdAt >= since }.forEach { showMediaNotification(it, ctx) }
        }

        preferencesRepository.setLastSocialNotifiedId(ctx.id, newSocial.maxOf { it.id })
    }

    /** Titles on the viewer's lists changing on AniList, and the verdicts on their submissions. */
    private fun isMediaNotification(notification: Notification): Boolean =
        notification is RelatedMediaAdditionNotification ||
            notification is MediaDataChangeNotification ||
            notification is MediaMergeNotification ||
            notification is MediaDeletionNotification ||
            notification is MediaSubmissionUpdateNotification ||
            notification is StaffSubmissionUpdateNotification ||
            notification is CharacterSubmissionUpdateNotification

    private suspend fun showMediaNotification(notification: Notification, ctx: AcctCtx) {
        val alert = mediaAlert(notification) ?: return
        val builder = NotificationCompat.Builder(applicationContext, alert.channelId)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(alert.title)
            .setAutoCancel(true)
            .setWhen(notification.createdAt.toLong() * 1000L)
            .setShowWhen(true)
            .setContentIntent(deepLinkIntent(alert.deepLink, ctx, notification.id))
        if (alert.text.isNotBlank()) {
            builder.setContentText(alert.text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(alert.text))
        }
        alert.imageUrl?.let { loadImage(it) }?.let(builder::setLargeIcon)
        post(ctx, CATEGORY_MEDIA, notification.id, builder)
    }

    private data class MediaAlert(
        val title: String,
        val text: String,
        val channelId: String,
        val deepLink: String,
        val imageUrl: String?
    )

    /** Worded like the inbox card for the same notification, so the two read alike. */
    private fun mediaAlert(notification: Notification): MediaAlert? = when (notification) {
        is RelatedMediaAdditionNotification -> MediaAlert(
            title = notification.media?.title ?: string(R.string.notifications_item_media_added_fallback),
            text = notification.context.trim()
                .ifEmpty { string(R.string.notifications_item_media_added_context) },
            channelId = NotificationChannels.MEDIA_UPDATES_CHANNEL_ID,
            deepLink = "anisync://details/${notification.mediaId}",
            imageUrl = notification.media?.coverUrl
        )
        is MediaDataChangeNotification -> MediaAlert(
            title = notification.media?.title ?: string(R.string.notifications_item_media_changed_fallback),
            text = withNote(
                notification.context.trim()
                    .ifBlank { string(R.string.notifications_item_media_changed_context) },
                notification.reason
            ),
            channelId = NotificationChannels.MEDIA_UPDATES_CHANNEL_ID,
            deepLink = "anisync://details/${notification.mediaId}",
            imageUrl = notification.media?.coverUrl
        )
        is MediaMergeNotification -> MediaAlert(
            title = string(
                R.string.notifications_item_media_merged,
                notification.deletedMediaTitles.joinToString(", ")
                    .ifBlank { string(R.string.notifications_item_media_merged_fallback) },
                notification.media?.title ?: string(R.string.notifications_item_media_merged_target)
            ),
            text = withNote("", notification.reason),
            channelId = NotificationChannels.MEDIA_UPDATES_CHANNEL_ID,
            deepLink = "anisync://details/${notification.mediaId}",
            imageUrl = notification.media?.coverUrl
        )
        is MediaDeletionNotification -> MediaAlert(
            title = string(R.string.notifications_item_media_deleted, notification.deletedMediaTitle),
            text = withNote("", notification.reason),
            channelId = NotificationChannels.MEDIA_UPDATES_CHANNEL_ID,
            deepLink = "anisync://notifications",
            imageUrl = null
        )
        is MediaSubmissionUpdateNotification -> submissionAlert(
            subject = notification.media?.title ?: notification.submittedTitle,
            status = notification.status,
            notes = notification.notes,
            imageUrl = notification.media?.coverUrl,
            deepLink = notification.media?.id?.let { "anisync://details/$it" }
        )
        is StaffSubmissionUpdateNotification -> submissionAlert(
            subject = notification.staffName,
            status = notification.status,
            notes = notification.notes,
            imageUrl = notification.staffImageUrl,
            deepLink = notification.staffId?.let { "https://anilist.co/staff/$it" }
        )
        is CharacterSubmissionUpdateNotification -> submissionAlert(
            subject = notification.characterName,
            status = notification.status,
            notes = notification.notes,
            imageUrl = notification.characterImageUrl,
            deepLink = notification.characterId?.let { "https://anilist.co/character/$it" }
        )
        else -> null
    }

    private fun submissionAlert(
        subject: String?,
        status: String,
        notes: String,
        imageUrl: String?,
        deepLink: String?
    ) = MediaAlert(
        title = subject?.takeIf { it.isNotBlank() } ?: string(R.string.notifications_item_submission_fallback),
        text = withNote(
            status.takeIf { it.isNotBlank() }
                ?.let { string(R.string.notifications_item_submission_status, it.lowercase()) }
                .orEmpty(),
            notes
        ),
        channelId = NotificationChannels.SUBMISSIONS_CHANNEL_ID,
        deepLink = deepLink ?: "anisync://notifications",
        imageUrl = imageUrl
    )

    /** [line] with a moderator's note under it, flattened from AniList's markup. */
    private fun withNote(line: String, note: String): String {
        val plainNote = RichTextPlainText.excerpt(note)
        return listOf(line, plainNote).filter { it.isNotBlank() }.joinToString("\n")
    }

    private fun isSocialNotification(notification: Notification): Boolean {
        return notification is ThreadCommentReplyNotification ||
            notification is ThreadCommentSubscribedNotification ||
            notification is ThreadCommentMentionNotification ||
            notification is ThreadLikeNotification ||
            notification is ThreadCommentLikeNotification ||
            notification is ActivityReplyNotification ||
            notification is ActivityReplySubscribedNotification ||
            notification is ActivityMentionNotification ||
            notification is ActivityLikeNotification ||
            notification is ActivityReplyLikeNotification ||
            notification is ActivityMessageNotification ||
            notification is FollowingNotification ||
            notification is FollowRequestNotification ||
            notification is FollowRequestAcceptedNotification
    }

    private fun isTypeEnabled(notification: Notification): Boolean = when (notification) {
        is ThreadCommentReplyNotification -> notificationPreferences.threadCommentReplyEnabled.value
        is ThreadCommentSubscribedNotification -> notificationPreferences.threadSubscribedEnabled.value
        is ThreadCommentMentionNotification -> notificationPreferences.threadCommentMentionEnabled.value
        is ThreadLikeNotification -> notificationPreferences.threadLikeEnabled.value
        is ThreadCommentLikeNotification -> notificationPreferences.threadCommentLikeEnabled.value
        is ActivityReplyNotification,
        is ActivityReplySubscribedNotification -> notificationPreferences.activityReplyEnabled.value
        is ActivityMentionNotification -> notificationPreferences.activityMentionEnabled.value
        is ActivityLikeNotification,
        is ActivityReplyLikeNotification -> notificationPreferences.activityLikeEnabled.value
        is ActivityMessageNotification -> notificationPreferences.activityMessageEnabled.value
        is FollowingNotification -> notificationPreferences.followsEnabled.value
        is FollowRequestNotification,
        is FollowRequestAcceptedNotification -> notificationPreferences.followRequestsEnabled.value
        is RelatedMediaAdditionNotification,
        is MediaDataChangeNotification,
        is MediaMergeNotification,
        is MediaDeletionNotification -> notificationPreferences.mediaUpdatesEnabled.value
        is MediaSubmissionUpdateNotification,
        is StaffSubmissionUpdateNotification,
        is CharacterSubmissionUpdateNotification -> notificationPreferences.submissionUpdatesEnabled.value
        else -> false
    }

    private fun socialSlot(notification: Notification): SocialSlot? = when (notification) {
        is ThreadCommentReplyNotification -> SocialSlot("thread_reply", notification.threadId)
        is ThreadCommentSubscribedNotification -> SocialSlot("thread_sub", notification.threadId)
        is ThreadCommentMentionNotification -> SocialSlot("thread_mention", notification.threadId)
        is ThreadLikeNotification -> SocialSlot("thread_like", notification.threadId)
        is ThreadCommentLikeNotification -> SocialSlot("comment_like", notification.commentId ?: notification.threadId)
        is ActivityReplyNotification -> SocialSlot("act_reply", notification.activityId ?: notification.id)
        is ActivityReplySubscribedNotification -> SocialSlot("act_reply", notification.activityId ?: notification.id)
        is ActivityMentionNotification -> SocialSlot("act_mention", notification.activityId ?: notification.id)
        is ActivityLikeNotification -> SocialSlot("act_like", notification.activityId ?: notification.id)
        is ActivityReplyLikeNotification -> SocialSlot("reply_like", notification.activityId ?: notification.id)
        is ActivityMessageNotification -> SocialSlot("message", notification.user?.id ?: notification.id)
        is FollowingNotification -> SocialSlot("follow", notification.user?.id ?: notification.id)
        is FollowRequestNotification -> SocialSlot("follow_request", notification.user?.id ?: notification.id)
        is FollowRequestAcceptedNotification -> SocialSlot("follow_accepted", notification.user?.id ?: notification.id)
        else -> null
    }

    private fun socialActor(notification: Notification): User? = when (notification) {
        is ThreadCommentReplyNotification -> notification.user
        is ThreadCommentSubscribedNotification -> notification.user
        is ThreadCommentMentionNotification -> notification.user
        is ThreadLikeNotification -> notification.user
        is ThreadCommentLikeNotification -> notification.user
        is ActivityReplyNotification -> notification.user
        is ActivityReplySubscribedNotification -> notification.user
        is ActivityMentionNotification -> notification.user
        is ActivityLikeNotification -> notification.user
        is ActivityReplyLikeNotification -> notification.user
        is ActivityMessageNotification -> notification.user
        is FollowingNotification -> notification.user
        is FollowRequestNotification -> notification.user
        is FollowRequestAcceptedNotification -> notification.user
        else -> null
    }

    /** "Hameru", "Hameru and Bob", "Hameru and 2 others" — newest actor first. */
    private fun actorsLabel(actors: List<User>): String = when (actors.size) {
        0 -> string(R.string.notification_actor_someone)
        1 -> actors[0].name
        2 -> string(R.string.notification_actors_two, actors[0].name, actors[1].name)
        else -> quantityString(
            R.plurals.notification_actors_others,
            actors.size - 1,
            actors[0].name,
            actors.size - 1
        )
    }

    private fun string(resId: Int, vararg args: Any): String =
        applicationContext.getString(resId, *args)

    private fun quantityString(resId: Int, quantity: Int, vararg args: Any): String =
        applicationContext.resources.getQuantityStringOrDefault(applicationContext, resId, quantity, *args)

    /**
     * One forum line, picking the counted or single form and dropping to the untitled variant
     * when AniList serves no thread title.
     */
    private fun threadLine(
        threadTitle: String,
        count: Int,
        single: Int,
        singleUntitled: Int,
        counted: Int,
        countedUntitled: Int
    ): String {
        val titled = threadTitle.isNotBlank()
        return when {
            count > 1 && titled -> quantityString(counted, count, count, threadTitle)
            count > 1 -> quantityString(countedUntitled, count, count)
            titled -> string(single, threadTitle)
            else -> string(singleUntitled)
        }
    }

    /** The activity subtype as a noun, so a line reads "Liked your status update". */
    private fun kindNoun(kind: ActivityKind?, indefinite: Boolean = false): String = string(
        when (kind) {
            ActivityKind.TEXT ->
                if (indefinite) R.string.notification_kind_status_indefinite
                else R.string.notification_kind_status
            ActivityKind.ANIME_LIST ->
                if (indefinite) R.string.notification_kind_anime_list_indefinite
                else R.string.notification_kind_anime_list
            ActivityKind.MANGA_LIST ->
                if (indefinite) R.string.notification_kind_manga_list_indefinite
                else R.string.notification_kind_manga_list
            ActivityKind.MESSAGE ->
                if (indefinite) R.string.notification_kind_message_indefinite
                else R.string.notification_kind_message
            ActivityKind.UNKNOWN, null ->
                if (indefinite) R.string.notification_kind_post_indefinite
                else R.string.notification_kind_post
        }
    )

    /**
     * Display one tray entry for all [members] that landed in the same [slot]. Copy follows the
     * messaging convention: title = who, text = what they did; multiple events for the same target
     * combine actors and switch to a counted phrase.
     */
    private suspend fun showSocialNotification(slot: SocialSlot, members: List<Notification>, ctx: AcctCtx) {
        val rep = members.last()
        val count = members.size
        val actors = members.asReversed().mapNotNull(::socialActor).distinctBy { it.id }

        val data = when (rep) {
            is ThreadCommentReplyNotification -> SocialNotificationData(
                content = threadLine(
                    rep.threadTitle,
                    count,
                    R.string.notification_thread_reply,
                    R.string.notification_thread_reply_untitled,
                    R.plurals.notification_thread_replies,
                    R.plurals.notification_thread_replies_untitled
                ),
                channelId = NotificationChannels.THREAD_COMMENT_REPLY_CHANNEL_ID,
                threadId = rep.threadId,
                commentId = rep.commentId
            )
            is ThreadCommentSubscribedNotification -> SocialNotificationData(
                content = threadLine(
                    rep.threadTitle,
                    count,
                    R.string.notification_thread_comment,
                    R.string.notification_thread_comment_untitled,
                    R.plurals.notification_thread_comments,
                    R.plurals.notification_thread_comments_untitled
                ),
                channelId = NotificationChannels.THREAD_SUBSCRIBED_CHANNEL_ID,
                threadId = rep.threadId,
                commentId = rep.commentId
            )
            is ThreadCommentMentionNotification -> SocialNotificationData(
                content = if (rep.threadTitle.isNotBlank()) {
                    string(R.string.notification_thread_mention, rep.threadTitle)
                } else {
                    string(R.string.notification_thread_mention_untitled)
                },
                channelId = NotificationChannels.THREAD_COMMENT_MENTION_CHANNEL_ID,
                threadId = rep.threadId,
                commentId = rep.commentId
            )
            is ThreadLikeNotification -> SocialNotificationData(
                content = if (rep.threadTitle.isNotBlank()) {
                    string(R.string.notification_liked_thread, rep.threadTitle)
                } else {
                    string(R.string.notification_liked_thread_untitled)
                },
                channelId = NotificationChannels.THREAD_LIKE_CHANNEL_ID,
                threadId = rep.threadId
            )
            is ThreadCommentLikeNotification -> SocialNotificationData(
                content = if (rep.threadTitle.isNotBlank()) {
                    string(R.string.notification_liked_comment, rep.threadTitle)
                } else {
                    string(R.string.notification_liked_comment_untitled)
                },
                channelId = NotificationChannels.THREAD_COMMENT_LIKE_CHANNEL_ID,
                threadId = rep.threadId,
                commentId = rep.commentId
            )
            is ActivityReplyNotification -> SocialNotificationData(
                content = if (count > 1) {
                    quantityString(
                        R.plurals.notification_activity_replies,
                        count,
                        count,
                        kindNoun(rep.activity?.kind)
                    )
                } else {
                    string(R.string.notification_activity_reply, kindNoun(rep.activity?.kind))
                },
                channelId = NotificationChannels.ACTIVITY_REPLY_CHANNEL_ID,
                activityId = rep.activityId
            )
            is ActivityReplySubscribedNotification -> SocialNotificationData(
                content = if (count > 1) {
                    quantityString(R.plurals.notification_activity_replies_subscribed, count, count)
                } else {
                    string(R.string.notification_activity_reply_subscribed)
                },
                channelId = NotificationChannels.ACTIVITY_REPLY_CHANNEL_ID,
                activityId = rep.activityId
            )
            is ActivityMentionNotification -> SocialNotificationData(
                content = string(
                    R.string.notification_activity_mention,
                    kindNoun(rep.activity?.kind, indefinite = true)
                ),
                channelId = NotificationChannels.ACTIVITY_MENTION_CHANNEL_ID,
                activityId = rep.activityId
            )
            is ActivityLikeNotification -> SocialNotificationData(
                content = string(R.string.notification_activity_like, kindNoun(rep.activity?.kind)),
                channelId = NotificationChannels.ACTIVITY_LIKE_CHANNEL_ID,
                activityId = rep.activityId
            )
            is ActivityReplyLikeNotification -> SocialNotificationData(
                content = string(R.string.notification_activity_reply_like),
                channelId = NotificationChannels.ACTIVITY_LIKE_CHANNEL_ID,
                activityId = rep.activityId
            )
            is ActivityMessageNotification -> SocialNotificationData(
                content = if (count > 1) {
                    quantityString(R.plurals.notification_activity_messages, count, count)
                } else {
                    string(R.string.notification_activity_message)
                },
                channelId = NotificationChannels.ACTIVITY_MESSAGE_CHANNEL_ID,
                activityId = rep.activityId
            )
            is FollowingNotification -> SocialNotificationData(
                content = string(R.string.notification_following),
                channelId = NotificationChannels.FOLLOW_CHANNEL_ID,
                userName = rep.user?.name
            )
            // The answer is given from the inbox, so the tap goes there rather than to the profile.
            is FollowRequestNotification -> SocialNotificationData(
                content = string(R.string.notification_follow_request),
                channelId = NotificationChannels.FOLLOW_CHANNEL_ID
            )
            is FollowRequestAcceptedNotification -> SocialNotificationData(
                content = string(R.string.notification_follow_request_accepted),
                channelId = NotificationChannels.FOLLOW_CHANNEL_ID,
                userName = rep.user?.name
            )
            else -> return
        }

        val deepLinkUri = when {
            data.activityId != null -> "anisync://activity/${data.activityId}"
            data.commentId != null -> "anisync://forum/thread/${data.threadId}?commentId=${data.commentId}"
            data.threadId != null -> "anisync://forum/thread/${data.threadId}"
            data.userName != null -> "anisync://user/${Uri.encode(data.userName)}"
            else -> "anisync://notifications"
        }

        val largeIcon: Bitmap? = actors.firstOrNull()?.avatarUrl?.let { loadImage(it) }

        val builder = NotificationCompat.Builder(applicationContext, data.channelId)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(actorsLabel(actors))
            .setContentText(data.content)
            .setAutoCancel(true)
            .setWhen(rep.createdAt.toLong() * 1000L)
            .setShowWhen(true)
            .setGroup(groupKey(GROUP_KEY_SOCIAL, ctx))
            .setContentIntent(deepLinkIntent(deepLinkUri, ctx, slot.id))

        if (largeIcon != null) builder.setLargeIcon(largeIcon)

        post(ctx, slot.category, slot.id, builder)
    }

    private data class SocialNotificationData(
        val content: String,
        val channelId: String,
        val threadId: Int? = null,
        val commentId: Int? = null,
        val activityId: Int? = null,
        val userName: String? = null
    )

    /**
     * Group summary so social notifications bundle in the tray. Only needed once two or more are
     * actually showing; the system expands/collapses the stack and drops the summary with the
     * last child.
     */
    private fun maybePostSocialSummary(ctx: AcctCtx) {
        val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val group = groupKey(GROUP_KEY_SOCIAL, ctx)
        val children = nm.activeNotifications.filter { sbn ->
            sbn.notification.group == group &&
                (sbn.notification.flags and android.app.Notification.FLAG_GROUP_SUMMARY) == 0
        }
        if (children.size < 2) return

        // Take the most prominent channel among the children, so a stack of muted likes stays in
        // the silent section and a channel the user turned off can't hide the summary.
        val channelId = children
            .map { it.notification.channelId }
            .distinct()
            .maxBy { nm.getNotificationChannel(it)?.importance ?: NotificationManager.IMPORTANCE_NONE }

        val builder = NotificationCompat.Builder(applicationContext, channelId)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(string(R.string.notification_social_summary_title))
            .setContentText(
                quantityString(
                    R.plurals.notification_social_summary_count,
                    children.size,
                    children.size
                )
            )
            .setGroup(group)
            .setGroupSummary(true)
            // Each child already alerted on its own channel, so a muted type stays silent in a stack.
            .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
            .setAutoCancel(true)
            .setContentIntent(deepLinkIntent("anisync://notifications", ctx, SUMMARY_ID))

        post(ctx, CATEGORY_SOCIAL_SUMMARY, SUMMARY_ID, builder)
    }

    /**
     * Runs the two Planning checks only when the stored premieres say one can be due. The list is
     * read from AniList every few hours and when a title joins Planning, so a poll with nothing
     * due costs no request. A check that does run asks AniList again before it alerts, so a
     * premiere that moved since the last look cannot produce a wrong alert.
     */
    private suspend fun runPlanningAlerts(ctx: AcctCtx) {
        val planningEnabled = notificationPreferences.planningEnabled.value
        val upcomingEnabled = notificationPreferences.upcomingEnabled.value
        if (!planningEnabled && !upcomingEnabled) {
            scheduler.cancelPlanningTimer()
            return
        }

        val planningIds = libraryDao.getByType(ctx.id, MediaType.ANIME)
            .filter { it.status == LibraryStatus.PLANNING }
            .map { it.mediaId }
            .toSet()
        if (planningIds.isEmpty()) {
            scheduler.cancelPlanningTimer()
            return
        }

        val nowMs = System.currentTimeMillis()
        var snapshot = premiereStore.read(ctx.id)
        if (PlanningAlerts.needsRefresh(snapshot, planningIds, nowMs)) {
            snapshot = refreshPremieres(ctx, planningIds, nowMs) ?: snapshot
        }
        val candidates = PlanningAlerts.candidates(snapshot?.premieres.orEmpty(), planningIds, nowMs / 1000)
        if (candidates.isNotEmpty()) {
            val sentMarkers = PlanningAlerts.upcomingMarkers(candidates)
                .filter { preferencesRepository.hasNotifiedWithKey(ctx.id, it) }
                .toSet()
            val due = PlanningAlerts.due(
                candidates,
                planningEnabled,
                upcomingEnabled,
                preferencesRepository.getNotifiedPlanningMediaIds(ctx.id),
                sentMarkers,
            )
            // The "has started" check must run first: it consumes the upcoming-notified markers that
            // checkUpcomingPlanningEpisodes prunes once an episode leaves the upcoming window.
            if (due.aired) checkPlanningFirstEpisodes(ctx)
            if (due.upcoming) checkUpcomingPlanningEpisodes(ctx)
        }
        armPlanningTimer(ctx, planningIds, snapshot, planningEnabled, upcomingEnabled)
    }

    /**
     * A poll every 30 minutes or slower can miss the window of an alert, an imminent notice is
     * worth nothing once the episode has aired. So the next second a premiere enters a tier gets
     * a timer of its own. At the fastest poll the poll is the timer.
     */
    private suspend fun armPlanningTimer(
        ctx: AcctCtx,
        planningIds: Set<Int>,
        snapshot: PremiereSnapshot?,
        planningEnabled: Boolean,
        upcomingEnabled: Boolean,
    ) {
        if (!scheduler.pollIsSlow()) {
            scheduler.cancelPlanningTimer()
            return
        }
        val premieres = snapshot?.premieres.orEmpty().filter { it.mediaId in planningIds }
        val sentMarkers = premieres
            .flatMap {
                listOf(
                    PlanningAlerts.markerKey(PremiereTier.Advance, it.airingId),
                    PlanningAlerts.markerKey(PremiereTier.Imminent, it.airingId),
                )
            }
            .filter { preferencesRepository.hasNotifiedWithKey(ctx.id, it) }
            .toSet()
        val nowMs = System.currentTimeMillis()
        val at = PlanningAlerts.nextAlertAt(
            premieres,
            nowMs / 1000,
            planningEnabled,
            upcomingEnabled,
            preferencesRepository.getNotifiedPlanningMediaIds(ctx.id),
            sentMarkers,
        )
        if (at == null) scheduler.cancelPlanningTimer() else scheduler.armPlanningTimer(at * 1000 + TIMER_SLACK_MS - nowMs)
    }

    /** One request for every Planning title's first episode, stored for the polls that follow. */
    private suspend fun refreshPremieres(ctx: AcctCtx, planningIds: Set<Int>, nowMs: Long): PremiereSnapshot? =
        when (val result = notificationRepository.getPlanningPremieres(planningIds.toList(), PlanningAlerts.window(nowMs / 1000))) {
            is DomainResult.Success -> PremiereSnapshot(nowMs, planningIds, result.data)
                .also { premiereStore.write(ctx.id, it) }

            is DomainResult.Error -> {
                result.rethrowWorkerSignals()
                Log.e(TAG, "Failed to read the Planning premieres: ${result.message}", result.exception)
                null
            }
        }

    /**
     * Check for upcoming Episode 1 airings for Planning list items (active account only).
     * Two-tier: 12h advance, then 2h imminent.
     */
    private suspend fun checkUpcomingPlanningEpisodes(ctx: AcctCtx) {
        val planningEntries = libraryDao.getByType(ctx.id, MediaType.ANIME)
            .filter { it.status == LibraryStatus.PLANNING }
        if (planningEntries.isEmpty()) return

        val mediaIds = planningEntries.map { it.mediaId }
        val currentTimeSeconds = System.currentTimeMillis() / 1000

        when (val result = notificationRepository.getUpcomingFirstEpisodes(mediaIds, ADVANCE_NOTICE_HOURS)) {
            is DomainResult.Success -> {
                val upcomingAirings = result.data
                val currentAiringIds = upcomingAirings.map { it.id }.toSet()
                preferencesRepository.cleanupOldUpcomingAirings(ctx.id, currentAiringIds)

                for (airing in upcomingAirings) {
                    val hoursUntil = ((airing.airingAt - currentTimeSeconds) / 3600).toInt()
                    when {
                        hoursUntil <= IMMINENT_NOTICE_HOURS -> {
                            val imminentKey = "imminent_${airing.id}"
                            if (!preferencesRepository.hasNotifiedWithKey(ctx.id, imminentKey)) {
                                showImminentEpisodeNotification(airing, hoursUntil, ctx)
                                preferencesRepository.markNotifiedWithKey(ctx.id, imminentKey)
                                preferencesRepository.markUpcomingAiringNotified(ctx.id, airing.id)
                            }
                        }
                        hoursUntil <= ADVANCE_NOTICE_HOURS -> {
                            val advanceKey = "advance_${airing.id}"
                            if (!preferencesRepository.hasNotifiedWithKey(ctx.id, advanceKey)) {
                                showAdvanceEpisodeNotification(airing, ctx)
                                preferencesRepository.markNotifiedWithKey(ctx.id, advanceKey)
                                preferencesRepository.markUpcomingAiringNotified(ctx.id, airing.id)
                            }
                        }
                    }
                }
            }
            is DomainResult.Error -> {
                result.rethrowWorkerSignals()
                Log.e(TAG, "Failed to fetch upcoming episodes: ${result.message}", result.exception)
            }
        }
    }

    /**
     * Check for already-aired Episode 1 for Planning list items (active account only).
     */
    private suspend fun checkPlanningFirstEpisodes(ctx: AcctCtx) {
        val planningEntries = libraryDao.getByType(ctx.id, MediaType.ANIME)
            .filter { it.status == LibraryStatus.PLANNING }
        if (planningEntries.isEmpty()) return

        val mediaIds = planningEntries.map { it.mediaId }
        val notifiedIds = preferencesRepository.getNotifiedPlanningMediaIds(ctx.id)
        val unnotifiedIds = mediaIds.filter { it !in notifiedIds }
        if (unnotifiedIds.isEmpty()) return

        val upcomingNotifiedAiringIds = preferencesRepository.getNotifiedUpcomingAiringIds(ctx.id)

        when (val result = notificationRepository.getFirstEpisodeAirings(unnotifiedIds)) {
            is DomainResult.Success -> {
                for (airing in result.data) {
                    if (airing.id in upcomingNotifiedAiringIds) {
                        // Already told the user this premiere was coming — don't repeat it.
                        preferencesRepository.markPlanningMediaAsNotified(ctx.id, airing.mediaId)
                        continue
                    }
                    showPlanningFirstEpisodeNotification(airing, ctx)
                    preferencesRepository.markPlanningMediaAsNotified(ctx.id, airing.mediaId)
                }
            }
            is DomainResult.Error -> {
                result.rethrowWorkerSignals()
                Log.e(TAG, "Failed to fetch planning first episodes: ${result.message}", result.exception)
            }
        }
    }

    private suspend fun showAiringNotification(notification: AiringNotification, ctx: AcctCtx) {
        val notificationId = notification.id
        val media = notification.media
        val title = media?.title ?: string(R.string.notification_episode_title_fallback)
        val content = string(R.string.notification_episode_aired, notification.episode)

        val largeIcon: Bitmap? = media?.coverUrl?.let { loadImage(it) }

        val builder = NotificationCompat.Builder(applicationContext, NotificationChannels.AIRING_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(content)
            .setAutoCancel(true)
            // Stamp with the airing moment (AniList createdAt) so it's consistent across devices
            // regardless of when each device's worker polled.
            .setWhen(notification.createdAt.toLong() * 1000L)
            .setShowWhen(true)
            .setGroup(groupKey(GROUP_KEY_AIRING, ctx))
            // Body tap opens the in-app inbox so the user lands on the row that fired it.
            .setContentIntent(deepLinkIntent("anisync://notifications", ctx, notificationId))

        if (largeIcon != null) builder.setLargeIcon(largeIcon)

        post(ctx, CATEGORY_AIRING, notificationId, builder)
    }

    private suspend fun showAdvanceEpisodeNotification(airing: AiringSchedule, ctx: AcctCtx) {
        // Same slot as the imminent tier: "starting soon" replaces "airs tomorrow" in the tray.
        val notificationId = airing.id
        val title = airing.mediaTitle

        val airingDate = java.util.Date(airing.airingAt * 1000)
        val timeFormat = DateFormat.getTimeFormat(applicationContext)
        val formattedTime = timeFormat.format(airingDate)

        val calendar = java.util.Calendar.getInstance()
        val currentDay = calendar.get(java.util.Calendar.DAY_OF_YEAR)
        calendar.time = airingDate
        val airingDay = calendar.get(java.util.Calendar.DAY_OF_YEAR)

        val dayPrefix = when {
            airingDay == currentDay -> string(R.string.notification_day_today)
            airingDay == currentDay + 1 -> string(R.string.notification_day_tomorrow)
            else -> {
                val dateFormat = DateFormat.getDateFormat(applicationContext)
                string(R.string.notification_day_on_date, dateFormat.format(airingDate))
            }
        }
        val content = string(R.string.notification_episode_one_airs_at, dayPrefix, formattedTime)

        val largeIcon: Bitmap? = airing.mediaCoverUrl?.let { loadImage(it) }

        val builder = NotificationCompat.Builder(applicationContext, NotificationChannels.UPCOMING_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(content)
            .setAutoCancel(true)
            .setGroup(groupKey(GROUP_KEY_PLANNING, ctx))
            .setContentIntent(deepLinkIntent("anisync://details/${airing.mediaId}", ctx, notificationId))

        if (largeIcon != null) builder.setLargeIcon(largeIcon)

        post(ctx, CATEGORY_UPCOMING, notificationId, builder)
        Log.d(TAG, "Sent advance notification for ${airing.mediaTitle}: $content")
    }

    private suspend fun showImminentEpisodeNotification(airing: AiringSchedule, hoursUntil: Int, ctx: AcctCtx) {
        val notificationId = airing.id
        val title = airing.mediaTitle

        val content = if (hoursUntil < 1) {
            string(R.string.notification_episode_one_airs_under_hour)
        } else {
            quantityString(
                R.plurals.notification_episode_one_airs_in_hours,
                hoursUntil,
                hoursUntil
            )
        }

        val largeIcon: Bitmap? = airing.mediaCoverUrl?.let { loadImage(it) }

        val builder = NotificationCompat.Builder(applicationContext, NotificationChannels.UPCOMING_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(content)
            .setAutoCancel(true)
            .setGroup(groupKey(GROUP_KEY_PLANNING, ctx))
            .setContentIntent(deepLinkIntent("anisync://details/${airing.mediaId}", ctx, notificationId))

        if (largeIcon != null) builder.setLargeIcon(largeIcon)

        post(ctx, CATEGORY_UPCOMING, notificationId, builder)
        Log.d(TAG, "Sent imminent notification for ${airing.mediaTitle}: $content")
    }

    private suspend fun showPlanningFirstEpisodeNotification(airing: AiringSchedule, ctx: AcctCtx) {
        val notificationId = airing.mediaId
        val title = airing.mediaTitle
        val content = string(R.string.notification_episode_one_available)

        // "Add to Watching" action button
        val addToWatchingIntent = Intent(applicationContext, AddToWatchingReceiver::class.java).apply {
            action = AddToWatchingReceiver.ACTION_ADD_TO_WATCHING
            putExtra(AddToWatchingReceiver.EXTRA_ACCOUNT_ID, ctx.id)
            putExtra(AddToWatchingReceiver.EXTRA_MEDIA_ID, airing.mediaId)
            putExtra(AddToWatchingReceiver.EXTRA_NOTIFICATION_ID, notificationId)
            putExtra(AddToWatchingReceiver.EXTRA_NOTIFICATION_TAG, notificationTag(ctx, CATEGORY_PLANNING))
            putExtra(AddToWatchingReceiver.EXTRA_MEDIA_TITLE, airing.mediaTitle)
        }
        val addToWatchingPendingIntent = PendingIntent.getBroadcast(
            applicationContext,
            notificationId + 1000000, // Unique request code to avoid conflicts
            addToWatchingIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val largeIcon: Bitmap? = airing.mediaCoverUrl?.let { loadImage(it) }

        val builder = NotificationCompat.Builder(applicationContext, NotificationChannels.PLANNING_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(content)
            .setAutoCancel(true)
            .setWhen(airing.airingAt * 1000L)
            .setShowWhen(true)
            .setGroup(groupKey(GROUP_KEY_PLANNING, ctx))
            .setContentIntent(deepLinkIntent("anisync://details/${airing.mediaId}", ctx, notificationId))
            .addAction(
                R.drawable.ic_notification,
                string(R.string.notification_action_add_to_watching),
                addToWatchingPendingIntent
            )

        if (largeIcon != null) builder.setLargeIcon(largeIcon)

        post(ctx, CATEGORY_PLANNING, notificationId, builder)
    }

    private fun showSummaryNotification(notifications: List<AiringNotification>, ctx: AcctCtx) {
        val summaryTitle = quantityString(
            R.plurals.notification_episodes_aired_summary,
            notifications.size,
            notifications.size
        )
        val inboxStyle = NotificationCompat.InboxStyle()
            .setBigContentTitle(summaryTitle)
            .setSummaryText(if (ctx.showLabel) ctx.name else "AniSync")

        for (notification in notifications) {
            val title = notification.media?.title
                ?: string(R.string.notification_media_title_fallback)
            inboxStyle.addLine(
                string(R.string.notification_episode_summary_line, title, notification.episode)
            )
        }

        val builder = NotificationCompat.Builder(applicationContext, NotificationChannels.AIRING_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(summaryTitle)
            .setStyle(inboxStyle)
            .setGroup(groupKey(GROUP_KEY_AIRING, ctx))
            .setGroupSummary(true)
            .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
            .setAutoCancel(true)
            .setContentIntent(deepLinkIntent("anisync://notifications", ctx, SUMMARY_ID))

        post(ctx, CATEGORY_AIRING, SUMMARY_ID, builder)
    }

    // ── Multi-account notification helpers ──────────────────────────────────────────────

    /** Group key salted per account so each account's notifications group under their own summary. */
    private fun groupKey(base: String, ctx: AcctCtx) = "$base.${ctx.id}"

    /** Deep link tagged with the account so a tap can switch to it first (see MainActivity). */
    private fun deepLinkIntent(uri: String, ctx: AcctCtx, requestCode: Int): PendingIntent {
        val withAccount = if (uri.contains('?')) "$uri&account=${ctx.id}" else "$uri?account=${ctx.id}"
        // Explicit, so a second installed build (debug, preview) cannot turn the tap into a chooser.
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(withAccount), applicationContext, MainActivity::class.java)
        return PendingIntent.getActivity(
            applicationContext,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun notificationTag(ctx: AcctCtx, category: String) = "acct_${ctx.id}_$category"

    /**
     * Posts under a per-account, per-category tag: two accounts can't overwrite each other, and
     * within an account the id only has to be unique per category (it's the target's own id, so
     * a newer event for the same target replaces the stale entry). Labels the account when more
     * than one is signed in.
     */
    private fun post(ctx: AcctCtx, category: String, id: Int, builder: NotificationCompat.Builder) {
        if (ctx.showLabel) builder.setSubText(ctx.name)
        val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(notificationTag(ctx, category), id, builder.build())
    }

    private suspend fun loadImage(url: String): Bitmap? {
        val request = ImageRequest.Builder(applicationContext)
            .data(url)
            .size(256, 256)
            .allowHardware(false)
            .build()

        val result = imageLoader.execute(request)
        return if (result is SuccessResult) {
            result.image.toBitmap()
        } else {
            null
        }
    }
}
