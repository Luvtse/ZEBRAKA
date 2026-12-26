package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [DreamHistoryEntity::class],
    version = 2,
    exportSchema = false,
)
abstract class ZebrakaDatabase : RoomDatabase() {
    abstract fun dreamHistoryDao(): DreamHistoryDao

    companion object {
        private const val DB_NAME = "zebraka_dreams.db"

        /**
         * Non-destructive migration preserving all existing local dream history records
         * while adding Phase 3 cloud sync and language metadata columns.
         */
        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE saved_dreams ADD COLUMN cloudStoryId TEXT")
                db.execSQL("ALTER TABLE saved_dreams ADD COLUMN userId TEXT")
                db.execSQL(
                    "ALTER TABLE saved_dreams ADD COLUMN inputLanguage TEXT NOT NULL DEFAULT 'en'"
                )
                db.execSQL(
                    "ALTER TABLE saved_dreams ADD COLUMN outputLanguage TEXT NOT NULL DEFAULT 'en'"
                )
                db.execSQL(
                    "ALTER TABLE saved_dreams ADD COLUMN syncStatus TEXT NOT NULL DEFAULT 'local_only'"
                )
            }
        }

        @Volatile
        private var instance: ZebrakaDatabase? = null

        fun getInstance(context: Context): ZebrakaDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    ZebrakaDatabase::class.java,
                    DB_NAME,
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { instance = it }
            }
    }
}
