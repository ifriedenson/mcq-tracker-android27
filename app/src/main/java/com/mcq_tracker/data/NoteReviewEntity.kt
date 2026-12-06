package com.mcq_tracker.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * A whole note in the plugin's note-review queue (`note-review.js`): notes
 * marked `note_review: true` with no question or card identity. The schedule
 * fields mirror a question note's so the same ladder and history rules apply.
 */
@Entity(tableName = "note_reviews", indices = [Index("due")])
data class NoteReviewEntity(
    @PrimaryKey val path: String,
    val title: String,
    val set: String = "Marked notes",
    val priority: String = "normal",
    val due: String? = null,
    val attempts: Int = 0,
    val correctCount: Int = 0,
    val streak: Int = 0,
    val intervalDays: Int = 0,
    val timeSpentTotal: Int = 0,
    val lastConfidence: Int = 0,
    val historyJson: String = "",
    val studyStatus: String = "active",
    val knownUntil: String? = null,
    val buriedUntil: String? = null,
    val excluded: Boolean = false,
    val minutes: Double = 2.0,
    val updatedAt: Long = 0L
)
