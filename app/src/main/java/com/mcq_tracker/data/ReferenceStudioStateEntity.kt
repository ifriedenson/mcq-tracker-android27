package com.mcq_tracker.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/** One JSON row per Reference workspace: geometry, 3D and vector field. */
@Entity(tableName = "reference_studio_state")
data class ReferenceStudioStateEntity(
    @PrimaryKey val id: Int,
    val stateJson: String = "",
    val updatedAt: Long = 0L,
)
