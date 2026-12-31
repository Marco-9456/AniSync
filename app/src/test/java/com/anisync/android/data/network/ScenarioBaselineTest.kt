package com.anisync.android.data.network

import com.anisync.android.data.freshness.Lifetimes
import com.anisync.android.domain.DiscoverSection
import com.anisync.android.domain.RefreshMode
import com.anisync.android.domain.ResultCategory
import com.anisync.android.presentation.profile.ProfileActivityFilter
import com.anisync.android.type.MediaType
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.util.Locale
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * Today's cost of every scenario in plan section 4, measured on the real request stack.
 *
 * These pin the behaviour before Phase 1 and are rewritten to the targets as each fix lands, so the
 * diff of a Phase 1 commit shows the number moving. A line per run goes to
 * `build/scenario-report.txt` for the baseline document.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ScenarioBaselineTest {

    @Before
    fun quietNetworkLogs() {
        NetLog.enabled = false
    }

    private fun TestScope.network() = ScenarioNetwork(this)

    private fun record(id: String, what: String, measure: Measure) {
        val line = String.format(
            Locale.ROOT,
            "%s | %s | units %d | asked %d | requests %d | 429s %d | deferred %d | blocked %.1fs | delayed>2s %d | elapsed %.1fs | %s",
            id, what, measure.units, measure.askedUnits, measure.requests, measure.rateLimited, measure.deferred,
            measure.blockedSeconds, measure.delayedOverTwoSeconds, measure.elapsedSeconds,
            measure.bySource.entries.sortedByDescending { it.value }.joinToString(" ") { "${it.key}=${it.value}" },
        )
        File("build/scenario-report.txt").apply { parentFile?.mkdirs() }.appendText(line + "\n")
    }

    private suspend fun TestScope.scenario(id: String, what: String, expectUnits: Int, run: suspend ScenarioNetwork.() -> Unit) {
        val measure = network().let { it.measured { run(it) } }
        record(id, what, measure)
        assertEquals("$id units", expectUnits, measure.units)
    }

    @Test fun s1FirstStartWithNothingRemembered() = runTest {
        scenario("S1a", "first start, nothing remembered", 6) { s1Start() }
    }

    @Test fun s1StartTenMinutesAfterTheLast() = runTest {
        val net = network()
        net.s1Start()
        delay(10.minutes)
        val measure = net.measured { s1Start() }
        record("S1", "start ten minutes after the last", measure)
        assertEquals("S1 units", 1, measure.units)
    }

    @Test fun s1StartFortyMinutesAfterTheLast() = runTest {
        val net = network()
        net.s1Start()
        delay(40.minutes)
        val measure = net.measured { s1Start() }
        record("S1c", "start forty minutes after the last", measure)
        assertEquals("S1c units: both libraries, then one viewer for options and badge", 3, measure.units)
    }

    @Test fun s1StartFourHoursAfterTheLast() = runTest {
        val net = network()
        net.s1Start()
        delay(4.hours)
        val measure = net.measured { s1Start() }
        record("S1d", "start four hours after the last", measure)
        assertEquals("S1d units: everything is due again", 6, measure.units)
    }

    @Test fun s21ThreeReturnsInsideTwoMinutes() = runTest {
        scenario("S21", "three returns to the app, twenty seconds apart", 1) { s21Resumes() }
    }

    @Test fun s21bThreeReturnsThreeMinutesApart() = runTest {
        scenario("S21b", "three returns to the app, three minutes apart", 3) { s21Resumes(gapSeconds = 180) }
    }

    @Test fun s2DiscoverAnimeFirstOpen() = runTest {
        scenario("S2", "Discover anime first open", 3) { openDiscoverAnime() }
    }

    @Test fun s3DiscoverAnimeMangaAnime() = runTest {
        scenario("S3", "Discover anime, manga, anime", 6) { s3DiscoverToggle() }
    }

    @Test fun s3bDiscoverAnimeScrolledToTheLastRail() = runTest {
        scenario("S3b", "Discover anime, scrolled to the last rail", 6) {
            DiscoverScript(this).apply {
                open(MediaType.ANIME)
                scrollTo(MediaType.ANIME, DiscoverSection.NOT_YET_RELEASED, DiscoverSection.NEWLY_ADDED, DiscoverSection.REVIEWS)
            }
        }
    }

    @Test fun s3cDiscoverBackToAnimeAfterTheLifetime() = runTest {
        scenario("S3c", "Discover anime, manga, anime after 31 minutes", 9) {
            val discover = DiscoverScript(this)
            discover.open(MediaType.ANIME)
            discover.open(MediaType.MANGA)
            delay(31.minutes)
            discover.open(MediaType.ANIME)
        }
    }

    @Test fun s3dDiscoverPullAfterOpening() = runTest {
        scenario("S3d", "Discover anime, then a pull", 6) {
            val discover = DiscoverScript(this)
            discover.open(MediaType.ANIME)
            delay(10_000)
            discover.pull(MediaType.ANIME)
        }
    }

    @Test fun s3eDiscoverPullFiveSecondsAfterOpening() = runTest {
        // Was 6: a pull asked for every rail again. The three rails came back five seconds ago.
        scenario("S3e", "Discover anime, then a pull five seconds later", 3) {
            val discover = DiscoverScript(this)
            discover.open(MediaType.ANIME)
            delay(5_000)
            discover.pull(MediaType.ANIME)
        }
    }

    @Test fun s4cTitlePulledThreeTimes() = runTest {
        // Was 9, then 3 while every pull asked for both previews, 1 now that they wait for the Social tab.
        scenario("S4c", "a title page pulled three times, two seconds apart", 1) { s4cTitlePulls() }
    }

    @Test fun s4dTitlePulledAfterTheCooldown() = runTest {
        scenario("S4d", "a title page pulled twice, a quarter of a minute apart", 2) { s4cTitlePulls(pulls = 2, gapSeconds = 15) }
    }

    @Test fun s4ThreeUnseenTitlesNotInLibrary() = runTest {
        scenario("S4a", "three unseen titles, not in the library", 3) { s4ThreeTitles(inLibrary = false) }
    }

    @Test fun s4ThreeUnseenTitlesInLibrary() = runTest {
        // Was 12 in the script, which sent the entry check next to the details. The page sends it
        // after them and a details fetch counts as one, so a title in the library costs no more.
        scenario("S4b", "three unseen titles, in the library", 3) { s4ThreeTitles(inLibrary = true) }
    }

    @Test fun s4eTitleReadAgainInsideItsLifetime() = runTest {
        scenario("S4e", "a title in the library read again after five minutes", 2) { s4eTitleRevisit() }
    }

    @Test fun s4gSocialTabShownThenPulled() = runTest {
        scenario("S4g", "a title page, its Social tab shown twice, then a pull", 6) { s4gSocialTab() }
    }

    @Test fun s5OneSearchSubmit() = runTest {
        scenario("S5", "one search submit, the reader opens a title", 2) { s5OneSearchSubmit() }
    }

    @Test fun s5bSearchLookedAtForAMoment() = runTest {
        scenario("S5b", "one search submit, the reader stays on the results", 6) { s5OneSearchSubmit(stay = 2.seconds) }
    }

    @Test fun s5cSameSearchInsideTheLifetime() = runTest {
        val net = network()
        val search = SearchScript(net)
        search.submit("mika", stay = 2.seconds)
        delay(5.minutes)
        val measure = net.measured { search.submit("mika", stay = 2.seconds) }
        record("S5c", "the same search again after five minutes", measure)
        assertEquals("S5c units", 0, measure.units)
    }

    @Test fun s5dSameSearchAfterTheLifetime() = runTest {
        val net = network()
        val search = SearchScript(net)
        search.submit("mika", stay = 2.seconds)
        delay(11.minutes)
        val measure = net.measured { search.submit("mika", stay = 2.seconds) }
        record("S5d", "the same search again after eleven minutes", measure)
        assertEquals("S5d units", 6, measure.units)
    }

    @Test fun s5eNameSearchAsksForPeopleAtOnce() = runTest {
        scenario("S5e", "a name, thin titles, the people come at once", 6) { s5OneSearchSubmit(mediaTotal = 1) }
    }

    @Test fun s5fPeopleCategoryOpen() = runTest {
        scenario("S5f", "the Characters category is open", 6) { s5OneSearchSubmit(category = ResultCategory.CHARACTERS) }
    }

    @Test fun s5gQueryRefinedBeforeTheMomentPasses() = runTest {
        scenario("S5g", "a query refined before the moment passes, then looked at", 8) {
            val search = SearchScript(this)
            search.submit("mik", stay = 600.milliseconds)
            search.submit("mika", stay = 2.seconds)
        }
    }

    @Test fun s6CalendarOpenAndTwoWeekSteps() = runTest {
        scenario("S6", "calendar on my list, open and two week steps", 3) { s6CalendarThreeWeeks() }
    }

    @Test fun s6bCalendarOnEverything() = runTest {
        scenario("S6b", "calendar on everything, open and two week steps", 9) { s6CalendarThreeWeeks(mine = false) }
    }

    @Test fun s6cCalendarReopenedInsideTheLifetime() = runTest {
        scenario("S6c", "calendar opened twice, 20 minutes apart", 1) {
            val calendar = CalendarScript(this)
            calendar.openWeek(0)
            delay(20.minutes)
            calendar.openWeek(0)
        }
    }

    @Test fun s6dCalendarToggledToEverythingAndBack() = runTest {
        scenario("S6d", "calendar on my list, everything, my list again", 4) {
            val calendar = CalendarScript(this)
            calendar.openWeek(0)
            calendar.showMine(false)
            calendar.openWeek(0)
            calendar.showMine(true)
            calendar.openWeek(0)
        }
    }

    @Test fun s6eCalendarPulledToRefresh() = runTest {
        scenario("S6e", "calendar on my list, then a pull", 2) {
            val calendar = CalendarScript(this)
            calendar.openWeek(0)
            delay(10_000)
            calendar.openWeek(0, refresh = true)
        }
    }

    @Test fun s6fCalendarOnMyListAfterAnAdd() = runTest {
        // The week is built from the titles on the list, so an add asks for it again: the week, the save, the week.
        scenario("S6f", "calendar on my list, a title is added, the week again", 3) { s6fCalendarAfterAnAdd() }
    }

    @Test fun s7TenProgressTapsOnATitlePage() = runTest {
        scenario("S7", "ten progress taps on a title page", 2) { s7TenProgressTaps() }
    }

    @Test fun s7bTenSlowProgressTaps() = runTest {
        scenario("S7b", "ten progress taps two seconds apart", 20) { s7TenProgressTaps(gapMs = 2_000) }
    }

    @Test fun s8OwnProfileOpen() = runTest {
        // Was 8: the profile and its feed were loaded twice and the list was fetched by username.
        scenario("S8", "own profile open", 6) { s8OwnProfile() }
    }

    @Test fun s8rOwnProfileOpenWithTheReviewCardInView() = runTest {
        scenario("S8r", "own profile open, review card in view", 7) { s8OwnProfile(reviewsInView = true) }
    }

    @Test fun s8eOwnProfileReopenedInsideItsLifetime() = runTest {
        val net = network()
        net.s8OwnProfile()
        delay(2.minutes)
        val measure = net.measured { openProfileAgain(own = true) }
        record("S8e", "own profile reopened two minutes later", measure)
        assertEquals("S8e units: the profile, its stats and its counts are all inside their lifetimes", 0, measure.units)
    }

    @Test fun s8fOwnProfileReopenedAfterItsLifetime() = runTest {
        val net = network()
        net.s8OwnProfile()
        delay(11.minutes)
        val measure = net.measured { openProfileAgain(own = true) }
        record("S8f", "own profile reopened eleven minutes later", measure)
        assertEquals("S8f units: the profile and its feed, then the stats, the counts stand for an hour", 4, measure.units)
    }

    @Test fun s8gOwnProfileReopenedAfterAnHour() = runTest {
        val net = network()
        net.s8OwnProfile()
        delay(70.minutes)
        val measure = net.measured { openProfileAgain(own = true) }
        record("S8g", "own profile reopened seventy minutes later", measure)
        assertEquals("S8g units: everything is due again", 6, measure.units)
    }

    @Test fun s8hOwnProfilePulledFiveSecondsLater() = runTest {
        // Was 9: the pull asked for the profile and its feed again.
        scenario("S8h", "own profile open, then a pull five seconds later", 6) { s8hOwnProfileThenPull(gapSeconds = 5) }
    }

    @Test fun s8iOwnProfilePulledAfterTheCooldown() = runTest {
        // Was 9: the pull also asks for the follower and following totals, which are two roots.
        scenario("S8i", "own profile open, then a pull fifteen seconds later", 11) { s8hOwnProfileThenPull(gapSeconds = 15) }
    }

    @Test fun s8bOwnProfileThenStatus() = runTest {
        scenario("S8b", "own profile open, then its Status filter", 7) {
            s8OwnProfile()
            profileActivityFilters(own = true, filters = listOf(ProfileActivityFilter.STATUS))
        }
    }

    @Test fun s8cOwnProfileThenMessages() = runTest {
        scenario("S8c", "own profile open, then its Messages filter", 8) {
            s8OwnProfile()
            profileActivityFilters(own = true, filters = listOf(ProfileActivityFilter.MESSAGES))
        }
    }

    @Test fun s8dOwnProfileEveryFilterTwice() = runTest {
        scenario("S8d", "own profile open, every activity filter twice", 9) {
            s8OwnProfile()
            val filters = listOf(
                ProfileActivityFilter.STATUS,
                ProfileActivityFilter.MESSAGES,
                ProfileActivityFilter.LISTS,
                ProfileActivityFilter.ALL,
            )
            profileActivityFilters(own = true, filters = filters + filters)
        }
    }

    @Test fun s9FiveFeedRevisits() = runTest {
        val net = network()
        val feed = FeedScript(net).also { it.open() }
        record("S9", "five Feed revisits, twenty seconds apart", net.measured { s9FeedReturns(feed) }.also { assertEquals("S9 units", 0, it.units) })
    }

    @Test fun s9bFiveFeedRevisitsFortySecondsApart() = runTest {
        val net = network()
        val feed = FeedScript(net).also { it.open() }
        record("S9b", "five Feed revisits, forty seconds apart", net.measured { s9FeedReturns(feed, gapSeconds = 40) }.also { assertEquals("S9b units", 1, it.units) })
    }

    @Test fun s9cFeedPullSecondsAfterOpening() = runTest {
        // Was 2: a pull always asked for page 1 again.
        scenario("S9c", "open the Feed, then a pull six seconds later", 1) {
            val feed = FeedScript(this)
            feed.open()
            delay(6_000)
            feed.pull()
        }
    }

    @Test fun s9dFeedPullAfterTheWindow() = runTest {
        scenario("S9d", "open the Feed, then a pull half a minute later", 2) {
            val feed = FeedScript(this)
            feed.open()
            delay(30_000)
            feed.pull()
        }
    }

    /** Runs [run] once per refresh mode, in the order Automatic, Data saver, Manual, and pins what each cost. */
    private suspend fun TestScope.inEachMode(
        id: String,
        what: String,
        expectUnits: List<Int>,
        run: suspend ScenarioNetwork.() -> Unit,
    ) {
        try {
            RefreshMode.entries.forEachIndexed { index, mode ->
                Lifetimes.use(mode)
                val measure = network().let { it.measured { run(it) } }
                record("$id-$mode", "$what, $mode", measure)
                assertEquals("$id $mode units", expectUnits[index], measure.units)
            }
        } finally {
            Lifetimes.use(RefreshMode.Automatic)
        }
    }

    @Test fun s1oOptionsPageThreeMinutesAfterTheBadge() = runTest {
        // The page looks every two minutes in every mode, so the badge's answer of three minutes ago is too old.
        inEachMode("S1o", "badge at the start, the options page at once and three minutes later", listOf(2, 2, 2)) {
            val options = OptionsPageScript(this)
            options.resume()
            delay(1_000)
            options.open()
            delay(3.minutes)
            options.open()
        }
    }

    @Test fun s2mDiscoverReopenedFortyMinutesLater() = runTest {
        inEachMode("S2m", "Discover anime opened, then again forty minutes later", listOf(6, 3, 3)) {
            val discover = DiscoverScript(this)
            discover.open(MediaType.ANIME)
            delay(40.minutes)
            discover.open(MediaType.ANIME)
        }
    }

    @Test fun s9mFeedRevisitedFiveMinutesLater() = runTest {
        inEachMode("S9m", "Feed opened, then revisited five minutes later", listOf(2, 1, 1)) {
            val feed = FeedScript(this)
            feed.open()
            delay(5.minutes)
            feed.returns()
        }
    }

    @Test fun s1mStartFortyMinutesAfterTheLast() = runTest {
        // A new process has no unread figure in memory, so the second start asks for the badge once in every mode.
        inEachMode("S1m", "a start, then another forty minutes later", listOf(9, 7, 7)) {
            s1Start()
            delay(40.minutes)
            s1Start()
        }
    }

    @Test fun s10BackgroundDayTypical() = runTest {
        // Was 330: every start asked for the airing set and the options, every resume for the badge.
        // Was 318 until the Planning checks stopped asking on every poll, 288 of those were the
        // notification worker and 192 of the 288 were the two Planning queries.
        scenario("S10a", "background day, 3 starts and 10 resumes", 130) { s10BackgroundDay(starts = 3, resumes = 10) }
    }

    @Test fun s10BackgroundDayHeavy() = runTest {
        // Was 363, then 342.
        scenario("S10b", "background day, 6 starts and 25 resumes", 154) { s10BackgroundDay(starts = 6, resumes = 25) }
    }

    @Test fun s10dBackgroundDayEveryThirtyMinutes() = runTest {
        scenario("S10d", "background day, 3 starts, 10 resumes, notifications every 30 minutes", 82) {
            s10BackgroundDay(starts = 3, resumes = 10, intervalMinutes = 30)
        }
    }

    @Test fun s10hBackgroundDayWithoutWidgets() = runTest {
        // The airing schedule and trending syncs feed widgets only, so an install with none skips both.
        scenario("S10h", "background day, 3 starts, 10 resumes, no widget placed", 116) {
            s10BackgroundDay(starts = 3, resumes = 10, widgets = false)
        }
    }

    @Test fun s10eBackgroundDayOfADormantInstall() = runTest {
        // Dormancy puts an install nobody opened for three days to hourly polls.
        scenario("S10e", "background day, 3 starts, 10 resumes, notifications every hour", 58) {
            s10BackgroundDay(starts = 3, resumes = 10, intervalMinutes = 60)
        }
    }

    @Test fun s10cBackgroundDayWithAPremiere() = runTest {
        // One Planning title premieres at 19:00. The advance notice, the imminent notice and the
        // aired check each ask once, 3 units on top of the day above.
        scenario("S10c", "background day, 3 starts, 10 resumes and a Planning premiere at 19:00", 133) {
            s10BackgroundDay(starts = 3, resumes = 10, premiere = 19 * 3_600_000L)
        }
    }

    /** The second each alert of [premiereAt] comes due, in milliseconds into the day. */
    private fun boundariesOf(premiereAt: Long): Map<String, Long> = mapOf(
        "advance_500" to premiereAt - 13 * 3_600_000L + 1_000L,
        "imminent_500" to premiereAt - 3 * 3_600_000L + 1_000L,
        "aired_1" to premiereAt,
    )

    @Test fun s10fSlowPollWithTimersGivesEveryAlertOnTime() = runTest {
        val premiereAt = 20 * 3_600_000L + 7 * 60_000L
        val sent = mutableMapOf<String, Long>()
        scenario("S10f", "background day, notifications every 3 hours, a Planning premiere at 20:07, timers on", 45) {
            s10BackgroundDay(starts = 3, resumes = 10, premiere = premiereAt, intervalMinutes = 180, alertTimes = sent)
        }
        val due = boundariesOf(premiereAt)
        assertEquals(due.keys, sent.keys)
        due.forEach { (alert, at) ->
            val late = sent.getValue(alert) - at
            assertTrue("$alert came ${late}ms after it was due", late in 0..3 * 60_000L)
        }
    }

    @Test fun s10gSlowPollWithoutTimersGivesAlertsHoursLate() = runTest {
        val premiereAt = 20 * 3_600_000L + 7 * 60_000L
        val sent = mutableMapOf<String, Long>()
        scenario("S10g", "background day, notifications every 3 hours, a Planning premiere at 20:07, no timers", 45) {
            s10BackgroundDay(starts = 3, resumes = 10, premiere = premiereAt, intervalMinutes = 180, timers = false, alertTimes = sent)
        }
        val late = boundariesOf(premiereAt).map { (alert, at) -> (sent[alert] ?: Long.MAX_VALUE) - at }
        assertTrue("the slowest alert came ${late.max()}ms late", late.max() > 30 * 60_000L)
    }

    @Test fun s11OtherProfileFirstOpen() = runTest {
        // Was 11: the profile and its feed twice, the follow state twice, the latest review on open.
        // The follow state now comes with the profile response, which takes it to 6.
        scenario("S11", "another user's profile, first visit", 6) { s11OtherProfile() }
    }

    @Test fun s11cOtherProfileRevisitedInsideItsLifetime() = runTest {
        val net = network()
        net.s11OtherProfile()
        delay(2.minutes)
        val measure = net.measured { openProfileAgain(own = false) }
        record("S11c", "another user's profile revisited two minutes later", measure)
        assertEquals("S11c units: only the follow state, which is the viewer's and is asked once", 1, measure.units)
    }

    @Test fun s11dOtherProfileRevisitedAfterItsLifetime() = runTest {
        val net = network()
        net.s11OtherProfile()
        delay(11.minutes)
        val measure = net.measured { openProfileAgain(own = false) }
        record("S11d", "another user's profile revisited eleven minutes later", measure)
        assertEquals("S11d units: the profile and its feed, the stats and the follow state", 4, measure.units)
    }

    @Test fun s11bOtherProfileThenMessages() = runTest {
        scenario("S11b", "another user's profile, then its Messages filter", 7) {
            s11OtherProfile()
            profileActivityFilters(own = false, filters = listOf(ProfileActivityFilter.MESSAGES))
        }
    }

    @Test fun s12EditEntryOnTitlePage() = runTest {
        // Was 5, and 6 with the stats tab open (S12b): the save no longer pulls the page to refresh.
        scenario("S12a", "edit a title entry on its page", 2) { s12EditEntryOnTitlePage() }
    }

    @Test fun s12cAddNewEntryOnTitlePage() = runTest {
        // Was 5, read from the code: details on open, save, then the three requests of a refresh.
        scenario("S12c", "add a title with no library row from its page", 2) { s12cEditNewEntry() }
    }

    @Test fun s12dDeleteEntryOnTitlePage() = runTest {
        // Was 4, read from the code: the delete, then a refresh.
        scenario("S12d", "delete an entry from the title page", 1) { s12dDeleteEntry() }
    }

    @Test fun s12eRateReviewOnTitlePage() = runTest {
        // Was 4, read from the code: one rate for the burst, then a refresh.
        scenario("S12e", "rate a review or a recommendation on the title page", 1) { s12eRateReview() }
    }

    @Test fun s12fRecommendTitle() = runTest {
        // Was 4, read from the code: the save, then a refresh. Now the title alone, which has to come back.
        scenario("S12f", "recommend a title from the title page", 2) { s12fRecommendTitle() }
    }

    @Test fun s12gHoldACoverToAdd() = runTest {
        scenario("S12g", "hold a cover of a title on no list and add it", 2) { s12gHoldToAdd() }
    }

    @Test fun s12hHoldACoverToEdit() = runTest {
        scenario("S12h", "hold the cover of a tracked title and edit it", 2) { s12hHoldToEdit() }
    }

    @Test fun s13AddToPlanningFromACard() = runTest {
        // Was 2: the save, then the title's full details.
        scenario("S13", "add to planning from a Discover card", 1) { s13AddToPlanning() }
    }

    @Test fun s13bAddToPlanningForATitleNothingKnows() = runTest {
        scenario("S13b", "add to planning, the title known nowhere", 2) { s13AddToPlanning(card = null) }
    }

    @Test fun s13cAddToWatchingFromTheNotification() = runTest {
        // Was 2: the save, then the title's full details.
        scenario("S13c", "add to watching from the planning notification", 1) { s13cAddToWatchingFromNotification() }
    }

    @Test fun s14ReadFivePostsFromTheFeed() = runTest {
        val net = network()
        val feed = FeedScript(net).also { it.open() }
        record("S14", "five posts from the Feed", net.measured { s14FeedWithPosts(feed) }.also { assertEquals("S14 units", 5, it.units) })
    }

    @Test fun s15FiveNotificationFilters() = runTest {
        // Five filters, each tapped for the first time, so each one asks. The plan's target of 1 does
        // not follow from skipping a revisit, see S15b for what that saves.
        val net = network()
        val inbox = InboxScript(net).also { it.open() }
        record("S15", "five notification filters", net.measured { s15NotificationFilters(inbox) }.also { assertEquals("S15 units", 5, it.units) })
    }

    @Test fun s15bFlipBetweenTwoFilters() = runTest {
        // Was 6, read from the code: the first Airing tap asked, and so did each of the five taps after it.
        val net = network()
        val inbox = InboxScript(net).also { it.open() }
        record("S15b", "flip between Airing and All six times", net.measured { s15bFlipBetweenTwoFilters(inbox) }.also { assertEquals("S15b units", 1, it.units) })
    }

    @Test fun s15cInboxPullSecondsAfterOpening() = runTest {
        // Was 2: a pull always asked for page 1 again.
        scenario("S15c", "open the inbox, then a pull six seconds later", 1) {
            val inbox = InboxScript(this)
            inbox.open()
            delay(6_000)
            inbox.pull(null)
        }
    }

    @Test fun s16AuthorPickerWithTwoPauses() = runTest {
        // Was 8: two searches of four lists each, of which only the members were read.
        scenario("S16", "type mika in the author picker, two pauses", 2) { s16AuthorPicker() }
    }

    @Test fun s16bTheSameNameAskedAgain() = runTest {
        val net = network()
        val picker = PickerScript(net)
        picker.author("mika")
        delay(3.minutes)
        val measure = net.measured { picker.author("Mika ") }
        record("S16b", "the author picker asked for the same name again", measure)
        assertEquals("S16b units: the name is remembered, whatever its case", 0, measure.units)
    }

    @Test fun s16cATitleInAMediaPicker() = runTest {
        scenario("S16c", "a title in a media picker", 1) { PickerScript(this).title("frieren") }
    }

    @Test fun s16dTheSameTitleInAnotherPicker() = runTest {
        val net = network()
        val picker = PickerScript(net)
        picker.title("frieren")
        delay(2.minutes)
        val measure = net.measured { picker.title("frieren") }
        record("S16d", "the same title asked for in another picker", measure)
        assertEquals("S16d units: one memory serves every picker", 0, measure.units)
    }

    @Test fun s16eTheSameTitleAfterItsLifetime() = runTest {
        val net = network()
        val picker = PickerScript(net)
        picker.title("frieren")
        delay(11.minutes)
        val measure = net.measured { picker.title("frieren") }
        record("S16e", "the same title asked for after ten minutes", measure)
        assertEquals("S16e units", 1, measure.units)
    }

    @Test fun s17SameCharacterTwice() = runTest {
        // Was 2: the page always asked the network.
        scenario("S17", "open the same character twice", 1) { s17CharacterTwice() }
    }

    @Test fun s17bEachKindTwice() = runTest {
        // Was 6, read from the code: every open asked the network.
        scenario("S17b", "a character, a staff member and a studio, each opened twice", 3) { s17bEachKindTwice() }
    }

    @Test fun s17cOpenToggleReopen() = runTest {
        // Was 3 too. The toggle makes the cached page stale, so the reopen asks and stays correct.
        scenario("S17c", "open a character, toggle its favourite, open it again", 3) { s17cOpenToggleReopen() }
    }

    @Test fun s17dReopenAfterTheLifetime() = runTest {
        scenario("S17d", "open a character again after ten minutes", 2) { s17dReopenAfterItsLifetime() }
    }

    @Test fun s17eCharacterAddToListReopen() = runTest {
        // The page marks the viewer's titles, so an add reads it again: the open, the save, the open.
        scenario("S17e", "open a character, add a title to the list, open it again", 3) { s17eOpenAddToListReopen() }
    }

    @Test fun s18ThreePeoplePages() = runTest {
        // Was 12: a page of one people category also carried the other three lists.
        scenario("S18", "three more pages of a people category", 3) { s18PeoplePages() }
    }

    @Test fun s18bEachPeopleChipOnce() = runTest {
        // Was 16, read from the code: every page was four lists whichever chip was open.
        scenario("S18b", "a second page on each of the four people chips", 4) { s18bEachPeopleCategoryOnce() }
    }

    @Test fun s19SameThreadTwice() = runTest {
        // Was 4: the thread and its first comments were asked for on every open.
        scenario("S19", "open the same thread twice", 2) { s19ThreadTwice() }
    }

    @Test fun s19bThreadOpenedReplyReopened() = runTest {
        // Was 5 too. The reply makes the remembered copy out of date, so the reopen asks.
        scenario("S19b", "open a thread, reply, open it again", 5) { s19bOpenReplyReopen() }
    }

    @Test fun s19cThreadOpenedAfterItsLifetime() = runTest {
        scenario("S19c", "open the same thread again after two and a half minutes", 4) { s19cOpenAfterTheLifetime() }
    }

    @Test fun s19dThreadPulledThreeTimes() = runTest {
        // Was 8: the open and then three pulls of two requests each.
        scenario("S19d", "open a thread, pull it three times two seconds apart", 4) { s19dThreadPulls() }
    }

    @Test fun rv2ReviewFiltersFlippedBackAndForth() = runTest {
        // Was 6: See all asked although the rail had just done, and every flip back asked again.
        scenario("RV2", "Discover's reviews rail, See all, then the media filter flipped back and forth", 3) { rv2ReviewFilters() }
    }

    @Test fun rv2bReviewSortFlippedBack() = runTest {
        // Was 3: the way back asked again.
        scenario("RV2b", "the reviews sort changed and changed back", 2) { rv2bSortFlipped() }
    }

    @Test fun rv2cSeeAllAfterTheLifetime() = runTest {
        scenario("RV2c", "See all after the rail's page outlived its lifetime", 2) { rv2cSeeAllAfterTheLifetime() }
    }

    @Test fun rv2dVoteBetweenTheRailAndSeeAll() = runTest {
        scenario("RV2d", "a vote between the rail and See all", 3) { rv2dVoteBetween() }
    }

    @Test fun rv2ePullOnDiscover() = runTest {
        scenario("RV2e", "a pull on Discover fifteen seconds after the rail", 2) { rv2ePullOnDiscover() }
    }

    @Test fun lb10CustomListCreated() = runTest {
        // Was 2: the whole list was fetched again although a new list has no entries.
        scenario("LB10", "a custom list created on the Library screen", 1) { lb10CreateCustomList() }
    }

    @Test fun s22aLibraryPulledFiveSecondsAfterTheList() = runTest {
        // Was twice the list's cost: the pull fetched all of it again.
        scenario("S22a", "the Library list, then a pull five seconds later", 1) { s22LibraryPull(gapSeconds = 5) }
    }

    @Test fun s22bLibraryPulledAfterTheCooldown() = runTest {
        scenario("S22b", "the Library list, then a pull fifteen seconds later", 2) { s22LibraryPull(gapSeconds = 15) }
    }

    @Test fun s23aFeedScrolledToAHundredAndFiftyPosts() = runTest {
        // Was 6, read from the code: pages of 25 all the way down.
        scenario("S23a", "scroll the Feed to 150 posts", 4) { s23FeedScroll(150) }
    }

    @Test fun s23bFeedScrolledToFiftyPosts() = runTest {
        scenario("S23b", "scroll the Feed to 50 posts", 2) { s23FeedScroll(50) }
    }

    @Test fun s23cFeedScrolledToAHundredAndFiftyPostsWithLinks() = runTest {
        // A third of the posts link a title and one in twenty a person. The pages cost 4 and the four
        // page lookups 4. The eight people cost nothing while user previews are off, which they are
        // until the reader turns them on. Each post used to ask for its own links.
        scenario("S23c", "scroll the Feed to 150 posts, a third linking a title", 8) {
            s23cFeedScrollWithLinks(150, users = false)
        }
    }

    @Test fun s23dFeedScrolledToAHundredAndFiftyPostsWithUserPreviewsOn() = runTest {
        // The same scroll with user previews on: the eight people add a request of one unit each.
        scenario("S23d", "scroll the Feed to 150 posts, user previews on", 16) {
            s23cFeedScrollWithLinks(150, users = true)
        }
    }

    @Test fun s24InboxScrolledToAHundredAndFiftyNotifications() = runTest {
        // Was 6, read from the code.
        scenario("S24", "scroll the inbox to 150 notifications", 4) { s24InboxScroll(150) }
    }

    @Test fun s25aSeeAllScrolledToAHundredAndFiftyTitles() = runTest {
        // Was 8, read from the code: pages of 20.
        scenario("S25a", "scroll a See all grid to 150 titles", 4) { s25SeeAllScroll(150) }
    }

    @Test fun s25bSeeAllScrolledToFiftyTitles() = runTest {
        // Was 3: pages of 20.
        scenario("S25b", "scroll a See all grid to 50 titles", 2) { s25SeeAllScroll(50) }
    }

    @Test fun s26TwelveBodiesComposedTogether() = runTest {
        // Was 24, read from the code: each body asked for its title and its character on its own.
        scenario("S26", "twelve comments with a link each compose together", 2) { s26TwelveBodiesTogether() }
    }

    @Test fun s26bTwelveBodiesScrolledInThreeGroups() = runTest {
        // Was 24, read from the code.
        scenario("S26b", "the same twelve comments scroll in, four at a time", 6) { s26bTwelveBodiesScrolled() }
    }

    @Test fun s26cOneBodyWithThirtyTitles() = runTest {
        // Was 1 and lost five of the thirty: the query's page holds 25.
        scenario("S26c", "one comment links thirty titles", 2) { s26cOneBodyWithManyTitles(30) }
    }

    @Test fun s27aReplyToSomeoneElsesActivity() = runTest {
        // Unchanged at 3: a first reply from a page showing the bell off still reads, see ReplyRefetch.
        scenario("S27a", "open someone else's activity and reply", 3) { s27aReplyToSomeoneElse() }
    }

    @Test fun s27bReplyToASubscribedActivity() = runTest {
        // Was 3, read from the code: the page was read again after every save.
        scenario("S27b", "open a subscribed activity and reply", 2) { s27bReplyToASubscribedActivity() }
    }

    @Test fun s27cTwoReplies() = runTest {
        // Was 5, read from the code.
        scenario("S27c", "open an activity and reply twice, twenty seconds apart", 4) { s27cTwoReplies() }
    }

    @Test fun s27dEditAReply() = runTest {
        // Was 3, read from the code.
        scenario("S27d", "open an activity and edit your own reply", 2) { s27dEditAReply() }
    }

    @Test fun s27eReplyToAnOldPage() = runTest {
        // Unchanged at 3: others may have replied while the page sat open.
        scenario("S27e", "reply to an activity page open for three minutes", 3) { s27eReplyToAnOldPage() }
    }

    @Test fun s28EditAStatusOnItsOwnScreen() = runTest {
        // Was 4, read from the code: the page, the editor's read, the save and a read after it.
        scenario("S28", "open a status and edit it on its own screen", 2) { s28EditOnItsOwnScreen(offered = true) }
    }

    @Test fun s28bEditorWithoutTheOffer() = runTest {
        // Was 4, read from the code.
        scenario("S28b", "the same when the editor must read the status itself", 3) { s28EditOnItsOwnScreen(offered = false) }
    }

    @Test fun s20ForumOverviewThenAPull() = runTest {
        // Was 5: the pull asked for the sections again, the release threads from the cache.
        scenario("S20", "Forum overview, then a pull six seconds later", 3) { s20ForumOverviewThenPull() }
    }

    @Test fun s20bForumOverviewFeedSwitch() = runTest {
        // Was 6, read from the code: the way back to the Overview asked for its sections again.
        scenario("S20b", "Forum overview, another feed, and back", 4) { s20bOverviewFeedSwitch() }
    }

    @Test fun s20cForumPullAfterTheWindow() = runTest {
        scenario("S20c", "Forum overview, then a pull half a minute later", 5) { s20ForumOverviewThenPull(gapMs = 30_000) }
    }

    @Test fun acceptanceRunToday() = runTest {
        val net = network()
        val measure = net.measured {
            s1Start()
            s3DiscoverToggle()
            s4ThreeTitles(inLibrary = true)
            s5OneSearchSubmit()
            s6CalendarThreeWeeks()
            s7TenProgressTaps()
        }
        record("ACC", "S1, S3, S4 to S7 back to back", measure)
        assertEquals("ACC asked", 22, measure.askedUnits)
        assertEquals("ACC charged", 22, measure.units)
    }
}
