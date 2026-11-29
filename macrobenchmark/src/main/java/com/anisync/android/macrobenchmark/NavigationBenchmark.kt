package com.anisync.android.macrobenchmark

import androidx.benchmark.macro.FrameTimingMetric
import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private val tabs = listOf("discover", "feed", "forum", "profile", "library")

@RunWith(AndroidJUnit4::class)
class NavigationBenchmark {
    @get:Rule
    val rule = MacrobenchmarkRule()

    private fun frames(
        iterations: Int = 3,
        setup: MacrobenchmarkScope.() -> Unit,
        measure: MacrobenchmarkScope.() -> Unit
    ) = rule.measureRepeated(
        packageName = TARGET,
        metrics = listOf(FrameTimingMetric()),
        compilationMode = compilationMode(),
        startupMode = StartupMode.WARM,
        iterations = iterations(iterations),
        setupBlock = {
            restBetweenRuns()
            setup()
        },
        measureBlock = measure
    )

    /** First visit of every tab after a start, which is when each one fetches and composes. */
    @Test
    fun tabsFirstVisit() = frames(
        setup = { startApp() }
    ) {
        for (tab in tabs) {
            device.clickTag("nav_$tab")
            Thread.sleep(2_000)
        }
        capture("tabs-first")
    }

    /** The same switches once every tab has been visited, so only the transition is left. */
    @Test
    fun tabsRevisit() = frames(
        setup = {
            startApp()
            for (tab in tabs) {
                device.clickTag("nav_$tab")
                Thread.sleep(2_000)
            }
        }
    ) {
        for (tab in tabs) {
            device.clickTag("nav_$tab")
            Thread.sleep(1_200)
        }
        capture("tabs-revisit")
    }

    /** The cover morph from a Library card into the title page and back. */
    @Test
    fun libraryToTitle() = frames(
        iterations = 5,
        setup = {
            startApp()
            device.waitForTag("library_card")
            Thread.sleep(1_500)
        }
    ) {
        device.clickTag("library_card")
        device.waitForTag("tab_OVERVIEW")
        Thread.sleep(1_500)
        capture("title")
        device.pressBack()
        device.waitForTag("library_card")
        Thread.sleep(1_200)
    }

    /** A push from a title page into one of its grids and the pop back. */
    @Test
    fun titleToSubScreen() = frames(
        iterations = 5,
        setup = {
            openLink("https://anilist.co/anime/21")
            device.waitForTag("tab_OVERVIEW")
            Thread.sleep(1_500)
            // Fling until a See all is on screen, wherever the sections above it put it.
            var flings = 0
            while (!device.hasObject(By.res("see_all")) && flings < 6) {
                device.flingUp(1)
                flings++
            }
            device.waitForTag("see_all")
        }
    ) {
        device.clickTag("see_all")
        Thread.sleep(1_800)
        capture("title-sub")
        device.pressBack()
        device.waitForTag("see_all")
        Thread.sleep(1_200)
    }

    /** The profile strip from Overview through Lists, Stats and Activity. */
    @Test
    fun profileTabs() = frames(
        setup = {
            startApp()
            device.clickTag("nav_profile")
            device.waitForTag("tab_LISTS")
            Thread.sleep(2_000)
        }
    ) {
        for (tab in listOf("LISTS", "STATS", "ACTIVITY", "OVERVIEW")) {
            device.clickTag("tab_$tab")
            Thread.sleep(1_800)
        }
        capture("profile-tabs")
    }

    /** The Discover spotlight banner morph into the title page and back. */
    @Test
    fun discoverSpotlight() = frames(
        iterations = 5,
        setup = {
            openLink("anisync://discover")
            device.waitForText("#1")
            Thread.sleep(1_500)
        }
    ) {
        device.clickText("#1")
        device.waitForTag("tab_OVERVIEW")
        Thread.sleep(1_500)
        capture("discover-spotlight")
        device.pressBack()
        device.waitForText("#1")
        Thread.sleep(1_200)
    }

    /** The profile About overlay morph out of the BioPreview card and back. */
    @Test
    fun profileAbout() = frames(
        iterations = 5,
        setup = {
            openLink("https://anilist.co/user/Hameru")
            device.waitForTag("tab_LISTS")
            device.waitForText("Read more")
            Thread.sleep(1_500)
        }
    ) {
        device.clickText("Read more")
        device.waitForText("About Hameru")
        Thread.sleep(1_500)
        capture("profile-about")
        device.pressBack()
        device.waitForText("Read more")
        Thread.sleep(1_200)
    }

    /** An inline AniList link card morph from a forum thread into a title page and back. */
    @Test
    fun inlineLinkCard() = frames(
        iterations = 5,
        setup = {
            openLink("https://anilist.co/forum/thread/94281")
            device.waitForText("Medalist Movie")
            Thread.sleep(1_500)
        }
    ) {
        device.clickText("Medalist Movie")
        device.waitForTag("tab_OVERVIEW")
        Thread.sleep(1_500)
        capture("inline-link")
        device.pressBack()
        device.waitForText("Medalist Movie")
        Thread.sleep(1_200)
    }
}
