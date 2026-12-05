package com.anisync.android.data

import com.anisync.android.domain.TitleSet
import kotlinx.coroutines.CancellationException
import com.anisync.android.RemoveFollowerMutation
import com.anisync.android.data.util.InflightTracker
import com.anisync.android.GetFullUserProfileQuery
import com.anisync.android.GetUserFavoritesQuery
import com.anisync.android.GetUserFollowStateQuery
import com.anisync.android.GetViewerQuery
import com.anisync.android.ToggleUserFollowMutation
import com.anisync.android.data.account.AccountStore
import com.anisync.android.data.freshness.FreshnessKey
import com.anisync.android.data.freshness.FreshnessStore
import com.anisync.android.data.freshness.Lifetimes
import com.anisync.android.data.local.dao.UserProfileDao
import com.anisync.android.data.local.toDomain
import com.anisync.android.data.local.toEntity
import com.anisync.android.data.mapper.mapFuzzyDateToLong
import com.anisync.android.data.mapper.toDomainStatus
import com.anisync.android.data.util.dataOrThrow
import com.anisync.android.data.util.safeApiCall
import com.anisync.android.fragment.FavoriteCharacterFields
import com.anisync.android.fragment.FavoriteStaffFields
import com.anisync.android.fragment.MediaCardFields
import android.os.SystemClock
import android.os.Trace
import com.anisync.android.domain.ActivityRoot
import com.anisync.android.domain.CachePolicy
import com.anisync.android.domain.FollowChange
import com.anisync.android.domain.FollowState
import com.anisync.android.domain.LibraryEntry
import com.anisync.android.domain.LibraryStatus
import com.anisync.android.domain.LoadedProfile
import com.anisync.android.domain.ProfileRefreshTimings
import com.anisync.android.domain.ProfileRepository
import com.anisync.android.domain.Result
import com.anisync.android.domain.UserProfile
import com.anisync.android.type.UserPrivacy
import com.apollographql.apollo.ApolloClient
import com.apollographql.apollo.api.Optional
import com.apollographql.cache.normalized.FetchPolicy
import com.apollographql.cache.normalized.fetchPolicy
import com.apollographql.cache.normalized.isFromCache
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import javax.inject.Inject
import com.anisync.android.data.mapper.toDomain as activityFieldsToDomain

class ProfileRepositoryImpl @Inject constructor(
    private val apolloClient: ApolloClient,
    private val userProfileDao: UserProfileDao,
    private val notificationBadgeStore: NotificationBadgeStore,
    private val accountStore: AccountStore,
    private val freshness: FreshnessStore
) : ProfileRepository {

    /**
     * Shares one in-flight request between concurrent callers asking for the same thing.
     *
     * This used to be a per-key mutex, which serialised callers and then ran the block again for
     * each of them: the second caller waited for the first and still issued its own request.
     * [InflightTracker] hands them the first caller's result instead.
     */
    private val inflight = InflightTracker()

    private suspend fun <T> dedupe(key: String, block: suspend () -> T): T =
        inflight.deduplicate(key, block = block)

    private fun CachePolicy.toFetchPolicy(): FetchPolicy = when (this) {
        CachePolicy.CacheFirst -> FetchPolicy.CacheFirst
        CachePolicy.NetworkOnly -> FetchPolicy.NetworkOnly
        CachePolicy.NetworkFirst -> FetchPolicy.NetworkFirst
    }

    /** Whether each signed-in account takes follow requests. The saved profile does not keep it. */
    private val ownTakesRequests = MutableStateFlow<Map<Int, Boolean>>(emptyMap())

    /** The follow state a profile read over the network came with, for the follow check right behind it. */
    private val followMemory = FollowStateMemory()

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observeProfile(): Flow<UserProfile?> {
        // Re-subscribe per active account so the own-profile cache is account-scoped (the row's
        // primary key is the user id), and switching accounts shows the right cached profile.
        return accountStore.activeAccount
            .flatMapLatest { account ->
                userProfileDao.observe(account?.id ?: -1)
            }
            .map { entity -> entity?.toDomain() }
            .combine(ownTakesRequests) { profile, takes ->
                profile?.copy(takesFollowRequests = takes[profile.id] == true)
            }
    }

    override suspend fun fetchUserProfile(username: String, forceNetwork: Boolean): Result<LoadedProfile> =
        dedupe("profile:${username}:$forceNetwork") {
        safeApiCall {
            val isOwnProfile = username.isBlank()
            val owner = freshness.owner()

            // Resolve the userId up front when we can. The own profile reuses its
            // cached id; a cold first launch with no cache pays a one-time
            // GetViewer to learn id + name. Target profiles are addressed by name,
            // their id being unknown until User resolves.
            var knownUserId: Int? = null
            var queryName: String? = null
            if (isOwnProfile) {
                knownUserId = accountStore.activeAccount.value?.id?.takeIf { it > 0 }
                if (knownUserId == null) {
                    val viewerResponse = apolloClient.query(GetViewerQuery())
                        .fetchPolicy(FetchPolicy.NetworkOnly)
                        .execute()
                    val viewer = viewerResponse.data?.Viewer
                        ?: throw Exception("Unable to get current user")
                    knownUserId = viewer.id
                    queryName = viewer.name
                }
            } else {
                queryName = username
            }

            val policy = if (forceNetwork) FetchPolicy.NetworkOnly else FetchPolicy.CacheFirst

            val profileQueryStart = SystemClock.elapsedRealtime()
            val profileRequestedAt = System.currentTimeMillis()
            Trace.beginSection("AniSync.Profile.Query.FullProfile")
            val response = try {
                apolloClient.query(
                    GetFullUserProfileQuery(
                        userId = knownUserId?.let { Optional.present(it) } ?: Optional.absent(),
                        name = queryName?.let { Optional.present(it) } ?: Optional.absent(),
                        // Own-profile path piggybacks viewer fields so the notification
                        // badge updates without a separate GetViewer round-trip.
                        includeViewer = Optional.present(isOwnProfile)
                    )
                )
                    .fetchPolicy(policy)
                    .execute()
            } finally {
                Trace.endSection()
            }
            val profileQueryMs = SystemClock.elapsedRealtime() - profileQueryStart

            // A transport or parse failure leaves data AND errors null, so hasErrors() is false and
            // the null-User branch below would report a missing user for what is really an HTTP
            // status. That is how a hard 400 read as "User not found" for months.
            response.exception?.let { throw it }

            if (response.hasErrors()) {
                val firstError = response.errors?.firstOrNull()?.message
                throw Exception(firstError ?: "Failed to load user profile")
            }

            val user = response.data?.User
                ?: throw Exception("User not found: @${queryName ?: knownUserId}")

            // The response carries the viewer's follow state too, so the follow check that opens
            // right behind a first visit has nothing left to ask. A read from the cache says
            // nothing new, that one is asked for.
            if (!isOwnProfile && !response.isFromCache) {
                followMemory.remember(
                    user.id,
                    FollowState(
                        isFollowing = user.isFollowing ?: false,
                        isFollower = user.isFollower ?: false,
                        isRequested = user.isFollowRequested ?: false,
                        takesRequests = user.privacy == UserPrivacy.FOLLOWER_REQUESTS
                    )
                )
            }

            // Refresh the notification badge from the piggy-backed Viewer block, but only when
            // this read went to the network. A cached Viewer block carries whatever count was true
            // when it was stored, and feeding that to the badge is what used to resurrect an inbox
            // the user had just marked read.
            if (policy == FetchPolicy.NetworkOnly) {
                response.data?.Viewer?.unreadNotificationCount?.let {
                    notificationBadgeStore.setFromServer(it, profileRequestedAt)
                }
            }

            // Page-1 favourites preview only — the eager all-pages fan-out is gone.
            // The Favorites tab pulls the remaining anime pages on demand via getFavoriteAnime(),
            // so a profile load/refresh costs a single request. Favourite cards show only objective
            // media fields (title / cover / type / release date) — matching AniList's own favourites,
            // which don't surface the viewer's list status/progress.
            val favorites = user.favourites?.anime?.nodes?.filterNotNull()?.map { it.mediaCardFields.toFavoriteEntry() }.orEmpty()

            // Activities are a follow-up rather than part of the profile response: together they
            // cost 611 against AniList's 500 query-complexity budget (see GetFullUserProfile).
            val activitiesStart = SystemClock.elapsedRealtime()
            val rawActivities = mutableListOf<com.anisync.android.fragment.ActivityFields>()
            Trace.beginSection("AniSync.Profile.Query.UserActivities")
            // A failure here costs the Activity tab only, so the profile still loads (X7). A locked
            // profile has no activity to show the viewer, so it is not asked for.
            val isLocked = user.isLocked == true
            val activitiesResponse = if (isLocked) null else try {
                apolloClient.query(activityPagesQuery(user.id, setOf(ActivityRoot.ALL)))
                    .fetchPolicy(policy)
                    .execute()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.w("ProfileRepository", "Activities did not load", e)
                null
            } finally {
                Trace.endSection()
            }
            val activitiesFailed = !isLocked && activitiesResponse?.data == null
            activitiesResponse?.data?.activityFields()?.let { rawActivities.addAll(it) }
            val activitiesMs = SystemClock.elapsedRealtime() - activitiesStart

            val activities = rawActivities
                .mapNotNull { it.activityFieldsToDomain() }
                .distinctBy { it.id }
                .sortedWith(
                    compareByDescending<com.anisync.android.domain.UserActivity> { it.isPinned }
                        .thenByDescending { it.timestamp }
                )

            val stats = user.statistics?.anime
            val mangaStats = user.statistics?.manga
            val minutesWatched = stats?.minutesWatched ?: 0
            val daysWatched = minutesWatched / 1440f

            // Parse anime status counts
            val statusCounts = stats?.statuses?.filterNotNull()?.associate { 
                it.status to (it.count ?: 0) 
            } ?: emptyMap()
            
            val animeStatusCounts = com.anisync.android.domain.AnimeStatusCounts(
                watching = statusCounts[com.anisync.android.type.MediaListStatus.CURRENT] ?: 0,
                completed = statusCounts[com.anisync.android.type.MediaListStatus.COMPLETED] ?: 0,
                onHold = statusCounts[com.anisync.android.type.MediaListStatus.PAUSED] ?: 0,
                dropped = statusCounts[com.anisync.android.type.MediaListStatus.DROPPED] ?: 0,
                planning = statusCounts[com.anisync.android.type.MediaListStatus.PLANNING] ?: 0
            )
            
            val topGenres = stats?.genres?.filterNotNull()?.map { genre ->
                com.anisync.android.domain.GenreStat(
                    genre = genre.genre ?: "Unknown",
                    count = genre.count ?: 0,
                    meanScore = genre.meanScore?.toFloat() ?: 0f
                )
            } ?: emptyList()

            // Favorites already fetched in parallel with activities above.

            val overviewManga = user.favourites?.manga?.nodes?.filterNotNull()
                ?.map { it.mediaCardFields.toFavoriteEntry(withEpisodes = false) }
                ?: emptyList()

            val overviewCharacters = user.favourites?.characters?.nodes?.filterNotNull()
                ?.map { it.favoriteCharacterFields.toFavoriteCharacter() }
                ?: emptyList()

            val overviewStaff = user.favourites?.staff?.nodes?.filterNotNull()
                ?.map { it.favoriteStaffFields.toFavoriteStaff() }
                ?: emptyList()

            val overviewStudios = user.favourites?.studios?.nodes?.filterNotNull()?.map { studio ->
                com.anisync.android.domain.StudioInfo(
                    id = studio.id,
                    name = studio.name
                )
            } ?: emptyList()

            val profile = UserProfile(
                id = user.id ?: 0,
                name = user.name ?: "Unknown",
                profileColor = user.options?.profileColor,
                avatarUrl = user.avatar?.large,
                bannerUrl = user.bannerImage,
                about = user.about,
                aboutMarkdown = user.aboutRaw,
                activeAt = user.updatedAt?.toLong()?.times(1000),
                animeCount = stats?.count ?: 0,
                daysWatched = daysWatched,
                mangaCount = mangaStats?.count ?: 0,
                chaptersRead = mangaStats?.chaptersRead ?: 0,
                meanScore = stats?.meanScore?.toFloat() ?: 0f,
                animeStatusCounts = animeStatusCounts,
                favoriteAnime = favorites,
                activities = activities,
                topGenres = topGenres,
                favoriteMangaOverview = overviewManga,
                favoriteCharactersOverview = overviewCharacters,
                favoriteStaffOverview = overviewStaff,
                favoriteStudiosOverview = overviewStudios,
                donatorTier = user.donatorTier ?: 0,
                donatorBadge = user.donatorBadge,
                moderatorRoles = user.moderatorRoles?.filterNotNull()?.map { it.name } ?: emptyList(),
                createdAt = user.createdAt?.toLong()?.times(1000),
                isLocked = isLocked,
                takesFollowRequests = user.privacy == UserPrivacy.FOLLOWER_REQUESTS,
                previousNames = user.previousNames?.filterNotNull()
                    ?.mapNotNull { previous ->
                        previous.name?.takeIf { it.isNotBlank() }?.let {
                            com.anisync.android.domain.PreviousName(it, previous.createdAt?.toLong()?.times(1000))
                        }
                    }
                    .orEmpty()
            )

            val timings = ProfileRefreshTimings(
                profileQueryMs = profileQueryMs,
                activitiesQueryMs = activitiesMs,
                // Favourites are page-1 only on the hot path now; the rest loads
                // lazily from the Favorites tab, so there's no fan-out to time here.
                favoritesTotalMs = 0L,
                favoritesFirstPageMs = 0L,
                favoritesRestMs = 0L,
                favoritesPageCount = 1
            )
            if (isOwnProfile) ownTakesRequests.update { it + (profile.id to profile.takesFollowRequests) }
            // A profile counts as fetched when it and its feed both came over the network. A cache hit
            // or a feed that failed leaves the time alone, so the next open revalidates it (#88).
            val fromCache = response.isFromCache || activitiesFailed || activitiesResponse?.isFromCache == true
            freshness.recordAnswer(FreshnessKey.profile(profile.id), fromCache, owner)
            LoadedProfile(profile, activitiesFailed, timings)
        }
    }

    override suspend fun refreshProfile(username: String, forceNetwork: Boolean): Result<Unit> {
        return when (val r = refreshProfileTimed(username, forceNetwork)) {
            is Result.Success -> Result.Success(Unit)
            is Result.Error -> r
        }
    }

    override suspend fun refreshProfileTimed(
        username: String,
        forceNetwork: Boolean
    ): Result<LoadedProfile> {
        return when (val result = fetchUserProfile(username, forceNetwork)) {
            is Result.Success -> {
                val loaded = result.data
                // Activities that did not load would otherwise replace the saved ones with nothing.
                val kept = if (loaded.activitiesFailed) {
                    userProfileDao.get(loaded.profile.id)?.let { loaded.profile.copy(activities = it.activities) } ?: loaded.profile
                } else {
                    loaded.profile
                }
                userProfileDao.insert(kept.toEntity())
                Result.Success(loaded.copy(profile = kept))
            }
            is Result.Error -> result
        }
    }

    override suspend fun updateAbout(about: String): Result<Unit> {
        return safeApiCall {
            val response = apolloClient.mutation(
                com.anisync.android.UpdateAboutMutation(about = Optional.present(about))
            ).execute()

            if (response.hasErrors()) {
                throw Exception(response.errors?.first()?.message ?: "Failed to update profile")
            }

            // Refresh profile to update local cache
            refreshProfile("")
        }
    }

    private suspend fun fetchFavoritesTimed(
        userId: Int,
        policy: FetchPolicy = FetchPolicy.NetworkOnly,
        // Page 1 served from the calling `GetUserProfile` response when the
        // caller already paid for it inline. `null` falls back to issuing
        // `GetUserFavoritesQuery(page=1)` separately.
        seedPageOne: FavoritesPage? = null
    ): FavoritesResult {
        // Fetch page 1 sequentially to learn `lastPage`, then fan out the
        // remaining pages with a bounded Semaphore so the refresh latency is
        // O(slowest page) instead of O(total pages).
        val firstPageStart = SystemClock.elapsedRealtime()
        val firstPage = if (seedPageOne != null) {
            seedPageOne
        } else {
            try {
                Trace.beginSection("AniSync.Profile.Query.Favorites.Page1")
                try {
                    fetchFavoritesPage(userId, 1, policy)
                } finally {
                    Trace.endSection()
                }
            } catch (e: Exception) {
                android.util.Log.e("ProfileRepository", "Error fetching favorites page 1", e)
                return FavoritesResult(emptyList(), 0, SystemClock.elapsedRealtime() - firstPageStart, 0L)
            }
        }
        // Seeded calls cost zero ms; only count real network time.
        val firstPageMs = if (seedPageOne != null) 0L else SystemClock.elapsedRealtime() - firstPageStart

        val lastPage = firstPage.lastPage ?: 1
        if (lastPage <= 1) {
            return FavoritesResult(firstPage.entries, 1, firstPageMs, 0L)
        }

        val concurrencyLimit = Semaphore(permits = 4)
        val restStart = SystemClock.elapsedRealtime()
        val rest = coroutineScope {
            (2..lastPage).map { page ->
                async {
                    concurrencyLimit.withPermit {
                        Trace.beginSection("AniSync.Profile.Query.Favorites.Page$page")
                        try {
                            fetchFavoritesPage(userId, page, policy).entries
                        } catch (e: Exception) {
                            android.util.Log.e(
                                "ProfileRepository",
                                "Error fetching favorites page $page",
                                e
                            )
                            emptyList()
                        } finally {
                            Trace.endSection()
                        }
                    }
                }
            }.awaitAll()
        }
        val restMs = SystemClock.elapsedRealtime() - restStart

        val total = ArrayList<LibraryEntry>(firstPage.entries.size + rest.sumOf { it.size })
        total.addAll(firstPage.entries)
        rest.forEach(total::addAll)
        return FavoritesResult(total, lastPage, firstPageMs, restMs)
    }

    private data class FavoritesResult(
        val entries: List<LibraryEntry>,
        val pageCount: Int,
        val firstPageMs: Long,
        val restMs: Long
    )

    /** A favourite carries only the media's own fields, never anyone's list progress. */
    private fun MediaCardFields.toFavoriteEntry(withEpisodes: Boolean = true): LibraryEntry = LibraryEntry(
        id = 0,
        mediaId = id,
        titleRomaji = title?.romaji,
        titleEnglish = title?.english,
        titleNative = title?.native,
        titleUserPreferred = title?.userPreferred ?: "Unknown",
        coverUrl = coverImage?.large,
        cover = com.anisync.android.domain.CoverImage.of(coverImage?.medium, coverImage?.large, coverImage?.extraLarge),
        progress = 0,
        totalEpisodes = if (withEpisodes) episodes else null,
        totalChapters = chapters,
        totalVolumes = volumes,
        type = type,
        format = format,
        mediaStartDate = mapFuzzyDateToLong(startDate?.year, startDate?.month, startDate?.day),
        status = LibraryStatus.UNKNOWN
    )

    // A favourite character has no single role, and AniList leaves role and voice actor out of the
    // favourites connection, so the tile shows the picture, the name and their best known series.
    private fun FavoriteCharacterFields.toFavoriteCharacter() = com.anisync.android.domain.CharacterInfo(
        id = id,
        nameFull = name?.userPreferred ?: "Unknown",
        nameNative = null,
        nameUserPreferred = name?.userPreferred ?: "Unknown",
        imageUrl = image?.large,
        role = "",
        series = media?.nodes?.firstOrNull()?.title?.let {
            com.anisync.android.domain.TitleSet(it.romaji, it.english, it.native, it.userPreferred)
        }
    )

    private fun FavoriteStaffFields.toFavoriteStaff() = com.anisync.android.domain.StaffDetails(
        id = id,
        name = name?.userPreferred ?: "Unknown",
        nativeName = null,
        nameUserPreferred = name?.userPreferred ?: "Unknown",
        imageUrl = image?.large,
        description = null,
        gender = null,
        age = null,
        bloodType = null,
        dateOfBirth = null,
        dateOfDeath = null,
        favourites = null,
        language = null,
        primaryOccupations = primaryOccupations?.filterNotNull() ?: emptyList(),
        yearsActive = emptyList(),
        homeTown = null,
        voicedCharacters = emptyList()
    )

    private data class FavoritesPage(val entries: List<LibraryEntry>, val lastPage: Int?)

    private suspend fun fetchFavoritesPage(
        userId: Int,
        page: Int,
        policy: FetchPolicy
    ): FavoritesPage {
        val response = apolloClient.query(
            GetUserFavoritesQuery(userId = Optional.present(userId), page = Optional.present(page))
        )
            .fetchPolicy(policy)
            .execute()

        val data = response.data?.User?.favourites?.anime
        val nodes = data?.nodes?.filterNotNull() ?: emptyList()
        val pageInfo = data?.pageInfo

        val entries = nodes.map { it.mediaCardFields.toFavoriteEntry() }

        return FavoritesPage(entries = entries, lastPage = pageInfo?.lastPage)
    }

    override suspend fun getFavoriteAnime(userId: Int, policy: CachePolicy): Result<List<LibraryEntry>> =
        dedupe("favAnime:$userId:$policy") {
            safeApiCall {
                // Page 1 + bounded fan-out for the remaining pages. Invoked only when
                // the Favorites tab opens, never on the profile load/refresh hot path.
                fetchFavoritesTimed(userId, policy.toFetchPolicy(), seedPageOne = null).entries
            }
        }

    override suspend fun getPeopleCounts(userId: Int): Result<Pair<Int?, Int?>> =
        dedupe("people-counts:$userId") {
            safeApiCall {
                val owner = freshness.owner()
                val key = FreshnessKey.peopleCounts(userId)
                // Counts move slowly. Inside their lifetime the cached answer stands, and a follow
                // made in the app forgets them (see forgetPeopleCounts).
                val policy = if (freshness.isFresh(key, Lifetimes.PEOPLE_COUNTS, owner)) {
                    FetchPolicy.CacheFirst
                } else {
                    FetchPolicy.NetworkFirst
                }
                val response = apolloClient.query(com.anisync.android.GetUserPeopleCountsQuery(userId = userId))
                    .fetchPolicy(policy)
                    .execute()
                if (response.hasErrors()) {
                    throw Exception(response.errors?.first()?.message ?: "Unknown API Error")
                }
                val data = response.data ?: throw Exception("Empty response data")
                freshness.recordAnswer(key, response.isFromCache, owner)
                data.following?.pageInfo?.total to data.followers?.pageInfo?.total
            }
        }

    /** A follow changes the count on both profiles, so neither is read from the cache until it is asked again. */
    private fun forgetPeopleCounts(userId: Int) {
        freshness.forget(FreshnessKey.peopleCounts(userId))
        accountStore.activeAccount.value?.id?.takeIf { it > 0 }?.let { freshness.forget(FreshnessKey.peopleCounts(it)) }
    }

    override suspend fun getFavoritesOfKind(
        userId: Int,
        kind: com.anisync.android.domain.FavoriteKind,
        policy: CachePolicy
    ): Result<com.anisync.android.domain.FavoriteKindItems> = dedupe("favorites:$userId:$kind:$policy") {
        safeApiCall {
            val manga = mutableListOf<LibraryEntry>()
            val characters = mutableListOf<com.anisync.android.domain.CharacterInfo>()
            val staff = mutableListOf<com.anisync.android.domain.StaffDetails>()
            val studios = mutableListOf<com.anisync.android.domain.StudioInfo>()
            var page = 1
            while (page <= MAX_FAVORITE_PAGES) {
                val response = apolloClient.query(
                    com.anisync.android.GetUserFavoriteKindQuery(
                        userId = Optional.present(userId),
                        page = Optional.present(page),
                        manga = Optional.present(kind == com.anisync.android.domain.FavoriteKind.MANGA),
                        characters = Optional.present(kind == com.anisync.android.domain.FavoriteKind.CHARACTERS),
                        staff = Optional.present(kind == com.anisync.android.domain.FavoriteKind.STAFF),
                        studios = Optional.present(kind == com.anisync.android.domain.FavoriteKind.STUDIOS)
                    )
                ).fetchPolicy(policy.toFetchPolicy()).execute()
                if (response.hasErrors()) {
                    throw Exception(response.errors?.first()?.message ?: "Unknown API Error")
                }
                val favourites = response.data?.User?.favourites ?: break
                val hasNext = when (kind) {
                    com.anisync.android.domain.FavoriteKind.MANGA -> {
                        favourites.manga?.nodes?.filterNotNull()?.forEach { manga += it.mediaCardFields.toFavoriteEntry(withEpisodes = false) }
                        favourites.manga?.pageInfo?.hasNextPage == true
                    }
                    com.anisync.android.domain.FavoriteKind.CHARACTERS -> {
                        favourites.characters?.nodes?.filterNotNull()?.forEach { characters += it.favoriteCharacterFields.toFavoriteCharacter() }
                        favourites.characters?.pageInfo?.hasNextPage == true
                    }
                    com.anisync.android.domain.FavoriteKind.STAFF -> {
                        favourites.staff?.nodes?.filterNotNull()?.forEach { staff += it.favoriteStaffFields.toFavoriteStaff() }
                        favourites.staff?.pageInfo?.hasNextPage == true
                    }
                    com.anisync.android.domain.FavoriteKind.STUDIOS -> {
                        favourites.studios?.nodes?.filterNotNull()?.forEach { studio ->
                            studios += com.anisync.android.domain.StudioInfo(id = studio.id, name = studio.name)
                        }
                        favourites.studios?.pageInfo?.hasNextPage == true
                    }
                }
                if (!hasNext) break
                page++
            }
            com.anisync.android.domain.FavoriteKindItems(
                manga = manga.distinctBy { it.mediaId },
                characters = characters.distinctBy { it.id },
                staff = staff.distinctBy { it.id },
                studios = studios.distinctBy { it.id }
            )
        }
    }

    override suspend fun getSocialData(
        userId: Int,
        page: Int,
        policy: CachePolicy,
        sort: com.anisync.android.type.UserSort?,
        lists: Set<com.anisync.android.domain.SocialList>
    ): Result<com.anisync.android.domain.UserSocialPage> = dedupe("social:$userId:$page:$policy:$sort:$lists") {
        safeApiCall {
            val response = apolloClient.query(
                com.anisync.android.GetUserSocialDataQuery(
                    userId = userId,
                    page = Optional.present(page),
                    sort = Optional.presentIfNotNull(sort?.let { listOf(it) }),
                    withFollowing = Optional.present(com.anisync.android.domain.SocialList.FOLLOWING in lists),
                    withFollowers = Optional.present(com.anisync.android.domain.SocialList.FOLLOWERS in lists),
                    withMutuals = Optional.present(com.anisync.android.domain.SocialList.MUTUALS in lists),
                    withThreads = Optional.present(com.anisync.android.domain.SocialList.THREADS in lists),
                    withComments = Optional.present(com.anisync.android.domain.SocialList.COMMENTS in lists)
                )
            )
            .fetchPolicy(policy.toFetchPolicy())
            .execute()

            if (response.hasErrors()) {
                throw Exception(response.errors?.first()?.message ?: "Unknown API Error")
            }

            val data = response.data ?: throw Exception("Empty response data")

            val following = data.following?.following?.filterNotNull()?.map {
                com.anisync.android.domain.SocialUser(
                    id = it.id,
                    name = it.name,
                    avatarUrl = it.avatar?.large,
                    isFollowing = it.isFollowing == true,
                    isFollowRequested = it.isFollowRequested == true,
                    takesFollowRequests = it.privacy == UserPrivacy.FOLLOWER_REQUESTS
                )
            } ?: emptyList()

            val followers = data.followers?.followers?.filterNotNull()?.map {
                com.anisync.android.domain.SocialUser(
                    id = it.id,
                    name = it.name,
                    avatarUrl = it.avatar?.large,
                    isFollowing = it.isFollowing == true,
                    isFollowRequested = it.isFollowRequested == true,
                    takesFollowRequests = it.privacy == UserPrivacy.FOLLOWER_REQUESTS
                )
            } ?: emptyList()

            val mutuals = data.mutuals?.mutualFollowers?.filterNotNull()?.map {
                com.anisync.android.domain.SocialUser(
                    id = it.id,
                    name = it.name,
                    avatarUrl = it.avatar?.large,
                    isFollowing = it.isFollowing == true,
                    isFollowRequested = it.isFollowRequested == true,
                    takesFollowRequests = it.privacy == UserPrivacy.FOLLOWER_REQUESTS
                )
            } ?: emptyList()

            val threads = data.threads?.threads?.filterNotNull()?.map { thread ->
                com.anisync.android.domain.ForumThread(
                    id = thread.id,
                    title = thread.title ?: "",
                    body = null,
                    replyCount = thread.replyCount ?: 0,
                    viewCount = thread.viewCount ?: 0,
                    likeCount = thread.likeCount ?: 0,
                    isLiked = thread.isLiked ?: false,
                    isSubscribed = thread.isSubscribed ?: false,
                    isLocked = thread.isLocked ?: false,
                    isSticky = thread.isSticky ?: false,
                    authorId = thread.user?.id ?: 0,
                    authorName = thread.user?.name ?: "Unknown",
                    authorAvatarUrl = thread.user?.avatar?.large,
                    authorDonatorTier = thread.user?.donatorTier ?: 0,
                    authorDonatorBadge = thread.user?.donatorBadge,
                    repliedAt = thread.repliedAt?.toLong(),
                    replyUserName = thread.replyUser?.name,
                    replyUserAvatarUrl = thread.replyUser?.avatar?.large,
                    replyCommentId = thread.replyCommentId,
                    categories = thread.categories?.filterNotNull()?.map {
                        com.anisync.android.domain.ForumCategory(
                            id = it.id,
                            name = it.name ?: ""
                        )
                    } ?: emptyList(),
                    createdAt = thread.createdAt.toLong(),
                    updatedAt = thread.updatedAt.toLong(),
                    siteUrl = thread.siteUrl,
                    mediaTitle = null,
                    mediaCoverUrl = null
                )
            } ?: emptyList()

            val comments = data.comments?.threadComments?.filterNotNull()?.map { comment ->
                com.anisync.android.domain.SocialThreadComment(
                    id = comment.id,
                    threadId = comment.thread?.id ?: 0,
                    threadTitle = comment.thread?.title ?: "",
                    commentHtml = comment.comment,
                    likeCount = comment.likeCount,
                    isLiked = comment.isLiked ?: false,
                    createdAt = comment.createdAt.toLong(),
                    authorId = comment.user?.id ?: 0,
                    authorName = comment.user?.name ?: "Unknown",
                    authorAvatarUrl = comment.user?.avatar?.large
                )
            } ?: emptyList()

            com.anisync.android.domain.UserSocialPage(
                data = com.anisync.android.domain.UserSocialData(
                    following = following,
                    followers = followers,
                    mutuals = mutuals,
                    threads = threads,
                    comments = comments
                ),
                followingTotal = data.following?.pageInfo?.total,
                followersTotal = data.followers?.pageInfo?.total,
                mutualsTotal = data.mutuals?.pageInfo?.total,
                followingHasNextPage = data.following?.pageInfo?.hasNextPage == true,
                followersHasNextPage = data.followers?.pageInfo?.hasNextPage == true,
                mutualsHasNextPage = data.mutuals?.pageInfo?.hasNextPage == true,
                threadsHasNextPage = data.threads?.pageInfo?.hasNextPage == true,
                commentsHasNextPage = data.comments?.pageInfo?.hasNextPage == true
            )
        }
    }

    override suspend fun getFollowState(userId: Int, policy: CachePolicy): Result<FollowState> {
        // A first visit's profile response already carried it. A pull asks the server again.
        if (policy != CachePolicy.NetworkOnly) followMemory.recall(userId)?.let { return Result.Success(it) }
        return askFollowState(userId, policy)
    }

    private suspend fun askFollowState(userId: Int, policy: CachePolicy): Result<FollowState> =
        dedupe("follow:$userId:$policy") {
            safeApiCall {
                val response = apolloClient.query(GetUserFollowStateQuery(userId = userId))
                    .fetchPolicy(policy.toFetchPolicy())
                    .execute()
                if (response.hasErrors()) {
                    throw Exception(
                        response.errors?.firstOrNull()?.message ?: "Failed to get follow state"
                    )
                }

                val user = response.data?.User
                FollowState(
                    isFollowing = user?.isFollowing ?: false,
                    isFollower = user?.isFollower ?: false,
                    isRequested = user?.isFollowRequested ?: false,
                    takesRequests = user?.privacy == UserPrivacy.FOLLOWER_REQUESTS
                )
            }
        }

    override suspend fun toggleFollow(userId: Int): Result<FollowChange> {
        return safeApiCall {
            val response = apolloClient.mutation(ToggleUserFollowMutation(userId = userId)).execute()
            if (response.hasErrors()) {
                throw Exception(response.errors?.firstOrNull()?.message ?: "Failed to toggle follow")
            }

            forgetPeopleCounts(userId)
            followMemory.forget(userId)
            val user = response.data?.ToggleFollow
            FollowChange(
                isFollowing = user?.isFollowing ?: false,
                isRequested = user?.isFollowRequested ?: false
            )
        }
    }

    override suspend fun removeFollower(userId: Int): Result<Unit> {
        return safeApiCall {
            val response = apolloClient.mutation(RemoveFollowerMutation(userId = userId)).execute()
            response.exception?.let { throw it }
            if (response.hasErrors()) {
                throw Exception(response.errors?.firstOrNull()?.message ?: "Failed to remove follower")
            }
            forgetPeopleCounts(userId)
            followMemory.forget(userId)
        }
    }

    override suspend fun getUserReviews(
        userId: Int,
        page: Int,
        policy: CachePolicy
    ): Result<com.anisync.android.domain.UserReviewsPage> = dedupe("reviews:$userId:$page:$policy") {
        safeApiCall {
            val response = apolloClient.query(
                com.anisync.android.GetUserReviewsQuery(
                    userId = userId,
                    page = Optional.present(page)
                )
            )
            .fetchPolicy(policy.toFetchPolicy())
            .execute()

            if (response.hasErrors()) {
                throw Exception(response.errors?.first()?.message ?: "Failed to fetch user reviews")
            }

            val data = response.data ?: throw Exception("Empty response data")

            val reviews = data.Page?.reviews?.filterNotNull()?.map { review ->
                com.anisync.android.domain.MediaReview(
                    id = review.id,
                    summary = review.summary ?: "",
                    body = review.body,
                    score = review.score ?: 0,
                    rating = review.rating ?: 0,
                    ratingAmount = review.ratingAmount ?: 0,
                    userRating = review.userRating?.name,
                    userName = review.user?.name ?: "Unknown",
                    userAvatarUrl = review.user?.avatar?.large,
                    createdAt = review.createdAt.toLong(),
                    mediaId = review.media?.id,
                    mediaTitle = review.media?.title?.userPreferred,
                    mediaTitles = review.media?.title?.let { TitleSet(it.romaji, it.english, it.native, it.userPreferred) },
                    mediaCoverUrl = review.media?.coverImage?.large,
                    mediaCover = com.anisync.android.domain.CoverImage.of(review.media?.coverImage?.medium, review.media?.coverImage?.large, review.media?.coverImage?.extraLarge),
                    mediaBannerUrl = review.media?.bannerImage
                )
            } ?: emptyList()

            com.anisync.android.domain.UserReviewsPage(
                reviews = reviews,
                hasNextPage = data.Page?.pageInfo?.hasNextPage == true
            )
        }
    }

    override suspend fun getUserActivitiesPage(
        userId: Int,
        page: Int,
        types: List<com.anisync.android.domain.ActivityType>,
        policy: CachePolicy
    ): Result<com.anisync.android.domain.UserActivitiesPage> {
        val apiTypes = types.mapNotNull { it.toApiActivityType() }
        return dedupe("activitiesPage:$userId:$page:${apiTypes.joinToString(",")}:$policy") {
            safeApiCall {
                val response = apolloClient.query(
                    com.anisync.android.GetUserActivitiesPageQuery(
                        userId = Optional.present(userId),
                        page = page,
                        type_in = Optional.present(apiTypes)
                    )
                )
                    .fetchPolicy(policy.toFetchPolicy())
                    .execute()

                if (response.hasErrors()) {
                    throw Exception(
                        response.errors?.firstOrNull()?.message ?: "Failed to load activities"
                    )
                }

                val pageData = response.data?.Page
                val activities = pageData?.activities
                    ?.filterNotNull()
                    ?.mapNotNull { it.activityFields.activityFieldsToDomain() }
                    ?.distinctBy { it.id }
                    ?: emptyList()

                com.anisync.android.domain.UserActivitiesPage(
                    activities = activities,
                    hasNextPage = pageData?.pageInfo?.hasNextPage == true,
                    currentPage = pageData?.pageInfo?.currentPage ?: page
                )
            }
        }
    }

    override suspend fun getUserActivityRoots(
        userId: Int,
        roots: Set<ActivityRoot>,
        policy: CachePolicy
    ): Result<List<com.anisync.android.domain.UserActivity>> {
        val asked = if (userId == accountStore.activeAccount.value?.id) roots else roots - ActivityRoot.SENT
        if (asked.isEmpty()) return Result.Success(emptyList())
        return dedupe("activityRoots:$userId:${asked.sorted().joinToString(",")}:$policy") {
            safeApiCall {
                apolloClient.query(activityPagesQuery(userId, asked))
                    .fetchPolicy(policy.toFetchPolicy())
                    .execute()
                    .dataOrThrow()
                    .activityFields()
                    .mapNotNull { it.activityFieldsToDomain() }
                    .distinctBy { it.id }
            }
        }
    }

    override suspend fun getUserDayActivities(
        userId: Int,
        fromEpochSeconds: Long,
        toEpochSeconds: Long,
        policy: CachePolicy
    ): Result<List<com.anisync.android.domain.UserActivity>> {
        return dedupe("dayActivities:$userId:$fromEpochSeconds:$policy") {
            safeApiCall {
                val response = apolloClient.query(
                    com.anisync.android.GetUserDayActivitiesQuery(
                        userId = Optional.present(userId),
                        from = fromEpochSeconds.toInt(),
                        to = toEpochSeconds.toInt()
                    )
                )
                    .fetchPolicy(policy.toFetchPolicy())
                    .execute()

                if (response.hasErrors()) {
                    throw Exception(
                        response.errors?.firstOrNull()?.message ?: "Failed to load activities"
                    )
                }

                response.data?.Page?.activities
                    ?.filterNotNull()
                    ?.mapNotNull { it.activityFields.activityFieldsToDomain() }
                    ?.distinctBy { it.id }
                    ?: emptyList()
            }
        }
    }

    /** Maps a domain activity type to the AniList query enum; UNKNOWN has no query form. */
    private fun com.anisync.android.domain.ActivityType.toApiActivityType(): com.anisync.android.type.ActivityType? =
        when (this) {
            com.anisync.android.domain.ActivityType.TEXT -> com.anisync.android.type.ActivityType.TEXT
            com.anisync.android.domain.ActivityType.MESSAGE -> com.anisync.android.type.ActivityType.MESSAGE
            com.anisync.android.domain.ActivityType.MEDIA_LIST -> com.anisync.android.type.ActivityType.MEDIA_LIST
            com.anisync.android.domain.ActivityType.UNKNOWN -> null
        }

    override suspend fun getUserAnimeList(username: String): Result<List<LibraryEntry>> =
        dedupe("animeList:$username") {
            fetchUserList(username, com.anisync.android.type.MediaType.ANIME)
        }

    override suspend fun getUserMangaList(username: String): Result<List<LibraryEntry>> =
        dedupe("mangaList:$username") {
            fetchUserList(username, com.anisync.android.type.MediaType.MANGA)
        }

    private suspend fun fetchUserList(username: String, type: com.anisync.android.type.MediaType): Result<List<LibraryEntry>> {
        return safeApiCall {
            val query = com.anisync.android.GetUserLibraryQuery(username = Optional.present(username), type = type)

            val response = apolloClient.query(query)
                .fetchPolicy(FetchPolicy.CacheFirst)
                .execute()
                .takeIf { it.data?.MediaListCollection != null }
                ?: apolloClient.query(query)
                    .fetchPolicy(FetchPolicy.NetworkOnly)
                    .execute()

            val lists = response.data?.MediaListCollection?.lists?.filterNotNull() ?: emptyList()
            // The owner's global score format, so their scores render in their own units (#78).
            val scoreFormat = response.data?.MediaListCollection?.user?.mediaListOptions?.scoreFormat
                ?.let { mapScoreFormat(it.name) }
            val entryMap = HashMap<Int, LibraryEntry>(lists.sumOf { it.entries?.size ?: 0 })

            lists.forEach { group ->
                val listName = group.name ?: return@forEach
                val isCustom = group.isCustomList ?: false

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
                            rewatches = entry.repeat ?: 0,
                            notes = entry.notes,
                            scoreFormat = scoreFormat,
                            updatedAt = entry.updatedAt?.toLong()?.times(1000L),
                            createdAt = entry.createdAt?.toLong()?.times(1000L),
                            customLists = if (isCustom) listOf(listName) else emptyList(),
                            isPrivate = entry.`private` ?: false,
                            hiddenFromStatusLists = entry.hiddenFromStatusLists ?: false,
                            genres = media?.genres?.filterNotNull().orEmpty(),
                            mediaStartDate = mapFuzzyDateToLong(media?.startDate?.year, media?.startDate?.month, media?.startDate?.day),
                            startedAt = mapFuzzyDateToLong(entry.startedAt?.year, entry.startedAt?.month, entry.startedAt?.day),
                            completedAt = mapFuzzyDateToLong(entry.completedAt?.year, entry.completedAt?.month, entry.completedAt?.day),
                            averageScore = media?.averageScore,
                            popularity = media?.popularity
                        )
                    } else if (isCustom && !existing.customLists.contains(listName)) {
                        entryMap[entryId] = existing.copy(customLists = existing.customLists + listName)
                    }
                }
            }

            entryMap.values.sortedByDescending { it.updatedAt }
        }
    }

    override suspend fun sendMessageActivity(
        recipientId: Int,
        message: String,
        isPrivate: Boolean,
        id: Int?
    ): Result<Unit> {
        return safeApiCall {
            val response = apolloClient.mutation(
                com.anisync.android.SaveMessageActivityMutation(
                    id = if (id != null) Optional.present(id) else Optional.absent(),
                    recipientId = recipientId,
                    message = message,
                    `private` = Optional.present(isPrivate)
                )
            ).execute()
            if (response.hasErrors()) {
                throw Exception(
                    response.errors?.firstOrNull()?.message ?: "Failed to send message"
                )
            }
            Unit
        }
    }
}

/** Stops a runaway loop. Forty pages is a thousand favourites. */
private const val MAX_FAVORITE_PAGES = 40
