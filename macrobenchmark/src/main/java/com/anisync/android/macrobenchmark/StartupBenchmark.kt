package com.anisync.android.macrobenchmark

import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.StartupTimingMetric
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class StartupBenchmark {
    @get:Rule
    val rule = MacrobenchmarkRule()

    @Test
    fun cold() = startup(StartupMode.COLD)

    @Test
    fun warm() = startup(StartupMode.WARM)

    private fun startup(mode: StartupMode) = rule.measureRepeated(
        packageName = TARGET,
        metrics = listOf(StartupTimingMetric()),
        compilationMode = compilationMode(),
        startupMode = mode,
        iterations = iterations(5),
        setupBlock = {
            pressHome()
            restBetweenRuns()
        }
    ) {
        startApp()
        // The Library reports itself fully drawn once its covers are in, which the trace has to
        // hold for StartupTimingMetric to give the time to full display.
        device.waitForTag("library_card")
        Thread.sleep(1_500)
        capture("startup-${mode.name.lowercase()}")
    }
}
