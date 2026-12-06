package com.mcq_tracker.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * A saved filter preset (`plugin.js:12946-12968`): a name, the OR'd filter
 * sets and the pick mode. The sets are encoded by `Filters.encodeSets`.
 */
@Entity(tableName = "filter_presets")
data class FilterPresetEntity(
    @PrimaryKey val id: String,
    val name: String,
    val sets: String,
    val mode: String,
    val createdAt: Long
)
