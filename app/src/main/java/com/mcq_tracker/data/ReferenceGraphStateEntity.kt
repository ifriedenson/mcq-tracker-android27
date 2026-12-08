package com.mcq_tracker.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/** The one Reference graph, stored as the plugin's global graph settings rather than per note. */
@Entity(tableName = "reference_graph_state")
data class ReferenceGraphStateEntity(
    @PrimaryKey val id: Int = 1,
    val stateJson: String = "",
    val updatedAt: Long = 0L,
)
