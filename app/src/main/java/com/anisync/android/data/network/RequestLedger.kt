package com.anisync.android.data.network

import com.anisync.android.data.util.Clock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.Instant
import java.time.ZoneId

/** How a request that reached [RequestLedger] ended. */
enum class RequestOutcome {
    Ok,

    /** AniList answered 429. */
    RateLimited,

    /** The gate bounced a background or prefetch request, nothing was sent. */
    Deferred,

    /** The gate bounced an interactive request that would have waited past its limit. */
    Refused,

    /** A non-2xx answer other than 429, or a transport failure. */
    Failed,

    /** The answer arrived after another account became active and was thrown away. */
    SessionChanged,

    /** The caller went away first. */
    Cancelled,
}

/**
 * One request AniList was asked to serve, or was never asked because the gate said no.
 *
 * Recorded per network request, never per caller: a query several screens asked for at once
 * reaches the interceptor once and is one entry.
 */
data class LedgerEntry(
    /** Wall clock, when the request was first seen. */
    val atMs: Long,
    val operation: String,
    val source: String,
    val priority: RequestPriority,

    /** What AniList charges for it, see [RequestCost]. */
    val cost: Int,
    val outcome: RequestOutcome,

    /** HTTP status when an answer came back. */
    val status: Int?,

    /** The server's own count after this request, when it said. */
    val remaining: Int?,

    /** Time spent waiting at [RateLimitGate]. */
    val waitedMs: Long,

    /** Round trip, from leaving the gate to the answer. */
    val tookMs: Long,

    /** Gap since an identical request (same operation and variables) left, if one did recently. */
    val repeatGapMs: Long?,

    /**
     * True when the request left the gate. A refused request is still charged by AniList, so this
     * holds for every answer. A transport failure and a cancellation are counted too, because the
     * gate counts them as spent and cannot tell whether the request arrived.
     */
    val charged: Boolean,
) {
    val units: Int get() = if (charged) cost else 0
}

/** What one source of requests has cost since the process started. */
data class SourceTotals(
    val source: String,
    val requests: Int,
    val units: Int,
    val rateLimited: Int,
    val deferred: Int,
    /** Units spent on requests identical to one sent less than [RequestLedger.REPEAT_WINDOW_MS] before. */
    val repeatUnits: Int,
)

/** What one operation has cost since the process started. */
data class OperationTotals(
    val operation: String,
    val requests: Int,
    val units: Int,
    val repeatUnits: Int,
)

/** Requests and units for one local calendar day. Survives the process. */
data class DayTotals(
    val day: String,
    val requests: Int = 0,
    val units: Int = 0,
    val interactiveUnits: Int = 0,
    val prefetchUnits: Int = 0,
    val backgroundUnits: Int = 0,
    val rateLimited: Int = 0,
    val deferred: Int = 0,
)

/** Everything the Developer Tools readout and the tests look at, as one immutable value. */
data class LedgerState(
    /** The most recent requests, newest first. */
    val recent: List<LedgerEntry> = emptyList(),
    val bySource: List<SourceTotals> = emptyList(),
    val byOperation: List<OperationTotals> = emptyList(),
    val inFlight: Int = 0,

    /**
     * Units the server counted over the last minute that this app's own requests do not explain.
     * An estimate of what other devices and apps on the same address spent. Rough on purpose, see
     * [UnexplainedConsumption].
     */
    val unexplainedUnits: Int = 0,
    val today: DayTotals? = null,
    val days: List<DayTotals> = emptyList(),
) {
    val totalUnits: Int get() = bySource.sumOf { it.units }
    val totalRequests: Int get() = bySource.sumOf { it.requests }
}

/** Where [RequestLedger] keeps its per day totals. */
interface LedgerPersistence {
    fun readDays(): List<DayTotals>
    fun writeDay(totals: DayTotals)

    /** Forgets every stored day that is not in [days], so the file stays as long as the ledger. */
    fun keepOnly(days: Set<String>)

    object None : LedgerPersistence {
        override fun readDays(): List<DayTotals> = emptyList()
        override fun writeDay(totals: DayTotals) = Unit
        override fun keepOnly(days: Set<String>) = Unit
    }
}

/**
 * A record of every request the app sends to AniList, who asked for it and what it cost.
 *
 * Nothing here is sent anywhere. The ring and the per source table live in memory, the per day
 * totals live in preferences, and the Developer Tools screen is the only reader besides the tests.
 *
 * Callers use [begin] when a request reaches [AniListHttpInterceptor], [admitted] when the gate lets
 * it go and [finish] once, whatever the ending. [finish] is idempotent so a `finally` can call it.
 */
class RequestLedger(
    private val clock: Clock,
    private val wallClock: () -> Long = System::currentTimeMillis,
    private val persistence: LedgerPersistence = LedgerPersistence.None,
    private val capacity: Int = DEFAULT_CAPACITY,
    private val zone: ZoneId = ZoneId.systemDefault(),
) {

    /** A request between [begin] and [finish]. */
    class Ticket internal constructor(
        internal val operation: String,
        internal val source: String,
        internal val priority: RequestPriority,
        internal val cost: Int,
        internal val fingerprint: String?,
        internal val startedAtMs: Long,
        internal val wallAtMs: Long,
    ) {
        internal var admittedAtMs: Long? = null
        internal var repeatGapMs: Long? = null
        internal var open = true
    }

    private val lock = Any()
    private val ring = ArrayDeque<LedgerEntry>(capacity)
    private val sources = HashMap<String, MutableTotals>()
    private val operations = HashMap<String, MutableTotals>()
    private val lastLeft = HashMap<String, Long>()
    private val unexplained = UnexplainedConsumption()
    private val days = LinkedHashMap<String, DayTotals>()
    private var inFlight = 0

    private val _state = MutableStateFlow(LedgerState())
    val state: StateFlow<LedgerState> = _state.asStateFlow()

    init {
        val stored = persistence.readDays().sortedBy { it.day }
        stored.takeLast(KEEP_DAYS).forEach { days[it.day] = it }
        if (stored.size > KEEP_DAYS) persistence.keepOnly(days.keys.toSet())
        publish()
    }

    fun begin(
        operation: String,
        source: String,
        priority: RequestPriority,
        cost: Int,
        fingerprint: String? = null,
    ): Ticket = synchronized(lock) {
        inFlight++
        val ticket = Ticket(operation, source, priority, cost, fingerprint, clock.nowMs(), wallClock())
        publish()
        ticket
    }

    /** The gate let the request go. */
    fun admitted(ticket: Ticket) {
        synchronized(lock) {
            if (!ticket.open) return
            val now = clock.nowMs()
            ticket.admittedAtMs = now
            ticket.fingerprint?.let { key ->
                ticket.repeatGapMs = lastLeft[key]?.let { now - it }
                lastLeft[key] = now
                if (lastLeft.size > MAX_FINGERPRINTS) {
                    lastLeft.values.removeAll { now - it > FINGERPRINT_TTL_MS }
                }
            }
        }
    }

    fun finish(
        ticket: Ticket,
        outcome: RequestOutcome,
        status: Int? = null,
        remaining: Int? = null,
    ) {
        synchronized(lock) { finishLocked(ticket, outcome, status, remaining) }
    }

    private fun finishLocked(
        ticket: Ticket,
        outcome: RequestOutcome,
        status: Int?,
        remaining: Int?,
    ) {
        if (!ticket.open) return
        ticket.open = false
        inFlight = (inFlight - 1).coerceAtLeast(0)

        val now = clock.nowMs()
        val admittedAt = ticket.admittedAtMs
        val charged = admittedAt != null && outcome != RequestOutcome.Deferred && outcome != RequestOutcome.Refused
        val entry = LedgerEntry(
            atMs = ticket.wallAtMs,
            operation = ticket.operation,
            source = ticket.source,
            priority = ticket.priority,
            cost = ticket.cost,
            outcome = outcome,
            status = status,
            remaining = remaining,
            waitedMs = (admittedAt ?: now) - ticket.startedAtMs,
            tookMs = if (admittedAt == null) 0L else now - admittedAt,
            repeatGapMs = ticket.repeatGapMs,
            charged = charged,
        )

        if (ring.size == capacity) ring.removeLast()
        ring.addFirst(entry)
        NetLog.d(TAG) {
            "AniSyncNet event=request op=${entry.operation} source=${entry.source} " +
                "priority=${entry.priority} cost=${entry.cost} outcome=${entry.outcome} " +
                "left=${entry.remaining} waited_ms=${entry.waitedMs}"
        }

        val repeated = charged && (entry.repeatGapMs ?: Long.MAX_VALUE) < REPEAT_WINDOW_MS
        sources.getOrPut(entry.source) { MutableTotals() }.add(entry, repeated)
        operations.getOrPut(entry.operation) { MutableTotals() }.add(entry, repeated)
        addToDay(entry)

        if (charged) {
            val extra = unexplained.onResponse(
                nowMs = now,
                ownUnits = entry.cost,
                remaining = remaining,
                othersInFlight = inFlight,
                rateLimited = outcome == RequestOutcome.RateLimited,
            )
            if (extra != 0) {
                NetLog.i(TAG) {
                    "AniSyncNet event=drift op=${entry.operation} extra=$extra remaining=$remaining"
                }
            }
        }
        publish()
    }

    private fun addToDay(entry: LedgerEntry) {
        val day = Instant.ofEpochMilli(entry.atMs).atZone(zone).toLocalDate().toString()
        val before = days[day] ?: DayTotals(day)
        val units = entry.units
        val after = before.copy(
            requests = before.requests + if (entry.charged) 1 else 0,
            units = before.units + units,
            interactiveUnits = before.interactiveUnits + if (entry.priority == RequestPriority.Interactive) units else 0,
            prefetchUnits = before.prefetchUnits + if (entry.priority == RequestPriority.Prefetch) units else 0,
            backgroundUnits = before.backgroundUnits + if (entry.priority == RequestPriority.Background) units else 0,
            rateLimited = before.rateLimited + if (entry.outcome == RequestOutcome.RateLimited) 1 else 0,
            deferred = before.deferred + if (entry.outcome == RequestOutcome.Deferred) 1 else 0,
        )
        if (after == before) return
        days[day] = after
        var dropped = false
        while (days.size > KEEP_DAYS) {
            val oldest = days.keys.minOrNull() ?: break
            days.remove(oldest)
            dropped = true
        }
        persistence.writeDay(after)
        if (dropped) persistence.keepOnly(days.keys.toSet())
    }

    private fun publish() {
        val now = clock.nowMs()
        val recent = ring.toList()
        _state.value = LedgerState(
            recent = recent,
            bySource = sources.map { (source, t) ->
                SourceTotals(source, t.requests, t.units, t.rateLimited, t.deferred, t.repeatUnits)
            }.sortedWith(compareByDescending<SourceTotals> { it.units }.thenBy { it.source }),
            byOperation = operations.map { (operation, t) ->
                OperationTotals(operation, t.requests, t.units, t.repeatUnits)
            }.sortedWith(compareByDescending<OperationTotals> { it.units }.thenBy { it.operation }),
            inFlight = inFlight,
            unexplainedUnits = unexplained.unitsSince(now, now - UNEXPLAINED_WINDOW_MS),
            today = days.keys.maxOrNull()?.let { days[it] },
            days = days.values.sortedBy { it.day },
        )
    }

    /**
     * Units over the last minute that nothing this app sent explains, read now rather than as of the
     * last request. The gate reads it for its margin and reserves, see [NeighbourSpend].
     */
    fun unexplainedUnits(): Int = synchronized(lock) {
        val now = clock.nowMs()
        unexplained.unitsSince(now, now - UNEXPLAINED_WINDOW_MS)
    }

    /** Forgets everything but the per day totals, so a walk can start from zero. */
    fun reset() {
        synchronized(lock) {
            ring.clear()
            sources.clear()
            operations.clear()
            lastLeft.clear()
            unexplained.reset()
            publish()
        }
    }

    private class MutableTotals {
        var requests = 0
        var units = 0
        var rateLimited = 0
        var deferred = 0
        var repeatUnits = 0

        fun add(entry: LedgerEntry, repeated: Boolean) {
            if (entry.charged) requests++
            units += entry.units
            if (entry.outcome == RequestOutcome.RateLimited) rateLimited++
            if (entry.outcome == RequestOutcome.Deferred) deferred++
            if (repeated) repeatUnits += entry.units
        }
    }

    companion object {
        const val DEFAULT_CAPACITY = 300

        /** Two requests this close together with the same operation and variables count as a repeat. */
        const val REPEAT_WINDOW_MS = 60_000L

        const val KEEP_DAYS = 14
        const val UNEXPLAINED_WINDOW_MS = 60_000L
        private const val MAX_FINGERPRINTS = 400
        private const val FINGERPRINT_TTL_MS = 5 * 60_000L
        private const val TAG = "RequestLedger"
    }
}
