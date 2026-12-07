package com.anisync.android.presentation.onboarding

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OnboardingUiStateTest {

    @Test
    fun `back walks the choice steps and stops at the import`() {
        assertNull(OnboardingStep.WELCOME.previous)
        assertNull(OnboardingStep.SYNCING.previous)
        assertEquals(OnboardingStep.SYNCING, OnboardingStep.PERSONALISE.previous)
        assertEquals(OnboardingStep.PERSONALISE, OnboardingStep.TRACKING.previous)
        assertEquals(OnboardingStep.TRACKING, OnboardingStep.PERMISSIONS.previous)
        assertEquals(OnboardingStep.PERMISSIONS, OnboardingStep.DONE.previous)
    }

    @Test
    fun `the header counts the three choice steps in order`() {
        val numbered = OnboardingStep.entries.filter { it.numberedIndex > 0 }
        assertEquals(
            listOf(OnboardingStep.PERSONALISE, OnboardingStep.TRACKING, OnboardingStep.PERMISSIONS),
            numbered
        )
        assertEquals(listOf(1, 2, 3), numbered.map { it.numberedIndex })
        assertEquals(3, OnboardingStep.numberedCount)
    }

    @Test
    fun `welcome, the import and the summary carry no step number`() {
        listOf(OnboardingStep.WELCOME, OnboardingStep.SYNCING, OnboardingStep.DONE).forEach {
            assertEquals(it.name, 0, it.numberedIndex)
        }
    }

    @Test
    fun `a fresh import has nothing done`() {
        val progress = SyncProgress()
        assertEquals(0, progress.doneCount)
        assertEquals(4, progress.taskCount)
        assertEquals(0f, progress.fraction, 0f)
        assertFalse(progress.isComplete)
    }

    @Test
    fun `a running task is not counted as done`() {
        val progress = SyncProgress(library = TaskState.Done, airing = TaskState.Running)
        assertEquals(1, progress.doneCount)
        assertEquals(0.25f, progress.fraction, 0f)
        assertFalse(progress.isComplete)
    }

    @Test
    fun `the import is complete once every task is done`() {
        val progress = SyncProgress(
            library = TaskState.Done,
            airing = TaskState.Done,
            notifications = TaskState.Done,
            widgets = TaskState.Done
        )
        assertEquals(4, progress.doneCount)
        assertEquals(1f, progress.fraction, 0f)
        assertTrue(progress.isComplete)
    }
}
