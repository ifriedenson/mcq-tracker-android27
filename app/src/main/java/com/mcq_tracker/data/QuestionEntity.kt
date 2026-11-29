package com.mcq_tracker.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Obsidian parity: one row per question .md note.
 * Read props: course, test, section, domain, skill, unit, difficulty,
 *   question_type, choices, answer, tolerance, stimulus_id.
 * Written by practice: result, attempts, correct_count, streak,
 *   next_review, history (JSON), flagged, study_status.
 * Sync-ready: updated_at + origin fields reserved for later sync.
 */
@Entity(tableName = "questions")
data class QuestionEntity(
    @PrimaryKey val id: String, // official ID or filename stem
    val course: String = "",
    val skill: String = "",
    val domain: String = "",
    val difficulty: String = "",
    val questionType: String = "mcq", // mcq|spr|true_false|select_all|fill_in|matching
    val stimulusId: String? = null,
    val stimulus: String = "",
    val stem: String = "",
    val choicesJson: String = "[]", // ["A · ...", ...]
    val answer: String = "", // e.g. "B"
    val explanation: String = "",
    val attempts: Int = 0,
    val correctCount: Int = 0,
    val streak: Int = 0,
    val nextReview: String? = null, // ISO date YYYY-MM-DD
    val lastConfidence: Int? = null,
    val flagged: Boolean = false,
    val studyStatus: String = "active", // active|known|buried|suspended|excluded
    val historyJson: String = "[]",
    val updatedAt: Long = 0L, // sync-ready clock
    val origin: String = "local" // local|import|sample
)
