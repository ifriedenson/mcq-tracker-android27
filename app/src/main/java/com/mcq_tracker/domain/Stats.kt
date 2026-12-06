package com.mcq_tracker.domain

import com.mcq_tracker.data.QuestionEntity
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

data class OverallStats(
    val total: Int,
    val attempted: Int,
    val attempts: Int,
    val correct: Int,
    val due: Int,
    val newCount: Int,
    val accuracy: Double?,
    val readiness: Int,
    val heldByCap: Int = 0
)

data class SkillRow(val skill: String, val attempts: Int, val correct: Int, val accuracy: Double)

data class HeatDay(
    val date: String,
    val attempts: Int,
    val minutes: Int,
    val level: Int,
    val future: Boolean
)

data class HeatWeek(val start: String, val days: List<HeatDay>)

/**
 * Port of the plugin's analytics arithmetic (`src/analytics.js`,
 * `src/study-plan.js`): credit-weighted accuracy, skill weakness ordering and
 * the twelve-week Monday-first heatmap.
 */
object Stats {
    fun overall(
        questions: List<QuestionEntity>,
        today: String,
        daysLeft: Int? = null,
        dailyCap: Int = 0
    ): OverallStats {
        val attempts = questions.sumOf { it.attempts }
        val correct = questions.sumOf { minOf(it.correctCount, it.attempts) }
        val due = QuestionQueue.dueCount(questions, today)
        return OverallStats(
            total = questions.size,
            attempted = questions.count { it.isAttempted },
            attempts = attempts,
            correct = correct,
            due = due,
            newCount = QuestionQueue.newCount(questions, today),
            accuracy = if (attempts == 0) null else correct.toDouble() / attempts,
            readiness = QuestionQueue.readiness(questions, due, daysLeft),
            heldByCap = if (dailyCap > 0) maxOf(0, due - dailyCap) else 0
        )
    }

    fun skills(questions: List<QuestionEntity>): List<SkillRow> {
        val rows = LinkedHashMap<String, Pair<Int, Int>>()
        for (q in questions) {
            if (q.attempts <= 0) continue
            val skill = q.skill.trim().ifEmpty { "Unspecified" }
            val current = rows[skill] ?: (0 to 0)
            rows[skill] = (current.first + q.attempts) to (current.second + minOf(q.correctCount, q.attempts))
        }
        return rows.map { (skill, counts) ->
            SkillRow(skill, counts.first, counts.second, counts.second.toDouble() / counts.first)
        }.sortedWith(compareBy<SkillRow> { it.accuracy }.thenByDescending { it.attempts })
    }

    /** Lowest-accuracy attempted skill with at least two attempts; falls back to any attempted skill. */
    fun weakest(questions: List<QuestionEntity>): SkillRow? {
        val rows = skills(questions)
        return rows.firstOrNull { it.attempts >= 2 } ?: rows.firstOrNull()
    }

    /**
     * Twelve Monday-first weeks ending with the current week, counting history
     * rows exactly as `activityByDay` does in the plugin: a skipped row is
     * activity too. Minutes come from logged study sessions in the plugin, so
     * they stay at zero here until sessions are ported.
     */
    fun heatmap(questions: List<QuestionEntity>, today: LocalDate, weeks: Int = 12): List<HeatWeek> {
        val count = weeks.coerceIn(1, 26)
        val activity = HashMap<String, Int>()
        for (question in questions) {
            for (row in History.parse(question.historyJson)) {
                val day = row.whenText.take(10)
                if (day.length < 10) continue
                activity[day] = (activity[day] ?: 0) + 1
            }
        }
        val todayText = today.toString()
        val first = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            .minusWeeks((count - 1).toLong())
        val out = ArrayList<HeatWeek>()
        for (w in 0 until count) {
            val start = first.plusWeeks(w.toLong())
            val days = ArrayList<HeatDay>()
            for (d in 0 until 7) {
                val date = start.plusDays(d.toLong()).toString()
                val attemptCount = activity[date] ?: 0
                val minutes = 0
                days.add(
                    HeatDay(
                        date = date,
                        attempts = attemptCount,
                        minutes = minutes,
                        level = activityLevel(minutes, attemptCount),
                        future = date > todayText
                    )
                )
            }
            out.add(HeatWeek(start.toString(), days))
        }
        return out
    }

    fun activityLevel(minutes: Int, attempts: Int): Int {
        if (minutes == 0 && attempts == 0) return 0
        if (minutes > 60 || attempts >= 20) return 4
        if (minutes > 30 || attempts >= 10) return 3
        if (minutes > 15 || attempts >= 5) return 2
        return 1
    }
}
