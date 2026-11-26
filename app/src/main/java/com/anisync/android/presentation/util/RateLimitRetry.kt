package com.anisync.android.presentation.util

import com.anisync.android.domain.Result
import kotlinx.coroutines.delay

/**
 * Asks again while AniList answers with a rate limit, once the wait it names is over plus a second,
 * at most [maxRetries] times. A rate limit is the one failure that says when to try again, so a page
 * holding its placeholders through one resolves itself when the block lifts.
 */
suspend fun <T> retryRateLimited(maxRetries: Int = 3, load: suspend () -> Result<T>): Result<T> {
    var retries = 0
    while (true) {
        val result = load()
        val waitSeconds = (result as? Result.Error)?.countdownSeconds
        if (waitSeconds == null || waitSeconds <= 0 || retries++ >= maxRetries) return result
        delay(waitSeconds * 1_000 + RetryGraceMillis)
    }
}

private const val RetryGraceMillis = 1_000L
