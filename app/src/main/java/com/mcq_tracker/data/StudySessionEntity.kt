package com.mcq_tracker.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/** One logged study block: the focus timer or the manual log. */
@Entity(tableName = "study_sessions")
data class StudySessionEntity(
    @PrimaryKey val id: String,
    val date: String,
    val minutes: Int,
    val seconds: Int = 0,
    val course: String = "",
    val note: String = "",
    val source: String = "manual",
    val startedAt: Long = 0,
    val endedAt: Long = 0
)

/** The one running or paused focus session, so a restart keeps its clock. */
@Entity(tableName = "focus_session")
data class FocusSessionEntity(
    @PrimaryKey val id: Int = 1,
    val sessionId: String,
    val course: String = "",
    val task: String = "",
    val targetMinutes: Int = 25,
    val startedAt: Long,
    val runningSince: Long? = startedAt,
    val accumulatedMs: Long = 0
)
