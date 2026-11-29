package com.abbassabah.tafsir.domain.model

/** Stable identity for a Quran ayah. Surah numbers are 1..114 and ayah numbers are 1-based. */
data class AyahId(val surahNumber: Int, val ayahNumber: Int) {
    init {
        require(surahNumber in 1..114) { "Surah number must be between 1 and 114." }
        require(ayahNumber >= 1) { "Ayah number must be positive." }
    }
}

/** Current guided-reading state. completedToday is scoped to readingDate. */
data class ReadingProgress(
    val currentAyah: AyahId,
    val completedToday: Int = 0,
    val journeyCompleted: Boolean = false,
    val readingDate: String = ""
) {
    init {
        require(completedToday in 0..5) { "Daily completion count must be between 0 and 5." }
    }
}

/** Supplies verified ayah counts from bundled Quran metadata. */
fun interface SurahCatalog {
    fun ayahCount(surahNumber: Int): Int
}

sealed interface CompletionResult {
    data class Advanced(val progress: ReadingProgress, val completedAyah: AyahId) : CompletionResult
    data class DailyGoalReached(val progress: ReadingProgress, val completedAyah: AyahId) : CompletionResult
    data class JourneyFinished(val progress: ReadingProgress, val completedAyah: AyahId) : CompletionResult
}

/**
 * Explicit completion is the only action that advances guided reading.
 * Free browsing must never call this policy.
 */
class ReadingProgressPolicy(private val catalog: SurahCatalog) {
    fun completeCurrent(progress: ReadingProgress): CompletionResult {
        require(!progress.journeyCompleted) { "The Quran journey is already complete." }
        require(progress.completedToday < 5) { "The daily reading goal is already complete." }
        validateAyah(progress.currentAyah)

        val completed = progress.currentAyah
        val nextCount = progress.completedToday + 1

        if (isLastAyah(completed)) {
            return CompletionResult.JourneyFinished(
                progress.copy(completedToday = nextCount.coerceAtMost(5), journeyCompleted = true),
                completed
            )
        }

        if (nextCount >= 5) {
            return CompletionResult.DailyGoalReached(
                progress.copy(currentAyah = nextAyah(completed), completedToday = 5),
                completed
            )
        }

        return CompletionResult.Advanced(
            progress.copy(currentAyah = nextAyah(completed), completedToday = nextCount),
            completed
        )
    }

    private fun validateAyah(ayah: AyahId) {
        val count = catalog.ayahCount(ayah.surahNumber)
        require(count > 0) { "Missing verified ayah count for surah ${ayah.surahNumber}." }
        require(ayah.ayahNumber <= count) { "Ayah number exceeds the verified surah length." }
    }

    private fun isLastAyah(ayah: AyahId): Boolean =
        ayah.surahNumber == 114 && ayah.ayahNumber == catalog.ayahCount(114)

    private fun nextAyah(current: AyahId): AyahId {
        val count = catalog.ayahCount(current.surahNumber)
        return if (current.ayahNumber < count) {
            current.copy(ayahNumber = current.ayahNumber + 1)
        } else {
            AyahId(current.surahNumber + 1, 1)
        }
    }
}
