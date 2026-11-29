package com.abbassabah.tafsir.data.local

import android.content.Context
import androidx.room.Room

private val databaseLock = Any()

@Volatile
private var instance: TafsirDatabase? = null

fun provideTafsirDatabase(context: Context): TafsirDatabase =
    instance ?: synchronized(databaseLock) {
        instance ?: Room.databaseBuilder(
            context.applicationContext,
            TafsirDatabase::class.java,
            "tafsir.db"
        ).build().also { instance = it }
    }
