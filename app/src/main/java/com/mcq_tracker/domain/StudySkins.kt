package com.mcq_tracker.domain

import com.mcq_tracker.data.QuestionEntity

/**
 * The five review skins from `review-session.js` and `study-skin.js`: flip,
 * choice, Learn, Test and Match, over one set of items. The set is usually the
 * queue the practice screen already holds, so a skin never needs the vault.
 *
 * Everything here is pure: the order comes from a seed, so a test can assert it
 * and the same set looks the same on a retry.
 */
object StudySkins {
    /** The plugin's five skins, in its order. */
    val SKINS = listOf("flip", "choice", "learn", "test", "match")

    /** The most pairs one Match board shows before it needs a second board. */
    const val MATCH_PAIRS = 6

    /** The most items a skin puts in front of the reader at once. */
    const val QUEUE_LIMIT = 20

    data class Item(
        val id: String,
        val front: String,
        val back: String,
        /** The question's own choices, empty when it has none. */
        val choices: List<String> = emptyList()
    )

    /** The plugin's four grades; the Learn skin uses the same ladder as the scheduler. */
    val GRADES: List<String> get() = CardScheduler.GRADES

    /**
     * One item per question: the stem faces the reader, the answer is the back,
     * and a letter answer becomes the choice text so the back reads as content.
     */
    fun fromQuestions(questions: List<QuestionEntity>): List<Item> = questions.mapNotNull { question ->
        val front = question.stem.trim()
        if (front.isEmpty()) return@mapNotNull null
        val choices = question.choices.map { it.text.trim() }
        val answer = question.answer.trim()
        val byLetter = question.choices.firstOrNull { it.letter.equals(answer, true) }?.text?.trim()
        val back = when {
            !byLetter.isNullOrBlank() -> byLetter
            answer.isNotBlank() -> answer
            question.explanation.isNotBlank() -> question.explanation.trim()
            else -> ""
        }
        if (back.isEmpty()) return@mapNotNull null
        Item(id = question.id, front = front, back = back, choices = choices)
    }

    /** Deterministic order for a seed: the same set and seed always look the same. */
    fun queue(items: List<Item>, seed: String, limit: Int = QUEUE_LIMIT): List<Item> =
        items.sortedBy { item -> "$seed:${item.id}".hashCode() }.take(limit.coerceAtLeast(1))

    // ---- Flip --------------------------------------------------------------

    data class Flip(val index: Int = 0, val revealed: Boolean = false) {
        fun done(size: Int): Boolean = index >= size
    }

    fun reveal(flip: Flip): Flip = flip.copy(revealed = true)

    /** Moves on and hides the next back again. Null when the set is finished. */
    fun nextFlip(flip: Flip, size: Int): Flip? =
        if (flip.index + 1 >= size) null else Flip(index = flip.index + 1, revealed = false)

    // ---- Choice and Test ---------------------------------------------------

    /**
     * Four options: the right back plus up to three other backs, in a seeded
     * order with no duplicate. A set with fewer than four distinct backs gives
     * fewer options rather than a fake one.
     */
    fun options(item: Item, all: List<Item>, seed: String, size: Int = 4): List<String> {
        val others = all.map { it.back }.filter { it.isNotBlank() && it != item.back }.distinct()
        val distractors = others.sortedBy { back -> "$seed:$back".hashCode() }.take((size - 1).coerceAtLeast(0))
        return (listOf(item.back) + distractors).sortedBy { option -> "$seed:option:$option".hashCode() }
    }

    fun isRight(item: Item, picked: String): Boolean = picked == item.back

    // ---- Learn -------------------------------------------------------------

    /**
     * The Learn skin's queue: a correct grade removes the item, `again` puts it
     * back at the end. Returns the next size of the working set.
     */
    fun learnRemaining(size: Int, grade: String): Int =
        if (grade == "again") size else (size - 1).coerceAtLeast(0)

    // ---- Match -------------------------------------------------------------

    data class Match(
        val pairs: List<Item>,
        val backs: List<String>,
        val matched: Set<String> = emptySet(),
        val picked: String? = null,
        val misses: Int = 0,
        val matches: Int = 0
    ) {
        val done: Boolean get() = pairs.isNotEmpty() && matched.size == pairs.size
    }

    /** A board of at most [MATCH_PAIRS] items; the right column is seeded, not in step with the left. */
    fun startMatch(items: List<Item>, seed: String, pairs: Int = MATCH_PAIRS): Match {
        val board = items.take(pairs.coerceAtLeast(1))
        return Match(
            pairs = board,
            backs = board.map { it.back }.sortedBy { back -> "$seed:back:$back".hashCode() }
        )
    }

    /** Tapping a left card selects it; tapping the same card again clears the pick. */
    fun pickLeft(match: Match, id: String): Match =
        match.copy(picked = if (match.picked == id) null else id)

    /**
     * Tapping a right card scores the pair when a left card is picked: a right
     * pair clears both sides, a wrong pair counts one miss and clears the pick.
     */
    fun pickRight(match: Match, back: String): Match {
        val id = match.picked ?: return match
        val item = match.pairs.firstOrNull { it.id == id } ?: return match.copy(picked = null)
        return if (item.back == back) {
            match.copy(
                matched = match.matched + id,
                picked = null,
                matches = match.matches + 1
            )
        } else {
            match.copy(picked = null, misses = match.misses + 1)
        }
    }
}
