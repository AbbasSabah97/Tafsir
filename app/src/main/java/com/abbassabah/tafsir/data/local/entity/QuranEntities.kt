package com.abbassabah.tafsir.data.local.entity
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
@Entity(tableName="surahs") data class SurahEntity(@PrimaryKey val number:Int,val nameArabic:String,val ayahCount:Int,val revelationType:String)
@Entity(tableName="ayahs",primaryKeys=["surahNumber","ayahNumber"],indices=[Index("surahNumber")]) data class AyahEntity(val surahNumber:Int,val ayahNumber:Int,val textArabic:String,val juzNumber:Int?=null,val pageNumber:Int?=null)
@Entity(tableName="tafsir_sources") data class TafsirSourceEntity(@PrimaryKey val id:String,val title:String,val author:String,val edition:String,val sourceUrl:String?,val licenseStatus:String)
@Entity(tableName="tafsir_texts",primaryKeys=["sourceId","surahNumber","ayahNumber"],indices=[Index("surahNumber","ayahNumber")]) data class TafsirTextEntity(val sourceId:String,val surahNumber:Int,val ayahNumber:Int,val text:String,val edition:String)
@Entity(tableName="reading_progress") data class ReadingProgressEntity(@PrimaryKey val id:Int=1,val currentSurah:Int=1,val currentAyah:Int=1,val completedToday:Int=0,val readingDate:String="",val journeyNumber:Int=1,val journeyCompleted:Boolean=false)
@Entity(tableName="completed_ayahs",indices=[Index(value=["journeyNumber","surahNumber","ayahNumber"],unique=true),Index("completedDate")]) data class CompletedAyahEntity(@PrimaryKey(autoGenerate=true) val id:Long=0,val journeyNumber:Int,val surahNumber:Int,val ayahNumber:Int,val completedDate:String,val completedAtEpochMillis:Long)
@Entity(tableName="favorites",primaryKeys=["surahNumber","ayahNumber"]) data class FavoriteEntity(val surahNumber:Int,val ayahNumber:Int,val createdAtEpochMillis:Long)
@Entity(tableName="reminder_settings") data class ReminderSettingEntity(@PrimaryKey val prayerKey:String,val enabled:Boolean,val minutesOffset:Int=0)
@Entity(tableName="app_settings") data class AppSettingEntity(@PrimaryKey val settingKey:String,val value:String)
