package com.mcq_tracker.domain

import com.mcq_tracker.data.QuestionEntity

/** One reviewed item: what was chosen, whether it was right, and its timing. */
data class ExamItemResult(
    val question: QuestionEntity,
    val answered: Boolean,
    val correct: Boolean?,
    val chosen: String,
    val seconds: Int,
    val confidence: Int,
    val flagged: Boolean,
    val section: Int,
    val right: Int? = null,
    val total: Int? = null,
    val interpreted: String = "",
    val reason: String = ""
)

data class ExamSectionResult(
    val name: String,
    val total: Int,
    val answered: Int,
    val correct: Int,
    val seconds: Int
)

data class ExamSkillResult(val skill: String, val total: Int, val correct: Int)

data class ExamConfidenceLevel(val level: Int, val total: Int, val correct: Int)

data class ExamSummary(
    val correct: Int,
    val answered: Int,
    val total: Int,
    val usedSeconds: Int,
    val allowedSeconds: Int,
    val timeUp: Boolean,
    val passScore: Int,
    val passed: Boolean?,
    val sections: List<ExamSectionResult>,
    val skills: List<ExamSkillResult>,
    val confidence: List<ExamConfidenceLevel>,
    val rated: Int,
    val avgSeconds: Int,
    val results: List<ExamItemResult>
) {
    /** `fmtPct`: whole percent, none when there are no objective items. */
    val percent: Int? get() = ExamReview.percent(correct, total)
}

/**
 * Port of `exam-view.js:859-945` and the review summary in `:985-1080`:
 * objective score, per-section and per-skill tallies, confidence calibration,
 * the pass mark, and one result row per item.
 */
object ExamReview {
    fun percent(correct: Int, total: Int): Int? =
        if (total <= 0) null else Math.round(correct * 100.0 / total).toInt()

    fun grade(question: QuestionEntity, chosen: String): GradedAnswer? {
        if (chosen.isBlank()) return null
        if (question.questionType == QuestionMode.MATCH) return Matching.grade(question.pairs, chosen)
        return NumericGrading.grade(question.questionType, question.numericSpec(), chosen)
    }

    fun summarize(
        items: List<ExamItem>,
        sections: List<ExamSection>,
        usedSeconds: Int,
        allowedSeconds: Int,
        timeUp: Boolean,
        passScore: Int
    ): ExamSummary {
        val results = items.mapIndexed { index, item ->
            val answered = Exam.itemAnswered(item.question, item.sel)
            val graded = if (answered) grade(item.question, item.sel) else null
            val matching = item.question.questionType == QuestionMode.MATCH && answered
            ExamItemResult(
                question = item.question,
                answered = answered,
                correct = graded?.correct,
                chosen = item.sel,
                seconds = Math.round(item.seconds).toInt(),
                confidence = item.confidence,
                flagged = item.flagged,
                section = item.section,
                right = if (matching) matchingRight(item.question.pairs, item.sel) else null,
                total = if (matching) item.question.pairs.size else null,
                interpreted = graded?.interpreted.orEmpty(),
                reason = graded?.reason.orEmpty()
            )
        }.toList()

        val answered = results.count { it.answered }
        val correct = results.count { it.correct == true }
        val total = results.size
        val score = percent(correct, total)
        val passed = if (passScore > 0 && score != null) score >= passScore else null

        val levels = (1..3).map { level ->
            val rated = results.filter { it.answered && it.confidence == level }
            ExamConfidenceLevel(level, rated.size, rated.count { it.correct == true })
        }
        val ratedCount = results.count { it.answered && it.confidence in 1..3 }

        val sections = items.zip(results)
            .groupBy { it.first.section }
            .toSortedMap()
            .map { (index, rows) ->
                ExamSectionResult(
                    name = sections.getOrNull(index)?.name ?: "Section ${index + 1}",
                    total = rows.size,
                    answered = rows.count { it.second.answered },
                    correct = rows.count { it.second.correct == true },
                    seconds = rows.sumOf { it.second.seconds }
                )
            }

        val skills = results.filter { it.question.skill.isNotBlank() }
            .groupBy { it.question.skill.trim() }
            .map { (skill, rows) -> ExamSkillResult(skill, rows.size, rows.count { it.correct == true }) }
            .sortedWith(compareBy<ExamSkillResult> { if (it.total == 0) 0.0 else it.correct.toDouble() / it.total }.thenBy { it.skill })

        return ExamSummary(
            correct = correct,
            answered = answered,
            total = total,
            usedSeconds = usedSeconds,
            allowedSeconds = allowedSeconds,
            timeUp = timeUp,
            passScore = passScore,
            passed = passed,
            sections = sections,
            skills = skills,
            confidence = levels,
            rated = ratedCount,
            avgSeconds = if (answered > 0) usedSeconds / answered else 0,
            results = results
        )
    }

    private fun matchingRight(pairs: List<Pair<String, String>>, chosen: String): Int {
        val picks = Matching.parsePicks(chosen)
        var right = 0
        for ((index, pair) in pairs.withIndex()) {
            val at = picks.getOrNull(index) ?: -1
            val picked = pairs.getOrNull(at)?.second ?: continue
            if (Matching.normalizeTextAnswer(picked) == Matching.normalizeTextAnswer(pair.second)) right++
        }
        return right
    }
}
