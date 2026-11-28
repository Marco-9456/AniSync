package com.anisync.android.presentation.util

import com.anisync.android.domain.AccountMemory
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AccountMemoryImpl @Inject constructor(
    private val recentPages: RecentPages,
) : AccountMemory {

    /** Every hand-off and morph offer lives in a [HandoffStore], so this reaches all of them. */
    override fun clearHandoffs() = HandoffStore.clearAll()

    override fun forget(accountId: Int) = recentPages.forget(accountId)
}
