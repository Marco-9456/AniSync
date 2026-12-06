package com.anisync.android.domain

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Counts the times a title joined or left a list. A view built from the list's titles, such as the
 * calendar's own week, cannot tell that from what it holds, so it keeps the count it was built under
 * and asks again once the count has moved. A counter rather than an event, like [ListSaves].
 *
 * It counts for the whole device, so one account's change also sends another account's view back
 * once, which costs a request and never shows a wrong list.
 */
@Singleton
class ListMembership @Inject constructor() {

    private val _count = MutableStateFlow(0L)
    val count: StateFlow<Long> = _count.asStateFlow()

    fun changed() = _count.update { it + 1 }
}
