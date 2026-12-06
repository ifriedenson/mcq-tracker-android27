package com.mcq_tracker.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/** The one saved Pomodoro clock. Wall-clock fields let a reopened app resume honestly. */
@Entity(tableName = "pomodoro_state")
data class PomodoroStateEntity(
    @PrimaryKey val id: Int = 1,
    val phase: String = "work",
    val remainingSec: Int = 25 * 60,
    val running: Boolean = false,
    val startedAt: Long = 0L,
    val workSessions: Int = 0,
    val completed: Int = 0,
    val skipped: Int = 0,
    val lastCompleted: String = ""
)
