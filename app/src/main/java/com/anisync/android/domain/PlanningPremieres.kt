package com.anisync.android.domain

import kotlin.time.Duration.Companion.hours

/** The first episode of a Planning title and when AniList says it airs. */
data class PlanningPremiere(
    val airingId: Int,
    val mediaId: Int,
    val airingAt: Long,
)

/**
 * Where a premiere stands against the clock. The hour arithmetic is the one the alerts always used,
 * whole hours truncated, so a premiere 2 h 59 min away is still imminent.
 */
enum class PremiereTier {
    /** Further away than the advance notice reaches. */
    Later,

    /** Inside the advance notice, "airs tomorrow at 18:00". */
    Advance,

    /** Inside the imminent notice, "airs in 2 hours". */
    Imminent,

    /** Aired, and recently enough that the person has not been told yet. */
    Aired,

    /** Aired longer ago than an alert is worth. */
    Expired,
}

/** What the last look at the Planning titles' first episodes saw, and which titles it covered. */
data class PremiereSnapshot(
    val fetchedAtMs: Long,
    val coveredMediaIds: Set<Int>,
    val premieres: List<PlanningPremiere>,
)

/**
 * Decides from a stored list of premieres whether an alert can be due, so a poll that finds nothing
 * due asks AniList nothing. The list is read from AniList every [REFRESH_EVERY] and whenever a title
 * joins the Planning list. Before an alert is shown the worker still asks AniList about the
 * candidates, so a premiere that moved since the last look cannot produce a wrong alert.
 */
object PlanningAlerts {
    const val ADVANCE_NOTICE_HOURS = 12
    const val IMMINENT_NOTICE_HOURS = 2
    const val RECENCY_DAYS = 7

    val REFRESH_EVERY = 6.hours

    /** The look ahead reaches the advance notice of anything that could come due before the next refresh. */
    private const val LOOKAHEAD_HOURS = ADVANCE_NOTICE_HOURS + 6 + 2
    private const val SECONDS_PER_HOUR = 3600L
    private const val SECONDS_PER_DAY = 24 * SECONDS_PER_HOUR

    fun tier(premiere: PlanningPremiere, nowSeconds: Long): PremiereTier {
        val until = premiere.airingAt - nowSeconds
        return when {
            until <= 0 -> if (-until <= RECENCY_DAYS * SECONDS_PER_DAY) PremiereTier.Aired else PremiereTier.Expired
            until / SECONDS_PER_HOUR <= IMMINENT_NOTICE_HOURS -> PremiereTier.Imminent
            until / SECONDS_PER_HOUR <= ADVANCE_NOTICE_HOURS -> PremiereTier.Advance
            else -> PremiereTier.Later
        }
    }

    /** The window one refresh asks for, in epoch seconds: the recent past and the day ahead. */
    fun window(nowSeconds: Long): LongRange =
        (nowSeconds - RECENCY_DAYS * SECONDS_PER_DAY)..(nowSeconds + LOOKAHEAD_HOURS * SECONDS_PER_HOUR)

    /**
     * True when the stored look is missing, old, from a clock that has since gone backwards, or
     * does not cover a title that is on the Planning list now. A title that left the list does not
     * make it stale, the alerts only read the titles still on it.
     */
    fun needsRefresh(snapshot: PremiereSnapshot?, planningIds: Set<Int>, nowMs: Long): Boolean {
        if (snapshot == null) return true
        val age = nowMs - snapshot.fetchedAtMs
        if (age < 0 || age >= REFRESH_EVERY.inWholeMilliseconds) return true
        return planningIds.any { it !in snapshot.coveredMediaIds }
    }

    /** The marker that records a tier's alert as sent, shared with the alert code. */
    fun markerKey(tier: PremiereTier, airingId: Int): String = when (tier) {
        PremiereTier.Imminent -> "imminent_$airingId"
        else -> "advance_$airingId"
    }

    /** Which of the two checks an alert can come from right now. */
    data class Due(val aired: Boolean, val upcoming: Boolean)

    /**
     * Which checks have something to say. [notifiedMedia] are the titles whose premiere alert was
     * already sent, [sentMarkers] the advance and imminent markers already written. A check that
     * is switched off is never due.
     */
    fun due(
        candidates: List<Pair<PlanningPremiere, PremiereTier>>,
        planningEnabled: Boolean,
        upcomingEnabled: Boolean,
        notifiedMedia: Set<Int>,
        sentMarkers: Set<String>,
    ): Due = Due(
        aired = planningEnabled && candidates.any { (premiere, tier) ->
            tier == PremiereTier.Aired && premiere.mediaId !in notifiedMedia
        },
        upcoming = upcomingEnabled && candidates.any { (premiere, tier) ->
            (tier == PremiereTier.Advance || tier == PremiereTier.Imminent) &&
                markerKey(tier, premiere.airingId) !in sentMarkers
        },
    )

    /**
     * The next instant, in epoch seconds, at which a premiere gains an alert it has not given yet,
     * or null when none will. An alert already sent, a check switched off and a boundary already
     * behind give nothing, so a premiere whose alert is due now is left to the run looking at it.
     * A timer is set for this instant when the poll is too slow to be there on time.
     */
    fun nextAlertAt(
        premieres: List<PlanningPremiere>,
        nowSeconds: Long,
        planningEnabled: Boolean,
        upcomingEnabled: Boolean,
        notifiedMedia: Set<Int>,
        sentMarkers: Set<String>,
    ): Long? {
        var next: Long? = null
        fun consider(at: Long) {
            if (at > nowSeconds && (next == null || at < next!!)) next = at
        }
        for (premiere in premieres) {
            if (upcomingEnabled) {
                if (markerKey(PremiereTier.Advance, premiere.airingId) !in sentMarkers) {
                    consider(enters(premiere, ADVANCE_NOTICE_HOURS))
                }
                if (markerKey(PremiereTier.Imminent, premiere.airingId) !in sentMarkers) {
                    consider(enters(premiere, IMMINENT_NOTICE_HOURS))
                }
            }
            if (planningEnabled && premiere.mediaId !in notifiedMedia) consider(premiere.airingAt)
        }
        return next
    }

    /** The first second at which [tier] counts a premiere inside a notice of [hours] whole hours. */
    private fun enters(premiere: PlanningPremiere, hours: Int): Long =
        premiere.airingAt - (hours + 1) * SECONDS_PER_HOUR + 1

    /** The markers [due] needs to know about, for the caller to look up. */
    fun upcomingMarkers(candidates: List<Pair<PlanningPremiere, PremiereTier>>): List<String> =
        candidates
            .filter { (_, tier) -> tier == PremiereTier.Advance || tier == PremiereTier.Imminent }
            .map { (premiere, tier) -> markerKey(tier, premiere.airingId) }

    /**
     * The premieres of titles still on the Planning list that sit in a tier an alert can come from,
     * for the caller to test against its own sent markers.
     */
    fun candidates(
        premieres: List<PlanningPremiere>,
        planningIds: Set<Int>,
        nowSeconds: Long,
    ): List<Pair<PlanningPremiere, PremiereTier>> =
        premieres.asSequence()
            .filter { it.mediaId in planningIds }
            .map { it to tier(it, nowSeconds) }
            .filter { (_, tier) -> tier == PremiereTier.Advance || tier == PremiereTier.Imminent || tier == PremiereTier.Aired }
            .toList()
}

/** Turns a [PremiereSnapshot] into one line of text and back, so it can sit in preferences. */
object PremiereCodec {
    private const val VERSION = "v1"

    fun encode(snapshot: PremiereSnapshot): String = listOf(
        VERSION,
        snapshot.fetchedAtMs.toString(),
        snapshot.coveredMediaIds.sorted().joinToString(","),
        snapshot.premieres.joinToString(",") { "${it.airingId}:${it.mediaId}:${it.airingAt}" },
    ).joinToString("|")

    /** Null for anything that is not a well formed v1 line, which reads as "never looked". */
    fun decode(text: String?): PremiereSnapshot? {
        if (text == null) return null
        val parts = text.split("|")
        if (parts.size != 4 || parts[0] != VERSION) return null
        val fetchedAt = parts[1].toLongOrNull() ?: return null
        val covered = parts[2].splitToList().map { it.toIntOrNull() ?: return null }.toSet()
        val premieres = parts[3].splitToList().map { entry ->
            val fields = entry.split(":")
            if (fields.size != 3) return null
            PlanningPremiere(
                airingId = fields[0].toIntOrNull() ?: return null,
                mediaId = fields[1].toIntOrNull() ?: return null,
                airingAt = fields[2].toLongOrNull() ?: return null,
            )
        }
        return PremiereSnapshot(fetchedAt, covered, premieres)
    }

    private fun String.splitToList(): List<String> = if (isEmpty()) emptyList() else split(",")
}
