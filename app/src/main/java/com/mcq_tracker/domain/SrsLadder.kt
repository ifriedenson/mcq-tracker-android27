package com.mcq_tracker.domain

/**
 * Obsidian parity SRS ladder.
 * Correct (confidence 2..5, not guessing): 1 → 3 → 7 → 21 → 60 days (editable LADDER).
 * Correct rated "Guessing" (confidence 1): returns in 2 days, streak unchanged.
 * Miss: streak reset, returns tomorrow.
 * Pure function of (streak, correct, confidence) — unit-testable without Android.
 */
object SrsLadder {
    val LADDER = listOf(1, 3, 7, 21, 60)

    data class Result(val nextInDays: Int, val newStreak: Int)

    fun next(streak: Int, correct: Boolean, confidence: Int = 3): Result {
        if (!correct) return Result(nextInDays = 1, newStreak = 0)
        if (confidence <= 1) return Result(nextInDays = 2, newStreak = streak)
        val idx = streak.coerceIn(0, LADDER.size - 1)
        return Result(nextInDays = LADDER[idx], newStreak = streak + 1)
    }

    fun grade(picked: String, answer: String): Boolean =
        picked.trim().uppercase() == answer.trim().uppercase()
}
