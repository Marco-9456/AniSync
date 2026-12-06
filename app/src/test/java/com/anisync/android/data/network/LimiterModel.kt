package com.anisync.android.data.network

import com.anisync.android.data.util.ApiError
import com.anisync.android.data.util.Clock
import kotlinx.coroutines.delay
import kotlin.random.Random

/**
 * A model of AniList's limiter for tests that drive the real [RateLimitGate].
 *
 * The invariant tests and the scenario budgets both need a server that keeps its own count and its
 * own window boundary, and only ever answers the way AniList answers. It lives here so neither has
 * to copy it.
 */
internal class Answer(
    val status: Int,
    val limit: Int?,
    val remaining: Int?,
    val retryAfterSeconds: Long?,
)

/**
 * AniList's limiter as documented, with one addition: [windowStartMs] says where its window
 * boundary really sits. The client cannot see it and has to infer one, and the gap between the
 * two is what a rollover guess gets wrong.
 */
internal class FakeAniList(
    private val clock: Clock,
    private val limit: Int,
    windowStartMs: Long,
    private val chaos: Chaos = Chaos.None,
) {
    private var windowStart = windowStartMs
    private var used = 0

    var served = 0
        private set

    /** Units the server charged for requests it served. */
    var unitsServed = 0
        private set

    var rateLimited = 0
        private set

    /** Requests the server was asked to serve while it had nothing left. */
    var overspent = 0
        private set

    /** [cost] is what AniList charges the request, one per root field or listed page. */
    fun answer(cost: Int = 1): Answer {
        val now = clock.nowMs()
        while (now - windowStart >= RateLimitWindow.WINDOW_MS) {
            windowStart += RateLimitWindow.WINDOW_MS
            used = 0
        }
        if (used + cost > limit) {
            rateLimited++
            overspent++
            val leftMs = windowStart + RateLimitWindow.WINDOW_MS - now
            return chaos.mangle(
                Answer(429, limit, 0, (leftMs + 999) / 1_000),
            )
        }
        used += cost
        served++
        unitsServed += cost
        return chaos.mangle(Answer(200, limit, limit - used, null))
    }
}

/**
 * Header shapes the client has no right to expect but must survive: a limit of zero, a negative
 * count, a `Retry-After` of hours, no rate limit headers at all.
 *
 * None of these are hypothetical in the sense that matters. They are what a proxy, a cache or a
 * maintenance page in front of the API can produce, and the window folds every one of them in
 * without being told which it is getting.
 */
internal fun interface Chaos {
    fun mangle(answer: Answer): Answer

    companion object {
        val None = Chaos { it }

        fun seeded(random: Random) = Chaos { answer ->
            when (random.nextInt(0, 12)) {
                0 -> Answer(answer.status, null, null, answer.retryAfterSeconds)
                1 -> Answer(answer.status, 0, answer.remaining, answer.retryAfterSeconds)
                2 -> Answer(answer.status, answer.limit, -1, answer.retryAfterSeconds)
                3 -> Answer(answer.status, answer.limit, answer.remaining, 9_999L)
                4 -> Answer(answer.status, answer.limit, answer.remaining, null)
                5 -> Answer(answer.status, -5, answer.remaining, answer.retryAfterSeconds)
                else -> answer
            }
        }
    }
}

internal sealed interface Outcome {
    data object Served : Outcome
    data object RateLimited : Outcome
    data class Refused(val error: ApiError) : Outcome
}

internal const val MODEL_LATENCY_MS = 500L

/**
 * One request end to end: wait for the gate, spend a round trip, report what came back.
 *
 * The `finally` is the contract the gate depends on, so the test honours it exactly as
 * [AniListHttpInterceptor] does, cancellation included.
 */
internal suspend fun call(
    gate: RateLimitGate,
    server: FakeAniList,
    priority: RequestPriority = RequestPriority.Interactive,
    latencyMs: Long = MODEL_LATENCY_MS,
    retriesOn429: Int = 1,
    cost: Int = 1,
): Outcome {
    var attempts = 0
    while (true) {
        attempts++
        try {
            gate.acquire(priority, cost)
        } catch (e: ApiError) {
            return Outcome.Refused(e)
        }
        val answer = try {
            delay(latencyMs)
            server.answer(cost).also {
                gate.onResponse(it.status, it.limit, it.remaining, it.retryAfterSeconds, cost)
            }
        } finally {
            gate.release()
        }
        if (answer.status != 429) return Outcome.Served
        if (attempts > retriesOn429) return Outcome.RateLimited
        // The 429 has blocked the gate, so the next acquire waits the timeout out before it
        // goes again. That is what RetryPolicy and the error interceptor do between them.
    }
}

/** Production spacing and reserves, with the interactive wait long enough to span a boundary. */
internal val ModelGateConfig = RateLimitConfig(
    minGapMs = 120L,
    maxInteractiveWaitMs = 40_000L,
    jitterMs = 0L,
)

internal fun modelGate(
    clock: Clock,
    monitor: RateLimitMonitor,
    config: RateLimitConfig = ModelGateConfig,
    seed: Int = 0,
    neighbours: NeighbourSpend = NeighbourSpend.None,
) = RateLimitGate(
    clock = clock,
    monitor = monitor,
    persistence = RateLimitPersistence.None,
    config = config,
    random = Random(seed),
    neighbours = neighbours,
)

/** A ledger on a real clock, for tests that only need the interceptor to have one. */
internal fun testLedger(clock: Clock = Clock { System.nanoTime() / 1_000_000 }) = RequestLedger(clock)
