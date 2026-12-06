package com.mcq_tracker.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * One local Study workspace. The plugin stores these records in its settings
 * object; the app keeps them in one row so the four local tabs share a single
 * atomic save and later tabs can extend the same document.
 */
@Entity(tableName = "study_workspace_state")
data class StudyWorkspaceEntity(
    @PrimaryKey val id: Int = 1,
    val stateJson: String,
    val updatedAt: Long
)
