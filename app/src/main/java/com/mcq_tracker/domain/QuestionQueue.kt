package com.mcq_tracker.domain

import com.mcq_tracker.data.QuestionEntity

/** How a practice session chooses its questions. */
enum class SessionMode {
    DUE,
    MIXED,
    NEW,
    WEAK,
    FLAGGED,
    CRAM
}

/**
 * Port of the plugin's selection rules (`src/filters.js`, `src/due-queue.js`).
 *
 * A question is due only once it has been attempted and its next review is
 * today or earlier; never-attempted questions are "new", never due. A known or
 * buried status that has expired becomes active again.
 */
object QuestionQueue {
    fun effectiveStatus(question: QuestionEntity, today: String): String {
        val status = question.studyStatus.trim().lowercase()
        return when (status) {
            "excluded", "suspended" -> status
            "buried" -> if (!question.buriedUntil.isNullOrBlank() && question.buriedUntil > today) "buried" else "active"
            "known" -> if (!question.knownUntil.isNullOrBlank() && question.knownUntil > today) "known" else "active"
            else -> "active"
        }
    }

    fun isStudyable(question: QuestionEntity, today: String): Boolean =
        effectiveStatus(question, today) == "active"

    fun isDue(question: QuestionEntity, today: String): Boolean {
        if (!isStudyable(question, today)) return false
        if (question.attempts <= 0) return false
        val next = question.nextReview?.take(10) ?: return false
        return next.isNotEmpty() && next <= today
    }

    fun isNew(question: QuestionEntity): Boolean = question.attempts == 0

    /** The plugin's review weighting: due 5, unseen 4, missed 3, flagged ×2. */
    fun weight(question: QuestionEntity, today: String): Int {
        var weight = when {
            isDue(question, today) -> 5
            question.attempts == 0 -> 4
            question.result == "incorrect" -> 3
            else -> 1
        }
        if (question.flagged) weight *= 2
        return weight
    }

    fun accuracy(question: QuestionEntity): Double? =
        if (question.attempts <= 0) null
        else minOf(question.correctCount, question.attempts).toDouble() / question.attempts

    /**
     * Builds one session. `dailyCap` is the plugin's due-queue cap
     * (`src/due-queue.js:91-93`, 0 = no cap): due overflow stays due but is
     * held for another day instead of entering the session.
     */
    fun build(
        questions: List<QuestionEntity>,
        mode: SessionMode,
        today: String,
        limit: Int,
        skill: String? = null,
        dailyCap: Int = 0
    ): List<QuestionEntity> {
        val cap = dailyCap.coerceAtLeast(0)
        val pool = questions.filter { isStudyable(it, today) }
        val ordered = when (mode) {
            SessionMode.DUE -> pool.filter { isDue(it, today) }
                .sortedWith(compareBy<QuestionEntity> { it.nextReview ?: "" }.thenBy { it.id })
                .let { if (cap > 0) it.take(cap) else it }
            SessionMode.NEW -> pool.filter { isNew(it) }.sortedBy { it.id }
            SessionMode.FLAGGED -> pool.filter { it.flagged }.sortedBy { it.id }
            SessionMode.WEAK -> {
                val target = skill ?: Stats.weakest(pool)?.skill ?: return emptyList()
                pool.filter { (it.skill.ifBlank { "Unspecified" }) == target }
                    .sortedWith(compareByDescending<QuestionEntity> { weight(it, today) }.thenBy { it.id })
            }
            SessionMode.MIXED -> {
                val due = pool.filter { isDue(it, today) }
                    .sortedWith(compareBy<QuestionEntity> { it.nextReview ?: "" }.thenBy { it.id })
                    .let { if (cap > 0) it.take(cap) else it }
                // Due overflow is held, never slipped back in as a "new" item.
                val rest = pool.filter { !isDue(it, today) }
                    .sortedWith(
                        compareByDescending<QuestionEntity> { weight(it, today) }
                            .thenBy { it.nextReview ?: "9999-12-31" }
                            .thenBy { it.attempts }
                            .thenBy { it.id }
                    )
                due + rest
            }
            SessionMode.CRAM -> pool.sortedWith(
                compareBy<QuestionEntity> { accuracy(it) ?: 0.5 }
                    .thenByDescending { weight(it, today) }
                    .thenBy { it.id }
            )
        }
        return ordered.distinctBy { it.id }.take(maxOf(0, limit))
    }

    fun dueCount(questions: List<QuestionEntity>, today: String): Int =
        questions.count { isDue(it, today) }

    fun newCount(questions: List<QuestionEntity>, today: String): Int =
        questions.count { isStudyable(it, today) && isNew(it) }

    /**
     * The plugin's readiness formula:
     * 100 × (0.5 × accuracy + 0.32 × coverage + 0.18 × (1 − backlog)) − urgency.
     */
    fun readiness(questions: List<QuestionEntity>, due: Int, daysLeft: Int?): Int {
        val total = questions.size
        if (total == 0) return 0
        val seen = questions.count { it.isAttempted }
        val attempts = questions.sumOf { it.attempts }
        val correct = questions.sumOf { minOf(it.correctCount, it.attempts) }
        val accuracy = if (attempts == 0) 0.0 else correct.toDouble() / attempts
        val coverage = seen.toDouble() / total
        val backlog = due.toDouble() / maxOf(1, total)
        val urgency = if (daysLeft != null && daysLeft <= 2) 0.04 else 0.0
        val score = 100.0 * (0.5 * accuracy + 0.32 * coverage + 0.18 * (1.0 - backlog)) - urgency * 100.0
        return score.coerceIn(0.0, 100.0).toInt()
    }
}
