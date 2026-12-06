package com.mcq_tracker.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/** A saved timed-test recipe (`exam-view.js` setup: sections, range, mode). */
@Entity(tableName = "test_blueprints")
data class TestBlueprintEntity(
    @PrimaryKey val name: String,
    val sections: String,
    val fromQ: Int,
    val toQ: Int,
    val mode: String,
    val passScore: Int = 0,
    val createdAt: Long
)
