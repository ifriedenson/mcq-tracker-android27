package com.mcq_tracker.domain

import com.mcq_tracker.data.QuestionEntity

/**
 * The plugin's eight pick modes (`src/constants.js:45-54`) plus the app's
 * `WEAK` shortcut, which is not a plugin mode and is only used by the
 * weakest-skill links. `MIXED` and `NEW` were the app's old names; [parse]
 * keeps them readable in saved presets and sessions.
 */
enum class SessionMode(val label: String) {
    SMART("Smart mix (weighted)"),
    ADAPTIVE("Adaptive mastery"),
    DUE("Due for review"),
    UNSEEN("Never attempted"),
    MISSED("Missed last time"),
    CRAM("Cram: most-missed first"),
    FLAGGED("Flagged"),
    RANDOM("Pure random"),
    WEAK("Weakest skill");

    companion object {
        /** The plugin's picker menu, in its exact order. */
        val PICKER_MODES: List<SessionMode> = listOf(
            SMART, ADAPTIVE, DUE, UNSEEN, MISSED, CRAM, FLAGGED, RANDOM
        )

        fun parse(raw: String?): SessionMode? = when (raw?.trim()?.uppercase()) {
            null, "" -> null
            "MIXED" -> SMART
            "NEW" -> UNSEEN
            else -> entries.firstOrNull { it.name == raw.trim().uppercase() }
        }

        fun parseOr(raw: String?, fallback: SessionMode = SMART): SessionMode =
            parse(raw) ?: fallback
    }
}

/**
 * Port of the plugin's selection rules (`src/filters.js:32-42`,
 * `src/filters.js:219-275`, `src/quick-practice.js:buildQuickQueue`).
 *
 * A question is due only once it has been attempted and its next review is
 * today or earlier; never-attempted questions are "unseen", never due. A known
 * or buried status that has expired becomes active again.
 *
 * `build` repeats the plugin's single pick over the remaining pool, so `SMART`
 * is weighted random rather than a fixed due/new/missed ordering, and `RANDOM`
 * gives every eligible question the same chance. The daily cap is the app's
 * due-queue rule: when set, due overflow stays out of the due and smart pools,
 * while non-due questions are unaffected.
 */
object QuestionQueue {
    fun effectiveStatus(question: QuestionEntity, today: String): String =
        StudyStatus.effective(question, today)

    fun isStudyable(question: QuestionEntity, today: String): Boolean =
        effectiveStatus(question, today) == "active"

    fun isDue(question: QuestionEntity, today: String): Boolean {
        if (!isStudyable(question, today)) return false
        if (question.attempts <= 0) return false
        val next = question.nextReview?.take(10) ?: return false
        return next.isNotEmpty() && next <= today
    }

    fun isNew(question: QuestionEntity): Boolean = question.attempts == 0

    /** `MODE_PRED`: only due, unseen, missed and flagged narrow the pool. */
    fun matchesMode(question: QuestionEntity, mode: SessionMode, today: String): Boolean = when (mode) {
        SessionMode.DUE -> isDue(question, today)
        SessionMode.UNSEEN -> question.attempts == 0
        SessionMode.MISSED -> question.result == "incorrect"
        SessionMode.FLAGGED -> question.flagged
        else -> true
    }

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

    /** Nearby difficulty is preferred: exact target 5, one step away 2, else 1. */
    fun adaptiveWeight(question: QuestionEntity, targetRank: Int): Int {
        val rank = when (question.difficulty.trim().lowercase()) {
            "easy" -> 0
            "medium" -> 1
            "hard" -> 2
            else -> return 1
        }
        return when (kotlin.math.abs(rank - targetRank)) {
            0 -> 5
            1 -> 2
            else -> 1
        }
    }

    /** The plugin's adaptive difficulty target: medium until the history says otherwise. */
    fun adaptiveTargetRank(items: List<QuestionEntity>): Int {
        val attempted = items.filter { it.attempts > 0 }
        if (attempted.isEmpty()) return 1
        val accuracy = attempted.sumOf { question ->
            question.attempts.toDouble().let { attempts ->
                if (attempts == 0.0) 0.0 else question.correctCount / attempts
            }
        } / attempted.size
        val streak = attempted.sumOf { it.streak }.toDouble() / attempted.size
        if (accuracy >= 0.85 && streak >= 2.0) return 2
        if (accuracy < 0.65) return 0
        return 1
    }

    /**
     * One pick, exactly as `pickQuestion` does it: narrow by mode, drop
     * non-studyable questions, avoid the most recent paths when possible,
     * return the planner's first cram item, weight smart/adaptive picks, and
     * delegate adaptive mode to [MasteryPicker].
     */
    fun pickQuestion(
        pool: List<QuestionEntity>,
        mode: SessionMode,
        today: String,
        recent: List<String> = emptyList(),
        rnd: () -> Double = { Math.random() },
        all: List<QuestionEntity>? = null
    ): QuestionEntity? {
        var items = pool.filter { matchesMode(it, mode, today) }
        items = items.filter { isStudyable(it, today) }
        if (items.isEmpty()) return null
        if (mode == SessionMode.ADAPTIVE) {
            return MasteryPicker.pick(items, all ?: items, today, recent, rnd)?.question
        }
        val tiers = listOf(recent, recent.takeLast(1), emptyList())
        for (exclude in tiers) {
            val alternative = items.filter { question ->
                question.path.isEmpty() || question.path !in exclude
            }
            if (alternative.isNotEmpty()) {
                items = alternative
                break
            }
        }
        if (mode == SessionMode.CRAM) return items[0] // the planner already put the most-missed item first
        val targetRank = if (mode == SessionMode.ADAPTIVE) adaptiveTargetRank(items) else 0
        val weights = items.map { question ->
            when (mode) {
                SessionMode.SMART -> weight(question, today)
                SessionMode.ADAPTIVE -> adaptiveWeight(question, targetRank)
                else -> 1
            }
        }
        var mark = rnd() * weights.sum()
        for (i in items.indices) {
            mark -= weights[i]
            if (mark <= 0) return items[i]
        }
        return items.last()
    }

    fun accuracy(question: QuestionEntity): Double? =
        if (question.attempts <= 0) null
        else minOf(question.correctCount, question.attempts).toDouble() / question.attempts

    /**
     * Builds one planned session by repeating [pickQuestion] over the shrinking
     * pool, as `buildQuickQueue` does. `limit` is the requested session length;
     * `dailyCap` is the app's due-queue cap (`0` = no cap).
     */
    fun build(
        questions: List<QuestionEntity>,
        mode: SessionMode,
        today: String,
        limit: Int,
        skill: String? = null,
        dailyCap: Int = 0,
        random: () -> Double = { Math.random() }
    ): List<QuestionEntity> {
        val wanted = maxOf(0, limit)
        if (wanted == 0) return emptyList()
        val cap = dailyCap.coerceAtLeast(0)
        val studyable = questions.filter { isStudyable(it, today) }
        if (mode == SessionMode.WEAK) {
            val target = skill ?: Stats.weakest(studyable)?.skill ?: return emptyList()
            return studyable
                .filter { (it.skill.ifBlank { "Unspecified" }) == target }
                .sortedWith(
                    compareByDescending<QuestionEntity> { weight(it, today) }
                        .thenBy { it.id }
                )
                .take(wanted)
        }
        var pool = studyable
        if (cap > 0 && (mode == SessionMode.DUE || mode == SessionMode.SMART)) {
            val due = pool.filter { isDue(it, today) }
                .sortedWith(compareBy<QuestionEntity> { it.nextReview ?: "" }.thenBy { it.id })
            val kept = due.take(cap).map { it.id }.toSet()
            pool = pool.filter { !isDue(it, today) || it.id in kept }
        }
        val rest = pool.toMutableList()
        val out = ArrayList<QuestionEntity>()
        while (out.size < wanted && rest.isNotEmpty()) {
            val pick = pickQuestion(rest, mode, today, emptyList(), random, null) ?: break
            out.add(pick)
            rest.remove(pick)
        }
        return out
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
