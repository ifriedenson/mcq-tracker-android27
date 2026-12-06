package com.mcq_tracker.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/** The release version this install has already read about. */
@Entity(tableName = "whats_new_state")
data class WhatsNewStateEntity(
    @PrimaryKey val id: Int = 1,
    val seenVersion: String = "",
    val seenAt: String = ""
)
