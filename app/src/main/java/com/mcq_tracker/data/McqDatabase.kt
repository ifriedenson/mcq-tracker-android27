package com.mcq_tracker.data

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [QuestionEntity::class, AttemptEntity::class],
    version = 1,
    exportSchema = false
)
abstract class McqDatabase : RoomDatabase() {
    abstract fun questionDao(): QuestionDao
}
