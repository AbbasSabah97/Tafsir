package com.abbassabah.tafsir.data.local
import android.content.Context
import androidx.room.Room
@Volatile private var INSTANCE:TafsirDatabase?=null
fun provideTafsirDatabase(context:Context):TafsirDatabase = INSTANCE ?: synchronized(this) {
 INSTANCE ?: Room.databaseBuilder(context.applicationContext,TafsirDatabase::class.java,"tafsir.db").build().also { INSTANCE=it }
}
