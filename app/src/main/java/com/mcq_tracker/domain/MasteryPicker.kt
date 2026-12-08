package com.mcq_tracker.domain

import com.mcq_tracker.data.QuestionEntity
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.min

/**
 * Port of `src/mastery-picker.js`.
 *
 * Adaptive practice looks at the learner's whole history, ranks the
 * course/unit/skill/test facets that look weakest, then picks a different
 * question from the weakest facet. A question is never repeated in the same
 * session, and a question whose last attempt was a miss stays out until its
 * weak facet has improved to 75% with at least five attempts. If the filtered
 * pool has no other eligible question, the least recently attempted item is the
 * last-resort safety valve so a very small pool can still be practised.
 *
 * Every facet except `course` is scoped by the question's course. A note with
 * no course keeps its own empty scope, and the shrinkage prior comes from the
 * same course-scoped facet only.
 *
 * The module is pure: it reads question fields and history only, makes no
 * network request and never writes a question or schedule.
 */
object MasteryPicker {
    const val PRIOR_ATTEMPTS = 5.0
    const val MASTERY_RELEASE = 0.75
    const val MASTERY_MIN_ATTEMPTS = 5
    const val MIN_SHARED_PROPERTIES = 2

    val TARGET_FACETS: List<Pair<String, Double>> = listOf(
        "skill" to 1.15,
        "unit" to 1.05,
        "topic" to 0.95,
        "subtopic" to 0.9,
        "test" to 0.8,
        "exam" to 0.8,
        "course" to 0.7,
        "section" to 0.6,
        "tags" to 0.45
    )
    val CONTEXT_FACETS: List<Pair<String, Double>> = listOf(
        "source_note" to 0.3,
        "difficulty" to 0.25,
        "question_type" to 0.2
    )
    private val TARGET_WEIGHT = TARGET_FACETS.toMap()

    data class Facet(val kind: String, val value: String, val scope: String)

    data class HistoryRow(
        val whenText: String,
        val result: String,
        val seconds: Int,
        val score: Double?
    )

    data class Summary(
        val attempts: Int,
        val credit: Double,
        val seconds: Double,
        val targetSeconds: Double,
        val skipped: Int,
        val lastDay: String,
        val lastResult: String,
        val lastScore: Double?,
        val lastCredit: Double
    )

    data class FacetRow(
        val kind: String,
        val value: String,
        val scope: String,
        val questions: Int,
        val attempted: Int,
        val attempts: Int,
        val credit: Double,
        val seconds: Double,
        val targetSeconds: Double,
        val skipped: Int,
        val lastDay: String,
        val globalAttempts: Int,
        val prior: Double,
        val effective: Double,
        val evidence: Double,
        val pace: Double?,
        val skipRate: Double,
        val priority: Double
    )

    data class Reason(
        val kind: String?,
        val value: String,
        val scope: String,
        val accuracy: Double?,
        val attempts: Int,
        val similarity: String? = null,
        val exhausted: Boolean = false
    )

    data class Pick(val question: QuestionEntity, val reason: Reason)

    private fun clean(value: String): String =
        value.trim().lowercase().replace(Regex("\\s+"), " ").take(160)

    private fun dayKey(value: String?): String {
        val day = value.orEmpty().take(10)
        return if (Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(day)) day else ""
    }

    private fun daysBetween(from: String, to: String): Int? {
        if (from.isEmpty() || to.isEmpty()) return null
        return try {
            val a = LocalDate.parse(from)
            val b = LocalDate.parse(to)
            java.time.temporal.ChronoUnit.DAYS.between(a, b).toInt()
        } catch (_: RuntimeException) {
            null
        }
    }

    private fun historyRows(question: QuestionEntity): List<HistoryRow> =
        question.historyJson.split("\n").filter { it.isNotBlank() }.map { line ->
            val parts = line.split("|")
            val rawScore = parts.getOrNull(8)
            val score = rawScore?.takeIf { it.trim().isNotEmpty() }?.toDoubleOrNull()
            HistoryRow(
                whenText = parts.getOrNull(0).orEmpty(),
                result = parts.getOrNull(1).orEmpty(),
                seconds = parts.getOrNull(2)?.toIntOrNull() ?: 0,
                score = score?.coerceIn(0.0, 100.0)
            )
        }

    /** `creditOf`: a recorded score wins, otherwise correct is 1 and anything else 0. */
    private fun creditOf(row: HistoryRow): Double {
        row.score?.let { return (it / 100.0).coerceIn(0.0, 1.0) }
        return if (row.result == "correct") 1.0 else 0.0
    }

    private fun valuesFor(question: QuestionEntity, key: String): List<String> {
        val raw: List<String> = when (key) {
            "course" -> listOf(question.course)
            "test" -> listOf(question.test)
            "section" -> listOf(question.section)
            "domain" -> listOf(question.domain)
            "skill" -> listOf(question.skill)
            "unit" -> listOf(question.unit)
            "difficulty" -> listOf(question.difficulty)
            "topic" -> listOf(question.topic)
            "subtopic" -> listOf(question.subtopic)
            "exam" -> listOf(question.exam)
            "tags" -> question.tags
            "source_note" -> listOf(question.sourceNote)
            "question_type" -> listOf(
                question.declaredType.ifBlank { question.questionType }
            )
            else -> emptyList()
        }
        return raw.map(::clean).filter { it.isNotEmpty() }
    }

    /** A question's facet scopes: each course it names, or one empty scope. */
    private fun scopesOf(question: QuestionEntity): List<String> {
        val courses = valuesFor(question, "course")
        return if (courses.isNotEmpty()) courses else listOf("")
    }

    private fun facetKey(facet: Facet): String = "${facet.kind}\u0000${facet.scope}\u0000${facet.value}"

    /**
     * The identity and context facets a question belongs to, scoped to its
     * course. Duplicate values are removed. A `course` facet is not scoped by
     * itself.
     */
    fun facetsOf(question: QuestionEntity): List<Facet> {
        val out = ArrayList<Facet>()
        val seen = HashSet<String>()
        val scopes = scopesOf(question)
        for ((kind, _) in TARGET_FACETS + CONTEXT_FACETS) {
            val kindScopes = if (kind == "course") listOf("") else scopes
            for (value in valuesFor(question, kind)) {
                for (scope in kindScopes) {
                    val facet = Facet(kind, value, scope)
                    val key = facetKey(facet)
                    if (seen.add(key)) out.add(facet)
                }
            }
        }
        return out
    }

    /** History plus the note counters, with the plugin's fallback for trimmed history. */
    fun summaryOf(question: QuestionEntity): Summary {
        val rows = historyRows(question).filter {
            it.result == "correct" || it.result == "incorrect" || it.score != null
        }
        val counterAttempts = question.attempts.coerceAtLeast(0)
        val counterCorrect = min(counterAttempts, question.correctCount.coerceAtLeast(0))
        val historyCorrect = rows.count { it.result == "correct" }
        val attempts = maxOf(counterAttempts, rows.size)
        val extraAttempts = (attempts - rows.size).coerceAtLeast(0)
        val extraCorrect = min(extraAttempts, (counterCorrect - historyCorrect).coerceAtLeast(0))
        var credit = rows.sumOf { creditOf(it) } + extraCorrect
        val seconds = rows.sumOf { it.seconds.coerceAtLeast(0).toDouble() }
        if (rows.isEmpty()) credit = counterCorrect.toDouble()
        var last: HistoryRow? = null
        for (entry in rows) {
            if (last == null || entry.whenText >= last.whenText) last = entry
        }
        var lastDay = ""
        for (entry in rows) {
            val day = dayKey(entry.whenText)
            if (day > lastDay) lastDay = day
        }
        if (lastDay.isEmpty()) lastDay = dayKey(question.dateAttempted)
        val lastScore = last?.score
        val lastResult = last?.result ?: question.result.lowercase()
        val lastCredit = when {
            last != null -> creditOf(last)
            lastScore != null -> lastScore / 100.0
            lastResult == "correct" -> 1.0
            else -> 0.0
        }
        val targetSeconds = question.targetSeconds.coerceAtLeast(0).toDouble() * attempts
        return Summary(
            attempts = attempts,
            credit = credit,
            seconds = seconds,
            targetSeconds = targetSeconds,
            skipped = question.skipCount.coerceAtLeast(0),
            lastDay = lastDay,
            lastResult = lastResult,
            lastScore = lastScore,
            lastCredit = lastCredit
        )
    }

    /** A miss is the last result, or a partial score below 60. */
    fun needsMastery(summary: Summary): Boolean {
        if (summary.attempts == 0) return false
        if (summary.lastResult == "incorrect") return true
        return summary.lastScore != null && summary.lastScore < 60.0
    }

    /** Enough evidence and enough accuracy to let an exact missed item return. */
    fun masteryReady(facet: FacetRow?): Boolean =
        facet != null && facet.attempts >= MASTERY_MIN_ATTEMPTS && facet.effective >= MASTERY_RELEASE

    private data class Aggregate(
        val kind: String,
        val value: String,
        val scope: String,
        var questions: Int = 0,
        var attempted: Int = 0,
        var attempts: Int = 0,
        var credit: Double = 0.0,
        var seconds: Double = 0.0,
        var targetSeconds: Double = 0.0,
        var skipped: Int = 0,
        var lastDay: String = ""
    )

    private fun aggregate(questions: List<QuestionEntity>): Map<String, Aggregate> {
        val map = LinkedHashMap<String, Aggregate>()
        for (question in questions) {
            val summary = summaryOf(question)
            for (facet in facetsOf(question)) {
                val key = facetKey(facet)
                val row = map.getOrPut(key) { Aggregate(facet.kind, facet.value, facet.scope) }
                row.questions++
                if (summary.attempts > 0) row.attempted++
                row.attempts += summary.attempts
                row.credit += summary.credit
                row.seconds += summary.seconds
                row.targetSeconds += summary.targetSeconds
                row.skipped += summary.skipped
                if (summary.lastDay > row.lastDay) row.lastDay = summary.lastDay
            }
        }
        return map
    }

    /**
     * Rank scoped facets by weakness. A facet with little scoped evidence
     * borrows its prior from the same course-scoped facet across the whole
     * vault, so one miss in a one-question unit does not dominate a
     * ten-question skill in that course, and another course's results never
     * stand in for it.
     */
    fun rankFacets(questions: List<QuestionEntity>, allQuestions: List<QuestionEntity>): List<FacetRow> {
        val scoped = aggregate(questions)
        val global = aggregate(if (allQuestions.isNotEmpty()) allQuestions else questions)
        val rows = ArrayList<FacetRow>()
        for ((key, row) in scoped) {
            val weight = TARGET_WEIGHT[row.kind] ?: continue
            val priorRow = global[key]
            val prior = if (priorRow != null && priorRow.attempts > 0) {
                priorRow.credit / priorRow.attempts
            } else {
                0.5
            }
            val effective = (row.credit + prior * PRIOR_ATTEMPTS) / (row.attempts + PRIOR_ATTEMPTS)
            val evidence = row.attempts / (row.attempts + PRIOR_ATTEMPTS)
            val pace = if (row.targetSeconds != 0.0) row.seconds / row.targetSeconds else null
            val totalMarks = row.attempts + row.skipped
            val skipRate = if (totalMarks != 0) row.skipped.toDouble() / totalMarks else 0.0
            val priority =
                (1.0 - effective) *
                    (0.55 + 0.45 * evidence) *
                    weight *
                    (if (pace != null && pace > 1.15) 1.08 else 1.0) *
                    (1.0 + min(0.25, skipRate * 0.25)) *
                    (if (row.attempts > 0) 1.0 else 1.08)
            rows.add(
                FacetRow(
                    kind = row.kind,
                    value = row.value,
                    scope = row.scope,
                    questions = row.questions,
                    attempted = row.attempted,
                    attempts = row.attempts,
                    credit = row.credit,
                    seconds = row.seconds,
                    targetSeconds = row.targetSeconds,
                    skipped = row.skipped,
                    lastDay = row.lastDay,
                    globalAttempts = priorRow?.attempts ?: 0,
                    prior = prior,
                    effective = effective,
                    evidence = evidence,
                    pace = pace,
                    skipRate = skipRate,
                    priority = priority
                )
            )
        }
        rows.sortWith(
            compareByDescending<FacetRow> { it.priority }
                .thenByDescending { it.attempts }
                .thenBy { it.kind }
                .thenBy { it.scope }
                .thenBy { it.value }
        )
        return rows
    }

    private fun eligible(
        question: QuestionEntity,
        today: String,
        recent: List<String>,
        facet: FacetRow?
    ): Boolean {
        if (!QuestionQueue.isStudyable(question, today)) return false
        if (question.path.isNotEmpty() && question.path in recent) return false
        val summary = summaryOf(question)
        if (!needsMastery(summary)) return true
        return masteryReady(facet)
    }

    private fun hasFacet(question: QuestionEntity, facet: FacetRow): Boolean =
        facetsOf(question).any {
            it.kind == facet.kind && it.value == facet.value && it.scope == facet.scope
        }

    private fun facetKeySet(question: QuestionEntity): Set<String> =
        facetsOf(question).map { facetKey(it) }.toSet()

    /** How many identity/context properties two questions share. */
    fun sharedPropertyCount(a: QuestionEntity?, b: QuestionEntity?): Int {
        if (a == null || b == null) return 0
        val other = facetKeySet(b)
        return facetKeySet(a).count { it in other }
    }

    fun isSimilar(question: QuestionEntity, anchor: QuestionEntity?): Boolean =
        anchor != null && sharedPropertyCount(question, anchor) >= MIN_SHARED_PROPERTIES

    /** The most recent question in a facet, preferring the current session's question. */
    fun anchorFor(questions: List<QuestionEntity>, facet: FacetRow, recent: List<String>): QuestionEntity? {
        val matching = questions.filter { hasFacet(it, facet) }
        if (matching.isEmpty()) return null
        val recentPaths = recent.filter { it.isNotEmpty() }
        for (i in recentPaths.indices.reversed()) {
            val found = matching.firstOrNull { it.path.isNotEmpty() && it.path == recentPaths[i] }
            if (found != null) return found
        }
        var best: QuestionEntity? = null
        var bestDay = ""
        for (question in matching) {
            val summary = summaryOf(question)
            if (summary.lastDay.isEmpty()) continue
            if (best == null || summary.lastDay >= bestDay) {
                best = question
                bestDay = summary.lastDay
            }
        }
        return best ?: matching[0]
    }

    private fun difficultyRank(value: String): Int = when (clean(value)) {
        "easy" -> 0
        "medium" -> 1
        "hard" -> 2
        else -> 1
    }

    fun candidateWeight(question: QuestionEntity, facet: FacetRow, today: String, anchor: QuestionEntity?): Double {
        val summary = summaryOf(question)
        val desired = when {
            facet.effective < 0.6 -> 0
            facet.effective < 0.85 -> 1
            else -> 2
        }
        val distance = abs(difficultyRank(question.difficulty) - desired)
        val difficulty = when (distance) {
            0 -> 1.2
            1 -> 1.0
            else -> 0.75
        }
        val gap = if (summary.lastDay.isNotEmpty()) daysBetween(summary.lastDay, dayKey(today)) else null
        val novelty = if (summary.attempts > 0) {
            1.0 + min(1.0, (gap ?: 0).coerceAtLeast(0) / 30.0)
        } else {
            1.4
        }
        val todayKey = dayKey(today)
        val next = dayKey(question.nextReview)
        val due = if (next.isNotEmpty() && todayKey.isNotEmpty() && next <= todayKey) 1.15 else 1.0
        val shared = 1.0 + 0.25 * min(4, (sharedPropertyCount(question, anchor) - 1).coerceAtLeast(0))
        return shared * difficulty * novelty * due
    }

    private fun weightedPick(
        items: List<QuestionEntity>,
        weightFor: (QuestionEntity) -> Double,
        rnd: () -> Double
    ): QuestionEntity {
        val weights = items.map { maxOf(0.0001, weightFor(it)) }
        val total = weights.sum()
        var mark = rnd() * total
        for (i in items.indices) {
            mark -= weights[i]
            if (mark <= 0) return items[i]
        }
        return items.last()
    }

    /**
     * Pick the next adaptive question. `pool` is the selected subgroup; `all`
     * is the whole question set used only for the prior. Returns null when
     * every question in the subgroup is already in the cooldown.
     */
    fun pick(
        pool: List<QuestionEntity>,
        all: List<QuestionEntity> = emptyList(),
        today: String,
        recent: List<String> = emptyList(),
        rnd: () -> Double = { Math.random() }
    ): Pick? {
        val available = pool.filter { QuestionQueue.isStudyable(it, today) }
        if (available.isEmpty()) return null
        val global = if (all.isNotEmpty()) all else available
        val ranked = rankFacets(available, global)
        val top = ranked.take(4)

        fun choose(
            facet: FacetRow,
            candidates: List<QuestionEntity>,
            anchor: QuestionEntity?,
            similarity: String? = null
        ): Pick? {
            if (candidates.isEmpty()) return null
            return Pick(
                question = weightedPick(
                    candidates,
                    { candidateWeight(it, facet, today, anchor) },
                    rnd
                ),
                reason = Reason(
                    kind = facet.kind,
                    value = facet.value,
                    scope = facet.scope,
                    accuracy = facet.effective,
                    attempts = facet.attempts,
                    similarity = similarity
                )
            )
        }

        // First pass: the replacement shares the weak facet plus another
        // property with the most recent question in that facet.
        for (facet in top) {
            val anchor = anchorFor(available, facet, recent)
            val candidates = available.filter {
                it !== anchor &&
                    eligible(it, today, recent, facet) &&
                    hasFacet(it, facet) &&
                    isSimilar(it, anchor)
            }
            choose(facet, candidates, anchor)?.let { return it }
        }

        // Second pass: a same-area question is still better than no practice
        // when the pool has no second-property match.
        for (facet in top) {
            val anchor = anchorFor(available, facet, recent)
            val candidates = available.filter {
                it !== anchor && eligible(it, today, recent, facet) && hasFacet(it, facet)
            }
            choose(facet, candidates, anchor, "same-area")?.let { return it }
        }

        // Any eligible question, even one outside the currently weakest facets.
        val fallback = available.filter { eligible(it, today, recent, null) }
        if (fallback.isNotEmpty()) {
            return Pick(
                question = weightedPick(
                    fallback,
                    { if (summaryOf(it).attempts > 0) 1.0 else 1.5 },
                    rnd
                ),
                reason = Reason(
                    kind = null,
                    value = "",
                    scope = "",
                    accuracy = null,
                    attempts = 0,
                    similarity = "any"
                )
            )
        }

        // Last resort: every remaining item was missed and its area is still
        // weak. Return the least recently attempted item rather than an empty
        // session.
        val recentPaths = recent.filter { it.isNotEmpty() }.toSet()
        val leftovers = available
            .filter { it.path.isEmpty() || it.path !in recentPaths }
            .sortedWith(
                compareBy<QuestionEntity> { summaryOf(it).lastDay }
                    .thenBy { it.path }
            )
        if (leftovers.isEmpty()) return null
        return Pick(
            question = leftovers.first(),
            reason = Reason(
                kind = null,
                value = "",
                scope = "",
                accuracy = null,
                attempts = 0,
                exhausted = true
            )
        )
    }
}
