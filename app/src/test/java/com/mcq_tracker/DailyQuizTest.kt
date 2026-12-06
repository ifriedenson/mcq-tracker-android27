package com.mcq_tracker

import com.mcq_tracker.data.QuestionEntity
import com.mcq_tracker.domain.DailyQuiz
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DailyQuizTest {
    private fun q(
        id: String,
        attempts: Int = 0,
        next: String? = null,
        status: String = "active"
    ) = QuestionEntity(id = id, attempts = attempts, nextReview = next, studyStatus = status)

    private fun model(
        enabled: Boolean = true,
        count: Int = 5,
        freezeEnabled: Boolean = false,
        freezeEvery: Int = 5,
        freezes: Int = 0,
        completions: Int = 0,
        lastDate: String = "",
        ids: List<String> = emptyList(),
        streak: Int = 0,
        best: Int = 0,
        lastCompleted: String = ""
    ) = DailyQuiz.Model(
        enabled = enabled,
        count = count,
        freezeEnabled = freezeEnabled,
        freezeEvery = freezeEvery,
        freezes = freezes,
        completions = completions,
        lastDate = lastDate,
        ids = ids,
        streak = streak,
        best = best,
        lastCompleted = lastCompleted
    )

    @Test
    fun `settings clamp to the plugin ranges and default off`() {
        val defaults = DailyQuiz.normalize()
        assertFalse(defaults.enabled)
        assertEquals(5, defaults.count)
        assertEquals(5, defaults.freezeEvery)
        val clamped = DailyQuiz.normalize(count = 99, freezeEvery = 51, freezes = 9)
        assertEquals(50, clamped.count)
        assertEquals(50, clamped.freezeEvery)
        assertEquals(3, clamped.freezes)
        assertEquals(1, DailyQuiz.normalize(count = 0).count)
        assertEquals(5, DailyQuiz.normalize(freezeEvery = 1).freezeEvery)
    }

    @Test
    fun `the same day and count always pick the same questions`() {
        val questions = (1..12).map { q("q$it") }
        val first = DailyQuiz.build(questions, "2026-12-06", 5).map { it.id }
        val again = DailyQuiz.build(questions, "2026-12-06", 5).map { it.id }
        val other = DailyQuiz.build(questions, "2026-12-07", 5).map { it.id }
        assertEquals(first, again)
        assertEquals(5, first.size)
        assertTrue(first != other)
    }

    @Test
    fun `due questions come before fresh ones and then the rest`() {
        val questions = listOf(
            q("rest1", attempts = 2, next = "2026-12-20"),
            q("new1"),
            q("due1", attempts = 1, next = "2026-12-05"),
            q("due2", attempts = 3, next = "2026-12-06"),
            q("new2"),
            q("hidden", status = "suspended")
        )
        val picked = DailyQuiz.build(questions, "2026-12-06", 4)
        assertEquals(setOf("due1", "due2", "new1", "new2"), picked.map { it.id }.toSet())
        assertTrue(picked.take(2).all { it.id.startsWith("due") })
        assertFalse(picked.any { it.id == "hidden" })
    }

    @Test
    fun `today's cached set is reused until one id stops resolving`() {
        val questions = (1..8).map { q("q$it") }
        val cached = model(count = 3, lastDate = "2026-12-06", ids = listOf("q1", "q2", "q3"))
        val picked = DailyQuiz.pick(questions, cached, "2026-12-06")
        assertEquals(listOf("q1", "q2", "q3"), picked.ids)
        assertEquals(cached, picked.state)

        val missing = DailyQuiz.pick(questions.drop(1), cached, "2026-12-06")
        assertEquals("2026-12-06", missing.state.lastDate)
        assertEquals(3, missing.ids.size)
        assertFalse(missing.ids.contains("q1"))

        val hidden = questions.map { if (it.id == "q2") it.copy(studyStatus = "known", knownUntil = "2026-12-20") else it }
        val regenerated = DailyQuiz.pick(hidden, cached, "2026-12-06")
        assertFalse(regenerated.ids.contains("q2"))
    }

    @Test
    fun `streak holds today and yesterday but resets after a real gap`() {
        assertEquals(0, DailyQuiz.streak(model(), "2026-12-06"))
        assertEquals(4, DailyQuiz.streak(model(streak = 4, lastCompleted = "2026-12-06"), "2026-12-06"))
        assertEquals(4, DailyQuiz.streak(model(streak = 4, lastCompleted = "2026-12-05"), "2026-12-06"))
        assertEquals(0, DailyQuiz.streak(model(streak = 4, lastCompleted = "2026-12-04"), "2026-12-06"))
    }

    @Test
    fun `a freeze ledger protects a gap when it can cover every missed day`() {
        val protectedModel = model(streak = 4, best = 6, lastCompleted = "2026-12-03", freezeEnabled = true, freezes = 2)
        assertEquals(4, DailyQuiz.streak(protectedModel, "2026-12-06"))
        val status = DailyQuiz.freezeStatus(protectedModel, "2026-12-06")
        assertEquals(2, status.missedDays)
        assertTrue(status.canProtect)
        assertEquals(5, status.nextEarnIn)

        val tooFew = protectedModel.copy(freezes = 1)
        assertEquals(0, DailyQuiz.streak(tooFew, "2026-12-06"))
        assertFalse(DailyQuiz.freezeStatus(tooFew, "2026-12-06").canProtect)
    }

    @Test
    fun `completing twice in one day counts once`() {
        val done = model(streak = 2, lastCompleted = "2026-12-06")
        assertEquals(done, DailyQuiz.complete(done, "2026-12-06"))
    }

    @Test
    fun `consecutive completion extends the streak and a gap starts at one`() {
        val next = DailyQuiz.complete(model(streak = 2, best = 2, lastCompleted = "2026-12-05"), "2026-12-06")
        assertEquals(3, next.streak)
        assertEquals(3, next.best)
        assertEquals(1, next.completions)
        assertEquals("2026-12-06", next.lastCompleted)

        val afterGap = DailyQuiz.complete(model(streak = 7, best = 7, lastCompleted = "2026-12-01"), "2026-12-06")
        assertEquals(1, afterGap.streak)
        assertEquals(7, afterGap.best)
    }

    @Test
    fun `a completion spends the freezes it needs and earns one every N`() {
        val spent = DailyQuiz.complete(
            model(streak = 3, best = 3, lastCompleted = "2026-12-03", freezeEnabled = true, freezes = 2),
            "2026-12-06"
        )
        assertEquals(4, spent.streak)
        assertEquals(0, spent.freezes)

        val earned = DailyQuiz.complete(
            model(freezeEnabled = true, freezeEvery = 5, completions = 4, freezes = 1, lastCompleted = "2026-12-05"),
            "2026-12-06"
        )
        assertEquals(5, earned.completions)
        assertEquals(2, earned.freezes)

        val capped = DailyQuiz.complete(
            model(freezeEnabled = true, completions = 4, freezes = 3, lastCompleted = "2026-12-05"),
            "2026-12-06"
        )
        assertEquals(3, capped.freezes)
    }

    @Test
    fun `missed days are the calendar days strictly between the last completion and today`() {
        assertEquals(listOf("2026-12-02", "2026-12-03"), DailyQuiz.missedDays("2026-12-01", "2026-12-04"))
        assertEquals(emptyList<String>(), DailyQuiz.missedDays("2026-12-03", "2026-12-04"))
        assertEquals(emptyList<String>(), DailyQuiz.missedDays("", "2026-12-04"))
    }
}
