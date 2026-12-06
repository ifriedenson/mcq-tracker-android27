package com.mcq_tracker.domain

import com.mcq_tracker.data.QuestionEntity
import java.time.LocalDate

/**
 * Port of `src/daily-quiz.js`: a deterministic set of questions for one day,
 * plus its own streak and freeze ledger. The cache stores question ids instead
 * of vault paths, because the app has no file paths to resolve.
 */
object DailyQuiz {
    const val MAX_FREEZES = 3

    data class Model(
        val enabled: Boolean = false,
        val count: Int = 5,
        val freezeEnabled: Boolean = false,
        val freezeEvery: Int = 5,
        val freezes: Int = 0,
        val completions: Int = 0,
        val lastDate: String = "",
        val ids: List<String> = emptyList(),
        val streak: Int = 0,
        val best: Int = 0,
        val lastCompleted: String = ""
    )

    data class Status(
        val enabled: Boolean,
        val done: Boolean,
        val streak: Int,
        val best: Int,
        val freezes: Int,
        val freezeEnabled: Boolean,
        val count: Int
    )

    data class Pick(val state: Model, val ids: List<String>)

    fun normalize(
        enabled: Boolean = false,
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
    ): Model = Model(
        enabled = enabled,
        count = count.coerceIn(1, 50),
        freezeEnabled = freezeEnabled,
        freezeEvery = if (freezeEvery >= 2) freezeEvery.coerceAtMost(50) else 5,
        freezes = freezes.coerceIn(0, MAX_FREEZES),
        completions = completions.coerceAtLeast(0),
        lastDate = dayKey(lastDate),
        ids = ids.filter { it.isNotBlank() },
        streak = streak.coerceAtLeast(0),
        best = best.coerceAtLeast(0),
        lastCompleted = dayKey(lastCompleted)
    )

    fun dayKey(value: String): String {
        val text = value.trim().take(10)
        return if (Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(text)) text else ""
    }

    fun previousDay(value: String): String {
        val key = dayKey(value)
        return if (key.isEmpty()) "" else LocalDate.parse(key).minusDays(1).toString()
    }

    fun missedDays(lastCompleted: String, today: String): List<String> {
        val start = dayKey(lastCompleted)
        val end = dayKey(today)
        if (start.isEmpty() || end.isEmpty()) return emptyList()
        val out = ArrayList<String>()
        var cursor = LocalDate.parse(start).plusDays(1)
        val last = LocalDate.parse(end)
        while (cursor.isBefore(last)) {
            out.add(cursor.toString())
            cursor = cursor.plusDays(1)
        }
        return out
    }

    fun done(model: Model, today: String): Boolean {
        val current = normalize(model.enabled, model.count, model.freezeEnabled, model.freezeEvery, model.freezes, model.completions, model.lastDate, model.ids, model.streak, model.best, model.lastCompleted)
        return current.lastCompleted.isNotEmpty() && current.lastCompleted == dayKey(today)
    }

    fun streak(model: Model, today: String): Int {
        val current = normalize(model.enabled, model.count, model.freezeEnabled, model.freezeEvery, model.freezes, model.completions, model.lastDate, model.ids, model.streak, model.best, model.lastCompleted)
        val day = dayKey(today)
        if (current.lastCompleted.isEmpty()) return 0
        if (current.lastCompleted == day || current.lastCompleted == previousDay(day)) return current.streak
        if (current.freezeEnabled) {
            val missed = missedDays(current.lastCompleted, day)
            if (missed.isNotEmpty() && current.freezes >= missed.size) return current.streak
        }
        return 0
    }

    data class FreezeStatus(
        val enabled: Boolean,
        val freezes: Int,
        val every: Int,
        val missedDays: Int,
        val canProtect: Boolean,
        val nextEarnIn: Int
    )

    fun freezeStatus(model: Model, today: String): FreezeStatus {
        val current = normalize(model.enabled, model.count, model.freezeEnabled, model.freezeEvery, model.freezes, model.completions, model.lastDate, model.ids, model.streak, model.best, model.lastCompleted)
        val missed = missedDays(current.lastCompleted, today)
        return FreezeStatus(
            enabled = current.freezeEnabled,
            freezes = current.freezes,
            every = current.freezeEvery,
            missedDays = missed.size,
            canProtect = current.freezeEnabled && missed.isNotEmpty() && current.freezes >= missed.size,
            nextEarnIn = current.freezeEvery - (current.completions % current.freezeEvery)
        )
    }

    fun status(model: Model, today: String): Status = Status(
        enabled = model.enabled,
        done = done(model, today),
        streak = streak(model, today),
        best = model.best,
        freezes = model.freezes,
        freezeEnabled = model.freezeEnabled,
        count = model.count
    )

    /** Due first, then unseen, then the rest; each group shuffled with today's seed. */
    fun build(questions: List<QuestionEntity>, today: String, count: Int): List<QuestionEntity> {
        val day = dayKey(today)
        val eligible = questions.filter { QuestionQueue.isStudyable(it, day) }
        val groups = listOf(
            eligible.filter { QuestionQueue.isDue(it, day) },
            eligible.filter { !QuestionQueue.isDue(it, day) && it.attempts == 0 },
            eligible.filter { !QuestionQueue.isDue(it, day) && it.attempts > 0 }
        )
        val seed = hashSeed("$day||${count.coerceIn(1, 50)}")
        val ordered = ArrayList<QuestionEntity>()
        groups.forEachIndexed { index, group ->
            ordered.addAll(shuffle(group, seed + index * 7919))
        }
        return ordered.take(count.coerceIn(1, 50))
    }

    /**
     * Reuse today's cached ids while every one still resolves to a studyable
     * question; otherwise rebuild and save the new set.
     */
    fun pick(questions: List<QuestionEntity>, model: Model, today: String): Pick {
        val current = normalize(model.enabled, model.count, model.freezeEnabled, model.freezeEvery, model.freezes, model.completions, model.lastDate, model.ids, model.streak, model.best, model.lastCompleted)
        val day = dayKey(today)
        val byId = questions.associateBy { it.id }
        if (current.lastDate == day && current.ids.isNotEmpty()) {
            val cached = current.ids.mapNotNull { byId[it] }
            if (cached.size == current.ids.size && cached.all { QuestionQueue.isStudyable(it, day) }) {
                return Pick(current, cached.map { it.id })
            }
        }
        val picked = build(questions, day, current.count)
        return Pick(current.copy(lastDate = day, ids = picked.map { it.id }), picked.map { it.id })
    }

    /** Completing twice in one day never increments the streak twice. */
    fun complete(model: Model, today: String): Model {
        val current = normalize(model.enabled, model.count, model.freezeEnabled, model.freezeEvery, model.freezes, model.completions, model.lastDate, model.ids, model.streak, model.best, model.lastCompleted)
        val day = dayKey(today)
        if (current.lastCompleted == day) return current
        val missed = missedDays(current.lastCompleted, day)
        var freezes = current.freezes
        var streak = 1
        if (current.lastCompleted == previousDay(day)) {
            streak = current.streak + 1
        } else if (current.freezeEnabled && current.lastCompleted.isNotEmpty() && missed.isNotEmpty() && freezes >= missed.size) {
            freezes -= missed.size
            streak = current.streak + 1
        }
        val completions = current.completions + 1
        if (current.freezeEnabled && completions % current.freezeEvery == 0) {
            freezes = (freezes + 1).coerceAtMost(MAX_FREEZES)
        }
        return current.copy(
            freezes = freezes,
            completions = completions,
            lastCompleted = day,
            streak = streak,
            best = maxOf(current.best, streak)
        )
    }

    fun hashSeed(text: String): Int {
        var h = 2166136261.toInt()
        for (ch in text) {
            h = h xor ch.code
            h *= 16777619
        }
        return h
    }

    private fun randomFrom(seed: Int): () -> Double {
        var a = seed
        return {
            a += 0x6d2b79f5
            var t = (a xor (a ushr 15)) * (1 or a)
            t = (t + ((t xor (t ushr 7)) * 61)) xor t
            ((t xor (t ushr 14)).toUInt().toDouble()) / 4294967296.0
        }
    }

    private fun shuffle(items: List<QuestionEntity>, seed: Int): List<QuestionEntity> {
        val out = items.toMutableList()
        val rnd = randomFrom(seed)
        for (i in out.indices.reversed()) {
            if (i == 0) break
            val j = kotlin.math.floor(rnd() * (i + 1)).toInt()
            val tmp = out[i]
            out[i] = out[j]
            out[j] = tmp
        }
        return out
    }
}
