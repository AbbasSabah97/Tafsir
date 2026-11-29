package com.abbassabah.tafsir.data.local

import android.content.Context
import androidx.room.withTransaction
import com.abbassabah.tafsir.data.TafsirCatalog
import com.abbassabah.tafsir.data.local.entity.AyahEntity
import com.abbassabah.tafsir.data.local.entity.SurahEntity
import com.abbassabah.tafsir.data.local.entity.TafsirSourceEntity
import com.abbassabah.tafsir.data.local.entity.TafsirTextEntity
import org.json.JSONObject
import java.io.InputStreamReader

/**
 * Imports bundled, checksum-audited content once. Quran text is inserted exactly
 * as received from Tanzil; the importer does not normalize or rewrite it.
 */
object ContentImporter {
    suspend fun importIfNeeded(context: Context, database: TafsirDatabase): ImportResult {
        val dao = database.tafsirDao()
        val currentSurahs = dao.getSurahs()
        val currentSource = dao.getTafsirSource(TafsirCatalog.TABARI_SOURCE_ID)
        val currentAyahCount = dao.countAyahs()
        val currentTabariCount = dao.countTabariEntries()
        val ayahsWithoutTabari = if (currentAyahCount == 6236) dao.countAyahsWithoutTabari() else -1
        // Counts alone are insufficient: a misplaced row can keep the total at 6,236
        // while leaving a real Quran ayah without its corresponding Tabari passage.
        if (currentSurahs.size == 114 && currentAyahCount == 6236 && currentTabariCount == 6236 &&
            ayahsWithoutTabari == 0 && currentSource != null) {
            return ImportResult.AlreadyImported
        }

        val quran = context.assets.open("content/quran.json").use { input ->
            JSONObject(InputStreamReader(input, Charsets.UTF_8).readText())
        }
        val tabari = context.assets.open("content/tabari.json").use { input ->
            JSONObject(InputStreamReader(input, Charsets.UTF_8).readText())
        }
        val surahArray = quran.getJSONArray("surahs")
        val ayahArray = quran.getJSONArray("ayahs")
        val tafsirMeta = tabari.getJSONObject("metadata")
        val tafsirArray = tabari.getJSONArray("entries")

        require(surahArray.length() == 114) { "Quran source must contain 114 surahs." }
        require(ayahArray.length() == 6236) { "Quran source must contain exactly 6,236 ayahs." }
        require(tafsirMeta.getInt("bookId") == 4) { "Only the verified Tabari book (Quranpedia book 4) is accepted." }
        require(tafsirArray.length() == 6236) {
            "Tabari coverage must map all 6,236 Quran ayahs; got ${tafsirArray.length()}."
        }

        val surahs = (0 until surahArray.length()).map { index ->
            val item = surahArray.getJSONObject(index)
            SurahEntity(
                number = item.getInt("number"),
                nameArabic = item.getString("nameArabic"),
                ayahCount = item.getInt("ayahCount"),
                revelationType = item.optString("revelationType", "unknown")
            )
        }
        val ayahs = (0 until ayahArray.length()).map { index ->
            val item = ayahArray.getJSONObject(index)
            AyahEntity(
                surahNumber = item.getInt("surah"),
                ayahNumber = item.getInt("ayah"),
                textArabic = item.getString("text")
            )
        }
        val seenTafsirReferences = HashSet<Pair<Int, Int>>()
        val tafsirTexts = (0 until tafsirArray.length()).map { index ->
            val item = tafsirArray.getJSONObject(index)
            val surahNumber = item.getInt("surah")
            val ayahNumber = item.getInt("ayah")
            require(surahNumber in 1..114) { "Invalid Tabari surah: $surahNumber" }
            require(ayahNumber in 1..surahs[surahNumber - 1].ayahCount) {
                "Invalid Tabari ayah reference: $surahNumber:$ayahNumber"
            }
            require(seenTafsirReferences.add(surahNumber to ayahNumber)) {
                "Duplicate Tabari mapping: $surahNumber:$ayahNumber"
            }
            val text = item.getString("text")
            require(text.isNotBlank()) { "Empty Tabari passage: $surahNumber:$ayahNumber" }
            TafsirTextEntity(
                sourceId = TafsirCatalog.TABARI_SOURCE_ID,
                surahNumber = surahNumber,
                ayahNumber = ayahNumber,
                text = text,
                edition = "Quranpedia dump ${tafsirMeta.getString("version")} · book ${tafsirMeta.getInt("bookId")}"
            )
        }

        require(seenTafsirReferences.size == 6236) {
            "Tabari mapping coverage is incomplete: ${seenTafsirReferences.size}/6236."
        }

        database.withTransaction {
            // Replace the complete content snapshot atomically; do not leave stale rows
            // behind when repairing a partially imported or corrupted local database.
            dao.clearTafsirTexts()
            dao.clearTafsirSources()
            dao.clearAyahs()
            dao.clearSurahs()
            dao.insertSurahs(surahs)
            ayahs.chunked(400).forEach { dao.insertAyahs(it) }
            dao.insertTafsirSource(
                TafsirSourceEntity(
                    id = TafsirCatalog.TABARI_SOURCE_ID,
                    title = tafsirMeta.getString("title"),
                    author = tafsirMeta.getString("author"),
                    edition = "Quranpedia ${tafsirMeta.getString("version")} · book 4",
                    sourceUrl = tafsirMeta.getString("downloadUrl"),
                    licenseStatus = "Quranpedia in-app use; see source license"
                )
            )
            tafsirTexts.chunked(150).forEach { dao.insertTafsirTexts(it) }
        }
        return ImportResult.Imported(
            surahs = surahs.size,
            ayahs = ayahs.size,
            tafsirAyahs = tafsirTexts.size
        )
    }
}

sealed interface ImportResult {
    data object AlreadyImported : ImportResult
    data class Imported(val surahs: Int, val ayahs: Int, val tafsirAyahs: Int) : ImportResult
}
