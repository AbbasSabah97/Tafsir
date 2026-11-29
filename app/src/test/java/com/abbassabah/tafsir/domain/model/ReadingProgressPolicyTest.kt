package com.abbassabah.tafsir.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertThrows
import org.junit.Test

class ReadingProgressPolicyTest {
    private val catalog = SurahCatalog { surah ->
        when (surah) {
            1 -> 7
            2 -> 286
            114 -> 6
            else -> 10
        }
    }
    private val policy = ReadingProgressPolicy(catalog)

    @Test fun completionAdvancesOnlyOneAyah() {
        val start = ReadingProgress(AyahId(1, 1))
        val result = policy.completeCurrent(start)
        assertTrue(result is CompletionResult.Advanced)
        assertEquals(AyahId(1, 2), (result as CompletionResult.Advanced).progress.currentAyah)
        assertEquals(1, result.progress.completedToday)
    }

    @Test fun lastAyahOfSurahMovesToFirstAyahOfNextSurah() {
        val result = policy.completeCurrent(ReadingProgress(AyahId(1, 7)))
        assertEquals(AyahId(2, 1), (result as CompletionResult.Advanced).progress.currentAyah)
    }

    @Test fun fifthCompletionStopsDailyProgression() {
        val start = ReadingProgress(AyahId(2, 20), completedToday = 4)
        val result = policy.completeCurrent(start)
        assertTrue(result is CompletionResult.DailyGoalReached)
        assertEquals(AyahId(2, 21), (result as CompletionResult.DailyGoalReached).progress.currentAyah)
        assertEquals(5, result.progress.completedToday)
    }

    @Test fun fifthCompletionAtSurahBoundaryPreparesNextSurahForTomorrow() {
        val result = policy.completeCurrent(ReadingProgress(AyahId(1, 7), completedToday = 4))
        assertTrue(result is CompletionResult.DailyGoalReached)
        assertEquals(AyahId(2, 1), (result as CompletionResult.DailyGoalReached).progress.currentAyah)
        assertEquals(5, result.progress.completedToday)
    }

    @Test fun finalAyahCompletesTheJourney() {
        val result = policy.completeCurrent(ReadingProgress(AyahId(114, 6)))
        assertTrue(result is CompletionResult.JourneyFinished)
        assertTrue((result as CompletionResult.JourneyFinished).progress.journeyCompleted)
    }

    @Test fun completionIsRejectedAfterDailyGoal() {
        val start = ReadingProgress(AyahId(2, 20), completedToday = 5)
        assertThrows(IllegalArgumentException::class.java) { policy.completeCurrent(start) }
    }

    @Test fun completedJourneyCannotAdvanceAgain() {
        val start = ReadingProgress(AyahId(114, 6), completedToday = 5, journeyCompleted = true)
        assertThrows(IllegalArgumentException::class.java) { policy.completeCurrent(start) }
    }

    @Test fun invalidAyahBeyondSurahLengthIsRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            policy.completeCurrent(ReadingProgress(AyahId(1, 8)))
        }
    }

}
