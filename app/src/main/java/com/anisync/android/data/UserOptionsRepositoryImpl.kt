package com.anisync.android.data

import android.content.Context
import com.anisync.android.GetViewerQuery
import com.anisync.android.UpdateUserOptionsMutation
import com.anisync.android.data.account.AccountManager
import com.anisync.android.data.freshness.FreshnessKey
import com.anisync.android.data.freshness.FreshnessStore
import com.anisync.android.data.util.safeApiCall
import com.anisync.android.domain.AniListListActivityStatus
import com.anisync.android.domain.AniListStaffNameLanguage
import com.anisync.android.domain.AniListTitleLanguage
import com.anisync.android.domain.AniListUserOptions
import com.anisync.android.domain.ConflictState
import com.anisync.android.domain.LocalOptionsState
import com.anisync.android.domain.Result
import com.anisync.android.domain.ScoreFormat
import com.anisync.android.domain.UserOptionsPatch
import com.anisync.android.domain.UserOptionsRepository
import com.anisync.android.domain.acknowledged
import com.anisync.android.domain.edited
import com.anisync.android.domain.patchForFields
import com.anisync.android.domain.pushBatches
import com.anisync.android.domain.reconciledWith
import com.anisync.android.domain.takeFields
import com.anisync.android.worker.LibrarySyncWorker
import com.anisync.android.worker.UserOptionsFlushWorker
import com.apollographql.apollo.ApolloClient
import com.apollographql.apollo.api.Optional
import com.apollographql.cache.normalized.FetchPolicy
import com.apollographql.cache.normalized.apolloStore
import com.apollographql.cache.normalized.fetchPolicy
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton
import com.anisync.android.type.MediaListStatus as ApiListStatus
import com.anisync.android.type.MediaType
import com.anisync.android.type.ScoreFormat as ApiScoreFormat
import com.anisync.android.type.UserStaffNameLanguage as ApiStaffNameLanguage
import com.anisync.android.type.UserTitleLanguage as ApiTitleLanguage
import kotlin.time.Duration

@Singleton
class UserOptionsRepositoryImpl @Inject constructor(
    private val apolloClient: ApolloClient,
    private val store: UserOptionsStore,
    private val accountManager: AccountManager,
    private val appSettings: AppSettings,
    private val freshness: FreshnessStore,
    private val viewerSnapshot: ViewerSnapshot,
    @ApplicationContext private val context: Context,
) : UserOptionsRepository {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val flushMutex = Mutex()
    private var debounceJob: Job? = null

    private val _state = MutableStateFlow(currentAccountId()?.let { store.read(it) })

    override val cachedOptions: StateFlow<AniListUserOptions?> =
        _state.map { it?.local }.stateIn(scope, SharingStarted.Eagerly, _state.value?.local)

    override val conflict: StateFlow<ConflictState?> =
        _state.map { it?.conflict }.stateIn(scope, SharingStarted.Eagerly, _state.value?.conflict)

    init {
        // On account switch, load that account's cached state (offline) and re-mirror immediately.
        // A fresh network pull is driven separately by UserOptionsSyncManager.
        scope.launch {
            accountManager.activeAccount
                .map { it?.id }
                .distinctUntilChanged()
                .collect { id ->
                    val loaded = id?.let { store.read(it) }
                    _state.value = loaded
                    loaded?.local?.let { mirror(it) }
                }
        }
    }

    override suspend fun pull(): Result<Unit> = safeApiCall {
        val accountId = currentAccountId() ?: throw Exception("Not signed in")
        val response = apolloClient.query(GetViewerQuery())
            .fetchPolicy(FetchPolicy.NetworkFirst)
            .execute()
        if (response.hasErrors()) {
            throw Exception(response.errors?.firstOrNull()?.message ?: "Failed to load account options")
        }
        val fresh = response.data?.Viewer?.toDomain() ?: throw Exception("Not signed in")
        reconcile(accountId, fresh)
        freshness.markFetched(FreshnessKey.USER_OPTIONS, accountId)
        // This answer is newer than anything the unread badge fetched before it.
        viewerSnapshot.clear()
    }

    override suspend fun pullIfStale(lifetime: Duration): Result<Unit> {
        if (freshness.isFresh(FreshnessKey.USER_OPTIONS, lifetime)) return Result.Success(Unit)
        // The unread badge fetches the same viewer at the first resume, and its answer holds these
        // options too, so one request serves both when it is as young as the caller wants.
        val accountId = currentAccountId()
        val shared = if (accountId != null) viewerSnapshot.recent(within = lifetime) else null
        if (accountId != null && shared != null) {
            reconcile(accountId, shared.viewer.toDomain())
            freshness.markFetched(FreshnessKey.USER_OPTIONS, accountId)
            return Result.Success(Unit)
        }
        return pull()
    }

    private fun reconcile(accountId: Int, fresh: AniListUserOptions) {
        commit(accountId, (_state.value ?: LocalOptionsState()).reconciledWith(fresh))
    }

    override fun applyEdit(patch: UserOptionsPatch) {
        val accountId = currentAccountId() ?: return
        commit(accountId, (_state.value ?: LocalOptionsState()).edited(patch))
        // The library shows every score in the scoring system, and AniList only converts them once the
        // new one reaches it, so that change goes out without waiting.
        scheduleFlush(immediate = patch.scoreFormat != null)
    }

    override suspend fun flush() {
        flushMutex.withLock {
            val accountId = currentAccountId() ?: return
            if ((_state.value?.dirty).isNullOrEmpty()) return

            // Refresh from the server first so a concurrent web change is detected as a conflict
            // rather than silently overwritten. Offline → keep the pending edits and retry later.
            if (pull() is Result.Error) return

            val state = _state.value ?: return
            val pushFields = state.dirty - (state.conflict?.fields ?: emptySet())
            if (pushFields.isEmpty()) return

            for (batch in state.local.pushBatches(pushFields)) {
                val sent = _state.value ?: return
                // The answer to the first request can already hold what the second was going to send.
                val fields = batch intersect sent.dirty
                if (fields.isEmpty()) continue
                val patch = sent.local.patchForFields(fields)
                // Through safeApiCall like everything else: classification throws now, and this was the
                // one call left that let an ApiError out. The gate refusing a background push is
                // temporary, but it reached the worker as a thrown exception, which WorkManager turns
                // into a permanent failure rather than a retry.
                val push = safeApiCall {
                    val response = apolloClient.mutation(patch.toMutation()).execute()
                    if (response.hasErrors()) throw Exception(response.errors?.firstOrNull()?.message)
                    response.data?.UpdateUser?.toDomain() ?: throw Exception("No options came back")
                }
                // keep dirty; a later flush retries
                val updated = (push as? Result.Success)?.data ?: return

                val now = _state.value ?: return
                commit(accountId, now.acknowledged(fields, sent.local, updated))
                // What the badge fetched before this push still shows the old values.
                viewerSnapshot.clear()
            }
        }
    }

    override fun resolveConflict(keepLocal: Boolean) {
        val accountId = currentAccountId() ?: return
        val state = _state.value ?: return
        val conflict = state.conflict ?: return

        val resolved = if (keepLocal) {
            // Re-baseline the conflicting fields to the server value so the next flush pushes local.
            state.copy(
                serverSnapshot = state.serverSnapshot.takeFields(conflict.fields, conflict.serverValues),
                conflict = null,
            )
        } else {
            // Adopt the website's values and drop the local edits for those fields.
            state.copy(
                local = state.local.takeFields(conflict.fields, conflict.serverValues),
                serverSnapshot = state.serverSnapshot.takeFields(conflict.fields, conflict.serverValues),
                dirty = state.dirty - conflict.fields,
                conflict = null,
            )
        }
        commit(accountId, resolved)
        viewerSnapshot.clear()
        if (keepLocal) scheduleFlush()
    }

    /** Persist, publish, and mirror behavior-affecting values into [AppSettings]. */
    private fun commit(accountId: Int, state: LocalOptionsState) {
        val before = _state.value?.serverSnapshot
        store.write(accountId, state)
        _state.value = state
        mirror(state.local)
        // AniList has converted every list score to the new scoring system, so the stored ones are stale.
        if (before?.scoreFormat != null && before.scoreFormat != state.serverSnapshot.scoreFormat) {
            LibrarySyncWorker.resync(context, MediaType.ANIME)
            LibrarySyncWorker.resync(context, MediaType.MANGA)
        }
        // AniList writes character and staff names in the account's order, and the cache keeps them a week.
        if (before?.staffNameLanguage != null && before.staffNameLanguage != state.serverSnapshot.staffNameLanguage) {
            scope.launch { runCatching { apolloClient.apolloStore.clearAll() } }
        }
    }

    private fun scheduleFlush(immediate: Boolean = false) {
        debounceJob?.cancel()
        debounceJob = scope.launch {
            if (!immediate) delay(FLUSH_DEBOUNCE_MS)
            // Launched beside the debounce rather than inside it, so an edit made while a push is out
            // restarts the wait without cancelling a request AniList may already have applied.
            scope.launch { flush() }
        }
        // Safety net: survives process death and waits for connectivity.
        UserOptionsFlushWorker.enqueue(context)
    }

    /** The options that drive local app behavior always follow the local working copy. */
    private fun mirror(local: AniListUserOptions) {
        appSettings.setShowAdultContent(local.displayAdultContent)
        appSettings.setAdultSubOptions(
            inSearch = local.includeAdultContentInSearch,
            inQuickSearch = local.includeAdultContentInQuickSearch,
            othersActivity = local.displayAdultActivities,
        )
        local.titleLanguage?.let { appSettings.setTitleLanguage(it.toLocalTitleLanguage()) }
        local.staffNameLanguage?.let { appSettings.setStaffNameLanguage(it.toLocalStaffNameLanguage()) }
        local.scoreFormat?.let { appSettings.setUserScoreFormat(it) }
    }

    private fun currentAccountId(): Int? = accountManager.activeAccount.value?.id

    // ── Mapping: generated GraphQL types → domain ────────────────────────────────────────────────

    private fun GetViewerQuery.Viewer.toDomain(): AniListUserOptions = buildOptions(
        titleLanguage = options?.titleLanguage,
        displayAdultContent = options?.displayAdultContent,
        includeAdultContentInSearch = options?.includeAdultContentInSearch,
        includeAdultContentInQuickSearch = options?.includeAdultContentInQuickSearch,
        displayAdultActivities = options?.displayAdultActivities,
        airingNotifications = options?.airingNotifications,
        profileColor = options?.profileColor,
        timezone = options?.timezone,
        activityMergeTime = options?.activityMergeTime,
        staffNameLanguage = options?.staffNameLanguage,
        restrictMessagesToFollowing = options?.restrictMessagesToFollowing,
        disabledListActivity = options?.disabledListActivity?.mapNotNull { it?.type to (it?.disabled ?: false) },
        scoreFormat = mediaListOptions?.scoreFormat,
    )

    private fun UpdateUserOptionsMutation.UpdateUser.toDomain(): AniListUserOptions = buildOptions(
        titleLanguage = options?.titleLanguage,
        displayAdultContent = options?.displayAdultContent,
        includeAdultContentInSearch = options?.includeAdultContentInSearch,
        includeAdultContentInQuickSearch = options?.includeAdultContentInQuickSearch,
        displayAdultActivities = options?.displayAdultActivities,
        airingNotifications = options?.airingNotifications,
        profileColor = options?.profileColor,
        timezone = options?.timezone,
        activityMergeTime = options?.activityMergeTime,
        staffNameLanguage = options?.staffNameLanguage,
        restrictMessagesToFollowing = options?.restrictMessagesToFollowing,
        disabledListActivity = options?.disabledListActivity?.mapNotNull { it?.type to (it?.disabled ?: false) },
        scoreFormat = mediaListOptions?.scoreFormat,
    )

    private fun buildOptions(
        titleLanguage: ApiTitleLanguage?,
        displayAdultContent: Boolean?,
        includeAdultContentInSearch: Boolean?,
        includeAdultContentInQuickSearch: Boolean?,
        displayAdultActivities: Boolean?,
        airingNotifications: Boolean?,
        profileColor: String?,
        timezone: String?,
        activityMergeTime: Int?,
        staffNameLanguage: ApiStaffNameLanguage?,
        restrictMessagesToFollowing: Boolean?,
        disabledListActivity: List<Pair<ApiListStatus?, Boolean>>?,
        scoreFormat: ApiScoreFormat?,
    ): AniListUserOptions = AniListUserOptions(
        titleLanguage = titleLanguage.toDomain(),
        displayAdultContent = displayAdultContent ?: false,
        includeAdultContentInSearch = includeAdultContentInSearch ?: true,
        includeAdultContentInQuickSearch = includeAdultContentInQuickSearch ?: true,
        displayAdultActivities = displayAdultActivities ?: true,
        airingNotifications = airingNotifications ?: true,
        profileColor = profileColor,
        timezone = timezone,
        activityMergeTime = activityMergeTime,
        staffNameLanguage = staffNameLanguage.toDomain(),
        restrictMessagesToFollowing = restrictMessagesToFollowing ?: false,
        disabledListActivity = disabledListActivity
            ?.mapNotNull { (status, disabled) -> status.toDomain()?.let { it to disabled } }
            ?.toMap()
            .orEmpty(),
        scoreFormat = scoreFormat.toDomain(),
    )

    private fun UserOptionsPatch.toMutation(): UpdateUserOptionsMutation = UpdateUserOptionsMutation(
        displayAdultContent = displayAdultContent.toOptional(),
        includeAdultContentInSearch = includeAdultContentInSearch.toOptional(),
        includeAdultContentInQuickSearch = includeAdultContentInQuickSearch.toOptional(),
        displayAdultActivities = displayAdultActivities.toOptional(),
        titleLanguage = (titleLanguage?.toApi()).toOptional(),
        staffNameLanguage = (staffNameLanguage?.toApi()).toOptional(),
        scoreFormat = (scoreFormat?.toApi()).toOptional(),
        airingNotifications = airingNotifications.toOptional(),
        restrictMessagesToFollowing = restrictMessagesToFollowing.toOptional(),
        activityMergeTime = activityMergeTime.toOptional(),
        profileColor = profileColor.toOptional(),
        disabledListActivity = disabledListActivity?.map { (status, disabled) ->
            com.anisync.android.type.ListActivityOptionInput(
                disabled = Optional.present(disabled),
                type = Optional.present(status.toApi()),
            )
        }.toOptional(),
    )

    private companion object {
        const val FLUSH_DEBOUNCE_MS = 5_000L
    }
}

private fun <T : Any> T?.toOptional(): Optional<T> =
    if (this != null) Optional.present(this) else Optional.absent()

private fun ApiTitleLanguage?.toDomain(): AniListTitleLanguage? = when (this) {
    ApiTitleLanguage.ROMAJI -> AniListTitleLanguage.ROMAJI
    ApiTitleLanguage.ENGLISH -> AniListTitleLanguage.ENGLISH
    ApiTitleLanguage.NATIVE -> AniListTitleLanguage.NATIVE
    ApiTitleLanguage.ROMAJI_STYLISED -> AniListTitleLanguage.ROMAJI_STYLISED
    ApiTitleLanguage.ENGLISH_STYLISED -> AniListTitleLanguage.ENGLISH_STYLISED
    ApiTitleLanguage.NATIVE_STYLISED -> AniListTitleLanguage.NATIVE_STYLISED
    else -> null
}

private fun AniListTitleLanguage.toApi(): ApiTitleLanguage = when (this) {
    AniListTitleLanguage.ROMAJI -> ApiTitleLanguage.ROMAJI
    AniListTitleLanguage.ENGLISH -> ApiTitleLanguage.ENGLISH
    AniListTitleLanguage.NATIVE -> ApiTitleLanguage.NATIVE
    AniListTitleLanguage.ROMAJI_STYLISED -> ApiTitleLanguage.ROMAJI_STYLISED
    AniListTitleLanguage.ENGLISH_STYLISED -> ApiTitleLanguage.ENGLISH_STYLISED
    AniListTitleLanguage.NATIVE_STYLISED -> ApiTitleLanguage.NATIVE_STYLISED
}

private fun ApiStaffNameLanguage?.toDomain(): AniListStaffNameLanguage? = when (this) {
    ApiStaffNameLanguage.ROMAJI_WESTERN -> AniListStaffNameLanguage.ROMAJI_WESTERN
    ApiStaffNameLanguage.ROMAJI -> AniListStaffNameLanguage.ROMAJI
    ApiStaffNameLanguage.NATIVE -> AniListStaffNameLanguage.NATIVE
    else -> null
}

private fun AniListStaffNameLanguage.toApi(): ApiStaffNameLanguage = when (this) {
    AniListStaffNameLanguage.ROMAJI_WESTERN -> ApiStaffNameLanguage.ROMAJI_WESTERN
    AniListStaffNameLanguage.ROMAJI -> ApiStaffNameLanguage.ROMAJI
    AniListStaffNameLanguage.NATIVE -> ApiStaffNameLanguage.NATIVE
}

private fun ApiScoreFormat?.toDomain(): ScoreFormat? = when (this) {
    ApiScoreFormat.POINT_100 -> ScoreFormat.POINT_100
    ApiScoreFormat.POINT_10_DECIMAL -> ScoreFormat.POINT_10_DECIMAL
    ApiScoreFormat.POINT_10 -> ScoreFormat.POINT_10
    ApiScoreFormat.POINT_5 -> ScoreFormat.POINT_5
    ApiScoreFormat.POINT_3 -> ScoreFormat.POINT_3
    else -> null
}

private fun ScoreFormat.toApi(): ApiScoreFormat = when (this) {
    ScoreFormat.POINT_100 -> ApiScoreFormat.POINT_100
    ScoreFormat.POINT_10_DECIMAL -> ApiScoreFormat.POINT_10_DECIMAL
    ScoreFormat.POINT_10 -> ApiScoreFormat.POINT_10
    ScoreFormat.POINT_5 -> ApiScoreFormat.POINT_5
    ScoreFormat.POINT_3 -> ApiScoreFormat.POINT_3
}

private fun ApiListStatus?.toDomain(): AniListListActivityStatus? = when (this) {
    ApiListStatus.CURRENT -> AniListListActivityStatus.CURRENT
    ApiListStatus.PLANNING -> AniListListActivityStatus.PLANNING
    ApiListStatus.COMPLETED -> AniListListActivityStatus.COMPLETED
    ApiListStatus.DROPPED -> AniListListActivityStatus.DROPPED
    ApiListStatus.PAUSED -> AniListListActivityStatus.PAUSED
    ApiListStatus.REPEATING -> AniListListActivityStatus.REPEATING
    else -> null
}

private fun AniListListActivityStatus.toApi(): ApiListStatus = when (this) {
    AniListListActivityStatus.CURRENT -> ApiListStatus.CURRENT
    AniListListActivityStatus.PLANNING -> ApiListStatus.PLANNING
    AniListListActivityStatus.COMPLETED -> ApiListStatus.COMPLETED
    AniListListActivityStatus.DROPPED -> ApiListStatus.DROPPED
    AniListListActivityStatus.PAUSED -> ApiListStatus.PAUSED
    AniListListActivityStatus.REPEATING -> ApiListStatus.REPEATING
}
