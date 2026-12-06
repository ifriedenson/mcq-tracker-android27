package com.mcq_tracker.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/** The first-run guide's per-install state, mirroring the plugin's localStorage record. */
@Entity(tableName = "welcome_state")
data class WelcomeStateEntity(
    @PrimaryKey val id: Int = 1,
    val seenVersion: String = "",
    val dismissed: Boolean = false,
    val completed: String = ""
)
