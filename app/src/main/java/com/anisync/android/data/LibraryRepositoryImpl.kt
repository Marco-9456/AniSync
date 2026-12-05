package com.anisync.android.data

import android.content.Context
import com.anisync.android.GetLibraryTagsQuery
import com.anisync.android.GetMediaTagsQuery
import com.anisync.android.GetUserLibraryQuery
import com.anisync.android.GetViewerQuery
import com.anisync.android.data.account.AccountStore
import com.anisync.android.data.freshness.FreshnessKey
import com.anisync.android.data.freshness.FreshnessStore
import com.anisync.android.data.freshness.forgetEntityPages
import com.anisync.android.data.local.dao.LibraryDao
import com.anisync.android.data.local.dao.MediaDetailsDao
import com.anisync.android.data.local.dao.MediaTagsDao
import com.anisync.android.data.local.entity.MediaTagsEntity
import com.anisync.android.data.local.toDomain
import com.anisync.android.data.local.toEntity
import com.anisync.android.data.mapper.mapFuzzyDateToLong
import com.anisync.android.data.mapper.toApiStatus
import com.anisync.android.data.mapper.toDomainStatus
import com.anisync.android.data.mapper.toFuzzyDateInput
import com.anisync.android.data.mapper.toScoreMap
import com.anisync.android.data.mapper.todayUtcMillis
import com.anisync.android.data.mapper.withHeader
import com.anisync.android.data.util.dataOrThrow
import com.anisync.android.data.util.ApiError
import com.anisync.android.data.util.safeApiCall
import com.anisync.android.domain.LibraryEntry
import com.anisync.android.domain.LibraryRepository
import com.anisync.android.domain.LibraryStatus
import com.anisync.android.domain.LibraryTabs
import com.anisync.android.domain.ListSaves
import com.anisync.android.domain.Result
import com.anisync.android.domain.map
import com.anisync.android.domain.Tag
import com.anisync.android.fragment.ViewerListEntryFields
import com.anisync.android.type.MediaListStatus
import com.anisync.android.type.MediaType
import com.anisync.android.widget.core.WidgetRefresh
import com.apollographql.apollo.ApolloClient
import com.apollographql.apollo.api.Optional
import com.apollographql.cache.normalized.FetchPolicy
import com.apollographql.cache.normalized.doNotStore
import com.apollographql.cache.normalized.fetchPolicy
import dagger.Lazy
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import kotlin.coroutines.coroutineContext

/** Owner id that matches no rows — used when there is no active account. */
private const val NO_OWNER = -1

private val SCORE_FORMAT_BY_NAME: Map<String, com.anisync.android.domain.ScoreFormat> = mapOf(
    "POINT_100" to com.anisync.android.domain.ScoreFormat.POINT_100,
    "POINT_10_DECIMAL" to com.anisync.android.domain.ScoreFormat.POINT_10_DECIMAL,
    "POINT_10" to com.anisync.android.domain.ScoreFormat.POINT_10,
    "POINT_5" to com.anisync.android.domain.ScoreFormat.POINT_5,
    "POINT_3" to com.anisync.android.domain.ScoreFormat.POINT_3,
)

internal fun mapScoreFormat(name: String?): com.anisync.android.domain.ScoreFormat =
    name?.let { SCORE_FORMAT_BY_NAME[it] } ?: com.anisync.android.domain.ScoreFormat.POINT_100

class LibraryRepositoryImpl @Inject constructor(
    private val apolloClientLazy: Lazy<ApolloClient>,
    private val libraryDao: LibraryDao,
    private val mediaDetailsDao: MediaDetailsDao,
    private val mediaTagsDao: MediaTagsDao,
    private val appSettings: AppSettings,
    private val accountStore: AccountStore,
    private val freshness: FreshnessStore,
    private val listSaves: ListSaves,
    @param:ApplicationContext private val context: Context
) : LibraryRepository {
    private val apolloClient: ApolloClient get() = apolloClientLazy.get()

    private fun currentOwnerId(): Int = accountStore.activeAccount.value?.id ?: NO_OWNER

    /**
     * Observe the active account's library from Room (SSOT). Re-subscribes when the active account
     * changes, so switching accounts immediately shows the new account's cached entries.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observeLibrary(username: String, type: MediaType): Flow<List<LibraryEntry>> {
        return accountStore.activeAccount
            .flatMapLatest { account ->
                libraryDao.observeByType(account?.id ?: NO_OWNER, type)
            }
            .map { entities -> entities.map { it.toDomain() } }
    }

    /**
     * Observe list membership for the active account, re-subscribing on account switch so an
     * indicator never survives from the outgoing account's library.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observeListStatuses(): Flow<Map<Int, LibraryStatus>> {
        return accountStore.activeAccount
            .flatMapLatest { account ->
                libraryDao.observeListStatuses(account?.id ?: NO_OWNER)
            }
            .map { rows -> rows.associate { it.mediaId to it.status } }
            .distinctUntilChanged()
    }

    /**
     * Fetches the active account's list by its id and stores it under that same id.
     *
     * Asking for the cached viewer's name instead let a switch mid-sync fetch the previous account's
     * list and file it under the next one.
     */
    override suspend fun refreshLibrary(type: MediaType): Result<Unit> = safeApiCall {
        fetchForActiveAccount(
            activeOwner = { accountStore.activeAccount.value?.id?.takeIf { it > 0 } },
            fetch = { owner ->
                val response = apolloClient.query(GetUserLibraryQuery(userId = Optional.present(owner), type = type))
                    .fetchPolicy(FetchPolicy.NetworkOnly)
                    .execute()
                if (response.hasErrors()) {
                    throw Exception(response.errors?.firstOrNull()?.message ?: "Unknown error")
                }
                response.data
            },
            store = { owner, data -> storeLibrary(owner, type, data) },
        )
    }

    private suspend fun storeLibrary(owner: Int, type: MediaType, data: GetUserLibraryQuery.Data?) {
        val lists = data?.MediaListCollection?.lists ?: emptyList()
        val options = data?.MediaListCollection?.user?.mediaListOptions

        // The scores in this response are in the scoring system it names, and a cached viewer can
        // still hold the one AniList converted them away from.
        val scoreFormatApi = options?.scoreFormat
            ?: apolloClient.query(GetViewerQuery())
                .fetchPolicy(FetchPolicy.CacheFirst)
                .execute()
                .data?.Viewer?.takeIf { it.id == owner }?.mediaListOptions?.scoreFormat
        if (scoreFormatApi != null) {
            appSettings.setUserScoreFormat(mapScoreFormat(scoreFormatApi.name))
        }

        val animeCustomLists = options?.animeList?.customLists?.filterNotNull() ?: emptyList()
        val mangaCustomLists = options?.mangaList?.customLists?.filterNotNull() ?: emptyList()

        // The categories are the key to the per-entry scores: the save mutation takes a bare
        // array, so the order AniList returns them in is the order scores go back in.
        appSettings.setAdvancedScoring(
            MediaType.ANIME,
            options?.animeList?.advancedScoring?.filterNotNull() ?: emptyList(),
            options?.animeList?.advancedScoringEnabled == true
        )
        appSettings.setAdvancedScoring(
            MediaType.MANGA,
            options?.mangaList?.advancedScoring?.filterNotNull() ?: emptyList(),
            options?.mangaList?.advancedScoringEnabled == true
        )

        val apiAnimeSet = animeCustomLists.toHashSet()
        val apiMangaSet = mangaCustomLists.toHashSet()

        val currentAnimeOrder = appSettings.animeListOrder.value
        val currentAnimeOrderSet = currentAnimeOrder.toHashSet()
        val syncedAnime = currentAnimeOrder.filter { it.startsWith("status:") || it in apiAnimeSet } +
                animeCustomLists.filter { it !in currentAnimeOrderSet }
        if (syncedAnime != currentAnimeOrder) {
            appSettings.setAnimeListOrder(syncedAnime)
        }

        val currentMangaOrder = appSettings.mangaListOrder.value
        val currentMangaOrderSet = currentMangaOrder.toHashSet()
        val syncedManga = currentMangaOrder.filter { it.startsWith("status:") || it in apiMangaSet } +
                mangaCustomLists.filter { it !in currentMangaOrderSet }
        if (syncedManga != currentMangaOrder) {
            appSettings.setMangaListOrder(syncedManga)
        }

        val apiCustomNamesForType = if (type == MediaType.ANIME) apiAnimeSet else apiMangaSet

        // Group by entry ID to handle duplicates from custom lists
        val entryMap = mutableMapOf<Int, LibraryEntry>()

        lists.filterNotNull().forEach { group ->
            val listName = group.name ?: return@forEach
            val isCustom = group.isCustomList == true ||
                    (group.isCustomList != false && listName in apiCustomNamesForType)

            group.entries?.filterNotNull()?.forEach { entry ->
                val entryId = entry.id ?: return@forEach
                val media = entry.media
                val existing = entryMap[entryId]

                if (existing == null) {
                    val status = entry.status?.toDomainStatus() ?: LibraryStatus.UNKNOWN
                    entryMap[entryId] = LibraryEntry(
                        id = entryId,
                        mediaId = media?.id ?: 0,
                        titleRomaji = media?.title?.romaji,
                        titleEnglish = media?.title?.english,
                        titleNative = media?.title?.native,
                        titleUserPreferred = media?.title?.userPreferred ?: "Unknown Title",
                        coverUrl = media?.coverImage?.extraLarge,
                        cover = com.anisync.android.domain.CoverImage.of(media?.coverImage?.medium, media?.coverImage?.large, media?.coverImage?.extraLarge),
                        progress = entry.progress ?: 0,
                        progressVolumes = entry.progressVolumes,
                        totalEpisodes = media?.episodes,
                        totalChapters = media?.chapters,
                        totalVolumes = media?.volumes,
                        type = media?.type,
                        format = media?.format,
                        status = status,
                        nextAiringEpisode = media?.nextAiringEpisode?.episode,
                        timeUntilAiring = media?.nextAiringEpisode?.timeUntilAiring,
                        mediaStatus = media?.status?.name,
                        nextAiringEpisodeTime = media?.nextAiringEpisode?.airingAt?.toLong(),
                        score = entry.score,
                        advancedScores = entry.advancedScores.toScoreMap(),
                        rewatches = entry.repeat ?: 0,
                        priority = entry.priority ?: 0,
                        notes = entry.notes,
                        startedAt = entry.startedAt?.let { mapFuzzyDateToLong(it.year, it.month, it.day) },
                        completedAt = entry.completedAt?.let { mapFuzzyDateToLong(it.year, it.month, it.day) },
                        updatedAt = entry.updatedAt?.toLong()?.times(1000L),
                        createdAt = entry.createdAt?.toLong()?.times(1000L),
                        mediaStartDate = media?.startDate?.let { mapFuzzyDateToLong(it.year, it.month, it.day) },
                        genres = media?.genres?.filterNotNull() ?: emptyList(),
                        customLists = if (isCustom) listOf(listName) else emptyList(),
                        isPrivate = entry.`private` ?: false,
                        hiddenFromStatusLists = entry.hiddenFromStatusLists ?: false,
                        averageScore = media?.averageScore
                    ).let { built -> media?.mediaHeaderFields?.let(built::withHeader) ?: built }
                } else if (isCustom && !existing.customLists.contains(listName)) {
                    entryMap[entryId] = existing.copy(customLists = existing.customLists + listName)
                }
            }
        }

        // Collapse any rows that resolve to the same media into one (AniList media merges, or a
        // duplicate written by an external sync tool, can produce two list entries for one media).
        // Keep the most recently updated, carrying over every custom-list membership, so the cache
        // holds a single row per media and the grid never gets two cards with the same key.
        val entries = entryMap.values
            .groupBy { it.mediaId }
            .map { (_, dups) ->
                if (dups.size == 1) {
                    dups[0]
                } else {
                    val keep = dups.maxByOrNull { it.updatedAt ?: 0L } ?: dups[0]
                    keep.copy(customLists = dups.flatMap { it.customLists }.distinct())
                }
            }

        // Smart merge to preserve locally-added entries during API sync delay, under the account
        // that asked, so each account's library persists independently.
        //
        // An empty response is far likelier to be a throttled or partial fetch than an account
        // that just deleted its entire list for this media type — a 429 whose body still parses
        // gets here with no lists at all. smartMergeByType reads "absent from the response" as
        // "removed on the server", so without this the cached library is wiped and the screen
        // shows an empty-state for a library that is still perfectly intact upstream.
        if (entries.isEmpty() && libraryDao.getByType(owner, type).isNotEmpty()) {
            return
        }

        libraryDao.smartMergeByType(owner, type, entries.map { it.toEntity(type).copy(ownerId = owner) })
        freshness.markFetched(FreshnessKey.library(type), owner)
    }

    override fun observeLibraryTags(): Flow<Map<Int, List<Tag>>> =
        mediaTagsDao.observeAll().map { rows -> rows.associate { it.mediaId to it.tags } }

    override suspend fun syncLibraryTags(type: MediaType): Result<Unit> {
        val owner = currentOwnerId()
        if (owner == NO_OWNER) return Result.Success(Unit)
        val now = System.currentTimeMillis()
        val plan = planTagSync(
            libraryMediaIds = libraryDao.getMediaIdsByType(owner, type),
            fetchedAt = mediaTagsDao.getStamps().associate { it.mediaId to it.fetchedAt },
            now = now
        )
        return safeApiCall {
            val rows = when (plan) {
                TagSyncPlan.UpToDate -> return@safeApiCall
                is TagSyncPlan.Titles -> fetchTagsFor(plan.mediaIds, now)
                TagSyncPlan.WholeList -> fetchTagsForList(owner, type, now)
            }
            mediaTagsDao.upsertAll(rows)
            mediaTagsDao.deleteOrphans()
        }
    }

    private suspend fun fetchTagsFor(mediaIds: List<Int>, now: Long): List<MediaTagsEntity> {
        val media = apolloClient.query(GetMediaTagsQuery(ids = mediaIds, perPage = TAGS_PAGE_SIZE))
            .fetchPolicy(FetchPolicy.NetworkOnly)
            .doNotStore(true)
            .execute()
            .dataOrThrow()
            .Page?.media?.filterNotNull().orEmpty()
        val tagsById = media.associate { it.id to it.libraryMediaTags.toTags() }
        // A title the page leaves out is stored with no tags, so it waits out the week like the rest
        // instead of being asked for again on every refresh.
        return mediaIds.map { id -> MediaTagsEntity(id, tagsById[id].orEmpty(), now) }
    }

    private suspend fun fetchTagsForList(owner: Int, type: MediaType, now: Long): List<MediaTagsEntity> {
        val lists = apolloClient.query(GetLibraryTagsQuery(userId = owner, type = type))
            .fetchPolicy(FetchPolicy.NetworkOnly)
            .doNotStore(true)
            .execute()
            .dataOrThrow()
            .MediaListCollection?.lists.orEmpty()
        // Custom lists repeat their entries, so one title can come back several times.
        val rows = HashMap<Int, MediaTagsEntity>()
        for (list in lists.filterNotNull()) {
            for (entry in list.entries.orEmpty().filterNotNull()) {
                val media = entry.media ?: continue
                rows.getOrPut(media.id) {
                    MediaTagsEntity(media.id, media.libraryMediaTags.toTags(), now)
                }
            }
        }
        return rows.values.toList()
    }

    /**
     * Optimistic local update + network sync.
     * Automatically changes status to COMPLETED if progress reaches total.
     * Also sets completedAt date when completing.
     */
    /**
     * Optimistic local update + network sync.
     * Automatically changes status to COMPLETED if progress reaches total.
     * A first finish with no date gets today's, a finished rewatch keeps its date and counts.
     */
    override suspend fun updateProgress(mediaId: Int, progress: Int, owner: Int): Result<Unit> {
        // A run of taps can outlive its page, and the request carries whatever token is active when
        // it is sent, so a run for another account is turned away before it touches a row.
        if (currentOwnerId() != owner) {
            return safeApiCall { throw ApiError.SessionChanged() }
        }
        val before = libraryDao.getEntry(owner, mediaId)
        // 1. Update local
        val localResult = updateProgressLocal(owner, mediaId, progress)
        if (localResult is Result.Error) return localResult

        // 2. Need to recalculate completion status for Sync parameters
        // (Refetching entry or duplicating logic - refetching is safer)
        val entry = libraryDao.getEntry(owner, mediaId) ?: return Result.Error("Entry not found")
        val isCompleted = entry.status == LibraryStatus.COMPLETED
        // AniList counts the rewatch itself and leaves the date, so only a date the row gained is sent.
        val newDate = entry.completedAt?.takeIf { isCompleted && before?.completedAt == null }

        // 3. Try sync to network
        val result = safeApiCall {
            val response = apolloClient.mutation(
                com.anisync.android.SaveMediaListEntryMutation(
                    mediaId = Optional.present(mediaId),
                    progress = Optional.present(progress),
                    status = if (isCompleted) Optional.present(MediaListStatus.COMPLETED) else Optional.absent(),
                    completedAt = newDate?.let { Optional.present(it.toFuzzyDateInput()) } ?: Optional.absent()
                )
            ).execute()

            if (response.data?.SaveMediaListEntry == null || response.hasErrors()) {
                val errorMessage = response.errors?.firstOrNull()?.message ?: "Sync failed"
                throw Exception(errorMessage)
            }
        }
        // A count AniList never took stays out of the row, or the next edit would send it along.
        if (result is Result.Error && before != null &&
            libraryDao.getEntry(owner, mediaId)?.progress == progress
        ) {
            libraryDao.updateEntry(before)
            runCatching { WidgetRefresh.all(context) }
        }
        if (result is Result.Success) listSaves.note()
        return result
    }

    override suspend fun updateProgressLocal(mediaId: Int, progress: Int): Result<Unit> =
        updateProgressLocal(currentOwnerId(), mediaId, progress)

    private suspend fun updateProgressLocal(owner: Int, mediaId: Int, progress: Int): Result<Unit> {
        val entry = libraryDao.getEntry(owner, mediaId) ?: return Result.Error("Entry not found")

        // Determine the total based on media type
        val total = if (entry.mediaType == MediaType.MANGA) entry.totalChapters else entry.totalEpisodes

        // Check if this progress update completes the media
        val isCompleted = total != null && total > 0 && progress >= total
        val now = todayUtcMillis()

        if (isCompleted) {
            // The rules AniList applies to a finish reached through progress: an empty date is
            // filled, an existing one stays, and a rewatch that ends counts and keeps its date
            // even when there is none.
            val rewatch = entry.status == LibraryStatus.REPEATING
            libraryDao.updateFinish(
                ownerId = owner,
                mediaId = mediaId,
                status = LibraryStatus.COMPLETED,
                progress = progress,
                completedAt = if (rewatch) entry.completedAt else entry.completedAt ?: now,
                rewatches = if (rewatch) entry.rewatches + 1 else entry.rewatches
            )
        } else {
            libraryDao.updateProgress(owner, mediaId, progress)
        }
        // Watch Progress and Up Next both count off this row, and their 30 minute period would
        // otherwise leave the home screen showing a stale count right after an increment.
        runCatching { WidgetRefresh.all(context) }
        return Result.Success(Unit)
    }

    override suspend fun getEntry(mediaId: Int): LibraryEntry? =
        libraryDao.getEntry(currentOwnerId(), mediaId)?.toDomain()

    override suspend fun countByStatus(type: MediaType): Map<LibraryStatus, Int> =
        libraryDao.countByStatus(currentOwnerId(), type).associate { it.status to it.count }

    override suspend fun updateEntry(entry: LibraryEntry, baseline: LibraryEntry?): Result<Unit> {
        val owner = currentOwnerId()
        val stored = libraryDao.getEntry(owner, entry.mediaId)
        val current = stored?.toDomain()
        val from = baseline ?: current
        val now = todayUtcMillis()

        var updatedEntry = entry
        // Moving to Watching/Reading or Completed fills in the matching date when it is empty. Not
        // for a rewatch, whose dates belong to the first time through (the website's editor and,
        // since 23/11/2026, AniList itself leave them alone).
        val rewatching = from?.status == LibraryStatus.REPEATING || (from != null && entry.rewatches > from.rewatches)
        if (!rewatching && entry.status == LibraryStatus.CURRENT && from?.status != LibraryStatus.CURRENT && entry.startedAt == null) {
            updatedEntry = updatedEntry.copy(startedAt = now)
        }
        if (!rewatching && entry.status == LibraryStatus.COMPLETED && from?.status != LibraryStatus.COMPLETED && entry.completedAt == null) {
            updatedEntry = updatedEntry.copy(completedAt = now)
        }

        // A title AniList has no entry for yet goes whole.
        val edits = from?.takeIf { it.id != 0 }?.let { ListEntryEdits.between(it, updatedEntry) }
        if (edits != null && edits.isEmpty) return Result.Success(Unit)

        val local = if (current != null && edits != null) edits.applyTo(current, updatedEntry) else updatedEntry
        val askedAt = System.currentTimeMillis()
        libraryDao.updateEntry(local.toEntity(local.type ?: MediaType.ANIME).copy(ownerId = owner))

        val result = safeApiCall {
            val response = apolloClient.mutation(
                listEntryMutation(updatedEntry, edits, advancedScoresFor(updatedEntry))
            ).execute()

            val saved = response.data?.SaveMediaListEntry
            if (saved == null || response.hasErrors()) {
                val errorMessage = response.errors?.firstOrNull()?.message ?: "Sync failed"
                throw Exception(errorMessage)
            }
            saved.asViewerEntry()
        }
        // AniList still has the old entry, and a later edit would otherwise count from this one.
        if (result is Result.Error && stored != null) libraryDao.updateEntry(stored)
        if (result is Result.Success) {
            listSaves.note()
            if (stored == null) {
                freshness.forgetEntityPages(owner)
                insertSavedEntry(owner, updatedEntry, result.data, askedAt)
            }
        }
        return result.map { }
    }

    /**
     * The row for an entry AniList did not have before this save, which the update above could not
     * write because it only changes rows that exist. Built from the details already cached for the
     * title and the answer to the save, and held to the same rule as any other answer: a row that
     * landed meanwhile, say from a list sync that already knew the entry, is left alone.
     */
    private suspend fun insertSavedEntry(owner: Int, draft: LibraryEntry, saved: ViewerListEntryFields, askedAt: Long) {
        val current = libraryDao.getEntry(owner, draft.mediaId)
        if (planListEntrySync(localWhenAsked = null, local = current, server = saved, askedAt = askedAt) !is ListEntrySync.Take) return
        val media = mediaDetailsDao.getById(draft.mediaId)?.toLibraryEntry() ?: draft
        libraryDao.replaceEntry(media.withListEntry(saved).toEntity(media.type ?: MediaType.ANIME).copy(ownerId = owner))
    }

    /**
     * The categories the viewer configured for this media type, in AniList's order, paired with the
     * entry's scores. Absent when the viewer has no categories, so a save never clears scores that
     * this client simply does not know about.
     */
    private fun advancedScoresFor(entry: LibraryEntry): Optional<List<Double>> {
        val categories = if (entry.type == MediaType.MANGA) {
            appSettings.mangaAdvancedScoring.value
        } else {
            appSettings.animeAdvancedScoring.value
        }
        if (categories.isEmpty()) return Optional.absent()
        return Optional.present(categories.map { entry.advancedScores[it] ?: 0.0 })
    }

    override suspend fun deleteEntry(entryId: Int, mediaId: Int): Result<Unit> {
        val owner = currentOwnerId()
        // 1. Delete from local DB immediately (optimistic)
        libraryDao.deleteByMediaId(owner, mediaId)

        // 2. Delete from network
        return safeApiCall {
            val response = apolloClient.mutation(
                com.anisync.android.DeleteMediaListEntryMutation(
                    id = Optional.present(entryId)
                )
            ).execute()

            if (response.data?.DeleteMediaListEntry?.deleted == true && !response.hasErrors()) {
                freshness.forgetEntityPages(owner)
            } else {
                val errorMessage = response.errors?.firstOrNull()?.message ?: "Delete failed"
                throw Exception(errorMessage)
            }
        }
    }

    override suspend fun bulkUpdateEntries(
        entryIds: List<Int>,
        status: LibraryStatus?,
        score: Double?,
        priority: Int?,
        isPrivate: Boolean?
    ): Result<Unit> {
        if (entryIds.isEmpty()) return Result.Success(Unit)
        val owner = currentOwnerId()
        val now = System.currentTimeMillis()

        // Optimistic, one column at a time. Rewriting whole rows here would clobber progress
        // landing from a concurrent +1 on a row that happens to be in the selection.
        status?.let { libraryDao.updateStatusForIds(owner, entryIds, it, now) }
        score?.let { libraryDao.updateScoreForIds(owner, entryIds, it, now) }
        priority?.let { libraryDao.updatePriorityForIds(owner, entryIds, it, now) }
        isPrivate?.let { libraryDao.updatePrivateForIds(owner, entryIds, it, now) }

        return safeApiCall {
            val response = apolloClient.mutation(
                com.anisync.android.UpdateMediaListEntriesMutation(
                    ids = Optional.present(entryIds),
                    status = Optional.presentIfNotNull(status?.toApiStatus()),
                    score = Optional.presentIfNotNull(score),
                    priority = Optional.presentIfNotNull(priority),
                    `private` = Optional.presentIfNotNull(isPrivate)
                )
            ).execute()

            if (response.data?.UpdateMediaListEntries == null || response.hasErrors()) {
                throw Exception(response.errors?.firstOrNull()?.message ?: "Bulk update failed")
            }
        }
    }

    override suspend fun bulkAddToCustomList(
        entries: List<LibraryEntry>,
        listName: String,
        onProgress: (Int) -> Unit
    ): Result<Int> {
        val owner = currentOwnerId()
        var done = 0
        for (entry in entries) {
            if (listName in entry.customLists) {
                done++
                onProgress(done)
                continue
            }
            coroutineContext.ensureActive()
            val merged = entry.customLists + listName
            val result = safeApiCall {
                val response = apolloClient.mutation(
                    com.anisync.android.SaveMediaListEntryMutation(
                        mediaId = Optional.present(entry.mediaId),
                        customLists = Optional.present(merged)
                    )
                ).execute()
                if (response.data?.SaveMediaListEntry == null || response.hasErrors()) {
                    throw Exception(response.errors?.firstOrNull()?.message ?: "Add to list failed")
                }
            }
            when (result) {
                is Result.Success -> {
                    // Commit as each one lands, so a cancel leaves Room agreeing with AniList.
                    libraryDao.updateEntry(
                        entry.copy(customLists = merged)
                            .toEntity(entry.type ?: MediaType.ANIME)
                            .copy(ownerId = owner)
                    )
                    done++
                    onProgress(done)
                }
                is Result.Error -> return if (done > 0) Result.Success(done) else result
            }
        }
        return Result.Success(done)
    }

    override suspend fun bulkDeleteEntries(
        entries: List<LibraryEntry>,
        onProgress: (Int) -> Unit
    ): Result<Int> {
        val owner = currentOwnerId()
        var done = 0
        for (entry in entries) {
            coroutineContext.ensureActive()
            val result = safeApiCall {
                val response = apolloClient.mutation(
                    com.anisync.android.DeleteMediaListEntryMutation(id = Optional.present(entry.id))
                ).execute()
                if (response.data?.DeleteMediaListEntry?.deleted != true || response.hasErrors()) {
                    throw Exception(response.errors?.firstOrNull()?.message ?: "Delete failed")
                }
            }
            when (result) {
                is Result.Success -> {
                    libraryDao.deleteByMediaId(owner, entry.mediaId)
                    freshness.forgetEntityPages(owner)
                    done++
                    onProgress(done)
                }
                is Result.Error -> return if (done > 0) Result.Success(done) else result
            }
        }
        return Result.Success(done)
    }

    override suspend fun deleteCustomList(customList: String, type: MediaType): Result<Unit> {
        return safeApiCall {
            val response = apolloClient.mutation(
                com.anisync.android.DeleteCustomListMutation(
                    customList = customList,
                    type = type
                )
            ).execute()

            if (response.data?.DeleteCustomList?.deleted == true && !response.hasErrors()) {
                // Success - trigger refresh to update local data
            } else {
                val errorMessage = response.errors?.firstOrNull()?.message ?: "Delete custom list failed"
                throw Exception(errorMessage)
            }
        }
    }

    override suspend fun createCustomList(customList: String, type: MediaType): Result<Unit> {
        return safeApiCall {
            val isAnime = type == MediaType.ANIME
            
            // Get the full stored order (may contain status: entries)
            val currentOrder = if (isAnime) appSettings.animeListOrder.value else appSettings.mangaListOrder.value
            
            // Only real custom lists go to AniList. The status tabs and the All tab sit in the order too.
            val apiList = LibraryTabs.customListsWith(currentOrder, customList)
            
            // Full order for local storage — append new list at end
            val fullOrder = if (customList !in currentOrder) {
                currentOrder + customList
            } else {
                currentOrder
            }
            
            val response = apolloClient.mutation(
                com.anisync.android.UpdateCustomListsMutation(
                    animeCustomLists = if (isAnime) Optional.present(apiList) else Optional.absent(),
                    mangaCustomLists = if (!isAnime) Optional.present(apiList) else Optional.absent()
                )
            ).execute()

            if (response.hasErrors()) {
                val errorMessage = response.errors?.firstOrNull()?.message ?: "Create custom list failed"
                throw Exception(errorMessage)
            } else {
                // Update local so it doesn't blink out before a refresh
                if (isAnime) {
                    appSettings.setAnimeListOrder(fullOrder)
                } else {
                    appSettings.setMangaListOrder(fullOrder)
                }
            }
        }
    }

}
