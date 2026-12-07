package com.anisync.android.data

import com.anisync.android.data.local.dao.LinkPreviewDao
import com.anisync.android.data.local.entity.LinkPreviewEntity
import com.anisync.android.data.util.InflightTracker
import com.anisync.android.GetSearchTaxonomyQuery
import com.anisync.android.SearchAllQuery
import com.anisync.android.SearchEverythingQuery
import com.anisync.android.SearchMediaQuery
import com.anisync.android.data.mapper.mapFuzzyDateToLong
import com.anisync.android.data.mapper.toMediaSort
import com.anisync.android.data.util.safeApiCall
import com.anisync.android.data.util.dataOrThrow
import kotlinx.coroutines.CancellationException
import com.anisync.android.domain.GroupedSearchResults
import com.anisync.android.domain.LibraryEntry
import com.anisync.android.domain.LibraryStatus
import com.anisync.android.domain.MediaTag
import com.anisync.android.domain.Result
import com.anisync.android.domain.map
import com.anisync.android.domain.SearchEverythingResult
import com.anisync.android.domain.SearchFilters
import com.anisync.android.domain.SearchPage
import com.anisync.android.domain.SearchRepository
import com.anisync.android.domain.SearchResult
import com.anisync.android.domain.SearchSort
import com.anisync.android.fragment.MediaCardFields
import com.anisync.android.type.MediaSort
import com.anisync.android.type.MediaType
import com.anisync.android.type.ModRole
import com.apollographql.apollo.ApolloClient
import com.apollographql.apollo.api.Optional
import com.apollographql.cache.normalized.FetchPolicy
import com.apollographql.cache.normalized.doNotStore
import com.apollographql.cache.normalized.fetchPolicy
import javax.inject.Inject
import javax.inject.Singleton
import java.util.concurrent.ConcurrentHashMap

@Singleton
class SearchRepositoryImpl @Inject constructor(
    private val apolloClient: ApolloClient,
    private val appSettings: AppSettings,
    private val linkPreviewDao: LinkPreviewDao,
) : SearchRepository {

    /**
     * Resolves the `isAdult` query filter. The per-search [AdultMode] chip takes precedence; when it
     * is [AdultMode.ANY] (the default) the global "show adult content" preference acts as a floor, so
     * a user with adult content off never sees 18+ results unless they explicitly ask for them via
     * the chip. This is the fix for the previously-inert toggle. AniList's account also says whether
     * search and quick search take in 18+ titles by default, and leaves applying that to each app.
     */
    private fun resolveAdultFilter(
        mode: com.anisync.android.domain.AdultMode,
        quickSearch: Boolean,
    ): Optional<Boolean?> {
        val includeByDefault =
            if (quickSearch) appSettings.adultInQuickSearch.value else appSettings.adultInSearch.value
        return resolveAdultIsAdult(mode, appSettings.showAdultContent.value, includeByDefault)
            ?.let { Optional.present(it) } ?: Optional.absent()
    }

    private fun SearchFilters.sortFor(type: MediaType, query: String): MediaSort =
        sort.toMediaSort(type, appSettings.titleLanguage.value, hasQuery = query.isNotBlank())

    @Volatile private var cachedGenres: List<String>? = null
    @Volatile private var cachedTags: List<MediaTag>? = null

    /** A re-triggered identical search joins the request in flight instead of issuing a second. */
    private val inflight = InflightTracker()
    private val randomPageSelections = ConcurrentHashMap<String, MutableSet<Int>>()

    /** Pick a page from the full filtered AniList result set, without shuffling only the loaded page. */
    private fun randomPage(key: String, totalPages: Int, logicalPage: Int): Int =
        synchronized(randomPageSelections) {
            val used = randomPageSelections.getOrPut(key) { mutableSetOf() }
            if (logicalPage == 1) used.clear()
            if (used.size >= totalPages) used.clear()
            val selected = (1..totalPages).filterNot { it in used }.random()
            used.add(selected)
            selected
        }

    private suspend fun <T> dedupe(key: String, block: suspend () -> T): T =
        inflight.deduplicate(key, block = block)

    override suspend fun searchMedia(
        query: String,
        type: MediaType,
        filters: SearchFilters,
        page: Int,
        perPage: Int
    ): Result<SearchPage> {
        return safeApiCall {
            val randomSort = filters.sort.column == com.anisync.android.domain.SearchSortColumn.RANDOM
            suspend fun fetchPage(requestPage: Int) = apolloClient.query(
                SearchMediaQuery(
                    search = if (query.isBlank()) Optional.absent() else Optional.present(query),
                    type = Optional.present(type),
                    page = Optional.present(requestPage),
                    perPage = Optional.present(perPage),
                    sort = Optional.present(listOf(filters.sortFor(type, query))),
                    genre_in = filters.genresIncluded.toOptionalList(),
                    genre_not_in = filters.genresExcluded.toOptionalList(),
                    tag_in = filters.tagsIncluded.toOptionalList(),
                    tag_not_in = filters.tagsExcluded.toOptionalList(),
                    minimumTagRank = Optional.present(filters.minimumTagRank),
                    format_in = filters.formats.toOptionalList(),
                    status_in = filters.statuses.toOptionalList(),
                    source_in = filters.sources.toOptionalList(),
                    startDate_greater = filters.startDateFloor(),
                    startDate_lesser = filters.startDateCeiling(),
                    season = filters.season?.let { Optional.present(it) } ?: Optional.absent(),
                    seasonYear = filters.seasonYear()?.let { Optional.present(it) } ?: Optional.absent(),
                    weightedScore = filters.score.exact(),
                    weightedScore_greater = filters.score.greater(),
                    weightedScore_lesser = filters.score.lesser(),
                    episodes = filters.episodes.exact(),
                    episodes_greater = filters.episodes.greater(),
                    episodes_lesser = filters.episodes.lesser(),
                    chapters = filters.chapters.exact(),
                    chapters_greater = filters.chapters.greater(),
                    chapters_lesser = filters.chapters.lesser(),
                    countryOfOrigin = filters.country?.let { Optional.present(it.code) } ?: Optional.absent(),
                    isAdult = resolveAdultFilter(filters.adultMode, quickSearch = true),
                    onList = if (type == MediaType.ANIME && filters.hideMyAnime) Optional.present(false) else Optional.absent()
                )
            ).fetchPolicy(FetchPolicy.NetworkOnly).doNotStore(true).execute()

            val firstResponse = if (randomSort) fetchPage(1) else null
            val firstPageInfo = firstResponse?.data?.Page?.pageInfo
            val totalItems = firstPageInfo?.total ?: perPage
            val totalPages = ((totalItems + perPage - 1) / perPage).coerceAtLeast(1)
            val requestedPage = if (randomSort) {
                randomPage("media:$query:${type.name}:${filters.hashCode()}:$perPage", totalPages, page)
            } else page
            val response = if (randomSort && requestedPage == 1) firstResponse!! else fetchPage(requestedPage)
            val pageData = response.data?.Page
            val pageInfo = pageData?.pageInfo
            val mappedEntries = pageData?.media?.filterNotNull()?.map { it.toLibraryEntry() } ?: emptyList()
            persistSearchPreviews(mappedEntries)
            val entries = if (randomSort) mappedEntries.shuffled() else mappedEntries
            SearchPage(
                entries = entries,
                total = pageInfo?.total ?: entries.size,
                hasNextPage = if (randomSort) page < totalPages else pageInfo?.hasNextPage ?: false,
                currentPage = if (randomSort) page else pageInfo?.currentPage ?: page
            )
        }
    }

    override suspend fun searchAll(query: String): Result<GroupedSearchResults> {
        return safeApiCall {
            val response = apolloClient.query(
                SearchAllQuery(
                    search = Optional.present(query),
                    page = Optional.present(1),
                    perPage = Optional.present(5)
                )
            )
                .fetchPolicy(FetchPolicy.NetworkOnly)
                .doNotStore(true)
                .execute()

            val data = response.data

            val characters = data?.characters?.characters?.filterNotNull()?.map { c ->
                SearchResult.CharacterResult(
                    id = c.id,
                    displayName = c.name?.userPreferred ?: c.name?.full ?: "Unknown",
                    nativeName = c.name?.native,
                    imageUrl = c.image?.medium,
                    favourites = c.favourites
                )
            } ?: emptyList()

            val staff = data?.staff?.staff?.filterNotNull()?.map { s ->
                SearchResult.StaffResult(
                    id = s.id,
                    displayName = s.name?.userPreferred ?: s.name?.full ?: "Unknown",
                    nativeName = s.name?.native,
                    imageUrl = s.image?.medium,
                    primaryOccupations = s.primaryOccupations?.filterNotNull() ?: emptyList(),
                    favourites = s.favourites
                )
            } ?: emptyList()

            val users = data?.users?.users?.filterNotNull()?.map { u ->
                SearchResult.UserResult(
                    id = u.id,
                    displayName = u.name,
                    imageUrl = u.avatar?.medium,
                    donatorTier = u.donatorTier ?: 0,
                    donatorBadge = u.donatorBadge,
                    isActiveModerator = isActiveModerator(u.moderatorRoles)
                )
            } ?: emptyList()

            val studios = data?.studios?.studios?.filterNotNull()?.map { s ->
                SearchResult.StudioResult(
                    id = s.id,
                    displayName = s.name,
                    favourites = s.favourites
                )
            } ?: emptyList()

            GroupedSearchResults(
                characters = characters,
                staff = staff,
                users = users,
                studios = studios
            )
        }
    }

    override suspend fun searchEverything(
        query: String,
        filters: SearchFilters,
        page: Int,
        perPage: Int,
        wantAnime: Boolean,
        wantManga: Boolean,
        wantEntities: Boolean,
        wantStudios: Boolean
    ): Result<SearchEverythingResult> {
        val key = "all:$query:${filters.hashCode()}:$page:$perPage:$wantAnime:$wantManga:$wantEntities:$wantStudios"
        return dedupe(key) {
            safeApiCall {
                val randomSort = filters.sort.column == com.anisync.android.domain.SearchSortColumn.RANDOM
                suspend fun fetchPage(requestPage: Int) = apolloClient.query(
                    SearchEverythingQuery(
                        search = if (query.isBlank()) Optional.absent() else Optional.present(query),
                        page = Optional.present(requestPage),
                        perPage = Optional.present(perPage),
                        wantAnime = wantAnime,
                        wantManga = wantManga,
                        wantEntities = wantEntities,
                        wantStudios = wantStudios,
                        animeSort = Optional.present(listOf(filters.sortFor(MediaType.ANIME, query))),
                        mangaSort = Optional.present(listOf(filters.sortFor(MediaType.MANGA, query))),
                        genre_in = filters.genresIncluded.toOptionalList(),
                        genre_not_in = filters.genresExcluded.toOptionalList(),
                        tag_in = filters.tagsIncluded.toOptionalList(),
                        tag_not_in = filters.tagsExcluded.toOptionalList(),
                        minimumTagRank = Optional.present(filters.minimumTagRank),
                        format_in = filters.formats.toOptionalList(),
                        status_in = filters.statuses.toOptionalList(),
                        source_in = filters.sources.toOptionalList(),
                        startDate_greater = filters.startDateFloor(),
                        startDate_lesser = filters.startDateCeiling(),
                        season = filters.season?.let { Optional.present(it) } ?: Optional.absent(),
                        seasonYear = filters.seasonYear()?.let { Optional.present(it) } ?: Optional.absent(),
                        weightedScore = filters.score.exact(),
                        weightedScore_greater = filters.score.greater(),
                        weightedScore_lesser = filters.score.lesser(),
                        episodes = filters.episodes.exact(),
                        episodes_greater = filters.episodes.greater(),
                        episodes_lesser = filters.episodes.lesser(),
                        chapters = filters.chapters.exact(),
                        chapters_greater = filters.chapters.greater(),
                        chapters_lesser = filters.chapters.lesser(),
                        countryOfOrigin = filters.country?.let { Optional.present(it.code) } ?: Optional.absent(),
                        isAdult = resolveAdultFilter(filters.adultMode, quickSearch = false),
                        animeOnList = if (filters.hideMyAnime) Optional.present(false) else Optional.absent()
                    )
                ).fetchPolicy(FetchPolicy.NetworkOnly).execute()

                val firstResponse = if (randomSort) fetchPage(1) else null
                // Treat transport/GraphQL failures as errors instead of silently converting a
                // null payload into an empty result list.
                val firstData = firstResponse?.dataOrThrow()
                val totalItems = when {
                    wantAnime -> firstData?.anime?.pageInfo?.total
                    wantManga -> firstData?.manga?.pageInfo?.total
                    else -> null
                } ?: perPage
                val totalPages = ((totalItems + perPage - 1) / perPage).coerceAtLeast(1)
                val requestedPage = if (randomSort && (wantAnime || wantManga)) {
                    randomPage(
                        "all:$query:${filters.hashCode()}:$perPage:$wantAnime:$wantManga",
                        totalPages,
                        page
                    )
                } else page
                // Random mode needs a second request when the selected page isn't page 1.
                // If that extra request is throttled or fails, keep the already successful
                // filtered first page rather than showing a misleading "no results" state.
                val response = if (randomSort && requestedPage == 1) {
                    firstResponse!!
                } else if (randomSort) {
                    try {
                        val randomResponse = fetchPage(requestedPage).also { it.dataOrThrow() }
                        // Some filtered AniList requests can return a successful GraphQL
                        // envelope with an empty media page even though page 1 reported matches.
                        // Do not turn that transient/inconsistent page response into "no results".
                        val firstPageHasResults = when {
                            wantAnime -> !firstData?.anime?.media.isNullOrEmpty()
                            wantManga -> !firstData?.manga?.media.isNullOrEmpty()
                            else -> false
                        }
                        val randomPageHasResults = when {
                            wantAnime -> !randomResponse.data?.anime?.media.isNullOrEmpty()
                            wantManga -> !randomResponse.data?.manga?.media.isNullOrEmpty()
                            else -> true
                        }
                        if (firstPageHasResults && !randomPageHasResults) firstResponse!! else randomResponse
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        firstResponse!!
                    }
                } else {
                    fetchPage(requestedPage)
                }
                val entityData = response.dataOrThrow()
                val animePage = entityData?.anime
                val mangaPage = entityData?.manga


                val animeResults = animePage?.media?.filterNotNull()
                    ?.map { it.mediaCardFields.toSearchEntry() }.orEmpty()
                val mangaResults = mangaPage?.media?.filterNotNull()
                    ?.map { it.mediaCardFields.toSearchEntry() }.orEmpty()
                persistSearchPreviews(animeResults)
                persistSearchPreviews(mangaResults)
                val animeEntries = if (randomSort) animeResults.shuffled() else animeResults
                val mangaEntries = if (randomSort) mangaResults.shuffled() else mangaResults

                val characters = entityData?.characters?.characters?.filterNotNull()?.map { c ->
                    SearchResult.CharacterResult(
                        id = c.id,
                        displayName = c.name?.userPreferred ?: c.name?.full ?: "Unknown",
                        nativeName = c.name?.native,
                        imageUrl = c.image?.medium,
                        favourites = c.favourites,
                        birthdayMonth = c.dateOfBirth?.month,
                        birthdayDay = c.dateOfBirth?.day
                    )
                } ?: emptyList()

                val staff = entityData?.staff?.staff?.filterNotNull()?.map { s ->
                    SearchResult.StaffResult(
                        id = s.id,
                        displayName = s.name?.userPreferred ?: s.name?.full ?: "Unknown",
                        nativeName = s.name?.native,
                        imageUrl = s.image?.medium,
                        primaryOccupations = s.primaryOccupations?.filterNotNull() ?: emptyList(),
                        favourites = s.favourites,
                        birthdayMonth = s.dateOfBirth?.month,
                        birthdayDay = s.dateOfBirth?.day
                    )
                } ?: emptyList()

                val users = entityData?.users?.users?.filterNotNull()?.map { u ->
                    SearchResult.UserResult(
                        id = u.id,
                        displayName = u.name,
                        imageUrl = u.avatar?.medium,
                        donatorTier = u.donatorTier ?: 0,
                        donatorBadge = u.donatorBadge,
                        isActiveModerator = isActiveModerator(u.moderatorRoles)
                    )
                } ?: emptyList()

                val studios = entityData?.studios?.studios?.filterNotNull()?.map { s ->
                    SearchResult.StudioResult(
                        id = s.id,
                        displayName = s.name,
                        favourites = s.favourites
                    )
                } ?: emptyList()

                SearchEverythingResult(
                    anime = animeEntries,
                    manga = mangaEntries,
                    animeHasNextPage = if (randomSort && wantAnime) page < totalPages else animePage?.pageInfo?.hasNextPage ?: false,
                    mangaHasNextPage = if (randomSort && wantManga) page < totalPages else mangaPage?.pageInfo?.hasNextPage ?: false,
                    animeTotal = animePage?.pageInfo?.total ?: animeEntries.size,
                    mangaTotal = mangaPage?.pageInfo?.total ?: mangaEntries.size,
                    charactersHasNextPage = entityData?.characters?.pageInfo?.hasNextPage ?: false,
                    staffHasNextPage = entityData?.staff?.pageInfo?.hasNextPage ?: false,
                    usersHasNextPage = entityData?.users?.pageInfo?.hasNextPage ?: false,
                    studiosHasNextPage = entityData?.studios?.pageInfo?.hasNextPage ?: false,
                    grouped = GroupedSearchResults(
                        characters = characters,
                        staff = staff,
                        users = users,
                        studios = studios
                    )
                )
            }
        }
    }

    /**
     * Search results already contain the lightweight fields used by rich-text media cards.
     * Save them into the shared cache so previews can reuse data without another AniList call.
     */
    private suspend fun persistSearchPreviews(entries: List<LibraryEntry>) {
        if (entries.isEmpty()) return
        val rows = entries.mapNotNull { entry ->
            val type = when (entry.type) {
                MediaType.ANIME -> "anime"
                MediaType.MANGA -> "manga"
                else -> return@mapNotNull null
            }
            LinkPreviewEntity(
                cacheKey = "$type:${entry.mediaId}",
                type = type,
                mediaId = entry.mediaId,
                slug = null,
                title = entry.titleUserPreferred,
                imageUrl = entry.coverUrl ?: entry.cover?.large ?: entry.cover?.medium,
                coverColor = entry.coverColor,
                subtitle = listOfNotNull(
                    entry.format?.rawValue?.let(::prettyPreviewFormat),
                    entry.season?.rawValue?.let { season ->
                        listOfNotNull(prettyPreviewSeason(season), entry.seasonYear?.toString()).joinToString(" ")
                    } ?: entry.seasonYear?.toString(),
                    if (type == "anime") entry.totalEpisodes?.takeIf { it > 0 }?.let { "$it Episode" }
                    else entry.totalChapters?.takeIf { it > 0 }?.let { "$it Chapter" },
                    entry.averageScore?.takeIf { it > 0 }?.let { "$it%" }
                ).joinToString(" • ").takeIf { it.isNotBlank() },
                score = entry.averageScore,
                genres = entry.genres
            )
        }
        runCatching { linkPreviewDao.insertAll(rows) }
    }

    private fun prettyPreviewSeason(raw: String): String = when (raw.uppercase()) {
        "WINTER" -> "Winter"
        "SPRING" -> "Spring"
        "SUMMER" -> "Summer"
        "FALL" -> "Fall"
        else -> raw.lowercase().replaceFirstChar { it.uppercase() }
    }

    private fun prettyPreviewFormat(raw: String): String = when (raw.uppercase()) {
        "TV_SHORT" -> "TV Pendek"
        "ONE_SHOT" -> "One-shot"
        "NOVEL" -> "Light Novel"
        else -> raw.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }
    }

    override suspend fun getGenres(): Result<List<String>> {
        cachedGenres?.let { return Result.Success(it) }
        return loadTaxonomy().map { it.first }
    }

    override suspend fun getTags(): Result<List<MediaTag>> {
        cachedTags?.let { return Result.Success(it) }
        return loadTaxonomy().map { it.second }
    }

    private suspend fun loadTaxonomy(): Result<Pair<List<String>, List<MediaTag>>> {
        return safeApiCall {
            val response = apolloClient.query(GetSearchTaxonomyQuery())
                .fetchPolicy(FetchPolicy.CacheFirst)
                .execute()
            val genres = response.data?.GenreCollection?.filterNotNull().orEmpty()
            val tags = response.data?.MediaTagCollection?.filterNotNull()?.map { t ->
                MediaTag(
                    id = t.id,
                    name = t.name,
                    description = t.description,
                    category = t.category,
                    isAdult = t.isAdult ?: false
                )
            }.orEmpty()
            cachedGenres = genres
            cachedTags = tags
            genres to tags
        }
    }

    /**
     * A search result as the result row and poster read it. The score, start date and next episode
     * ride the shared card fragment already, so carrying them costs the request nothing.
     */
    private fun MediaCardFields.toSearchEntry(): LibraryEntry = LibraryEntry(
        id = 0,
        mediaId = id,
        titleRomaji = title?.romaji,
        titleEnglish = title?.english,
        titleNative = title?.native,
        titleUserPreferred = title?.userPreferred ?: "Unknown",
        coverUrl = coverImage?.extraLarge,
        cover = com.anisync.android.domain.CoverImage.of(
            coverImage?.medium, coverImage?.large, coverImage?.extraLarge
        ),
        coverColor = coverImage?.color,
        progress = 0,
        totalEpisodes = episodes,
        totalChapters = chapters,
        totalVolumes = volumes,
        type = type,
        format = format,
        status = LibraryStatus.UNKNOWN,
        mediaStatus = status?.name,
        averageScore = averageScore,
        mediaStartDate = startDate?.let { mapFuzzyDateToLong(it.year, it.month, it.day) },
        nextAiringEpisode = nextAiringEpisode?.episode,
        timeUntilAiring = nextAiringEpisode?.timeUntilAiring,
        nextAiringEpisodeTime = nextAiringEpisode?.airingAt?.toLong()
    )

    private fun SearchMediaQuery.Medium.toLibraryEntry(): LibraryEntry = LibraryEntry(
        id = 0,
        mediaId = id ?: 0,
        titleRomaji = title?.romaji,
        titleEnglish = title?.english,
        titleNative = title?.native,
        titleUserPreferred = title?.userPreferred ?: "Unknown",
        coverUrl = coverImage?.extraLarge,
        cover = com.anisync.android.domain.CoverImage.of(
            coverImage?.medium,
            coverImage?.large,
            coverImage?.extraLarge
        ),
        coverColor = coverImage?.color,
        progress = 0,
        totalEpisodes = episodes,
        totalChapters = chapters,
        totalVolumes = volumes,
        type = type,
        format = format,
        status = LibraryStatus.UNKNOWN,
        mediaStatus = status?.name
    )

    private fun <T> Set<T>.toOptionalList(): Optional<List<T?>?> =
        if (isEmpty()) Optional.absent() else Optional.present(this.toList())

    /**
     * A season picked with a single year goes out as AniList's seasonYear, which counts a late
     * December premiere into the Winter after it. A start date range would leave it out.
     */
    private fun SearchFilters.seasonYear(): Int? =
        yearRange.min?.takeIf { season != null && it == yearRange.max }

    private fun SearchFilters.startDateFloor(): Optional<Int?> =
        yearRange.min?.takeIf { seasonYear() == null }
            ?.let { Optional.present((it - 1) * 10000 + 1231) }
            ?: Optional.absent()

    private fun SearchFilters.startDateCeiling(): Optional<Int?> =
        yearRange.max?.takeIf { seasonYear() == null }
            ?.let { Optional.present((it + 1) * 10000 + 101) }
            ?: Optional.absent()

    /**
     * AniList's `*_greater` / `*_lesser` filters are strict, so "X or more"
     * needs `value - 1` and "X or less" needs `value + 1`. `EXACTLY` uses the
     * exact-match field instead.
     */
    private fun com.anisync.android.domain.IntComparatorFilter.exact(): Optional<Int?> =
        if (mode == com.anisync.android.domain.ComparatorMode.EXACTLY && value != null) {
            Optional.present(value)
        } else Optional.absent()

    private fun com.anisync.android.domain.IntComparatorFilter.greater(): Optional<Int?> =
        if (mode == com.anisync.android.domain.ComparatorMode.AT_LEAST && value != null) {
            Optional.present(value - 1)
        } else Optional.absent()

    private fun com.anisync.android.domain.IntComparatorFilter.lesser(): Optional<Int?> =
        when {
            maxValue != null -> Optional.present(maxValue + 1)
            mode == com.anisync.android.domain.ComparatorMode.AT_MOST && value != null ->
                Optional.present(value + 1)
            else -> Optional.absent()
        }
}

/** A moderator still serving. AniList's website shows their role where a donator badge would go. */
private fun isActiveModerator(roles: List<ModRole?>?): Boolean =
    !roles.isNullOrEmpty() && ModRole.RETIRED !in roles
