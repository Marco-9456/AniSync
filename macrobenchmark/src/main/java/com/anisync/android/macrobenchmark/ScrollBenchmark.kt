package com.anisync.android.macrobenchmark

import androidx.benchmark.macro.FrameTimingMetric
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ScrollBenchmark {
    @get:Rule
    val rule = MacrobenchmarkRule()

    private fun scroll(name: String, url: String, readyTag: String) = rule.measureRepeated(
        packageName = TARGET,
        metrics = listOf(FrameTimingMetric()),
        compilationMode = compilationMode(),
        startupMode = StartupMode.WARM,
        iterations = iterations(3),
        setupBlock = {
            restBetweenRuns()
            openLink(url)
            device.waitForTag(readyTag)
            Thread.sleep(4_000)
        }
    ) {
        device.flingUp(8)
        capture(name)
        device.flingDown(8)
    }

    /** A long list someone else keeps, the page the branch measured worse than main. */
    @Test
    fun profileList() = scroll("profile-list", "https://anilist.co/user/Hameru/animelist", "tab_LISTS")

    @Test
    fun discover() = scroll("discover", "anisync://discover", "nav_discover")
}
