package com.anisync.android.domain

import javax.inject.Inject
import kotlin.time.Duration

/**
 * Pulls the active account's AniList options and mirrors them into local settings. Safe to call on
 * app start and on account switch, it no-ops (returns an error result) when signed out.
 *
 * Pulled again only once the options are older than [lifetime], so a start soon after the last one
 * costs nothing. Pass [Duration.ZERO] to ask regardless.
 */
class SyncUserOptionsUseCase @Inject constructor(
    private val repository: UserOptionsRepository,
) {
    suspend operator fun invoke(lifetime: Duration): Result<Unit> = repository.pullIfStale(lifetime)
}
