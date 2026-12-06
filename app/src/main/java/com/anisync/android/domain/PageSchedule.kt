package com.anisync.android.domain

/** One request of a list that grows by scrolling: AniList's page number and how many items it holds. */
data class PageRequest(val page: Int, val perPage: Int)

/**
 * The size of each request of a list the reader scrolls through. AniList charges per request and
 * not per item, and a page holds at most 50. So the first two requests ask for [FIRST_SIZE] items
 * to paint quickly, and every one after asks for [LATER_SIZE].
 *
 * Both sizes sit on one grid, because [LATER_SIZE] is twice [FIRST_SIZE], so the ranges follow each
 * other with no gap and no overlap: items 1 to 25, 26 to 50, then 51 to 100 as page 2 of 50, 101 to
 * 150 as page 3, and on.
 *
 * Callers count their requests, a step each from 1, and keep that count in place of AniList's page
 * number. The two agree for the first two steps only.
 */
object PageSchedule {
    const val FIRST_SIZE = 25
    const val LATER_SIZE = 50

    /** The request to make at [step], counting from 1. */
    fun request(step: Int): PageRequest {
        require(step >= 1) { "Steps count from 1, got $step" }
        return if (step <= 2) {
            PageRequest(page = step, perPage = FIRST_SIZE)
        } else {
            PageRequest(page = step - 1, perPage = LATER_SIZE)
        }
    }
}
