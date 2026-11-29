package com.abbassabah.tafsir.data.local.dao

import androidx.room.*
import com.abbassabah.tafsir.data.local.entity.*

@Dao
interface TafsirDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertSurahs(items: List<SurahEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertAyahs(items: List<AyahEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertTafsirSource(item: TafsirSourceEntity)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertTafsirTexts(items: List<TafsirTextEntity>)
    @Query("DELETE FROM tafsir_texts") suspend fun clearTafsirTexts()
    @Query("DELETE FROM tafsir_sources") suspend fun clearTafsirSources()
    @Query("DELETE FROM ayahs") suspend fun clearAyahs()
    @Query("DELETE FROM surahs") suspend fun clearSurahs()
    @Query("SELECT * FROM surahs ORDER BY number") suspend fun getSurahs(): List<SurahEntity>
    @Query("SELECT * FROM surahs WHERE number=:number") suspend fun getSurah(number: Int): SurahEntity?
    @Query("SELECT * FROM ayahs WHERE surahNumber=:surah ORDER BY ayahNumber") suspend fun getAyahs(surah: Int): List<AyahEntity>
    @Query("SELECT * FROM ayahs WHERE surahNumber=:surah AND ayahNumber=:ayah") suspend fun getAyah(surah: Int, ayah: Int): AyahEntity?
    @Query("SELECT COUNT(*) FROM ayahs") suspend fun countAyahs(): Int
    @Query("SELECT COUNT(*) FROM tafsir_texts WHERE sourceId='tabari_jamic_bayan'") suspend fun countTabariEntries(): Int
    /** Counts Quran ayahs that do not have a non-empty Tabari row at the exact same reference. */
    @Query("""SELECT COUNT(*) FROM ayahs a LEFT JOIN tafsir_texts t ON t.sourceId='tabari_jamic_bayan' AND t.surahNumber=a.surahNumber AND t.ayahNumber=a.ayahNumber WHERE t.surahNumber IS NULL OR TRIM(t.text) = ''""") suspend fun countAyahsWithoutTabari(): Int
    @Query("SELECT * FROM tafsir_sources WHERE id=:sourceId") suspend fun getTafsirSource(sourceId: String): TafsirSourceEntity?
    @Query("SELECT * FROM tafsir_sources WHERE id='tabari_jamic_bayan'") suspend fun getTafsirSources(): List<TafsirSourceEntity>
    @Query("SELECT * FROM tafsir_texts WHERE sourceId='tabari_jamic_bayan' AND surahNumber=:surah AND ayahNumber=:ayah") suspend fun getTafsir(surah: Int, ayah: Int): List<TafsirTextEntity>
    @Query("SELECT * FROM reading_progress WHERE id=1") suspend fun getProgress(): ReadingProgressEntity?
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun saveProgress(progress: ReadingProgressEntity)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun addCompletedAyah(item: CompletedAyahEntity): Long
    @Query("SELECT * FROM completed_ayahs ORDER BY completedAtEpochMillis DESC") suspend fun getHistory(): List<CompletedAyahEntity>
    @Query("SELECT * FROM completed_ayahs WHERE journeyNumber=:journey ORDER BY completedAtEpochMillis DESC LIMIT 1") suspend fun getLastCompletion(journey: Int): CompletedAyahEntity?
    @Query("DELETE FROM completed_ayahs WHERE id=:id") suspend fun deleteCompletion(id: Long)
    @Query("SELECT COUNT(*) FROM completed_ayahs WHERE completedDate=:date") suspend fun completedCountForDate(date: String): Int
    @Query("SELECT COUNT(*) FROM completed_ayahs") suspend fun totalCompletedCount(): Int
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun addFavorite(item: FavoriteEntity)
    @Query("DELETE FROM favorites WHERE surahNumber=:surah AND ayahNumber=:ayah") suspend fun removeFavorite(surah: Int, ayah: Int)
    @Query("SELECT * FROM favorites ORDER BY createdAtEpochMillis DESC") suspend fun getFavorites(): List<FavoriteEntity>
    @Query("SELECT EXISTS(SELECT 1 FROM favorites WHERE surahNumber=:surah AND ayahNumber=:ayah)") suspend fun isFavorite(surah: Int, ayah: Int): Boolean
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun saveReminder(item: ReminderSettingEntity)
    @Query("SELECT * FROM reminder_settings ORDER BY prayerKey") suspend fun getReminders(): List<ReminderSettingEntity>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun saveSetting(item: AppSettingEntity)
    @Query("SELECT value FROM app_settings WHERE settingKey=:key") suspend fun getSetting(key: String): String?
}
