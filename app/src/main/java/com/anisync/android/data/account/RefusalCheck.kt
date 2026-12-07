package com.anisync.android.data.account

import com.anisync.android.GetViewerQuery
import com.anisync.android.data.network.findApiError
import com.anisync.android.data.network.withRequestSource
import com.anisync.android.data.util.ApiError
import com.apollographql.cache.normalized.FetchPolicy
import com.apollographql.cache.normalized.fetchPolicy
import dagger.Lazy
import kotlinx.coroutines.delay
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * Asks AniList again before a refused token signs an account out.
 *
 * AniList has refused tokens that still worked minutes later. Taking the first refusal as final
 * signed out every account on a phone nobody was using, because the switch to the next account met
 * the same refusal.
 */
@Singleton
class RefusalCheck @Inject constructor(
    private val clients: Lazy<TokenedApolloClientFactory>,
) {
    /** True only when a fresh `GetViewer` with [token] is refused again after every one of [pauses]. */
    suspend fun confirms(token: String, pauses: List<Duration> = PAUSES): Boolean =
        refusedThroughout(pauses) { viewerFailure(token) }

    private suspend fun viewerFailure(token: String): Throwable? = try {
        withRequestSource("account.recheck") {
            clients.get().create(token).query(GetViewerQuery())
                .fetchPolicy(FetchPolicy.NetworkOnly)
                .execute()
                .exception
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        e
    }

    companion object {
        /** A minute of refusals before a token counts as dead. */
        val PAUSES = listOf(10.seconds, 50.seconds)

        /** One question at once, to see whether AniList refuses another account right now too. */
        val NOW = listOf(Duration.ZERO)
    }
}

/**
 * Asks [probe] once after each of [pauses], true only when every answer is a refused token. An
 * answer, or a failure of any other kind, ends the check with false.
 */
internal suspend fun refusedThroughout(pauses: List<Duration>, probe: suspend () -> Throwable?): Boolean {
    for (pause in pauses) {
        delay(pause)
        if (probe().findApiError() !is ApiError.TokenRejected) return false
    }
    return true
}
