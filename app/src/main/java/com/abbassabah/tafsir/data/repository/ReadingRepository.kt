package com.abbassabah.tafsir.data.repository

import androidx.room.withTransaction
import com.abbassabah.tafsir.data.TafsirCatalog
import com.abbassabah.tafsir.data.local.TafsirDatabase
import com.abbassabah.tafsir.data.local.entity.CompletedAyahEntity
import com.abbassabah.tafsir.data.local.entity.FavoriteEntity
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
                old.readingDate != date -> old.copy(completedToday = 0, readingDate = date).also { dao.saveProgress(it) }
                else -> old
            }
        }

    suspend fun completeCurrent(today: LocalDate = LocalDate.now(), nowMillis: Long = System.currentTimeMillis()): CompletionResult =
        database.withTransaction {
            val progress = getOrCreateProgress(today)
            check(!progress.journeyCompleted) { "The reading journey is complete." }
            check(progress.completedToday < 5) { "The daily reading goal is already complete." }
            val counts = dao.getSurahs().associate { it.number to it.ayahCount }
            val policy = ReadingProgressPolicy(SurahCatalog { counts[it] ?: 0 })
            val current = ReadingProgress(AyahId(progress.currentSurah, progress.currentAyah), progress.completedToday, progress.journeyCompleted, progress.readingDate)
            val result = policy.completeCurrent(current)
            val completed = when (result) {
                is CompletionResult.Advanced -> result.completedAyah
                is CompletionResult.DailyGoalReached -> result.completedAyah
                is CompletionResult.JourneyFinished -> result.completedAyah
            }
            val insertedId = dao.addCompletedAyah(CompletedAyahEntity(
                journeyNumber = progress.journeyNumber,
                surahNumber = completed.surahNumber,
                ayahNumber = completed.ayahNumber,
                completedDate = today.toString(),
                completedAtEpochMillis = nowMillis
            ))
            check(insertedId != -1L) { "This ayah is already recorded in the current journey." }
            val next = when (result) {
                is CompletionResult.Advanced -> result.progress
                is CompletionResult.DailyGoalReached -> result.progress
                is CompletionResult.JourneyFinished -> result.progress
            }
            dao.saveProgress(progress.copy(
                currentSurah = next.currentAyah.surahNumber,
                currentAyah = next.currentAyah.ayahNumber,
                completedToday = next.completedToday,
                readingDate = today.toString(),
                journeyCompleted = next.journeyCompleted
            ))
            result
        }

    suspend fun undoLastCompletion(today: LocalDate = LocalDate.now()): Boolean = database.withTransaction {
        val progress = dao.getProgress() ?: return@withTransaction false
        val last = dao.getLastCompletion(progress.journeyNumber) ?: return@withTransaction false
        dao.deleteCompletion(last.id)
        val sameDay = last.completedDate == today.toString()
        dao.saveProgress(progress.copy(
            currentSurah = last.surahNumber,
            currentAyah = last.ayahNumber,
            completedToday = if (sameDay) (progress.completedToday - 1).coerceAtLeast(0) else progress.completedToday,
            readingDate = today.toString(),
            journeyCompleted = false
        ))
        true
    }

    suspend fun restartJourney(today: LocalDate = LocalDate.now()): Boolean = database.withTransaction {
        val progress = dao.getProgress() ?: return@withTransaction false
        if (!progress.journeyCompleted) return@withTransaction false
        dao.saveProgress(progress.copy(
            currentSurah = 1, currentAyah = 1, completedToday = 0,
            readingDate = today.toString(), journeyNumber = progress.journeyNumber + 1,
            journeyCompleted = false
        ))
        true
    }

    suspend fun browseAyah(surah: Int, ayah: Int) = dao.getAyah(surah, ayah)
    suspend fun ayahs(surah: Int) = dao.getAyahs(surah)
    suspend fun surahs() = dao.getSurahs()
    suspend fun history() = dao.getHistory()
    suspend fun favorites() = dao.getFavorites()
    suspend fun addFavorite(surah: Int, ayah: Int, nowMillis: Long = System.currentTimeMillis()) = dao.addFavorite(FavoriteEntity(surah, ayah, nowMillis))
    suspend fun removeFavorite(surah: Int, ayah: Int) = dao.removeFavorite(surah, ayah)
    suspend fun isFavorite(surah: Int, ayah: Int) = dao.isFavorite(surah, ayah)
    suspend fun completedCount(today: LocalDate = LocalDate.now()) = dao.completedCountForDate(today.toString())
    suspend fun totalCompleted() = dao.totalCompletedCount()
    suspend fun tafsirSources() = dao.getTafsirSources().filter { it.id == TafsirCatalog.TABARI_SOURCE_ID }
    suspend fun tafsir(surah: Int, ayah: Int) = dao.getTafsir(surah, ayah).filter { it.sourceId == TafsirCatalog.TABARI_SOURCE_ID }
}
