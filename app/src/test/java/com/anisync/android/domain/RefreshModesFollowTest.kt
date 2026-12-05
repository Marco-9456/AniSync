package com.anisync.android.domain

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RefreshModesFollowTest {

    @Test
    fun `the mode follows the setting and the phone's Data Saver, each change once`() = runTest(UnconfinedTestDispatcher()) {
        val chosen = MutableStateFlow(RefreshMode.Automatic)
        val saver = MutableStateFlow(false)
        val seen = mutableListOf<RefreshMode>()
        val collecting = launch { RefreshModes.follow(chosen, saver).toList(seen) }

        saver.value = true
        chosen.value = RefreshMode.Manual
        saver.value = false
        chosen.value = RefreshMode.Automatic
        collecting.cancel()

        assertEquals(
            "Data Saver turns Automatic into Data saver, Manual ignores it, and a flip that changes nothing says nothing",
            listOf(RefreshMode.Automatic, RefreshMode.DataSaver, RefreshMode.Manual, RefreshMode.Automatic),
            seen,
        )
    }

    @Test
    fun `a chosen Data saver stays Data saver whatever the phone says`() = runTest(UnconfinedTestDispatcher()) {
        val chosen = MutableStateFlow(RefreshMode.DataSaver)
        val saver = MutableStateFlow(false)
        val seen = mutableListOf<RefreshMode>()
        val collecting = launch { RefreshModes.follow(chosen, saver).toList(seen) }

        saver.value = true
        saver.value = false
        collecting.cancel()

        assertEquals(listOf(RefreshMode.DataSaver), seen)
    }
}
