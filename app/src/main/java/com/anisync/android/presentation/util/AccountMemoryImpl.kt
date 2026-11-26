package com.anisync.android.presentation.util

import com.anisync.android.domain.AccountMemory
import com.anisync.android.presentation.activity.ActivityHandoffs
import com.anisync.android.presentation.details.MediaHandoffs
import com.anisync.android.presentation.details.PersonHandoffs
import com.anisync.android.presentation.forum.ThreadHandoffs
import com.anisync.android.presentation.navigation.Morphs
import com.anisync.android.presentation.profile.ProfileHandoffs
import com.anisync.android.presentation.review.ReviewHandoffs
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AccountMemoryImpl @Inject constructor(
    private val recentPages: RecentPages,
) : AccountMemory {

    override fun clearHandoffs() {
        MediaHandoffs.clear()
        PersonHandoffs.clear()
        ProfileHandoffs.clear()
        ThreadHandoffs.clear()
        ReviewHandoffs.clear()
        ActivityHandoffs.clear()
        Morphs.clear()
    }

    override fun forget(accountId: Int) = recentPages.forget(accountId)
}
