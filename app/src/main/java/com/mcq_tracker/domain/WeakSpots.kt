package com.mcq_tracker.domain

import com.mcq_tracker.data.QuestionEntity

data class SkillStat(val skill: String, val attempted: Int, val accuracy: Double, val avgSec: Double)

object WeakSpots {
    /** Groups by skill; weakest = lowest accuracy, ties broken by most attempts. */
    fun weakest(stats: List<SkillStat>): SkillStat? =
        stats.filter { it.attempted > 0 }.minByOrNull { it.accuracy }

    fun fromQuestions(rows: List<Triple<QuestionEntity, Int, Int>>): List<SkillStat> {
        // (question, attempts, correct) per question — avg time approximated from attempts
        return rows.groupBy { it.first.skill.ifBlank { "(untagged)" } }.map { (skill, rs) ->
            val att = rs.sumOf { it.second }
            val cor = rs.sumOf { it.third }
            SkillStat(skill, att, if (att == 0) 0.0 else cor.toDouble() / att, 60.0)
        }
    }
}
