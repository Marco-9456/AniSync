package com.anisync.android.data.mapper

import com.anisync.android.domain.CardHeader
import com.anisync.android.domain.LibraryEntry
import com.anisync.android.domain.LibraryStatus
import com.anisync.android.domain.NextAiringEpisode
import com.anisync.android.domain.Trailer
import com.anisync.android.fragment.MediaHeaderFields
import com.anisync.android.type.FuzzyDateInput
import com.anisync.android.type.MediaListStatus
import com.anisync.android.type.MediaType
import com.apollographql.apollo.api.Optional
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

private val SYSTEM_ZONE: ZoneId = ZoneId.systemDefault()

/*
 * A FuzzyDate carries a pure calendar date (year/month/day) — no time, no zone.
 * We anchor it to UTC midnight so it round-trips cleanly with Material3's
 * DatePicker, whose selectedDateMillis is always UTC-based. Interpreting these
 * millis in the system zone (the previous behaviour) shifted the date by the UTC
 * offset — picking the 3rd stored the 2nd for users behind UTC. See issue #85.
 */

fun MediaListStatus.toDomainStatus(): LibraryStatus {
    return when (this) {
        MediaListStatus.CURRENT -> LibraryStatus.CURRENT
        MediaListStatus.PLANNING -> LibraryStatus.PLANNING
        MediaListStatus.COMPLETED -> LibraryStatus.COMPLETED
        MediaListStatus.DROPPED -> LibraryStatus.DROPPED
        MediaListStatus.PAUSED -> LibraryStatus.PAUSED
        MediaListStatus.REPEATING -> LibraryStatus.REPEATING
        MediaListStatus.UNKNOWN__ -> LibraryStatus.UNKNOWN
    }
}

fun LibraryStatus.toApiStatus(): MediaListStatus {
    return when (this) {
        LibraryStatus.CURRENT -> MediaListStatus.CURRENT
        LibraryStatus.PLANNING -> MediaListStatus.PLANNING
        LibraryStatus.COMPLETED -> MediaListStatus.COMPLETED
        LibraryStatus.DROPPED -> MediaListStatus.DROPPED
        LibraryStatus.PAUSED -> MediaListStatus.PAUSED
        LibraryStatus.REPEATING -> MediaListStatus.REPEATING
        LibraryStatus.UNKNOWN -> MediaListStatus.CURRENT
    }
}

/**
 * Reads AniList's `advancedScores` Json blob into a category-keyed map.
 *
 * The scalar arrives as `kotlin.Any`, a map whose values are whatever the JSON parser produced
 * (Int, Double or a numeric String depending on the entry), so every value goes through [Number] or
 * a parse rather than a cast. Unrated categories come back as 0 from AniList and are dropped, which
 * is what keeps them out of the average the sheet shows.
 */
fun Any?.toScoreMap(): Map<String, Double> {
    val raw = this as? Map<*, *> ?: return emptyMap()
    return raw.mapNotNull { (key, value) ->
        val name = key as? String ?: return@mapNotNull null
        val score = when (value) {
            is Number -> value.toDouble()
            is String -> value.toDoubleOrNull()
            else -> null
        } ?: return@mapNotNull null
        if (score <= 0.0) null else name to score
    }.toMap()
}

/**
 * Maps fuzzy date components to epoch millis at UTC 00:00 of the given date.
 */
fun mapFuzzyDateToLong(year: Int?, month: Int?, day: Int?): Long? {
    if (year == null) return null
    val safeMonth = month ?: 1
    val safeDay = day ?: 1
    return LocalDate.of(year, safeMonth, safeDay)
        .atStartOfDay(ZoneOffset.UTC)
        .toInstant()
        .toEpochMilli()
}

fun Long.toFuzzyDateInput(): FuzzyDateInput {
    val date = Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()
    return FuzzyDateInput(
        year = Optional.present(date.year),
        month = Optional.present(date.monthValue),
        day = Optional.present(date.dayOfMonth)
    )
}

/**
 * The user's *local* today, expressed as UTC-midnight millis so it matches the
 * fuzzy-date/DatePicker convention used everywhere else. Use this for auto-filled
 * start/completed dates instead of [System.currentTimeMillis], whose time-of-day
 * component would otherwise land on the wrong calendar day near midnight.
 */
fun todayUtcMillis(): Long =
    LocalDate.now(SYSTEM_ZONE).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

/**
 * Carries what a title page's header draws onto a card's entry, so the page opens on it. A trailer
 * counts only with an id and a site, the rule the title page itself maps it by.
 */
fun LibraryEntry.withHeader(header: MediaHeaderFields): LibraryEntry = copy(
    coverColor = header.coverImage?.color,
    bannerUrl = header.bannerImage,
    trailer = header.trailer?.takeIf { it.id != null && it.site != null }
        ?.let { Trailer(id = it.id, site = it.site, thumbnail = it.thumbnail) },
    season = header.season,
    duration = header.duration,
    mediaStartDate = mediaStartDate ?: header.startDate?.let { mapFuzzyDateToLong(it.year, it.month, it.day) },
    nextAiringEpisode = nextAiringEpisode ?: header.nextAiringEpisode?.episode,
    timeUntilAiring = timeUntilAiring ?: header.nextAiringEpisode?.timeUntilAiring,
    nextAiringEpisodeTime = nextAiringEpisodeTime ?: header.nextAiringEpisode?.airingAt?.toLong(),
    headerFetched = true
)

/** The same header for a related or recommended title, which has no entry of its own to carry it. */
fun MediaHeaderFields.toCardHeader(
    type: MediaType?,
    episodes: Int?,
    chapters: Int?,
    averageScore: Int?,
    format: String? = null
): CardHeader = CardHeader(
    type = type,
    format = format,
    episodes = episodes,
    chapters = chapters,
    averageScore = averageScore,
    coverColor = coverImage?.color,
    bannerUrl = bannerImage,
    trailer = trailer?.takeIf { it.id != null && it.site != null }
        ?.let { Trailer(id = it.id, site = it.site, thumbnail = it.thumbnail) },
    season = season?.name,
    startYear = startDate?.year,
    duration = duration,
    nextAiringEpisode = nextAiringEpisode?.let {
        NextAiringEpisode(episode = it.episode, airingAt = it.airingAt.toLong(), timeUntilAiring = it.timeUntilAiring)
    }
)
