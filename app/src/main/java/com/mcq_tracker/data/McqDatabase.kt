package com.mcq_tracker.data

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [QuestionEntity::class, AttemptEntity::class],
    version = 3,
    exportSchema = false
)
abstract class McqDatabase : RoomDatabase() {
    abstract fun questionDao(): QuestionDao

    companion object {
        /** Adds the note's time target and the skip counters without losing tracking. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE questions ADD COLUMN targetSeconds INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE questions ADD COLUMN skipCount INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE questions ADD COLUMN lastSkipped TEXT")
            }
        }

        /** Adds the study-status dates and snooze length, preserving all tracking. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE questions ADD COLUMN knownDays INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE questions ADD COLUMN excludedOn TEXT")
                db.execSQL("ALTER TABLE questions ADD COLUMN excludedReason TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE questions ADD COLUMN suspendedOn TEXT")
            }
        }
    }
}
