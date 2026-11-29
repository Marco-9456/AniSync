package com.anisync.android.macrobenchmark

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Records the Baseline Profile and the startup profile against the `profiling` build.
 *
 * Needs API 34 or later, where clearing the app's profiles leaves it signed in, and `am instrument`
 * rather than a connected test task, which uninstalls the app. The two files land in the results
 * folder and go to `app/src/main/baselineProfiles/`.
 */
@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {

    @get:Rule
    val rule = BaselineProfileRule()

    /** A launch to a drawn Library, which every start runs. */
    @Test
    fun startup() = rule.collect(
        packageName = TARGET,
        maxIterations = iterations(8),
        stableIterations = 2,
        includeInStartupProfile = true
    ) {
        startApp()
        device.waitForTag("library_card")
    }

    /** The places a visit goes, so their first frames run compiled code instead of the interpreter. */
    @Test
    fun journeys() = rule.collect(
        packageName = TARGET,
        maxIterations = iterations(4),
        stableIterations = 2
    ) {
        startApp()
        device.waitForTag("library_card")
        Thread.sleep(1_500)

        // A menu, which MenuHost draws in the app's own window.
        device.clickTag("library_overflow")
        Thread.sleep(800)
        device.pressBack()
        Thread.sleep(800)

        // Back while the page is still growing out of its card, which PushBack turns around.
        device.clickTag("library_card")
        Thread.sleep(120)
        device.pressBack()
        device.waitForTag("library_card")
        Thread.sleep(1_200)

        device.clickTag("library_card")
        device.waitForTag("tab_OVERVIEW")
        Thread.sleep(1_500)
        device.flingUp(2)
        device.findObject(By.res("see_all"))?.click()
        Thread.sleep(1_500)
        // Twice from a grid, once when the tap opened nothing, never out of the app.
        repeat(2) {
            if (!device.hasObject(By.res("library_card"))) {
                device.pressBack()
                Thread.sleep(1_200)
            }
        }
        device.waitForTag("library_card")
        Thread.sleep(1_000)

        for (tab in listOf("discover", "feed", "forum", "profile")) {
            device.clickTag("nav_$tab")
            Thread.sleep(2_000)
        }
        for (tab in listOf("LISTS", "STATS", "ACTIVITY", "OVERVIEW")) {
            device.clickTag("tab_$tab")
            Thread.sleep(1_500)
        }

        device.clickTag("nav_discover")
        Thread.sleep(1_000)
        device.flingUp(3)
        device.flingDown(3)

        device.clickTag("nav_library")
        Thread.sleep(1_000)
        device.flingUp(2)
        device.flingDown(2)

        // A long list on someone else's profile, kept clear of its top, where a swipe refreshes.
        // The profile opens on Watching, a handful of titles, so the list is switched to all of them.
        openLink("https://anilist.co/user/Hameru/animelist")
        device.clickTag("rail_ALL")
        Thread.sleep(3_000)
        device.flingUp(5)
        device.flingDown(3)
        restBetweenRuns()
    }
}
