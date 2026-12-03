package com.anisync.android.data

import com.anisync.android.GetUserActivitiesQuery
import com.anisync.android.domain.ActivityRoot
import com.anisync.android.fragment.ActivityFields
import com.apollographql.apollo.api.Optional

/**
 * The activity query for [roots] alone. AniList charges for every page it runs, so a page nobody is
 * looking at is switched off instead of fetched and ignored.
 */
internal fun activityPagesQuery(userId: Int, roots: Set<ActivityRoot>) = GetUserActivitiesQuery(
    userId = Optional.present(userId),
    withAll = Optional.present(ActivityRoot.ALL in roots),
    withText = Optional.present(ActivityRoot.TEXT in roots),
    withReceived = Optional.present(ActivityRoot.RECEIVED in roots),
    withSent = Optional.present(ActivityRoot.SENT in roots),
)

/** Every activity the answer carries, whichever of the pages were asked for. */
internal fun GetUserActivitiesQuery.Data.activityFields(): List<ActivityFields> {
    val out = ArrayList<ActivityFields>()
    allActivities?.activities?.filterNotNull()?.forEach { out.add(it.activityFields) }
    textActivities?.activities?.filterNotNull()?.forEach { out.add(it.activityFields) }
    messageReceived?.activities?.filterNotNull()?.forEach { out.add(it.activityFields) }
    messageSent?.activities?.filterNotNull()?.forEach { out.add(it.activityFields) }
    return out
}
