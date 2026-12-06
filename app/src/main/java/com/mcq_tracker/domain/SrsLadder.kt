package com.mcq_tracker.domain

/**
 * Obsidian parity SRS ladder (kept as the app's small public surface).
 *
 * Delegates to [Scheduler], which carries the editable interval list. The
 * default ladder produces 1 → 3 → 7 → 21 → 60 days; a correct answer rated
 * "Guessing" (confidence 1) returns in 2 days with the streak unchanged; a miss
 * returns tomorrow with the streak reset.
 */
object SrsLadder {
    val LADDER = Scheduler.DEFAULT_INTERVALS

    data class Result(val nextInDays: Int, val newStreak: Int)

    fun next(streak: Int, correct: Boolean, confidence: Int = 3): Result {
        val outcome = Scheduler.days(streak, correct, confidence, LADDER)
        return Result(outcome.nextInDays, outcome.streak)
    }

    fun grade(picked: String, answer: String): Boolean =
        picked.trim().uppercase() == answer.trim().uppercase()
}
