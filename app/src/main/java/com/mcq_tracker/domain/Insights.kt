package com.mcq_tracker.domain

import com.mcq_tracker.data.QuestionEntity
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/**
 * Port of `src/progress.js` (mastery bands, windows, weekly momentum and next
 * steps) and `src/stats.js` `errorLog`. Study minutes, the daily goal, courses
 * and FRQ panels are not computed here: the app has no focus log, course
 * registry or FRQ model yet, so those figures are left out rather than faked.
 */
object Insights {
    data class Band(val id: String, val label: String, val count: Int, val pct: Double)

    data class Mastery(
        val total: Int,
        val tried: Int,
        val mastered: Int,
        val bands: List<Band>,
        val days: Int,
        val since: String
    )

    data class Trend(
        val days: Int,
        val allTime: Boolean,
        val current: Mastery,
        val previous: Mastery,
        val delta: Int,
        val direction: String,
        val hasComparison: Boolean
    )

    data class Week(
        val start: String,
        val attempts: Int,
        val correct: Int,
        val accuracy: Double?,
        val activeDays: Int
    )

    data class Momentum(
        val current: Week,
        val previous: Week?,
        val attemptsDelta: Int?,
        val accuracyDelta: Int?
    )

    data class Next(
        val due: Int,
        val fresh: Int,
        val hidden: Int,
        val weak: SkillRow?
    )

    data class Progress(
        val today: String,
        val mastery: Mastery,
        val trend: Trend,
        val weeks: List<Week>,
        val momentum: Momentum?,
        val scopes: List<String>,
        val scope: String,
        val days: Int,
        val next: Next
    )

    data class ErrorNote(
        val questionId: String,
        val label: String,
        val skill: String,
        val difficulty: String,
        val dateAttempted: String
    )

    data class ErrorGroup(val type: String, val total: Int, val notes: List<ErrorNote>)

    val BANDS = listOf(
        "untried" to "Not tried",
        "weak" to "Needs work",
        "developing" to "Developing",
        "strong" to "Strong",
        "mastered" to "Mastered"
    )
    val WINDOWS = listOf(7, 30)
    const val POOL_NOTE_KEY = "pool_note"
    const val POOL_NOTE =
        "Band counts include hidden, suspended and excluded questions; band practice starts only the studyable ones."

    fun windowDays(value: Int): Int = if (value in 1..365) value else 0

    fun since(today: String, days: Int): String =
        runCatching {
            LocalDate.parse(today).minusDays((days - 1).toLong()).toString()
        }.getOrDefault(today)

    private fun dayOf(row: History.Row): String = row.whenText.take(10)

    /** All-time uses the note's counters; a window uses dated history rows, as the plugin does. */
    fun accuracy(question: QuestionEntity, days: Int, today: String): Double? {
        val window = windowDays(days)
        if (window == 0) {
            if (question.attempts <= 0) return null
            return question.correctCount.toDouble() / question.attempts
        }
        val from = since(today, window)
        var attempts = 0
        var correct = 0
        for (row in History.parse(question.historyJson)) {
            val day = dayOf(row)
            if (day.length != 10 || day < from || day > today) continue
            if (row.result != "correct" && row.result != "incorrect") continue
            attempts++
            if (row.result == "correct") correct++
        }
        return if (attempts > 0) correct.toDouble() / attempts else null
    }

    fun bandOf(question: QuestionEntity, days: Int, today: String): String {
        val value = accuracy(question, days, today) ?: return "untried"
        return when {
            value >= 1.0 -> "mastered"
            value >= 0.8 -> "strong"
            value >= 0.6 -> "developing"
            else -> "weak"
        }
    }

    fun mastery(questions: List<QuestionEntity>, days: Int, today: String): Mastery {
        val window = windowDays(days)
        val counts = BANDS.associate { it.first to 0 }.toMutableMap()
        for (question in questions) counts[bandOf(question, window, today)] = (counts[bandOf(question, window, today)] ?: 0) + 1
        val total = questions.size
        val bands = BANDS.map { (id, label) ->
            val count = counts[id] ?: 0
            Band(
                id = id,
                label = if (window > 0 && id == "untried") "Not tried recently" else label,
                count = count,
                pct = if (total > 0) count.toDouble() / total else 0.0
            )
        }
        return Mastery(
            total = total,
            tried = total - (counts["untried"] ?: 0),
            mastered = counts["mastered"] ?: 0,
            bands = bands,
            days = window,
            since = if (window > 0) since(today, window) else ""
        )
    }

    fun trend(questions: List<QuestionEntity>, days: Int, today: String): Trend {
        val selected = windowDays(days)
        val window = if (selected > 0) selected else 7
        val current = mastery(questions, window, today)
        val previousEnd = runCatching {
            LocalDate.parse(today).minusDays(window.toLong()).toString()
        }.getOrDefault(today)
        val previous = mastery(questions, window, previousEnd)
        val delta = current.mastered - previous.mastered
        return Trend(
            days = window,
            allTime = selected == 0,
            current = current,
            previous = previous,
            delta = delta,
            direction = if (delta > 0) "up" else if (delta < 0) "down" else "same",
            hasComparison = previous.tried > 0
        )
    }

    fun trendText(trend: Trend): String {
        val previous = "the previous ${trend.days} days"
        if (!trend.hasComparison) return "No earlier attempts in $previous to compare."
        val period = if (trend.allTime) " in the last 7 days" else ""
        if (trend.delta == 0) return "No change in mastered questions$period vs $previous."
        val sign = if (trend.delta > 0) "+" else ""
        return "$sign${trend.delta} mastered$period vs $previous."
    }

    /** Stable code and values for the screen, so the trend sentence can be translated. */
    data class TrendData(val code: String, val args: List<String>)

    fun trendData(trend: Trend): TrendData {
        val days = trend.days.toString()
        if (!trend.hasComparison) return TrendData("none", listOf(days))
        val window = if (trend.allTime) "window" else "all"
        if (trend.delta == 0) return TrendData("same_$window", listOf(days))
        val direction = if (trend.delta > 0) "up" else "down"
        return TrendData("${direction}_$window", listOf(trend.delta.toString(), days))
    }

    /** Monday-first weeks, oldest first; attempts come from history, as in `buildWeeks`. */
    fun weeks(questions: List<QuestionEntity>, today: String, count: Int): List<Week> {
        val span = count.coerceIn(1, 26)
        val end = LocalDate.parse(today)
        val first = end.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).minusWeeks((span - 1).toLong())
        val rows = (0 until span).map { index ->
            val start = first.plusWeeks(index.toLong())
            Week(start.toString(), 0, 0, null, 0)
        }.toMutableList()
        val active = Array(span) { HashSet<String>() }
        for (question in questions) {
            for (row in History.parse(question.historyJson)) {
                val day = dayOf(row)
                if (day.length != 10 || day > today) continue
                val date = runCatching { LocalDate.parse(day) }.getOrNull() ?: continue
                val monday = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                val index = ChronoUnit.WEEKS.between(first, monday).toInt()
                if (index !in 0 until span) continue
                val current = rows[index]
                rows[index] = current.copy(
                    attempts = current.attempts + 1,
                    correct = current.correct + if (row.result == "correct") 1 else 0
                )
                active[index].add(day)
            }
        }
        return rows.mapIndexed { index, week ->
            week.copy(
                accuracy = if (week.attempts > 0) week.correct.toDouble() / week.attempts else null,
                activeDays = active[index].size
            )
        }
    }

    fun momentum(weeks: List<Week>): Momentum? {
        val current = weeks.lastOrNull() ?: return null
        val previous = if (weeks.size > 1) weeks[weeks.size - 2] else null
        val accuracyDelta = if (
            previous != null && current.accuracy != null && previous.accuracy != null
        ) Math.round((current.accuracy - previous.accuracy) * 100).toInt() else null
        return Momentum(
            current = current,
            previous = previous,
            attemptsDelta = previous?.let { current.attempts - it.attempts },
            accuracyDelta = accuracyDelta
        )
    }

    fun scopes(questions: List<QuestionEntity>): List<String> {
        val seen = LinkedHashMap<String, String>()
        for (question in questions) {
            val label = question.course.trim()
            val key = courseKey(label)
            if (key.isNotBlank() && !seen.containsKey(key)) seen[key] = label
        }
        return seen.values.sortedWith(String.CASE_INSENSITIVE_ORDER)
    }

    private fun courseKey(value: String): String = value.trim().lowercase().replace(Regex("\\s+"), " ")

    fun inScope(questions: List<QuestionEntity>, scope: String): List<QuestionEntity> {
        val key = courseKey(scope)
        if (key.isBlank()) return questions
        return questions.filter { courseKey(it.course) == key }
    }

    fun next(questions: List<QuestionEntity>, today: String): Next {
        val visible = questions.filter { QuestionQueue.isStudyable(it, today) }
        return Next(
            due = visible.count { QuestionQueue.isDue(it, today) },
            fresh = visible.count { it.attempts == 0 },
            hidden = questions.size - visible.size,
            weak = Stats.weakest(visible)
        )
    }

    fun progress(
        questions: List<QuestionEntity>,
        today: String,
        scope: String = "",
        days: Int = 0,
        weekCount: Int = 12
    ): Progress {
        val scoped = inScope(questions, scope)
        val weekRows = weeks(questions, today, weekCount)
        return Progress(
            today = today,
            mastery = mastery(scoped, days, today),
            trend = trend(scoped, days, today),
            weeks = weekRows,
            momentum = momentum(weekRows),
            scopes = scopes(questions),
            scope = scope,
            days = windowDays(days),
            next = next(questions, today)
        )
    }

    fun bandQuestions(
        questions: List<QuestionEntity>,
        band: String,
        days: Int,
        today: String
    ): List<QuestionEntity> =
        if (BANDS.none { it.first == band }) emptyList() else
            questions.filter { bandOf(it, days, today) == band && QuestionQueue.isStudyable(it, today) }

    /** `errorLog`: the latest miss per question, grouped by the reason it was given. */
    fun errorLog(questions: List<QuestionEntity>): List<ErrorGroup> {
        val notes = LinkedHashMap<String, MutableList<QuestionEntity>>()
        val totals = HashMap<String, Int>()
        for (question in questions) {
            for (row in History.parse(question.historyJson)) {
                if (row.result == "incorrect" && row.error.isNotBlank()) {
                    totals[row.error] = (totals[row.error] ?: 0) + 1
                }
            }
            val type = question.lastErrorType.trim()
            if (type.isNotBlank()) {
                notes.getOrPut(type) { ArrayList() }.add(question)
            } else if (question.result == "incorrect") {
                notes.getOrPut("") { ArrayList() }.add(question)
                totals[""] = (totals[""] ?: 0) + 1
            }
        }
        return notes.map { (type, group) ->
            ErrorGroup(
                type = type,
                total = totals[type] ?: 0,
                notes = group.map { note(it) }
                    .sortedWith(compareByDescending<ErrorNote> { it.dateAttempted })
            )
        }.sortedWith(
            compareBy<ErrorGroup> { if (it.type.isBlank()) 1 else 0 }
                .thenByDescending { it.total }
                .thenBy { it.type }
        )
    }

    private fun note(question: QuestionEntity): ErrorNote {
        val historyDate = History.parse(question.historyJson).lastOrNull()?.whenText?.take(10).orEmpty()
        return ErrorNote(
            questionId = question.id,
            label = question.officialId.ifBlank { question.id },
            skill = question.skill,
            difficulty = question.difficulty,
            dateAttempted = question.dateAttempted?.take(10)?.takeIf { it.length == 10 } ?: historyDate
        )
    }
}
