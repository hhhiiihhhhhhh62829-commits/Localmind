package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        DownloadedModelEntity::class,
        ChatThreadEntity::class,
        ChatMessageEntity::class,
        InferenceSettingsEntity::class,
        CustomModelEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class LocalMindDatabase : RoomDatabase() {
    abstract fun modelDao(): ModelDao
    abstract fun chatDao(): ChatDao
    abstract fun settingsDao(): SettingsDao
    abstract fun customModelDao(): CustomModelDao

    companion object {
        @Volatile
        private var INSTANCE: LocalMindDatabase? = null

        fun getInstance(context: Context): LocalMindDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    LocalMindDatabase::class.java,
                    "localmind.db"
                ).fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
