package com.anisync.android.domain

/** What the screens keep in memory for the signed-in account, beside Room and Apollo. */
interface AccountMemory {
    /** The active account is changing, so nothing one of its screens handed to the next may stay. */
    fun clearHandoffs()

    /** [accountId] signed out or was removed, so the pages remembered for it go as well. */
    fun forget(accountId: Int)
}
