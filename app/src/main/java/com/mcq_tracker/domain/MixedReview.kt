package com.mcq_tracker.domain

import com.mcq_tracker.data.QuestionEntity
import com.mcq_tracker.domain.TodayDashboard.DueItem
import com.mcq_tracker.domain.TodayDashboard.ItemType
import java.time.LocalDateTime

/**
 * The interleaved mixed-review session, ported from `src/mixed-review.js`.
 *
 * The queue is the unified due queue (`buildDueQueue`, already ported as
 * [TodayDashboard.dueQueue]) split into due work and new work, each group woven
 * so consecutive items alternate between questions, cards and vocabulary. The
 * session only *drives* the existing schedulers: a question rating is an
 * ordinary [Scheduler.apply] attempt and a card rating goes through
 * [CardScheduler.review]. Nothing here changes grading or scheduling.
 */
object MixedReview {
    const val LIMIT = 20
    const val TITLE = "Mixed review"
    const val EMPTY_TITLE = "Nothing due across modules"
    const val EMPTY_BODY =
        "Turn on both MCQ Tracker and Flashcards, and add or review some questions and flashcards. " +
            "Due work from both modules will be woven into one session."
    const val REVEAL_HINT = "Recall the answer first, then reveal it and rate how well you did."
    const val RATING_HINT = "Again means not recalled; Hard, Good and Easy mark it recalled and schedule it."
    const val SAVE_HINT = "Ratings save to the note and the shared scheduler immediately."
    const val COMPLETE = "Mixed review complete"
    const val REVIEW_AGAIN = "Review again"
    const val NO_ANSWER = "This note has no answer text to show."
    const val CARD_DIAGRAM = "Open this card in Flashcards to see the diagram mask."
    const val SAVED_OFFLINE = "Saved offline. This result will be written when the vault is available."

    /** `MIXED_GRADES`: the four ratings and the attempt they write. */
    data class Grade(
        val key: String,
        val label: String,
        val hotkey: String,
        val correct: Boolean,
        val confidence: Int,
        val rating: Int
    )

    val GRADES = listOf(
        Grade("again", "Again", "1", correct = false, confidence = 0, rating = 1),
        Grade("hard", "Hard", "2", correct = true, confidence = 1, rating = 2),
        Grade("good", "Good", "3", correct = true, confidence = 2, rating = 3),
        Grade("easy", "Easy", "4", correct = true, confidence = 3, rating = 4)
    )

    /** An unknown grade coerces to Good, as `gradeKey` does. */
    fun gradeOf(value: String): Grade =
        GRADES.firstOrNull { it.key == value.trim().lowercase() } ?: GRADES.first { it.key == "good" }

    data class Queue(
        val items: List<DueItem>,
        val counts: TodayDashboard.DueCounts,
        val deferred: Int
    ) {
        val empty: Boolean get() = items.isEmpty()
    }

    fun typeLabel(item: DueItem): String = when (item.type) {
        ItemType.QUESTION -> "Question"
        ItemType.VOCAB -> "Vocabulary"
        ItemType.CARD -> "Flashcard"
    }

    /** `weave`: one item from each non-empty family, repeating until all are used. */
    fun weave(rows: List<DueItem>): List<DueItem> {
        val questions = rows.filter { it.type == ItemType.QUESTION }.toMutableList()
        val cards = rows.filter { it.type == ItemType.CARD }.toMutableList()
        val vocab = rows.filter { it.type == ItemType.VOCAB }.toMutableList()
        val out = ArrayList<DueItem>(rows.size)
        var moved = true
        while (moved) {
            moved = false
            if (questions.isNotEmpty()) { out += questions.removeAt(0); moved = true }
            if (cards.isNotEmpty()) { out += cards.removeAt(0); moved = true }
            if (vocab.isNotEmpty()) { out += vocab.removeAt(0); moved = true }
        }
        return out
    }

    /**
     * `buildMixedQueue`: due items ahead of new items, each group woven, then the
     * limit applied. `limit <= 0` keeps everything, `limit > 0` clamps to 1–100.
     */
    fun build(
        questions: List<QuestionEntity>,
        cards: List<Flashcards.Card>,
        cardsEnabled: Boolean,
        today: String,
        dailyCap: Int,
        limit: Int = LIMIT,
        now: LocalDateTime = LocalDateTime.now()
    ): Queue {
        val due = TodayDashboard.dueQueue(questions, cards, cardsEnabled, today, dailyCap, limit = 0, now = now)
        val rows = weave(due.all.filter { !it.isNew }) + weave(due.all.filter { it.isNew })
        val capped = if (limit <= 0) rows.size else limit.coerceIn(1, 100)
        return Queue(items = rows.take(capped), counts = due.shown, deferred = due.deferred)
    }

    /** The plugin only offers the session when both modules have something to show. */
    fun hasMixedWork(queue: Queue): Boolean =
        queue.items.any { it.type == ItemType.QUESTION } && queue.items.any { it.type != ItemType.QUESTION }

    fun progress(index: Int, total: Int): String = "${index + 1} / $total"

    fun summaryLine(reviewed: Int, correct: Int): String =
        "$reviewed item${if (reviewed == 1) "" else "s"} reviewed · $correct recalled."

    fun gradeLine(again: Int, hard: Int, good: Int, easy: Int): String =
        "Again $again · Hard $hard · Good $good · Easy $easy"
}
