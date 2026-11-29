package com.mcq_tracker.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "attempts")
data class AttemptEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val questionId: String = "",
    val picked: String = "",
    val correct: Boolean = false,
    val confidence: Int = 3, // 1..5
    val elapsedSec: Int = 0,
    val errorType: String? = null,
    val createdAt: Long = 0L
)
