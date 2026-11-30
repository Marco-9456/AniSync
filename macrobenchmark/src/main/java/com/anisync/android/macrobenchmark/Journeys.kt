package com.anisync.android.macrobenchmark

import android.content.Intent
import android.net.Uri
import androidx.benchmark.macro.BaselineProfileMode
import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.ExperimentalMacrobenchmarkApi
import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import java.io.File
import java.util.regex.Pattern

private val arguments get() = InstrumentationRegistry.getArguments()

val TARGET: String get() = arguments.getString("targetPackage") ?: "com.anisync.android.benchmark"

fun iterations(default: Int): Int = arguments.getString("iterations")?.toIntOrNull() ?: default

/**
 * Every mode except `ignore` resets compilation by reinstalling the app, which signs it out, so
 * runs leave compilation alone by default and the state is set with `cmd package compile` first.
 */
@OptIn(ExperimentalMacrobenchmarkApi::class)
fun compilationMode(): CompilationMode = when (arguments.getString("compilation")) {
    "none" -> CompilationMode.None()
    "partial" -> CompilationMode.Partial(BaselineProfileMode.Require)
    "full" -> CompilationMode.Full()
    "default" -> CompilationMode.DEFAULT
    else -> CompilationMode.Ignore()
}

/**
 * Every journey fetches from AniList, so iterations are spaced out to stay inside its rate limit.
 * Frames drawn over a rate-limit skeleton are not comparable with frames of real content.
 */
fun restBetweenRuns() {
    val seconds = arguments.getString("restSeconds")?.toLongOrNull() ?: 12L
    Thread.sleep(seconds * 1000)
}

fun UiDevice.waitForTag(tag: String, timeoutMs: Long = 20_000) {
    if (wait(Until.hasObject(By.res(tag)), timeoutMs)) return
    val dir = InstrumentationRegistry.getInstrumentation().targetContext.externalMediaDirs.first()
    dumpWindowHierarchy(File(dir, "missing-$tag.xml"))
    error("$tag never appeared")
}

fun UiDevice.clickTag(tag: String) {
    waitForTag(tag)
    findObject(By.res(tag)).click()
}

fun UiDevice.waitForText(text: String, timeoutMs: Long = 20_000) {
    if (wait(Until.hasObject(By.text(text)), timeoutMs)) return
    val dir = InstrumentationRegistry.getInstrumentation().targetContext.externalMediaDirs.first()
    dumpWindowHierarchy(File(dir, "missing-text.xml"))
    error("text '$text' never appeared")
}

fun UiDevice.clickText(text: String) {
    waitForText(text)
    findObject(By.text(text)).click()
}

/**
 * Taps the All chip of a profile's list rail. Builds from before the rail's chips were tagged, the
 * base of a comparison among them, are matched by the chip's label instead.
 */
fun UiDevice.clickAllListsChip() {
    val chip = wait(Until.findObject(By.res("rail_ALL")), 5_000)
        ?: wait(Until.findObject(By.desc(Pattern.compile("All, \\d+"))), 15_000)
        ?: error("the All chip never appeared")
    chip.click()
}

fun UiDevice.flingUp(times: Int) = repeat(times) {
    swipe(displayWidth / 2, displayHeight * 4 / 5, displayWidth / 2, displayHeight / 4, 12)
    Thread.sleep(700)
}

fun UiDevice.flingDown(times: Int) = repeat(times) {
    swipe(displayWidth / 2, displayHeight / 4, displayWidth / 2, displayHeight * 4 / 5, 12)
    Thread.sleep(700)
}

fun MacrobenchmarkScope.startApp() {
    startActivityAndWait()
    device.waitForTag("nav_library")
}

fun MacrobenchmarkScope.openLink(url: String) {
    startActivityAndWait(Intent(Intent.ACTION_VIEW, Uri.parse(url)).setPackage(packageName))
}

/** Keeps one picture per journey so a run can be checked for real content afterwards. */
fun MacrobenchmarkScope.capture(name: String) {
    val dir = InstrumentationRegistry.getInstrumentation().targetContext.externalMediaDirs.first()
    device.takeScreenshot(File(dir, "$name.png"))
}
