package com.anisync.android.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlanningAlertsTest {

    private val now = 1_800_000_000L
    private val hour = 3600L

    private fun premiere(until: Long, airingId: Int = 1, mediaId: Int = 10) =
        PlanningPremiere(airingId, mediaId, now + until)

    @Test
    fun `a premiere further away than the advance notice is later`() {
        assertEquals(PremiereTier.Later, PlanningAlerts.tier(premiere(13 * hour), now))
        assertEquals(PremiereTier.Later, PlanningAlerts.tier(premiere(5 * 24 * hour), now))
    }

    @Test
    fun `the advance notice counts whole hours the way the alerts always did`() {
        assertEquals(PremiereTier.Advance, PlanningAlerts.tier(premiere(13 * hour - 1), now))
        assertEquals(PremiereTier.Advance, PlanningAlerts.tier(premiere(3 * hour), now))
    }

    @Test
    fun `a premiere under three hours away is imminent`() {
        assertEquals(PremiereTier.Imminent, PlanningAlerts.tier(premiere(3 * hour - 1), now))
        assertEquals(PremiereTier.Imminent, PlanningAlerts.tier(premiere(1), now))
    }

    @Test
    fun `a premiere that aired in the last week is aired`() {
        assertEquals(PremiereTier.Aired, PlanningAlerts.tier(premiere(0), now))
        assertEquals(PremiereTier.Aired, PlanningAlerts.tier(premiere(-1), now))
        assertEquals(PremiereTier.Aired, PlanningAlerts.tier(premiere(-7 * 24 * hour), now))
    }

    @Test
    fun `a premiere that aired longer ago than a week is expired`() {
        assertEquals(PremiereTier.Expired, PlanningAlerts.tier(premiere(-7 * 24 * hour - 1), now))
    }

    @Test
    fun `the window reaches back a week and covers the advance notice of what comes due before the next refresh`() {
        val window = PlanningAlerts.window(now)

        assertEquals(now - 7 * 24 * hour, window.first)
        val lastToEnterAdvance = now + (PlanningAlerts.ADVANCE_NOTICE_HOURS + 1 + PlanningAlerts.REFRESH_EVERY.inWholeHours) * hour
        assertTrue(window.last >= lastToEnterAdvance)
    }

    @Test
    fun `a look that was never taken needs a refresh`() {
        assertTrue(PlanningAlerts.needsRefresh(null, setOf(1), now * 1000))
    }

    @Test
    fun `a recent look that covers every Planning title is kept`() {
        val look = PremiereSnapshot(fetchedAtMs = 1_000_000, coveredMediaIds = setOf(1, 2), premieres = emptyList())

        assertFalse(PlanningAlerts.needsRefresh(look, setOf(1, 2), 1_000_000 + 5 * 3_600_000L))
    }

    @Test
    fun `a look from six hours ago needs a refresh`() {
        val look = PremiereSnapshot(1_000_000, setOf(1), emptyList())

        assertFalse(PlanningAlerts.needsRefresh(look, setOf(1), 1_000_000 + 6 * 3_600_000L - 1))
        assertTrue(PlanningAlerts.needsRefresh(look, setOf(1), 1_000_000 + 6 * 3_600_000L))
    }

    @Test
    fun `a title that joined Planning needs a refresh and one that left does not`() {
        val look = PremiereSnapshot(1_000_000, setOf(1, 2), emptyList())

        assertTrue(PlanningAlerts.needsRefresh(look, setOf(1, 2, 3), 1_000_000 + 60_000))
        assertFalse(PlanningAlerts.needsRefresh(look, setOf(1), 1_000_000 + 60_000))
    }

    @Test
    fun `a clock that went backwards needs a refresh`() {
        val look = PremiereSnapshot(5_000_000, setOf(1), emptyList())

        assertTrue(PlanningAlerts.needsRefresh(look, setOf(1), 4_000_000))
    }

    @Test
    fun `only titles still on Planning in a tier an alert can come from are candidates`() {
        val premieres = listOf(
            premiere(until = 20 * hour, airingId = 1, mediaId = 1),
            premiere(until = 5 * hour, airingId = 2, mediaId = 2),
            premiere(until = hour, airingId = 3, mediaId = 3),
            premiere(until = -hour, airingId = 4, mediaId = 4),
            premiere(until = -8 * 24 * hour, airingId = 5, mediaId = 5),
            premiere(until = hour, airingId = 6, mediaId = 99),
        )

        val candidates = PlanningAlerts.candidates(premieres, setOf(1, 2, 3, 4, 5), now)

        assertEquals(
            listOf(2 to PremiereTier.Advance, 3 to PremiereTier.Imminent, 4 to PremiereTier.Aired),
            candidates.map { (premiere, tier) -> premiere.airingId to tier },
        )
    }

    private fun candidates(vararg untils: Long) = PlanningAlerts.candidates(
        untils.mapIndexed { index, until -> premiere(until, airingId = index + 1, mediaId = index + 1) },
        untils.indices.map { it + 1 }.toSet(),
        now,
    )

    @Test
    fun `an aired premiere nobody was told about makes the first episode check due`() {
        val due = PlanningAlerts.due(candidates(-hour), true, true, emptySet(), emptySet())

        assertEquals(PlanningAlerts.Due(aired = true, upcoming = false), due)
    }

    @Test
    fun `an aired premiere that was already announced is not due again`() {
        val due = PlanningAlerts.due(candidates(-hour), true, true, notifiedMedia = setOf(1), sentMarkers = emptySet())

        assertEquals(PlanningAlerts.Due(aired = false, upcoming = false), due)
    }

    @Test
    fun `a premiere inside the advance notice makes the upcoming check due until its marker is written`() {
        val candidates = candidates(8 * hour)

        assertTrue(PlanningAlerts.due(candidates, true, true, emptySet(), emptySet()).upcoming)
        assertFalse(PlanningAlerts.due(candidates, true, true, emptySet(), setOf("advance_1")).upcoming)
    }

    @Test
    fun `the imminent notice is a second alert after the advance one`() {
        val candidates = candidates(hour)

        assertTrue(PlanningAlerts.due(candidates, true, true, emptySet(), setOf("advance_1")).upcoming)
        assertFalse(PlanningAlerts.due(candidates, true, true, emptySet(), setOf("advance_1", "imminent_1")).upcoming)
    }

    @Test
    fun `a check that is switched off is never due`() {
        val candidates = candidates(-hour, 8 * hour)

        assertEquals(PlanningAlerts.Due(false, true), PlanningAlerts.due(candidates, false, true, emptySet(), emptySet()))
        assertEquals(PlanningAlerts.Due(true, false), PlanningAlerts.due(candidates, true, false, emptySet(), emptySet()))
        assertEquals(PlanningAlerts.Due(false, false), PlanningAlerts.due(candidates, false, false, emptySet(), emptySet()))
    }

    @Test
    fun `premieres further away than the advance notice make nothing due`() {
        assertEquals(PlanningAlerts.Due(false, false), PlanningAlerts.due(candidates(20 * hour), true, true, emptySet(), emptySet()))
    }

    @Test
    fun `only premieres in an upcoming tier have a marker to look up`() {
        val markers = PlanningAlerts.upcomingMarkers(candidates(-hour, hour, 8 * hour))

        assertEquals(listOf("imminent_2", "advance_3"), markers)
    }

    @Test
    fun `nothing is a candidate when no title is on Planning`() {
        assertTrue(PlanningAlerts.candidates(listOf(premiere(hour)), emptySet(), now).isEmpty())
    }

    @Test
    fun `the sent markers keep the names the alert code writes`() {
        assertEquals("imminent_7", PlanningAlerts.markerKey(PremiereTier.Imminent, 7))
        assertEquals("advance_7", PlanningAlerts.markerKey(PremiereTier.Advance, 7))
    }

    private fun nextAlert(
        premieres: List<PlanningPremiere>,
        planning: Boolean = true,
        upcoming: Boolean = true,
        notified: Set<Int> = emptySet(),
        sent: Set<String> = emptySet(),
    ) = PlanningAlerts.nextAlertAt(premieres, now, planning, upcoming, notified, sent)

    @Test
    fun `the timer waits for the premiere to enter the advance notice`() {
        val at = nextAlert(listOf(premiere(20 * hour)))

        assertEquals(now + 7 * hour + 1, at)
        assertEquals(PremiereTier.Later, PlanningAlerts.tier(premiere(20 * hour), at!! - 1))
        assertEquals(PremiereTier.Advance, PlanningAlerts.tier(premiere(20 * hour), at))
    }

    @Test
    fun `after the advance alert the timer waits for the imminent one`() {
        val at = nextAlert(listOf(premiere(10 * hour, airingId = 7)), sent = setOf("advance_7"))

        assertEquals(now + 7 * hour + 1, at)
        assertEquals(PremiereTier.Imminent, PlanningAlerts.tier(premiere(10 * hour, airingId = 7), at!!))
    }

    @Test
    fun `after both alerts the timer waits for the premiere to air`() {
        val at = nextAlert(listOf(premiere(90 * 60)), sent = setOf("advance_1", "imminent_1"))

        assertEquals(now + 90 * 60, at)
    }

    @Test
    fun `a premiere already announced has no airing alert left`() {
        val at = nextAlert(listOf(premiere(90 * 60)), sent = setOf("advance_1", "imminent_1"), notified = setOf(10))

        assertNull(at)
    }

    @Test
    fun `the timer is set for the earliest of several premieres`() {
        val at = nextAlert(listOf(premiere(30 * hour, airingId = 1, mediaId = 10), premiere(15 * hour, airingId = 2, mediaId = 11)))

        assertEquals(now + 2 * hour + 1, at)
    }

    @Test
    fun `a boundary that has passed is left to the run looking at it`() {
        val at = nextAlert(listOf(premiere(5 * hour)), sent = setOf("advance_1"))

        assertEquals(now + 2 * hour + 1, at)
        assertNull(nextAlert(listOf(premiere(2 * hour)), sent = setOf("advance_1", "imminent_1"), planning = false))
    }

    @Test
    fun `a check that is switched off sets no timer`() {
        val soon = listOf(premiere(20 * hour))

        assertNull(nextAlert(soon, planning = false, upcoming = false))
        assertEquals(now + 20 * hour, nextAlert(soon, upcoming = false))
        assertEquals(now + 7 * hour + 1, nextAlert(soon, planning = false))
    }

    @Test
    fun `no premieres set no timer`() {
        assertNull(nextAlert(emptyList()))
    }

    @Test
    fun `a look survives being written as text and read back`() {
        val look = PremiereSnapshot(
            fetchedAtMs = 1_800_000_000_123,
            coveredMediaIds = setOf(30, 4, 17),
            premieres = listOf(PlanningPremiere(9001, 4, 1_800_050_000), PlanningPremiere(9002, 17, 1_800_060_000)),
        )

        assertEquals(look, PremiereCodec.decode(PremiereCodec.encode(look)))
    }

    @Test
    fun `an empty look survives too`() {
        val look = PremiereSnapshot(5, emptySet(), emptyList())

        assertEquals(look, PremiereCodec.decode(PremiereCodec.encode(look)))
    }

    @Test
    fun `text that is not a look reads as never looked`() {
        assertNull(PremiereCodec.decode(null))
        assertNull(PremiereCodec.decode(""))
        assertNull(PremiereCodec.decode("v2|5||"))
        assertNull(PremiereCodec.decode("v1|five||"))
        assertNull(PremiereCodec.decode("v1|5|1,x|"))
        assertNull(PremiereCodec.decode("v1|5||1:2"))
        assertNull(PremiereCodec.decode("v1|5||1:2:z"))
    }
}
