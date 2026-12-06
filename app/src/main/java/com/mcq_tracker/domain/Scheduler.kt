package com.mcq_tracker.domain

import com.mcq_tracker.data.QuestionEntity
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * Port of the interval half of `applyAttempt` (`src/notes.js`).
 *
 * Ladder (default 1, 3, 7, 21, 60):
 *  - correct with confidence 2 or 3: new streak = old + 1, interval = ladder[new streak - 1]
 *  - correct rated Guessing (confidence 1): 2 days, streak unchanged
 *  - miss: 1 day, streak reset
 *
 * Cards' explicit Again/Hard/Good/Easy ratings, FSRS, SM-2, leech handling,
 * same-day reviews, exam caps and adaptive frequency are not ported yet; they
 * are listed as open gaps in docs/parity-gaps.md.
 */
object Scheduler {
    val DEFAULT_INTERVALS = listOf(1, 3, 7, 21, 60)
    private val STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss")

    data class Outcome(val correct: Boolean, val streak: Int, val nextInDays: Int)

    fun days(previousStreak: Int, correct: Boolean, confidence: Int, intervals: List<Int> = DEFAULT_INTERVALS): Outcome {
        val ladder = if (intervals.isEmpty()) DEFAULT_INTERVALS else intervals
        if (!correct) return Outcome(false, 0, 1)
        if (confidence <= 1) return Outcome(true, previousStreak, 2)
        val streak = previousStreak + 1
        val index = (maxOf(streak, 1) - 1).coerceAtMost(ladder.size - 1)
        return Outcome(true, streak, ladder[index])
    }

    /**
     * Port of `applySkip` (`src/notes.js:451-466`): a deliberate "don't know"
     * is not a wrong answer. Counters and streak are untouched, a skipped row
     * is logged, the skip counter grows, and the review is pulled forward to
     * tomorrow when it was later than that.
     */
    fun skip(question: QuestionEntity, now: LocalDateTime): QuestionEntity {
        val stamp = now.format(STAMP)
        val today = now.toLocalDate().toString()
        val tomorrow = now.toLocalDate().plusDays(1).toString()
        val current = question.nextReview?.take(10).orEmpty()
        val next = if (current.isEmpty() || current > tomorrow) tomorrow else current
        return question.copy(
            skipCount = question.skipCount + 1,
            lastSkipped = today,
            nextReview = next,
            historyJson = History.append(question.historyJson, History.buildSkipRow(stamp)),
            updatedAt = System.currentTimeMillis()
        )
    }

    /**
     * Applies one graded attempt to a question and returns the updated row:
     * counters, streak, next review, interval, time and the history row.
     */
    fun apply(
        question: QuestionEntity,
        correct: Boolean,
        confidence: Int,
        seconds: Int,
        chosen: String,
        now: LocalDateTime,
        intervals: List<Int> = DEFAULT_INTERVALS
    ): QuestionEntity {
        val outcome = days(question.streak, correct, confidence, intervals)
        val stamp = now.format(STAMP)
        val today = now.toLocalDate().toString()
        val nextReview = LocalDate.parse(today).plusDays(outcome.nextInDays.toLong()).toString()
        val row = History.buildRow(stamp, correct, seconds, chosen, confidence)
        return question.copy(
            attempts = question.attempts + 1,
            correctCount = question.correctCount + if (correct) 1 else 0,
            streak = outcome.streak,
            nextReview = nextReview,
            intervalDays = outcome.nextInDays,
            timeSpentTotal = question.timeSpentTotal + maxOf(0, seconds),
            lastAnswer = chosen,
            lastConfidence = confidence,
            lastErrorType = "",
            dateAttempted = today,
            result = if (correct) "correct" else "incorrect",
            historyJson = History.append(question.historyJson, row),
            firstAttempted = question.firstAttempted ?: stamp,
            needsFixing = question.needsFixing || !correct,
            updatedAt = System.currentTimeMillis()
        )
    }
}
