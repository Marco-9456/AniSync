package com.anisync.android.macrobenchmark

import androidx.benchmark.macro.FrameTimingMetric
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.UiDevice
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ScrollBenchmark {
    @get:Rule
    val rule = MacrobenchmarkRule()

    private fun scroll(
        name: String,
        url: String,
        readyTag: String,
        pickList: (UiDevice.() -> Unit)? = null,
    ) = rule.measureRepeated(
        packageName = TARGET,
        metrics = listOf(FrameTimingMetric()),
        compilationMode = compilationMode(),
        startupMode = StartupMode.WARM,
        iterations = iterations(3),
        setupBlock = {
            restBetweenRuns()
            openLink(url)
            device.waitForTag(readyTag)
            pickList?.invoke(device)
            Thread.sleep(4_000)
            // Into the list before measuring, so the flings back never reach the top, where a
            // swipe pulls the page to refresh instead of scrolling it.
            device.flingUp(4)
            Thread.sleep(1_500)
        }
    ) {
        device.flingUp(8)
        capture(name)
        // Fewer than on the way up: a fling up spends part of itself folding the profile's header.
        device.flingDown(6)
    }

    /**
     * A long list someone else keeps, the page the branch measured worse than main. The profile opens
     * on Watching, a handful of titles the flings ran off the end of, so the list is switched to all.
     */
    @Test
    fun profileList() = scroll("profile-list", "https://anilist.co/user/Hameru/animelist", "tab_LISTS") {
        clickAllListsChip()
    }

    @Test
    fun discover() = scroll("discover", "anisync://discover", "nav_discover")

    @Test
    fun feed() = scrollTab("feed", "nav_feed")

    @Test
    fun forum() = scrollTab("forum", "nav_forum")

    private fun scrollTab(name: String, navTag: String) = rule.measureRepeated(
        packageName = TARGET,
        metrics = listOf(FrameTimingMetric()),
        compilationMode = compilationMode(),
        startupMode = StartupMode.WARM,
        iterations = iterations(3),
        setupBlock = {
            restBetweenRuns()
            startApp()
            device.clickTag(navTag)
            Thread.sleep(4_000)
            device.flingUp(2)
            Thread.sleep(1_500)
        }
    ) {
        device.flingUp(8)
        capture(name)
        device.flingDown(6)
    }
}
