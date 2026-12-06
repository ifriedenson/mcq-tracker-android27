package com.mcq_tracker.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/** The opt-in daily quiz's settings, cached set and separate streak ledger. */
@Entity(tableName = "daily_quiz_state")
data class DailyQuizStateEntity(
    @PrimaryKey val id: Int = 1,
    val enabled: Boolean = false,
    val count: Int = 5,
    val freezeEnabled: Boolean = false,
    val freezeEvery: Int = 5,
    val freezes: Int = 0,
    val completions: Int = 0,
    val lastDate: String = "",
    val ids: String = "",
    val streak: Int = 0,
    val best: Int = 0,
    val lastCompleted: String = ""
)
