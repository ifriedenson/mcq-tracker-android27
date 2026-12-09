package com.mcq_tracker.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.mcq_tracker.domain.Choice
import com.mcq_tracker.domain.Codec
import com.mcq_tracker.domain.NumericSpec

/**
 * Obsidian parity: one row per question .md note.
 *
 * Read properties: course, test, section, domain, skill, unit, difficulty,
 * question_type, choices, answer, accepted_answers, tolerance, units,
 * stimulus_id.
 * Written by practice: result, attempts, correct_count, streak, next_review,
 * interval, time_spent_total, history, flagged, study_status.
 * Sync-ready: updated_at + origin fields reserved for later sync.
 */
@Entity(tableName = "questions")
data class QuestionEntity(
    @PrimaryKey val id: String, // filename stem, unique per note
    val officialId: String = "", // the PDF's own question id, when it has one
    val course: String = "",
    val test: String = "",
    val section: String = "",
    val domain: String = "",
    val skill: String = "",
    val unit: String = "",
    val topic: String = "", // adaptive mastery facet
    val subtopic: String = "", // adaptive mastery facet
    val exam: String = "", // adaptive mastery facet
    val tagsJson: String = "", // packed tag list, an adaptive mastery facet
    val difficulty: String = "",
    val questionType: String = "mcq", // mcq|multi|tf|spr|match|self
    val declaredType: String = "", // the note's question_type before inference
    val stimulusId: String? = null,
    val stimulus: String = "",
    val stem: String = "",
    val hint: String = "",
    val choicesJson: String = "", // packed (letter, text) records
    val pairsJson: String = "", // packed (left, right) records
    val answer: String = "", // normalized key: B, A, C, True, 3/4, left→right list
    val acceptedAnswers: String = "", // pipe-separated extra accepted answers
    val tolerance: Double? = null,
    val toleranceType: String = "",
    val units: String = "",
    val targetSeconds: Int = 0, // the note's target_seconds, 0 when unset
    val sigFigs: Int? = null,
    val sigFigsMode: String = "",
    val explanation: String = "",
    val notes: String = "",
    val attempts: Int = 0,
    val correctCount: Int = 0,
    val streak: Int = 0,
    val nextReview: String? = null, // ISO date YYYY-MM-DD
    val intervalDays: Int = 0,
    val timeSpentTotal: Int = 0,
    val lastAnswer: String = "",
    val lastConfidence: Int? = null,
    val lastErrorType: String = "",
    val skipCount: Int = 0,
    val lastSkipped: String? = null,
    val dateAttempted: String? = null, // the note's date attempted, for the error log
    val result: String = "", // correct|incorrect
    val flagged: Boolean = false,
    val needsFixing: Boolean = false,
    val studyStatus: String = "active", // active|known|buried|suspended|excluded
    val knownDays: Int = 0,
    val knownUntil: String? = null,
    val excludedOn: String? = null,
    val excludedReason: String = "",
    val suspendedOn: String? = null,
    val buriedUntil: String? = null,
    val historyJson: String = "", // one pipe row per attempt, newline separated
    val firstAttempted: String? = null,
    val path: String = "", // the note's path at import time, for export
    val sourceUri: String = "", // the picked document URI kept at import, for write-back
    val noteBody: String = "", // the imported note text, indexed by the knowledge record
    val sourcePath: String = "", // source_note/source_pdf/... grouped by the Concepts tab
    val sourceNote: String = "", // the note's source_note, an adaptive mastery facet
    val sourceLabel: String = "", // provenance label used by the results CSV
    val sourceLink: String = "", // explicit source_link or the generated Obsidian link
    val updatedAt: Long = 0L, // sync-ready clock
    val origin: String = "local" // local|import|sample
) {
    val choices: List<Choice>
        get() = Codec.unpack(choicesJson).mapNotNull { row ->
            if (row.size >= 2 && row[0].isNotBlank()) Choice(row[0], row[1]) else null
        }

    val pairs: List<Pair<String, String>>
        get() = Codec.unpack(pairsJson).mapNotNull { row ->
            if (row.size >= 2) row[0] to row[1] else null
        }

    val tags: List<String>
        get() = Codec.unpack(tagsJson).mapNotNull { row ->
            row.firstOrNull()?.takeIf { it.isNotBlank() }
        }

    val isAttempted: Boolean get() = attempts > 0

    fun numericSpec(): NumericSpec = NumericSpec(
        answer = answer,
        acceptedAnswers = acceptedAnswers,
        acceptedVariants = "",
        defaultUnit = units,
        tolerance = tolerance,
        toleranceType = toleranceType,
        sigFigs = sigFigs,
        sigFigsMode = sigFigsMode
    )
}
