package com.abbassabah.tafsir.data.local
import androidx.room.Database
import androidx.room.RoomDatabase
import com.abbassabah.tafsir.data.local.dao.TafsirDao
import com.abbassabah.tafsir.data.local.entity.*
@Database(entities=[SurahEntity::class,AyahEntity::class,TafsirSourceEntity::class,TafsirTextEntity::class,ReadingProgressEntity::class,CompletedAyahEntity::class,FavoriteEntity::class,ReminderSettingEntity::class,AppSettingEntity::class],version=1,exportSchema=true)
abstract class TafsirDatabase:RoomDatabase(){ abstract fun tafsirDao():TafsirDao }
