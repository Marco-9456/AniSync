package com.anisync.android.presentation.profile

import com.anisync.android.domain.ActivityRoot
import com.anisync.android.domain.UserActivity

/**
 * The activity pages a filter lists beyond the profile's own feed. AniList charges for each page, so
 * they are not part of the profile load: the filter asks for them when it opens.
 */
internal fun ProfileActivityFilter.extraRoots(own: Boolean): Set<ActivityRoot> = when (this) {
    ProfileActivityFilter.STATUS -> setOf(ActivityRoot.TEXT)
    ProfileActivityFilter.MESSAGES ->
        if (own) setOf(ActivityRoot.RECEIVED, ActivityRoot.SENT) else setOf(ActivityRoot.RECEIVED)
    ProfileActivityFilter.ALL,
    ProfileActivityFilter.LISTS,
    ProfileActivityFilter.REVIEWS,
    ProfileActivityFilter.THREADS,
    ProfileActivityFilter.COMMENTS -> emptySet()
}

/**
 * What the Status and Messages filters have fetched so far: each asks once when it first opens and
 * keeps its answer until a pull starts over.
 */
internal data class ProfileExtraActivities(
    val activities: List<UserActivity> = emptyList(),
    val loaded: Set<ProfileActivityFilter> = emptySet(),
    val loading: Set<ProfileActivityFilter> = emptySet(),
    val failed: Set<ProfileActivityFilter> = emptySet(),
    /** Bumped by [cleared], so an answer that was already on its way when a pull started is dropped. */
    val epoch: Int = 0,
) {
    fun shouldAsk(filter: ProfileActivityFilter, force: Boolean = false): Boolean =
        filter !in loading && (force || filter !in loaded)

    fun asking(filter: ProfileActivityFilter) = copy(loading = loading + filter, failed = failed - filter)

    fun answered(filter: ProfileActivityFilter, items: List<UserActivity>, epoch: Int): ProfileExtraActivities =
        if (epoch != this.epoch) this else copy(
            activities = (activities + items).distinctBy { it.id },
            loaded = loaded + filter,
            loading = loading - filter,
        )

    fun failed(filter: ProfileActivityFilter, epoch: Int): ProfileExtraActivities =
        if (epoch != this.epoch) this else copy(loading = loading - filter, failed = failed + filter)

    /** A pull starts over, what an earlier answer carried may have changed since. */
    fun cleared() = ProfileExtraActivities(epoch = epoch + 1)
}
