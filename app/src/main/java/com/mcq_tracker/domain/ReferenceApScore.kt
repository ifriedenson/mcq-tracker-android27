package com.mcq_tracker.domain

import kotlin.math.round

/**
 * Port of `src/ap-score.js`.
 *
 * Every profile keeps the published section weights and point totals for the
 * 2027 exam. Cut scores are practice defaults chosen by the user; the plugin
 * has no official curve and neither does this port. No network access.
 */
object ReferenceApScore {
    data class Part(val id: String, val label: String, val max: Double)

    data class Section(
        val id: String,
        val label: String,
        val weight: Double,
        val max: Double = 0.0,
        val parts: List<Part> = emptyList(),
    )

    data class Profile(
        val id: String,
        val name: String,
        val year: String,
        val source: String,
        val sections: List<Section>,
    )

    data class Cutoffs(val five: Double, val four: Double, val three: Double, val two: Double) {
        fun forScore(score: Int): Double = when (score) {
            5 -> five
            4 -> four
            3 -> three
            else -> two
        }
    }

    data class PartResult(val id: String, val label: String, val max: Double, val earned: Double?)

    data class SectionResult(
        val id: String,
        val label: String,
        val weight: Double,
        val complete: Boolean,
        val earned: Double?,
        val max: Double,
        val percent: Double?,
        val parts: List<PartResult>,
    )

    data class Result(
        val profile: Profile,
        val cutoffs: Cutoffs,
        val sections: List<SectionResult>,
        val complete: Boolean,
        val composite: Double?,
        val estimated: Int?,
        val range: Pair<Int, Int>?,
    )

    data class Requirement(
        val sectionId: String,
        val label: String,
        val neededPercent: Double? = null,
        val neededPoints: Double? = null,
        val max: Double = 0.0,
        val possible: Boolean? = null,
        val alreadyEnough: Boolean? = null,
        val reason: String? = null,
    )

    data class TargetPlan(val target: Int, val cutoff: Double, val requirements: List<Requirement>)

    val DEFAULT_CUTOFFS = Cutoffs(five = 75.0, four = 62.0, three = 50.0, two = 38.0)

    private fun frqs(count: Int, max: Double, prefix: String = "frq") = (1..count).map {
        Part(id = "$prefix$it", label = "Question $it", max = max)
    }

    val PROFILES = listOf(
        Profile(
            id = "ap-biology",
            name = "AP Biology",
            year = "2027",
            source = "https://apcentral.collegeboard.org/courses/ap-biology/exam",
            sections = listOf(
                Section("mcq", "Multiple choice", 0.5, max = 60.0),
                Section(
                    "frq",
                    "Free response",
                    0.5,
                    parts = listOf(
                        Part("long1", "Long question 1", 9.0),
                        Part("long2", "Long question 2", 9.0),
                        Part("short1", "Short question 1", 4.0),
                        Part("short2", "Short question 2", 4.0),
                        Part("short3", "Short question 3", 4.0),
                        Part("short4", "Short question 4", 4.0),
                    ),
                ),
            ),
        ),
        Profile(
            id = "ap-calculus-ab",
            name = "AP Calculus AB",
            year = "2027",
            source = "https://apcentral.collegeboard.org/courses/ap-calculus-ab/exam",
            sections = listOf(
                Section("mcq", "Multiple choice", 0.5, max = 42.0),
                Section("frq", "Free response", 0.5, parts = frqs(6, 9.0)),
            ),
        ),
        Profile(
            id = "ap-english-language",
            name = "AP English Language and Composition",
            year = "2027",
            source = "https://apcentral.collegeboard.org/courses/ap-english-language-and-composition/exam",
            sections = listOf(
                Section("mcq", "Multiple choice", 0.45, max = 45.0),
                Section(
                    "frq",
                    "Free response",
                    0.55,
                    parts = listOf(
                        Part("synthesis", "Synthesis essay", 6.0),
                        Part("rhetorical", "Rhetorical analysis", 6.0),
                        Part("argument", "Argument essay", 6.0),
                    ),
                ),
            ),
        ),
        Profile(
            id = "ap-us-history",
            name = "AP United States History",
            year = "2027",
            source = "https://apcentral.collegeboard.org/courses/ap-united-states-history/exam",
            sections = listOf(
                Section("mcq", "Multiple choice", 0.4, max = 55.0),
                Section(
                    "saq",
                    "Short answer",
                    0.2,
                    parts = listOf(
                        Part("saq1", "Short answer 1", 3.0),
                        Part("saq2", "Short answer 2", 3.0),
                        Part("saq3", "Short answer 3", 3.0),
                    ),
                ),
                Section("dbq", "Document-based question", 0.25, max = 7.0),
                Section("leq", "Long essay", 0.15, max = 6.0),
            ),
        ),
        Profile(
            id = "ap-world-history",
            name = "AP World History: Modern",
            year = "2027",
            source = "https://apcentral.collegeboard.org/courses/ap-world-history/exam",
            sections = listOf(
                Section("mcq", "Multiple choice", 0.4, max = 55.0),
                Section(
                    "saq",
                    "Short answer",
                    0.2,
                    parts = listOf(
                        Part("saq1", "Short answer 1", 3.0),
                        Part("saq2", "Short answer 2", 3.0),
                        Part("saq3", "Short answer 3", 3.0),
                    ),
                ),
                Section("dbq", "Document-based question", 0.25, max = 7.0),
                Section("leq", "Long essay", 0.15, max = 6.0),
            ),
        ),
        Profile(
            id = "ap-chemistry",
            name = "AP Chemistry",
            year = "2027",
            source = "https://apcentral.collegeboard.org/courses/ap-chemistry/exam",
            sections = listOf(
                Section("mcq", "Multiple choice", 0.5, max = 60.0),
                Section(
                    "frq",
                    "Free response",
                    0.5,
                    parts = listOf(
                        Part("long1", "Long question 1", 10.0),
                        Part("long2", "Long question 2", 10.0),
                        Part("long3", "Long question 3", 10.0),
                        Part("short1", "Short question 1", 4.0),
                        Part("short2", "Short question 2", 4.0),
                        Part("short3", "Short question 3", 4.0),
                        Part("short4", "Short question 4", 4.0),
                    ),
                ),
            ),
        ),
        Profile(
            id = "ap-calculus-bc",
            name = "AP Calculus BC",
            year = "2027",
            source = "https://apcentral.collegeboard.org/courses/ap-calculus-bc/exam",
            sections = listOf(
                Section("mcq", "Multiple choice", 0.5, max = 42.0),
                Section("frq", "Free response", 0.5, parts = frqs(6, 9.0)),
            ),
        ),
        Profile(
            id = "ap-statistics",
            name = "AP Statistics",
            year = "2027",
            source = "https://apcentral.collegeboard.org/courses/ap-statistics/exam",
            sections = listOf(
                Section("mcq", "Multiple choice", 0.5, max = 42.0),
                Section("frq", "Free response", 0.5, parts = frqs(4, 10.0)),
            ),
        ),
    )

    fun partsOf(section: Section): List<Part> =
        section.parts.ifEmpty { listOf(Part("score", section.label, section.max)) }

    fun sectionMax(section: Section): Double = partsOf(section).sumOf { it.max.coerceAtLeast(0.0) }

    fun normalizeCutoffs(value: Map<Int, Double?>): Cutoffs {
        fun cutoff(score: Int, fallback: Double): Double {
            val n = value[score]
            return if (n != null && n.isFinite()) n.coerceIn(0.0, 100.0) else fallback
        }
        val out = Cutoffs(
            five = cutoff(5, DEFAULT_CUTOFFS.five),
            four = cutoff(4, DEFAULT_CUTOFFS.four),
            three = cutoff(3, DEFAULT_CUTOFFS.three),
            two = cutoff(2, DEFAULT_CUTOFFS.two),
        )
        if (!(out.five > out.four && out.four > out.three && out.three > out.two)) return DEFAULT_CUTOFFS
        return out
    }

    /** JavaScript `Number()` semantics for the text fields the plugin stores. */
    private fun numberText(raw: String?): Double? {
        if (raw == null) return null
        val trimmed = raw.trim()
        val value = if (trimmed.isEmpty()) 0.0 else trimmed.toDoubleOrNull() ?: return null
        return if (value.isFinite()) value else null
    }

    fun normalizeCutoffText(value: Map<Int, String?>): Cutoffs =
        normalizeCutoffs(value.mapValues { (_, raw) -> numberText(raw) })

    fun estimateScore(composite: Double, cutoffs: Cutoffs): Int = when {
        composite >= cutoffs.five -> 5
        composite >= cutoffs.four -> 4
        composite >= cutoffs.three -> 3
        composite >= cutoffs.two -> 2
        else -> 1
    }

    private fun entered(raw: String?, part: Part): Double? {
        if (raw == null || raw == "") return null
        val value = numberText(raw) ?: return null
        return value.coerceIn(0.0, part.max.coerceAtLeast(0.0))
    }

    fun calculate(
        profile: Profile,
        scores: Map<String, Map<String, String?>>,
        cutoffs: Cutoffs,
    ): Result {
        val normalized = normalizeCutoffs(
            mapOf(5 to cutoffs.five, 4 to cutoffs.four, 3 to cutoffs.three, 2 to cutoffs.two),
        )
        val sections = profile.sections.map { section ->
            val parts = partsOf(section)
            val values = parts.map { entered(scores[section.id]?.get(it.id), it) }
            val complete = values.all { it != null }
            val earned = values.sumOf { it ?: 0.0 }
            val max = sectionMax(section)
            SectionResult(
                id = section.id,
                label = section.label,
                weight = section.weight,
                complete = complete,
                earned = if (complete) earned else null,
                max = max,
                percent = if (complete && max != 0.0) (earned / max) * 100 else null,
                parts = parts.mapIndexed { index, part ->
                    PartResult(part.id, part.label, part.max.coerceAtLeast(0.0), values[index])
                },
            )
        }
        val complete = sections.all { it.complete }
        val rawComposite = if (complete) {
            sections.sumOf { (it.percent ?: 0.0) * it.weight }
        } else {
            null
        }
        val composite = rawComposite?.let { round(it * 10) / 10 }
        val estimated = rawComposite?.let { estimateScore(it, normalized) }
        val range = rawComposite?.let {
            estimateScore(it - 4, normalized) to estimateScore(it + 4, normalized)
        }
        return Result(
            profile = profile,
            cutoffs = normalized,
            sections = sections,
            complete = complete,
            composite = composite,
            estimated = estimated,
            range = range,
        )
    }

    fun requiredForTarget(
        profile: Profile,
        scores: Map<String, Map<String, String?>>,
        target: Int,
        cutoffs: Cutoffs,
    ): TargetPlan? {
        if (target !in 2..5) return null
        val normalized = normalizeCutoffs(
            mapOf(5 to cutoffs.five, 4 to cutoffs.four, 3 to cutoffs.three, 2 to cutoffs.two),
        )
        val cut = normalized.forScore(target)
        val values = profile.sections.map { section ->
            val parts = partsOf(section)
            val enteredValues = parts.map { entered(scores[section.id]?.get(it.id), it) }
            val complete = enteredValues.all { it != null }
            Triple(
                section,
                complete,
                if (complete) {
                    (enteredValues.sumOf { it ?: 0.0 } / sectionMax(section)) * 100
                } else {
                    null
                },
            )
        }
        val requirements = values.map { (section, _, percent) ->
            val others = values.filter { it.first.id != section.id }
            if (!others.all { it.second }) {
                Requirement(
                    sectionId = section.id,
                    label = section.label,
                    possible = null,
                    reason = "Enter the other sections first.",
                )
            } else {
                val subtotal = others.sumOf { (other, _, otherPercent) ->
                    (otherPercent ?: 0.0) * other.weight
                }
                val weight = section.weight
                val neededPercent = if (weight != 0.0) (cut - subtotal) / weight else null
                val max = sectionMax(section)
                val neededPoints = neededPercent?.let { (it / 100) * max }
                Requirement(
                    sectionId = section.id,
                    label = section.label,
                    neededPercent = neededPercent?.let { round(it * 10) / 10 },
                    neededPoints = neededPoints?.let { round(it * 10) / 10 },
                    max = max,
                    possible = neededPercent != null && neededPercent <= 100 && neededPercent >= 0,
                    alreadyEnough = neededPercent != null && neededPercent < 0,
                )
            }
        }
        return TargetPlan(target = target, cutoff = cut, requirements = requirements)
    }

    fun profileById(id: String?): Profile = PROFILES.firstOrNull { it.id == id } ?: PROFILES.first()

    fun format(value: Double?): String =
        if (value == null) "—" else ReferenceUnits.formatNumber(value, 6)
}
