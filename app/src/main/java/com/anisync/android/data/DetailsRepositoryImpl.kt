package com.anisync.android.data

import com.anisync.android.DeleteMediaListEntryMutation
import com.anisync.android.GetCharacterDetailsQuery
import com.anisync.android.GetMediaCharactersQuery
import com.anisync.android.GetMediaDetailsQuery
import com.anisync.android.GetMediaStaffQuery
import com.anisync.android.GetMediaStatsQuery
import com.anisync.android.GetStaffCharactersPageQuery
import com.anisync.android.GetStaffDetailsQuery
import com.anisync.android.GetStaffProductionPageQuery
import com.anisync.android.GetStudioDetailsQuery
import com.anisync.android.GetViewerListEntryQuery
import com.anisync.android.SaveMediaListEntryMutation
import com.anisync.android.ToggleFavouriteMutation
import com.anisync.android.data.freshness.Lifetimes
import com.anisync.android.data.freshness.allowStaleInManual
import com.anisync.android.data.local.dao.LibraryDao
import com.anisync.android.data.local.dao.MediaDetailsDao
import com.anisync.android.data.local.entity.LibraryEntryEntity
import com.anisync.android.data.local.toDomain
import com.anisync.android.data.local.toEntity
import com.anisync.android.data.mapper.mapFuzzyDateToLong
import com.anisync.android.data.mapper.toApiStatus
import com.anisync.android.data.mapper.toCardHeader
import com.anisync.android.data.mapper.toDomainStatus
import com.anisync.android.data.util.dataOrThrow
import com.anisync.android.domain.RefreshMode
import com.anisync.android.data.util.safeApiCall
import com.anisync.android.domain.CharacterDetails
import com.anisync.android.domain.CharacterInfo
import com.anisync.android.domain.CharacterMedia
import com.anisync.android.domain.CharacterMediaAppearance
import com.anisync.android.domain.CoverImage
import com.anisync.android.domain.DetailsRepository
import com.anisync.android.domain.ExternalLink
import com.anisync.android.domain.ExternalLinkType
import com.anisync.android.domain.LibraryEntry
import com.anisync.android.domain.LibraryStatus
import com.anisync.android.domain.MediaAiringTrend
import com.anisync.android.domain.MediaDetails
import com.anisync.android.domain.MediaFollowingEntry
import com.anisync.android.domain.MediaRanking
import com.anisync.android.domain.MediaRankingType
import com.anisync.android.domain.MediaReview
import com.anisync.android.domain.MediaScoreSlice
import com.anisync.android.domain.MediaStats
import com.anisync.android.domain.MediaStatusSlice
import com.anisync.android.domain.MediaTrendPoint
import com.anisync.android.domain.PersonHeight
import com.anisync.android.domain.RecommendedMedia
import com.anisync.android.domain.RelatedMedia
import com.anisync.android.domain.Result
import com.anisync.android.domain.StaffDetails
import com.anisync.android.domain.StaffProductionMedia
import com.anisync.android.domain.StaffProductionMediaPage
import com.anisync.android.domain.StaffVoicedCharactersPage
import com.anisync.android.domain.StudioDetails
import com.anisync.android.domain.StudioMediaEntry
import com.anisync.android.domain.Tag
import com.anisync.android.domain.Trailer
import com.anisync.android.domain.VoiceActor
import com.anisync.android.domain.VoicedCharacter
import com.anisync.android.domain.titleOnly
import com.anisync.android.fragment.PersonHeightFields
import com.anisync.android.fragment.StaffProductionMediaFields
import com.anisync.android.fragment.StaffVoicedCharacterFields
import com.anisync.android.fragment.ViewerListEntryFields
import com.anisync.android.type.MediaType
import com.anisync.android.util.stripHtml
import com.apollographql.apollo.ApolloClient
import com.apollographql.apollo.api.Optional
import com.apollographql.cache.normalized.FetchPolicy
import com.apollographql.cache.normalized.doNotStore
import com.apollographql.cache.normalized.fetchPolicy
import com.apollographql.cache.normalized.isFromCache
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import kotlin.time.Duration.Companion.milliseconds

private const val HOUR_MS = 60L * 60L * 1000L
private const val DAY_MS = 24L * HOUR_MS

/** How long a checked copy of the viewer's own entry is trusted before a title page asks again. */
private const val LIST_ENTRY_RECHECK_MS = 60L * 1000L

private val MONTH_ABBR = arrayOf(
    "Jan", "Feb", "Mar", "Apr", "May", "Jun",
    "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"
)

private fun formatFuzzyDateLong(month: Int?, day: Int?, year: Int?): String? {
    val m = month?.takeIf { it in 1..12 }?.let { MONTH_ABBR[it - 1] }
    val d = day?.let { if (it < 10) "0$it" else it.toString() }
    return when {
        m != null && d != null && year != null -> "$m $d, $year"
        year != null -> year.toString()
        else -> null
    }
}

private fun formatFuzzyDateShort(month: Int?, day: Int?, year: Int?): String? {
    val m = month?.takeIf { it in 1..12 }?.let { MONTH_ABBR[it - 1] }
    return when {
        m != null && day != null && year != null -> "$m $day, $year"
        m != null && day != null -> "$m $day"
        year != null -> year.toString()
        else -> null
    }
}

/** Sends [progress] only when there is one to set, so a status change never overwrites it. */
internal fun listStatusMutation(mediaId: Int, status: LibraryStatus, progress: Int?) =
    SaveMediaListEntryMutation(
        mediaId = Optional.present(mediaId),
        status = Optional.present(status.toApiStatus()),
        progress = Optional.presentIfNotNull(progress)
    )

class DetailsRepositoryImpl @Inject constructor(
    private val apolloClient: ApolloClient,
    private val mediaDetailsDao: MediaDetailsDao,
    private val libraryDao: LibraryDao,
    private val pageReads: EntityPageReads,
    private val refreshTimes: LibraryRefreshTimes,
    private val accountStore: com.anisync.android.data.account.AccountStore,
    private val reviewLists: ReviewListMemory
) : DetailsRepository {

    private fun currentOwnerId(): Int = accountStore.activeOwnerId()

    override fun observeMediaDetails(id: Int): Flow<MediaDetails?> {
        return mediaDetailsDao.observeById(id)
            .map { entity -> entity?.toDomain() }
    }

    override suspend fun refreshMediaDetails(id: Int): Result<Unit> {
        val owner = accountStore.activeAccount.value?.id
        return safeApiCall {
            val rowWhenAsked = owner?.let { libraryDao.getEntry(it, id) }
            val askedAt = System.currentTimeMillis()
            val response = apolloClient.query(
                GetMediaDetailsQuery(id = Optional.present(id))
            )
                .fetchPolicy(FetchPolicy.NetworkOnly)
                .execute()

            val media = response.data?.Media ?: throw Exception("Media not found")

            // After a switch while this was out, the entry it carries can belong to either account,
            // so neither the page's copy nor the library row takes it.
            val sameAccount = owner != null && accountStore.activeAccount.value?.id == owner
            val listEntry = media.mediaListEntry?.viewerListEntryFields?.takeIf { sameAccount }
            val listStatus = listEntry?.status?.toDomainStatus()

            val characters = media.characters?.edges?.filterNotNull()?.map { edge ->
                CharacterInfo(
                    id = edge.node?.id ?: 0,
                    nameFull = edge.node?.name?.full ?: "Unknown",
                    nameNative = edge.node?.name?.native,
                    nameUserPreferred = edge.node?.name?.userPreferred ?: "Unknown",
                    imageUrl = edge.node?.image?.large,
                    role = edge.role?.name ?: "UNKNOWN"
                )
            }?.distinctBy { "${it.id}_${it.role}" } ?: emptyList()

            val staff = media.staff?.edges?.filterNotNull()?.mapNotNull { edge ->
                val node = edge.node ?: return@mapNotNull null
                com.anisync.android.domain.StaffInfo(
                    id = node.id,
                    nameFull = node.name?.full ?: "Unknown",
                    nameNative = node.name?.native,
                    nameUserPreferred = node.name?.userPreferred ?: node.name?.full ?: "Unknown",
                    imageUrl = node.image?.large,
                    role = edge.role.orEmpty(),
                    primaryOccupations = node.primaryOccupations?.filterNotNull().orEmpty()
                )
            }?.distinctBy { "${it.id}_${it.role}" } ?: emptyList()

            val relations = media.relations?.edges?.filterNotNull()?.map { edge ->
                val node = edge.node
                RelatedMedia(
                    id = node?.id ?: 0,
                    titleRomaji = node?.title?.romaji,
                    titleEnglish = node?.title?.english,
                    titleNative = node?.title?.native,
                    titleUserPreferred = node?.title?.userPreferred ?: "Unknown",
                    coverUrl = node?.coverImage?.large,
                    cover = com.anisync.android.domain.CoverImage.of(node?.coverImage?.medium, node?.coverImage?.large, node?.coverImage?.extraLarge),
                    format = node?.format?.name,
                    status = node?.status?.name,
                    relationType = edge.relationType?.name ?: "UNKNOWN",
                    header = node?.let {
                        it.mediaHeaderFields.toCardHeader(it.type, it.episodes, it.chapters, it.averageScore)
                    }
                )
            } ?: emptyList()

            val externalLinks = media.externalLinks?.filterNotNull()
                ?.filter { it.isDisabled != true }
                ?.map { link ->
                    ExternalLink(
                        id = link.id,
                        url = link.url,
                        site = link.site,
                        type = when (link.type?.name) {
                            "STREAMING" -> ExternalLinkType.STREAMING
                            "SOCIAL" -> ExternalLinkType.SOCIAL
                            "INFO" -> ExternalLinkType.INFO
                            else -> null
                        },
                        color = link.color,
                        icon = link.icon,
                        language = link.language,
                        notes = link.notes
                    )
                } ?: emptyList()

            val titleRomaji = media.title?.romaji
            val titleEnglish = media.title?.english
            val titleNative = media.title?.native
            val titleUserPreferred = media.title?.userPreferred ?: "Unknown"

            val formattedDate = formatFuzzyDateLong(
                media.startDate?.month, media.startDate?.day, media.startDate?.year
            )
            val formattedEndDate = formatFuzzyDateLong(
                media.endDate?.month, media.endDate?.day, media.endDate?.year
            )

            val tags = media.tags?.filterNotNull()?.map { tag ->
                Tag(
                    name = tag.name ?: "",
                    category = tag.category ?: "",
                    description = tag.description,
                    isMediaSpoiler = tag.isMediaSpoiler ?: false,
                    isGeneralSpoiler = tag.isGeneralSpoiler ?: false,
                    rank = tag.rank
                )
            } ?: emptyList()

            val trailer = media.trailer?.let { Trailer.of(it.id, it.site, it.thumbnail) }

            val recommendations =
                media.recommendations?.nodes?.filterNotNull()?.mapNotNull { node ->
                    val rec = node.mediaRecommendation ?: return@mapNotNull null
                    RecommendedMedia(
                        id = rec.id,
                        titleRomaji = rec.title?.romaji,
                        titleEnglish = rec.title?.english,
                        titleNative = rec.title?.native,
                        titleUserPreferred = rec.title?.userPreferred ?: "Unknown",
                        coverUrl = rec.coverImage?.large,
                        cover = com.anisync.android.domain.CoverImage.of(rec.coverImage?.medium, rec.coverImage?.large, rec.coverImage?.extraLarge),
                        format = rec.format?.name,
                        score = rec.averageScore,
                        rating = node.rating ?: 0,
                        userRating = node.userRating?.name,
                        header = rec.mediaHeaderFields.toCardHeader(rec.type, rec.episodes, rec.chapters, rec.averageScore)
                    )
                } ?: emptyList()

            val reviews = media.reviews?.nodes?.filterNotNull()?.map { node ->
                MediaReview(
                    id = node.id,
                    summary = node.summary ?: "",
                    body = node.body,
                    score = node.score ?: 0,
                    rating = node.rating ?: 0,
                    ratingAmount = node.ratingAmount ?: 0,
                    userRating = node.userRating?.name,
                    userName = node.user?.name ?: "Unknown",
                    userAvatarUrl = node.user?.avatar?.medium,
                    createdAt = (node.createdAt ?: 0).toLong()
                )
            } ?: emptyList()

            // AniList returns animation studios (isMain) and producers/distributors
            // (non-main) in one studio connection; split them here.
            val studioEdges = media.studios?.edges?.filterNotNull().orEmpty()
            val mainStudios = studioEdges
                .filter { it.isMain }
                .mapNotNull { edge -> edge.node?.let { com.anisync.android.domain.StudioRef(it.id, it.name) } }
            val producers = studioEdges
                .filter { !it.isMain }
                .mapNotNull { edge -> edge.node?.let { com.anisync.android.domain.StudioRef(it.id, it.name) } }
            val synonyms = media.synonyms?.filterNotNull().orEmpty()
            // AniList stores hashtags as a single space-separated string (e.g. "#rezero #リゼロ").
            val hashtags = media.hashtag
                ?.split(" ")
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() }
                .orEmpty()
            val rankings = media.rankings?.filterNotNull()?.mapNotNull { ranking ->
                val type = when (ranking.type) {
                    com.anisync.android.type.MediaRankType.RATED -> MediaRankingType.RATED
                    com.anisync.android.type.MediaRankType.POPULAR -> MediaRankingType.POPULAR
                    else -> return@mapNotNull null
                }
                MediaRanking(
                    rank = ranking.rank,
                    type = type,
                    year = ranking.year,
                    season = ranking.season?.rawValue,
                    allTime = ranking.allTime ?: false,
                    context = ranking.context
                )
            }.orEmpty()

            val details = MediaDetails(
                id = media.id ?: 0,
                titleRomaji = titleRomaji,
                titleEnglish = titleEnglish,
                titleNative = titleNative,
                titleUserPreferred = titleUserPreferred,
                coverUrl = media.coverImage?.extraLarge,
                cover = com.anisync.android.domain.CoverImage.of(media.coverImage?.medium, media.coverImage?.large, media.coverImage?.extraLarge),
                coverColor = media.coverImage?.color,
                bannerUrl = media.bannerImage,
                description = media.description?.stripHtml() ?: "",
                score = media.averageScore,
                meanScore = media.meanScore,
                popularity = media.popularity,
                favourites = media.favourites,
                episodes = media.episodes,
                nextAiringEpisode = media.nextAiringEpisode?.let { airing ->
                    com.anisync.android.domain.NextAiringEpisode(
                        episode = airing.episode,
                        airingAt = airing.airingAt.toLong(),
                        timeUntilAiring = airing.timeUntilAiring
                    )
                },
                chapters = media.chapters,
                volumes = media.volumes,
                type = media.type,
                status = media.status?.name ?: "UNKNOWN",
                format = media.format?.name,
                genres = media.genres?.filterNotNull() ?: emptyList(),
                synonyms = synonyms,
                hashtags = hashtags,
                rankings = rankings,
                source = media.source?.name,
                studio = mainStudios.firstOrNull(),
                studios = mainStudios,
                producers = producers,
                year = media.startDate?.year,
                startDate = formattedDate,
                endDate = formattedEndDate,
                season = media.season?.name,
                seasonYear = media.startDate?.year,
                duration = media.duration,
                tags = tags,
                trailer = trailer,
                listEntryId = listEntry?.id,
                listStatus = listStatus,
                listProgress = listEntry?.progress,
                listNotes = listEntry?.notes,
                listEntryPrivate = listEntry?.`private`,
                listEntryHiddenFromStatusLists = listEntry?.hiddenFromStatusLists,
                characters = characters,
                staff = staff,
                relations = relations,
                externalLinks = externalLinks,
                recommendations = recommendations,
                reviews = reviews,
                isFavourite = media.isFavourite ?: false,
                isRecommendationBlocked = media.isRecommendationBlocked,
                isReviewBlocked = media.isReviewBlocked
            )

            mediaDetailsDao.insert(details.toEntity())
            if (owner != null && sameAccount) {
                syncLibraryEntry(owner, media.toLibraryEntry(), rowWhenAsked, listEntry, askedAt)
            }
        }
    }

    /**
     * Brings the library row for [base]'s title in line with what AniList answered at [askedAt].
     *
     * The page shows the entry this fetch brought back while the edit sheet opens on the library row,
     * which otherwise only moves when the whole list is refetched. Saving a sheet that opened on an
     * older row sends that older progress back to AniList.
     */
    private suspend fun syncLibraryEntry(
        owner: Int,
        base: LibraryEntry,
        rowWhenAsked: LibraryEntryEntity?,
        server: ViewerListEntryFields?,
        askedAt: Long,
    ) {
        refreshTimes.markEntryChecked(owner, base.mediaId, askedAt)
        val row = libraryDao.getEntry(owner, base.mediaId)
        when (val plan = planListEntrySync(rowWhenAsked, row, server, askedAt)) {
            ListEntrySync.Keep -> fillThinRow(owner, base)
            ListEntrySync.Drop -> {
                libraryDao.deleteByMediaId(owner, base.mediaId)
                mediaDetailsDao.updateListEntry(base.mediaId, null, null, null, null, null, null)
            }
            is ListEntrySync.Take -> {
                val entry = base.withListEntry(plan.entry)
                libraryDao.replaceEntry(entry.toEntity(base.type ?: MediaType.ANIME).copy(ownerId = owner))
                // The page reads this copy once the library has no row, so it has to agree.
                mediaDetailsDao.updateListEntry(
                    id = entry.mediaId,
                    entryId = entry.id,
                    status = entry.status,
                    progress = entry.progress,
                    notes = entry.notes,
                    isPrivate = entry.isPrivate,
                    hiddenFromStatusLists = entry.hiddenFromStatusLists
                )
            }
        }
    }

    /**
     * A row an add to planning wrote from a card lacks the title's header, so the page gives it the
     * one it holds. Only a [header] that is complete counts, and a row that has its own is left.
     */
    private suspend fun fillThinRow(owner: Int, header: LibraryEntry) {
        if (!header.headerFetched) return
        libraryDao.fillHeader(owner, header.toEntity(header.type ?: MediaType.ANIME).copy(ownerId = owner))
    }

    /** The title's half of a library row, filled the way the list sync fills it. */
    private fun GetMediaDetailsQuery.Media.toLibraryEntry(): LibraryEntry = LibraryEntry(
        id = 0,
        mediaId = id,
        titleRomaji = title?.romaji,
        titleEnglish = title?.english,
        titleNative = title?.native,
        titleUserPreferred = title?.userPreferred ?: "Unknown Title",
        coverUrl = coverImage?.extraLarge,
        cover = CoverImage.of(coverImage?.medium, coverImage?.large, coverImage?.extraLarge),
        progress = 0,
        totalEpisodes = episodes,
        totalChapters = chapters,
        totalVolumes = volumes,
        type = type,
        format = format,
        status = LibraryStatus.UNKNOWN,
        nextAiringEpisode = nextAiringEpisode?.episode,
        timeUntilAiring = nextAiringEpisode?.timeUntilAiring,
        mediaStatus = status?.name,
        nextAiringEpisodeTime = nextAiringEpisode?.airingAt?.toLong(),
        mediaStartDate = startDate?.let { mapFuzzyDateToLong(it.year, it.month, it.day) },
        genres = genres?.filterNotNull() ?: emptyList(),
        averageScore = averageScore,
        coverColor = coverImage?.color,
        bannerUrl = bannerImage,
        trailer = trailer?.let { Trailer.of(it.id, it.site, it.thumbnail) },
        season = season,
        duration = duration,
        headerFetched = true
    )

    override suspend fun refreshMediaDetailsIfStale(id: Int): Result<Unit> {
        val cached = mediaDetailsDao.getById(id)
            ?: return refreshMediaDetails(id) // nothing cached yet → must fetch

        val now = System.currentTimeMillis()

        // The cached airing countdown has already elapsed (an episode aired since we
        // cached this): the data is provably stale, so refetch regardless of TTL. Data saver and
        // Manual leave that to the lifetime, or a show airing weekly would refetch at every open.
        // nextAiringEpisodeTime is a Unix timestamp in seconds.
        val countdownElapsed = Lifetimes.current == RefreshMode.Automatic &&
            cached.nextAiringEpisodeTime?.let { it * 1000L < now } == true

        val age = now - cached.lastUpdated
        val stale = countdownElapsed || age >= staleAfterMillis(cached.status)
        if (stale) return refreshMediaDetails(id)

        accountStore.activeAccount.value?.id?.let { fillThinRow(it, cached.toLibraryEntry()) }
        return Result.Success(Unit)
    }

    override suspend fun refreshListEntryIfStale(mediaId: Int): Result<Unit> =
        refreshListEntry(mediaId, LIST_ENTRY_RECHECK_MS)

    override suspend fun checkListEntry(mediaId: Int): Result<Unit> = refreshListEntry(mediaId, maxAgeMs = 0L)

    private suspend fun refreshListEntry(mediaId: Int, maxAgeMs: Long): Result<Unit> {
        val owner = accountStore.activeAccount.value?.id ?: return Result.Success(Unit)
        val local = libraryDao.getEntry(owner, mediaId) ?: return Result.Success(Unit)
        // A details fetch carries the entry too, so it counts as a check.
        val checkedAt = maxOf(
            local.lastUpdated,
            refreshTimes.entryCheckedAt(owner, mediaId) ?: 0L,
            mediaDetailsDao.getById(mediaId)?.lastUpdated ?: 0L
        )
        if (System.currentTimeMillis() - checkedAt < maxAgeMs) return Result.Success(Unit)

        return safeApiCall {
            val askedAt = System.currentTimeMillis()
            val media = apolloClient.query(GetViewerListEntryQuery(mediaId = mediaId))
                .fetchPolicy(FetchPolicy.NetworkOnly)
                .doNotStore(true)
                .execute()
                .dataOrThrow()
                .Media ?: return@safeApiCall
            if (accountStore.activeAccount.value?.id != owner) return@safeApiCall
            syncLibraryEntry(owner, local.toDomain(), local, media.mediaListEntry?.viewerListEntryFields, askedAt)
        }
    }

    override suspend fun loadListEntry(card: LibraryEntry): Result<LibraryEntry> {
        val owner = accountStore.activeAccount.value?.id ?: return Result.Success(card.titleOnly())
        return safeApiCall {
            val rowWhenAsked = libraryDao.getEntry(owner, card.mediaId)
            val askedAt = System.currentTimeMillis()
            val media = apolloClient.query(GetViewerListEntryQuery(mediaId = card.mediaId))
                .fetchPolicy(FetchPolicy.NetworkOnly)
                .doNotStore(true)
                .execute()
                .dataOrThrow()
                .Media ?: throw IllegalStateException("No media ${card.mediaId}")
            val title = card.titleOnly().copy(
                type = media.type ?: card.type,
                format = media.format ?: card.format,
                totalEpisodes = media.episodes ?: card.totalEpisodes,
                totalChapters = media.chapters ?: card.totalChapters,
                totalVolumes = media.volumes ?: card.totalVolumes,
            )
            // After a switch while the check was out, the rows belong to the other account.
            if (accountStore.activeAccount.value?.id != owner) return@safeApiCall title
            val base = mediaHalfForSave(rowWhenAsked, mediaDetailsDao.getById(card.mediaId), title) ?: title
            syncLibraryEntry(owner, base, rowWhenAsked, media.mediaListEntry?.viewerListEntryFields, askedAt)
            val row = libraryDao.getEntry(owner, card.mediaId)
            if ((rowWhenAsked == null) != (row == null)) pageReads.listMembershipChanged(owner)
            row?.toDomain()?.withTotalsFrom(title) ?: base.titleOnly().withTotalsFrom(title)
        }
    }

    /**
     * How long a cached media-details row stays fresh, keyed by AniList media status.
     * Airing / upcoming media changes often (new episodes, countdown, schedule
     * publication) so it expires quickly; finished media rarely changes so it lingers.
     */
    private fun staleAfterMillis(status: String): Long {
        val ladder = when (status) {
            "RELEASING" -> 3 * HOUR_MS          // weekly episodes + live countdown
            "NOT_YET_RELEASED" -> 6 * HOUR_MS   // air schedule can be published any time
            "FINISHED", "CANCELLED" -> 7 * DAY_MS
            else -> DAY_MS                       // HIATUS / unknown
        }
        return Lifetimes.details(ladder.milliseconds).inWholeMilliseconds
    }

    override suspend fun updateMediaListEntry(
        mediaId: Int,
        status: LibraryStatus,
        progress: Int?,
        card: LibraryEntry?
    ): Result<Unit> {
        val owner = accountStore.activeAccount.value?.id
        return safeApiCall {
            val rowWhenAsked = owner?.let { libraryDao.getEntry(it, mediaId) }
            val askedAt = System.currentTimeMillis()
            val response = apolloClient.mutation(listStatusMutation(mediaId, status, progress)).execute()
            val saved = response.data?.SaveMediaListEntry
            if (saved == null || response.hasErrors()) {
                throw Exception(response.errors?.firstOrNull()?.message ?: "Update failed")
            }
            if (owner != null && rowWhenAsked == null) pageReads.listMembershipChanged(owner)
            // After a switch while the save was out, the rows belong to the other account.
            if (owner == null || accountStore.activeAccount.value?.id != owner) return@safeApiCall

            // The save answers with the entry, so only the title's half of the row is missing. The
            // details fetch that used to supply it is paid for when nothing else knows the title.
            val media = mediaHalfForSave(rowWhenAsked, mediaDetailsDao.getById(mediaId), card)
            if (media != null) {
                syncLibraryEntry(owner, media, rowWhenAsked, saved.asViewerEntry(), askedAt)
            } else {
                refreshMediaDetails(mediaId)
            }
            // A change made in the same second leaves the row on the older status, so it takes this one.
            libraryDao.getEntry(owner, mediaId)?.takeIf { it.status != status }?.let { row ->
                libraryDao.updateStatusAndProgress(owner, mediaId, status, progress ?: row.progress)
            }
        }
    }

    override suspend fun deleteMediaListEntry(entryId: Int, mediaId: Int): Result<Unit> {
        val owner = currentOwnerId()
        return safeApiCall {
            val response = apolloClient.mutation(
                DeleteMediaListEntryMutation(id = Optional.present(entryId))
            ).execute()

            if (response.data?.DeleteMediaListEntry?.deleted == true && !response.hasErrors()) {
                pageReads.listMembershipChanged(owner)
                // After a switch while the delete was out, the rows belong to the other account.
                if (currentOwnerId() != owner) return@safeApiCall
                libraryDao.deleteByMediaId(owner, mediaId)
                // The page reads this copy once the library has no row, so it has to agree.
                mediaDetailsDao.updateListEntry(mediaId, null, null, null, null, null, null)
            } else {
                val errorMessage = response.errors?.firstOrNull()?.message ?: "Delete failed"
                throw Exception(errorMessage)
            }
        }
    }

    override suspend fun toggleFavourite(mediaId: Int, mediaType: MediaType): Result<Boolean> {
        // Flip the cached flag immediately so the heart fills/empties before the
        // network round-trip. We deliberately do NOT re-run GetMediaDetails after
        // the toggle (read-after-write on AniList is eventually consistent and
        // would overwrite the flip with a stale value) and do NOT derive the new
        // state from the mutation response's anime/manga nodes (paged, ~25 per
        // page — the toggled item is often absent from the first page, which
        // would falsely report "not favourited" and snap the heart back).
        // Mutation success is sufficient evidence the toggle landed.
        val previous = mediaDetailsDao.getById(mediaId)?.isFavourite ?: false
        val optimistic = !previous
        mediaDetailsDao.updateFavouriteStatus(mediaId, optimistic)

        val result = safeApiCall {
            val mutation = if (mediaType == MediaType.MANGA) {
                ToggleFavouriteMutation(
                    animeId = Optional.absent(),
                    mangaId = Optional.present(mediaId),
                    characterId = Optional.absent(),
                    staffId = Optional.absent(),
                    studioId = Optional.absent()
                )
            } else {
                ToggleFavouriteMutation(
                    animeId = Optional.present(mediaId),
                    mangaId = Optional.absent(),
                    characterId = Optional.absent(),
                    staffId = Optional.absent(),
                    studioId = Optional.absent()
                )
            }

            val response = apolloClient.mutation(mutation).execute()

            if (response.hasErrors()) {
                val errorMessage =
                    response.errors?.firstOrNull()?.message ?: "Toggle favourite failed"
                throw Exception(errorMessage)
            }

            optimistic
        }

        if (result is Result.Error) {
            mediaDetailsDao.updateFavouriteStatus(mediaId, previous)
        }
        return result
    }

    override suspend fun toggleCharacterFavourite(
        characterId: Int,
        newState: Boolean
    ): Result<Unit> {
        val owner = pageReads.owner()
        return safeApiCall {
            val mutation = ToggleFavouriteMutation(
                animeId = Optional.absent(),
                mangaId = Optional.absent(),
                characterId = Optional.present(characterId),
                staffId = Optional.absent(),
                studioId = Optional.absent()
            )

            val response = apolloClient.mutation(mutation).execute()

            if (response.hasErrors()) {
                val errorMessage =
                    response.errors?.firstOrNull()?.message ?: "Toggle favourite failed"
                throw Exception(errorMessage)
            }
            // Mutation success is sufficient — do not derive state from the
            // paged characters.nodes (only ~25 per page; toggled item often absent).
            // Override bridges AniList's eventual-consistency window: a follow-up
            // Character(id) query can still return the pre-toggle isFavourite for
            // several seconds. Cleared by getCharacterDetails once server catches up.
            // The cached page still holds the old flag, so it stops being served as well.
            pageReads.toggled(FavouriteEntity.CHARACTER, characterId, newState, owner)
        }
    }

    override suspend fun toggleStaffFavourite(
        staffId: Int,
        newState: Boolean
    ): Result<Unit> {
        val owner = pageReads.owner()
        return safeApiCall {
            val mutation = ToggleFavouriteMutation(
                animeId = Optional.absent(),
                mangaId = Optional.absent(),
                characterId = Optional.absent(),
                staffId = Optional.present(staffId),
                studioId = Optional.absent()
            )

            val response = apolloClient.mutation(mutation).execute()

            if (response.hasErrors()) {
                val errorMessage =
                    response.errors?.firstOrNull()?.message ?: "Toggle favourite failed"
                throw Exception(errorMessage)
            }
            // See toggleCharacterFavourite — paged response + EC window.
            pageReads.toggled(FavouriteEntity.STAFF, staffId, newState, owner)
        }
    }

    override suspend fun toggleStudioFavourite(
        studioId: Int,
        newState: Boolean
    ): Result<Unit> {
        val owner = pageReads.owner()
        return safeApiCall {
            val mutation = ToggleFavouriteMutation(
                animeId = Optional.absent(),
                mangaId = Optional.absent(),
                characterId = Optional.absent(),
                staffId = Optional.absent(),
                studioId = Optional.present(studioId)
            )

            val response = apolloClient.mutation(mutation).execute()

            if (response.hasErrors()) {
                val errorMessage =
                    response.errors?.firstOrNull()?.message ?: "Toggle favourite failed"
                throw Exception(errorMessage)
            }
            // See toggleCharacterFavourite — paged response + EC window.
            pageReads.toggled(FavouriteEntity.STUDIO, studioId, newState, owner)
        }
    }

    override suspend fun getCharacterDetails(id: Int, page: Int, allowCached: Boolean): Result<CharacterDetails> {
        return safeApiCall {
            // The toggle favourite mutation does not patch the normalized cache, so the page comes
            // from it only while EntityPageReads vouches for it.
            val owner = pageReads.owner()
            val firstPage = page == 1
            val response = apolloClient.query(
                GetCharacterDetailsQuery(id = id, page = Optional.presentIfNotNull(page))
            )
                .fetchPolicy(pageReads.policy(FavouriteEntity.CHARACTER, id, firstPage, allowCached, owner))
                .allowStaleInManual()
                .execute()

            val charData = response.data?.Character
                ?: throw Exception("Character not found")

            val alternativeNames = charData.name?.alternative?.filterNotNull()
                ?.filter { it.isNotBlank() } ?: emptyList()
            val spoilerNames = charData.name?.alternativeSpoiler?.filterNotNull()
                ?.filter { it.isNotBlank() } ?: emptyList()

            val pageInfo = charData.media?.pageInfo
            val hasNextPage = pageInfo?.hasNextPage ?: false

            val mediaList = charData.media?.edges?.filterNotNull()?.mapNotNull { edge ->
                val node = edge.node ?: return@mapNotNull null

                val voiceActorsList = edge.voiceActors?.mapNotNull { va ->
                    if (va == null) return@mapNotNull null
                    VoiceActor(
                        id = va.id ?: 0,
                        nameFull = va.name?.full ?: "Unknown",
                        nameNative = va.name?.native,
                        nameUserPreferred = va.name?.userPreferred ?: va.name?.full ?: "Unknown",
                        imageUrl = va.image?.medium,
                        language = va.languageV2
                    )
                } ?: emptyList()

                CharacterMedia(
                    id = node.id ?: 0,
                    titleRomaji = node.title?.romaji,
                    titleEnglish = node.title?.english,
                    titleNative = node.title?.native,
                    titleUserPreferred = node.title?.userPreferred ?: "Unknown",
                    coverUrl = node.coverImage?.large,
                    cover = com.anisync.android.domain.CoverImage.of(node.coverImage?.medium, node.coverImage?.large, node.coverImage?.extraLarge),
                    bannerUrl = node.bannerImage,
                    type = node.type,
                    characterRole = edge.characterRole?.name,
                    startYear = node.startDate?.year,
                    popularity = node.popularity,
                    averageScore = node.averageScore,
                    favourites = node.favourites,
                    isOnList = node.mediaListEntry?.id != null,
                    voiceActors = voiceActorsList,
                    header = node.mediaHeaderFields.toCardHeader(
                        node.type, null, null, node.averageScore, format = node.format?.name
                    )
                )
            }?.distinctBy { it.id } ?: emptyList()

            // Bridge AniList eventual consistency: a toggle set here wins until the server says
            // the same, and the page counts as fetched only once it does.
            val effectiveIsFav = pageReads.settle(
                FavouriteEntity.CHARACTER, id, charData.isFavourite ?: false, response.isFromCache, firstPage, owner
            )

            CharacterDetails(
                id = charData.id ?: 0,
                name = charData.name?.full ?: "Unknown",
                nativeName = charData.name?.native,
                nameUserPreferred = charData.name?.userPreferred ?: charData.name?.full ?: "Unknown",
                alternativeNames = alternativeNames,
                spoilerNames = spoilerNames,
                imageUrl = charData.image?.large,
                description = charData.description,
                gender = charData.gender,
                age = charData.age,
                bloodType = charData.bloodType,
                height = charData.height?.personHeightFields?.toDomain(),
                dateOfBirth = charData.dateOfBirth?.let { dob ->
                    if (dob.month != null && dob.day != null) {
                        "${dob.month}/${dob.day}" + (if (dob.year != null) "/${dob.year}" else "")
                    } else null
                },
                favourites = charData.favourites,
                isFavourite = effectiveIsFav,
                media = mediaList,
                hasNextPage = hasNextPage,
                mediaTotal = pageInfo?.total.exactConnectionTotal()
            )
        }
    }

    override suspend fun getMediaReviews(
        mediaId: Int,
        page: Int
    ): Result<Pair<List<MediaReview>, Boolean>> {
        return safeApiCall {
            val response = apolloClient.query(
                com.anisync.android.GetMediaReviewsQuery(
                    mediaId = mediaId,
                    page = page
                )
            )
                // Without an explicit policy the normalized cache defaults to
                // CacheFirst and the persistent SQLite tier serves the first
                // response forever — new reviews would never show up.
                .fetchPolicy(FetchPolicy.NetworkFirst)
                .execute()

            if (response.hasErrors() || response.data == null) {
                throw Exception(
                    response.errors?.firstOrNull()?.message ?: "Failed to fetch reviews"
                )
            }

            val pageData = response.data?.Page
            val hasNextPage = pageData?.pageInfo?.hasNextPage ?: false
            val nodes = pageData?.reviews?.filterNotNull() ?: emptyList()

            val mappedReviews = nodes.map { node ->
                MediaReview(
                    id = node.id,
                    summary = node.summary ?: "",
                    body = node.body,
                    score = node.score ?: 0,
                    rating = node.rating ?: 0,
                    ratingAmount = node.ratingAmount ?: 0,
                    userRating = node.userRating?.name,
                    userName = node.user?.name ?: "Unknown",
                    userAvatarUrl = node.user?.avatar?.medium,
                    createdAt = (node.createdAt ?: 0).toLong()
                )
            }

            Pair(mappedReviews, hasNextPage)
        }
    }

    override suspend fun getMediaFollowing(
        mediaId: Int,
        page: Int,
        perPage: Int,
        allowCached: Boolean
    ): Result<Pair<List<MediaFollowingEntry>, Boolean>> {
        return safeApiCall {
            val response = apolloClient.query(
                com.anisync.android.GetMediaFollowingQuery(
                    mediaId = mediaId,
                    page = page,
                    perPage = perPage
                )
            )
                // Followed users' avatars/score/progress/notes change often, and the cache used
                // to have no expiry at all, so the first response stayed pinned forever. It expires
                // now (User carries a six hour window), which is what makes a cached read safe for
                // the preview section. Callers showing the full list still ask the network.
                .fetchPolicy(if (allowCached) FetchPolicy.CacheFirst else FetchPolicy.NetworkFirst)
                .execute()

            if (response.hasErrors() || response.data == null) {
                throw Exception(
                    response.errors?.firstOrNull()?.message ?: "Failed to fetch following"
                )
            }

            val pageData = response.data?.Page
            val hasNextPage = pageData?.pageInfo?.hasNextPage ?: false
            val nodes = pageData?.mediaList?.filterNotNull() ?: emptyList()

            val mapped = nodes.mapNotNull { node ->
                val user = node.user ?: return@mapNotNull null
                MediaFollowingEntry(
                    userId = user.id,
                    userName = user.name,
                    // Prefer `large` — AniList serves the animated GIF original here;
                    // `medium` is often a static resized frame.
                    userAvatarUrl = user.avatar?.large ?: user.avatar?.medium,
                    status = node.status?.toDomainStatus()
                        ?: com.anisync.android.domain.LibraryStatus.UNKNOWN,
                    score = node.score?.takeIf { it > 0.0 },
                    progress = node.progress,
                    scoreFormat = mapScoreFormat(user.mediaListOptions?.scoreFormat?.name),
                    notes = node.notes?.takeIf { it.isNotBlank() }
                )
            }

            Pair(mapped, hasNextPage)
        }
    }

    override suspend fun rateReview(
        reviewId: Int,
        rating: com.anisync.android.type.ReviewRating,
        mediaId: Int?
    ): Result<MediaReview> {
        return safeApiCall {
            val response = apolloClient.mutation(
                com.anisync.android.RateReviewMutation(
                    reviewId = Optional.present(reviewId),
                    rating = Optional.present(rating)
                )
            ).execute()

            if (response.hasErrors() || response.data == null) {
                throw Exception(response.errors?.firstOrNull()?.message ?: "Failed to rate review")
            }

            val rateReviewData = response.data?.RateReview
                ?: throw Exception("Failed to rate review")
            reviewLists.changed()

            mediaId?.let {
                mediaDetailsDao.updateReviewRating(
                    id = it,
                    reviewId = rateReviewData.id,
                    rating = rateReviewData.rating ?: 0,
                    ratingAmount = rateReviewData.ratingAmount ?: 0,
                    userRating = rateReviewData.userRating?.name
                )
            }

            MediaReview(
                id = rateReviewData.id,
                summary = "", // Empty as not used by the updater
                body = null,
                score = 0,
                rating = rateReviewData.rating ?: 0,
                ratingAmount = rateReviewData.ratingAmount ?: 0,
                userRating = rateReviewData.userRating?.name,
                userName = "",
                userAvatarUrl = null,
                createdAt = 0L
            )
        }
    }

    override suspend fun rateRecommendation(
        mediaId: Int,
        recommendationId: Int,
        rating: com.anisync.android.type.RecommendationRating
    ): Result<Pair<Int, String?>> {
        return safeApiCall {
            val response = apolloClient.mutation(
                com.anisync.android.SaveRecommendationMutation(
                    mediaId = Optional.present(mediaId),
                    mediaRecommendationId = Optional.present(recommendationId),
                    rating = Optional.present(rating)
                )
            ).execute()

            if (response.hasErrors() || response.data == null) {
                throw Exception(
                    response.errors?.firstOrNull()?.message ?: "Failed to rate recommendation"
                )
            }

            val data = response.data?.SaveRecommendation
                ?: throw Exception("Failed to rate recommendation")

            mediaDetailsDao.updateRecommendationRating(
                id = mediaId,
                recommendedId = recommendationId,
                rating = data.rating ?: 0,
                userRating = data.userRating?.name
            )

            Pair(data.rating ?: 0, data.userRating?.name)
        }
    }

    @Volatile
    private var cachedViewerId: Int? = null

    private suspend fun resolveViewerId(): Int? {
        // The signed in account's id is the viewer's id, so nothing needs asking AniList.
        accountStore.activeAccount.value?.id?.takeIf { it > 0 }?.let { return it }
        cachedViewerId?.let { return it }
        return try {
            val response = apolloClient.query(com.anisync.android.GetViewerQuery())
                .fetchPolicy(FetchPolicy.CacheFirst)
                .execute()
            response.data?.Viewer?.id?.also { cachedViewerId = it }
        } catch (_: Exception) {
            null
        }
    }

    override suspend fun getViewerReview(mediaId: Int): Result<com.anisync.android.domain.ViewerReview?> {
        return safeApiCall {
            val viewerId = resolveViewerId() ?: throw Exception("Not signed in")
            val response = apolloClient.query(
                com.anisync.android.GetViewerReviewQuery(mediaId = mediaId, userId = viewerId)
            )
                .fetchPolicy(FetchPolicy.NetworkOnly)
                .execute()

            if (response.hasErrors()) {
                throw Exception(response.errors?.firstOrNull()?.message ?: "Failed to load review")
            }

            val node = response.data?.Page?.reviews?.filterNotNull()?.firstOrNull()
                ?: return@safeApiCall null

            com.anisync.android.domain.ViewerReview(
                id = node.id,
                summary = node.summary ?: "",
                body = node.body ?: "",
                score = node.score ?: 0,
                isPrivate = node.`private` ?: false
            )
        }
    }

    override suspend fun saveReview(
        reviewId: Int?,
        mediaId: Int,
        body: String,
        summary: String,
        score: Int,
        private: Boolean
    ): Result<Int> {
        return safeApiCall {
            val response = apolloClient.mutation(
                com.anisync.android.SaveReviewMutation(
                    id = Optional.presentIfNotNull(reviewId),
                    mediaId = Optional.present(mediaId),
                    body = Optional.present(body),
                    summary = Optional.present(summary),
                    score = Optional.present(score),
                    private = Optional.present(private)
                )
            ).execute()

            if (response.hasErrors() || response.data?.SaveReview == null) {
                throw Exception(response.errors?.firstOrNull()?.message ?: "Failed to save review")
            }
            reviewLists.changed()

            // Pull the new review into the cached details so the section updates.
            refreshMediaDetails(mediaId)

            response.data?.SaveReview?.id ?: 0
        }
    }

    override suspend fun deleteReview(reviewId: Int, mediaId: Int): Result<Unit> {
        return safeApiCall {
            val response = apolloClient.mutation(
                com.anisync.android.DeleteReviewMutation(id = Optional.present(reviewId))
            ).execute()

            if (response.hasErrors() || response.data?.DeleteReview?.deleted != true) {
                throw Exception(response.errors?.firstOrNull()?.message ?: "Failed to delete review")
            }
            reviewLists.changed()

            // Drop the deleted review from the cached details.
            refreshMediaDetails(mediaId)
        }
    }

    override suspend fun getStaffDetails(
        id: Int,
        page: Int,
        staffMediaPage: Int,
        allowCached: Boolean
    ): Result<StaffDetails> {
        return safeApiCall {
            // See getCharacterDetails for how a page comes from the cache.
            val owner = pageReads.owner()
            val firstPage = page == 1 && staffMediaPage == 1
            val response = apolloClient.query(
                GetStaffDetailsQuery(
                    id = id,
                    page = Optional.presentIfNotNull(page),
                    staffMediaPage = Optional.presentIfNotNull(staffMediaPage)
                )
            )
                .fetchPolicy(pageReads.policy(FavouriteEntity.STAFF, id, firstPage, allowCached, owner))
                .allowStaleInManual()
                .execute()

            val staffData = response.data?.Staff
                ?: throw Exception("Staff not found")

            val alternativeNames = staffData.name?.alternative?.filterNotNull() ?: emptyList()

            val pageInfo = staffData.characters?.pageInfo
            val hasNextPage = pageInfo?.hasNextPage ?: false

            val voicedCharacters = staffData.characters?.edges
                ?.mapNotNull { it?.staffVoicedCharacterFields?.toDomain() }
                ?.distinctBy { it.characterId }
                ?: emptyList()

            val effectiveIsFav = pageReads.settle(
                FavouriteEntity.STAFF, id, staffData.isFavourite ?: false, response.isFromCache, firstPage, owner
            )

            val productionMedia = staffData.staffMedia?.edges
                ?.mapNotNull { it?.staffProductionMediaFields?.toDomain() }
                ?.distinctBy { "${it.mediaId}_${it.staffRole.orEmpty()}" }
                ?: emptyList()
            val productionMediaHasNextPage =
                staffData.staffMedia?.pageInfo?.hasNextPage ?: false

            StaffDetails(
                id = staffData.id,
                name = staffData.name?.full ?: "Unknown",
                nativeName = staffData.name?.native,
                nameUserPreferred = staffData.name?.userPreferred ?: staffData.name?.full ?: "Unknown",
                alternativeNames = alternativeNames,
                imageUrl = staffData.image?.large,
                description = staffData.description,
                gender = staffData.gender,
                age = staffData.age,
                bloodType = staffData.bloodType,
                height = staffData.height?.personHeightFields?.toDomain(),
                dateOfBirth = staffData.dateOfBirth?.let {
                    formatFuzzyDateShort(it.month, it.day, it.year)
                },
                dateOfDeath = staffData.dateOfDeath?.let {
                    formatFuzzyDateShort(it.month, it.day, it.year)
                },
                favourites = staffData.favourites,
                isFavourite = effectiveIsFav,
                language = staffData.languageV2,
                primaryOccupations = staffData.primaryOccupations?.filterNotNull() ?: emptyList(),
                yearsActive = staffData.yearsActive?.filterNotNull() ?: emptyList(),
                homeTown = staffData.homeTown,
                voicedCharacters = voicedCharacters,
                hasNextPage = hasNextPage,
                productionMedia = productionMedia,
                productionMediaHasNextPage = productionMediaHasNextPage,
                charactersTotal = pageInfo?.total.exactConnectionTotal(),
                productionTotal = staffData.staffMedia?.pageInfo?.total.exactConnectionTotal()
            )
        }
    }

    override suspend fun getStaffCharactersPage(
        id: Int,
        page: Int
    ): Result<StaffVoicedCharactersPage> {
        return safeApiCall {
            val response = apolloClient.query(GetStaffCharactersPageQuery(id = id, page = page))
                .fetchPolicy(FetchPolicy.NetworkOnly)
                .execute()

            val characters = response.data?.Staff?.characters
                ?: throw Exception("Staff not found")

            StaffVoicedCharactersPage(
                characters = characters.edges
                    ?.mapNotNull { it?.staffVoicedCharacterFields?.toDomain() }
                    ?.distinctBy { it.characterId }
                    ?: emptyList(),
                hasNextPage = characters.pageInfo?.hasNextPage ?: false
            )
        }
    }

    override suspend fun getStaffProductionPage(
        id: Int,
        page: Int
    ): Result<StaffProductionMediaPage> {
        return safeApiCall {
            val response = apolloClient.query(GetStaffProductionPageQuery(id = id, page = page))
                .fetchPolicy(FetchPolicy.NetworkOnly)
                .execute()

            val staffMedia = response.data?.Staff?.staffMedia
                ?: throw Exception("Staff not found")

            StaffProductionMediaPage(
                media = staffMedia.edges
                    ?.mapNotNull { it?.staffProductionMediaFields?.toDomain() }
                    ?.distinctBy { "${it.mediaId}_${it.staffRole.orEmpty()}" }
                    ?: emptyList(),
                hasNextPage = staffMedia.pageInfo?.hasNextPage ?: false
            )
        }
    }

    override suspend fun getStudioDetails(id: Int, page: Int, allowCached: Boolean): Result<StudioDetails> {
        return safeApiCall {
            // See getCharacterDetails for how a page comes from the cache.
            val owner = pageReads.owner()
            val firstPage = page == 1
            val response = apolloClient.query(
                GetStudioDetailsQuery(id = Optional.present(id), page = Optional.present(page))
            )
                .fetchPolicy(pageReads.policy(FavouriteEntity.STUDIO, id, firstPage, allowCached, owner))
                .allowStaleInManual()
                .execute()

            val studioData = response.data?.Studio
                ?: throw Exception("Studio not found")

            val pageInfo = studioData.media?.pageInfo
            val hasNextPage = pageInfo?.hasNextPage ?: false

            // AniList can return the same media twice when a media has multiple
            // production links to a single studio (e.g. franchise re-issues).
            // Dedup by mediaId, preferring the edge marked as main studio.
            val mediaList = studioData.media?.edges?.filterNotNull()?.mapNotNull { edge ->
                val node = edge.node ?: return@mapNotNull null
                val mediaId = node.id ?: return@mapNotNull null
                StudioMediaEntry(
                    mediaId = mediaId,
                    titleUserPreferred = node.title?.userPreferred ?: "Unknown",
                    titleRomaji = node.title?.romaji,
                    titleEnglish = node.title?.english,
                    titleNative = node.title?.native,
                    coverUrl = node.coverImage?.large,
                    cover = com.anisync.android.domain.CoverImage.of(
                        node.coverImage?.medium,
                        node.coverImage?.large,
                        node.coverImage?.extraLarge
                    ),
                    bannerUrl = node.bannerImage,
                    format = node.format?.name,
                    type = node.type,
                    status = node.status?.name,
                    year = node.startDate?.year,
                    averageScore = node.averageScore,
                    popularity = node.popularity,
                    favourites = node.favourites,
                    isMainStudio = edge.isMainStudio,
                    isOnList = node.mediaListEntry?.id != null,
                    header = node.mediaHeaderFields.toCardHeader(
                        node.type, null, null, node.averageScore, format = node.format?.name
                    )
                )
            }
                ?.groupBy { it.mediaId }
                ?.map { (_, group) -> group.firstOrNull { it.isMainStudio } ?: group.first() }
                ?: emptyList()

            val effectiveIsFav = pageReads.settle(
                FavouriteEntity.STUDIO, id, studioData.isFavourite, response.isFromCache, firstPage, owner
            )

            StudioDetails(
                id = studioData.id,
                name = studioData.name,
                isAnimationStudio = studioData.isAnimationStudio,
                siteUrl = studioData.siteUrl,
                favourites = studioData.favourites ?: 0,
                isFavourite = effectiveIsFav,
                media = mediaList,
                hasNextPage = hasNextPage,
                mediaTotal = pageInfo?.total.exactConnectionTotal()
            )
        }
    }

    override suspend fun getMediaCharacters(
        mediaId: Int,
        page: Int,
        perPage: Int,
        sort: List<com.anisync.android.type.CharacterSort>?
    ): Result<Pair<List<CharacterInfo>, Boolean>> {
        return safeApiCall {
            val response = apolloClient.query(
                GetMediaCharactersQuery(
                    id = Optional.present(mediaId),
                    page = Optional.present(page),
                    perPage = Optional.present(perPage),
                    sort = Optional.presentIfNotNull(sort)
                )
            )
                // A show's cast does not change. Character carries a seven day window.
                .fetchPolicy(FetchPolicy.CacheFirst)
                .execute()

            val connection = response.data?.Media?.characters
                ?: throw Exception("Media not found")

            val characters = connection.edges?.filterNotNull()?.map { edge ->
                val voiceActors = edge.voiceActorRoles?.filterNotNull()?.mapNotNull { role ->
                    val va = role.voiceActor ?: return@mapNotNull null
                    VoiceActor(
                        id = va.id,
                        nameFull = va.name?.full ?: "Unknown",
                        nameNative = va.name?.native,
                        nameUserPreferred = va.name?.userPreferred ?: va.name?.full ?: "Unknown",
                        imageUrl = va.image?.large ?: va.image?.medium,
                        language = va.languageV2,
                        characterName = role.characterName?.takeIf { it.isNotBlank() },
                        dubGroup = role.dubGroup?.takeIf { it.isNotBlank() }
                    )
                }.orEmpty()
                CharacterInfo(
                    id = edge.node?.id ?: 0,
                    nameFull = edge.node?.name?.full ?: "Unknown",
                    nameNative = edge.node?.name?.native,
                    nameUserPreferred = edge.node?.name?.userPreferred ?: "Unknown",
                    imageUrl = edge.node?.image?.large,
                    role = edge.role?.name ?: "UNKNOWN",
                    voiceActors = voiceActors
                )
            }?.distinctBy { "${it.id}_${it.role}" } ?: emptyList()

            characters to (connection.pageInfo?.hasNextPage ?: false)
        }
    }

    override suspend fun getMediaStaff(
        mediaId: Int,
        page: Int,
        perPage: Int,
        sort: List<com.anisync.android.type.StaffSort>?
    ): Result<Pair<List<com.anisync.android.domain.StaffInfo>, Boolean>> {
        return safeApiCall {
            val response = apolloClient.query(
                GetMediaStaffQuery(
                    id = Optional.present(mediaId),
                    page = Optional.present(page),
                    perPage = Optional.present(perPage),
                    sort = Optional.presentIfNotNull(sort)
                )
            )
                // Same as the cast: crew credits are settled once a show has aired.
                .fetchPolicy(FetchPolicy.CacheFirst)
                .execute()

            val connection = response.data?.Media?.staff
                ?: throw Exception("Media not found")

            val staff = connection.edges?.filterNotNull()?.mapNotNull { edge ->
                val node = edge.node ?: return@mapNotNull null
                com.anisync.android.domain.StaffInfo(
                    id = node.id,
                    nameFull = node.name?.full ?: "Unknown",
                    nameNative = node.name?.native,
                    nameUserPreferred = node.name?.userPreferred ?: node.name?.full ?: "Unknown",
                    imageUrl = node.image?.large,
                    role = edge.role.orEmpty(),
                    primaryOccupations = node.primaryOccupations?.filterNotNull().orEmpty()
                )
            }?.distinctBy { "${it.id}_${it.role}" } ?: emptyList()

            staff to (connection.pageInfo?.hasNextPage ?: false)
        }
    }

    override suspend fun getMediaStats(mediaId: Int): Result<MediaStats> {
        return safeApiCall {
            val response = apolloClient.query(
                GetMediaStatsQuery(id = Optional.present(mediaId))
            )
                // Score distributions and status breakdowns move over days, not minutes, and
                // expire with Media's three hour window.
                .fetchPolicy(FetchPolicy.CacheFirst)
                .execute()

            val media = response.data?.Media ?: throw Exception("Media not found")

            val rankings = media.rankings?.filterNotNull()?.mapNotNull { ranking ->
                val type = when (ranking.type) {
                    com.anisync.android.type.MediaRankType.RATED -> MediaRankingType.RATED
                    com.anisync.android.type.MediaRankType.POPULAR -> MediaRankingType.POPULAR
                    else -> return@mapNotNull null
                }
                MediaRanking(
                    rank = ranking.rank,
                    type = type,
                    year = ranking.year,
                    season = ranking.season?.rawValue,
                    allTime = ranking.allTime ?: false,
                    context = ranking.context
                )
            }.orEmpty()

            val recentActivity = media.trends?.nodes?.filterNotNull()
                ?.map { node -> MediaTrendPoint(dateSeconds = node.date.toLong(), activity = node.trending) }
                ?.sortedBy { it.dateSeconds }
                .orEmpty()

            // The API records one trend row per day and several days can carry the same
            // episode number; keep the latest (most settled) row per episode and order
            // for the progression charts.
            val airingProgression = media.airingTrends?.nodes?.filterNotNull()
                ?.mapNotNull { node ->
                    val episode = node.episode ?: return@mapNotNull null
                    MediaAiringTrend(
                        episode = episode,
                        dateSeconds = node.date.toLong(),
                        averageScore = node.averageScore,
                        watching = node.inProgress
                    )
                }
                ?.groupBy { it.episode }
                ?.map { (_, rows) -> rows.maxBy { it.dateSeconds } }
                ?.sortedBy { it.episode }
                .orEmpty()

            val scoreDistribution = media.stats?.scoreDistribution?.filterNotNull()
                ?.mapNotNull { slice ->
                    val score = slice.score ?: return@mapNotNull null
                    MediaScoreSlice(score = score, amount = slice.amount ?: 0)
                }
                .orEmpty()

            val statusDistribution = media.stats?.statusDistribution?.filterNotNull()
                ?.mapNotNull { slice ->
                    val status = slice.status?.rawValue ?: return@mapNotNull null
                    MediaStatusSlice(status = status, amount = slice.amount ?: 0)
                }
                .orEmpty()

            MediaStats(
                rankings = rankings,
                recentActivity = recentActivity,
                airingProgression = airingProgression,
                scoreDistribution = scoreDistribution,
                statusDistribution = statusDistribution
            )
        }
    }
}

// One edge per character, already server-ordered by the characters' own favourites
// (FAVOURITES_DESC); edge.media carries the roles, so no client-side regrouping.
/**
 * AniList reports at most 500 for a nested connection's `pageInfo.total`, and it is the cap rather
 * than the data: Mayumi Tanaka, Erica Schroeder and Renato Novara all come back as exactly 500
 * however large their real cast lists are, at any page size (`lastPage` tracks the cap too). A total
 * sitting on the cap therefore means "at least this many", so it is dropped instead of being shown
 * as a count — every voice actor claiming 500 roles is worse than claiming none.
 */
private const val ANILIST_CONNECTION_TOTAL_CAP = 500

private fun Int?.exactConnectionTotal(): Int? = this?.takeIf { it < ANILIST_CONNECTION_TOTAL_CAP }

private fun StaffVoicedCharacterFields.toDomain(): VoicedCharacter? {
    val character = node ?: return null
    val charId = character.id ?: return null
    return VoicedCharacter(
        characterId = charId,
        characterName = character.name?.full ?: "Unknown",
        characterNameNative = character.name?.native,
        characterNameUserPreferred = character.name?.userPreferred
            ?: character.name?.full ?: "Unknown",
        characterImageUrl = character.image?.medium,
        mediaAppearances = media?.filterNotNull()?.mapNotNull { node ->
            val mediaId = node.id ?: return@mapNotNull null
            CharacterMediaAppearance(
                mediaId = mediaId,
                mediaTitle = node.title?.userPreferred ?: "Unknown",
                mediaTitleRomaji = node.title?.romaji,
                mediaTitleEnglish = node.title?.english,
                mediaTitleNative = node.title?.native,
                coverUrl = node.coverImage?.large,
                cover = CoverImage.of(
                    node.coverImage?.medium,
                    node.coverImage?.large,
                    node.coverImage?.extraLarge
                ),
                bannerUrl = node.bannerImage,
                startYear = node.startDate?.year,
                characterRole = role?.name,
                popularity = node.popularity,
                averageScore = node.averageScore,
                favourites = node.favourites,
                isOnList = node.mediaListEntry?.id != null,
                header = node.mediaHeaderFields.toCardHeader(
                    node.type, null, null, node.averageScore, format = node.format?.name
                )
            )
        }.orEmpty()
    )
}

private fun StaffProductionMediaFields.toDomain(): StaffProductionMedia? {
    val media = node ?: return null
    val mediaId = media.id ?: return null
    return StaffProductionMedia(
        mediaId = mediaId,
        titleUserPreferred = media.title?.userPreferred ?: "Unknown",
        titleRomaji = media.title?.romaji,
        titleEnglish = media.title?.english,
        titleNative = media.title?.native,
        coverUrl = media.coverImage?.large,
        cover = CoverImage.of(
            media.coverImage?.medium,
            media.coverImage?.large,
            media.coverImage?.extraLarge
        ),
        bannerUrl = media.bannerImage,
        type = media.type,
        startYear = media.startDate?.year,
        staffRole = staffRole,
        popularity = media.popularity,
        averageScore = media.averageScore,
        favourites = media.favourites,
        isOnList = media.mediaListEntry?.id != null,
        header = media.mediaHeaderFields.toCardHeader(
            media.type, null, null, media.averageScore, format = media.format?.name
        )
    )
}

private fun PersonHeightFields.toDomain(): PersonHeight? {
    fun value(metric: Double?, imperial: String?) = metric?.let { PersonHeight.Value(it, imperial) }
    return PersonHeight(
        initial = initial?.let { value(it.metric, it.imperial) },
        min = min?.let { value(it.metric, it.imperial) },
        max = max?.let { value(it.metric, it.imperial) }
    ).takeIf { it.ends != null }
}
