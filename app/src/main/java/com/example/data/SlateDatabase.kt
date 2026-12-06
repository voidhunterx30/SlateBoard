package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [BoardEntity::class, SlideEntity::class],
    version = 1,
    exportSchema = false
)
abstract class SlateDatabase : RoomDatabase() {
    abstract fun boardDao(): BoardDao

    companion object {
        @Volatile
        private var instance: SlateDatabase? = null

        fun getInstance(context: Context): SlateDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    SlateDatabase::class.java,
                    "slateboard.db"
                ).build().also { instance = it }
            }
        }
    }
}
