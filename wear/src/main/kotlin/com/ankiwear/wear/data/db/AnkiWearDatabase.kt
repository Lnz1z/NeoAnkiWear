package com.ankiwear.wear.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        DeckEntity::class,
        CardEntity::class,
        PendingReviewEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AnkiWearDatabase : RoomDatabase() {
    abstract fun dao(): AnkiWearDao

    companion object {
        @Volatile
        private var instance: AnkiWearDatabase? = null

        fun getInstance(context: Context): AnkiWearDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AnkiWearDatabase::class.java,
                    "ankiwear_watch.db"
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { instance = it }
            }
    }
}
