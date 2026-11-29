package com.abbassabah.tafsir.data.repository

import androidx.room.withTransaction
import com.abbassabah.tafsir.data.local.TafsirDatabase
import com.abbassabah.tafsir.data.local.entity.CompletedAyahEntity
import com.abbassabah.tafsir.data.local.entity.ReadingProgressEntity
import com.abbassabah.tafsir.domain.model.*
import java.time.LocalDate

class ReadingRepository(private val database: TafsirDatabase) {
    private val dao get() = database.tafsirDao()

    suspend fun getOrCreateProgress(today: LocalDate = LocalDate.now()): ReadingProgressEntity =
        database.withTransaction {
            val date = today.toString()
            val old = dao.getProgress()
            when {
                old == null -> ReadingProgressEntity(readingDate = date).also { dao.saveProgress(it) }
                old.journeyCompleted -> old
                old.readingDate != date ->
                    old.copy(completedToday = 0, readingDate = date).also { dao.saveProgress(it) }
                else -> old
            }
        }

    suspend fun completeCurrent(
        today: LocalDate = LocalDate.now(),
        nowMillis: Long = System.currentTimeMillis()
    ): CompletionResult = database.withTransaction {
        val progress = getOrCreateProgress(today)
        check(!progress.journeyCompleted) { "The reading journey is complete." }

        val counts = dao.getSurahs().associate { it.number to it.ayahCount }
        val policy = ReadingProgressPolicy(SurahCatalog { counts[it] ?: 0 })
        val current = ReadingProgress(
            currentAyah = AyahId(progress.currentSurah, progress.currentAyah),
            completedToday = progress.completedToday,
            journeyCompleted = progress.journeyCompleted,
            readingDate = progress.readingDate
        )
        val result = policy.completeCurrent(current)
        val completed = when (result) {
            is CompletionResult.Advanced -> result.completedAyah
            is CompletionResult.DailyGoalReached -> result.completedAyah
            is CompletionResult.JourneyFinished -> result.completedAyah
        }
        dao.addCompletedAyah(
            CompletedAyahEntity(
                journeyNumber = progress.journeyNumber,
                surahNumber = completed.surahNumber,
                ayahNumber = completed.ayahNumber,
                completedDate = today.toString(),
                completedAtEpochMillis = nowMillis
            )
        )
        val nextProgress = when (result) {
            is CompletionResult.Advanced -> result.progress
            is CompletionResult.DailyGoalReached -> result.progress
            is CompletionResult.JourneyFinished -> result.progress
        }
        dao.saveProgress(
            progress.copy(
                currentSurah = nextProgress.currentAyah.surahNumber,
                currentAyah = nextProgress.currentAyah.ayahNumber,
                completedToday = nextProgress.completedToday,
                readingDate = today.toString(),
                journeyCompleted = nextProgress.journeyCompleted
            )
        )
        result
    }

    suspend fun browseAyah(surah: Int, ayah: Int) = dao.getAyah(surah, ayah)
    suspend fun surahs() = dao.getSurahs()
    suspend fun history() = dao.getHistory()
    suspend fun completedCount(today: LocalDate = LocalDate.now()) =
        dao.completedCountForDate(today.toString())
    suspend fun totalCompleted() = dao.totalCompletedCount()
}
