package com.mcq_tracker.domain

import com.mcq_tracker.data.QuestionEntity

/**
 * Port of the Practice view's reference tool (`practice-view.js:2589-2605`,
 * `practice-tools.js:409-473`).
 *
 * The plugin sheet is not keyed to a course, skill or question id: every
 * question gets the same standard SAT math groups. The current question is
 * used only to decide whether the tool is available, because the plugin's
 * `runTool` refuses when no question is on screen.
 */
object PracticeMiniReference {
    data class Item(val name: String, val formula: String)

    data class Group(val group: String, val items: List<Item>)

    data class Sheet(val questionId: String, val groups: List<Group>)

    /** A string key: the panel turns it into words in the user's language. */
    const val INTRO = "practice_reference_sheet_intro"

    /** Group and item names are string keys; the formulas are the same in every language. */
    val GROUPS = listOf(
        Group(
            "ref_group_area",
            listOf(
                Item("ref_area_circle", "A = πr²"),
                Item("ref_circumference", "C = 2πr"),
                Item("ref_area_rectangle", "A = ℓw"),
                Item("ref_area_triangle", "A = ½bh"),
                Item("ref_area_trapezoid", "A = ½(b₁ + b₂)h"),
                Item("ref_arc_length", "s = (θ/360) · 2πr"),
                Item("ref_area_sector", "A = (θ/360) · πr²"),
            ),
        ),
        Group(
            "ref_group_volume",
            listOf(
                Item("ref_rect_solid", "V = ℓwh"),
                Item("ref_cylinder", "V = πr²h"),
                Item("ref_sphere", "V = (4/3)πr³"),
                Item("ref_cone", "V = (1/3)πr²h"),
                Item("ref_pyramid", "V = (1/3)Bh"),
            ),
        ),
        Group(
            "ref_group_right_triangles",
            listOf(
                Item("ref_pythagoras", "a² + b² = c²"),
                Item("ref_triangle_45", "x, x, x√2"),
                Item("ref_triangle_30", "x, x√3, 2x"),
            ),
        ),
        Group(
            "ref_group_angles",
            listOf(
                Item("ref_triangle_angles", "180°"),
                Item("ref_circle_angles", "360° = 2π radians"),
                Item("ref_degrees_radians", "radians = degrees · π/180"),
            ),
        ),
        Group(
            "ref_group_quadratics",
            listOf(
                Item("ref_quadratic_formula", "x = (−b ± √(b² − 4ac)) / 2a"),
                Item("ref_discriminant", "b² − 4ac"),
                Item("ref_vertex", "x = −b / 2a"),
            ),
        ),
        Group(
            "ref_group_exponents",
            listOf(
                Item("ref_product_rule", "xᵃ · xᵇ = xᵃ⁺ᵇ"),
                Item("ref_power_rule", "(xᵃ)ᵇ = xᵃᵇ"),
                Item("ref_exp_growth", "y = a(1 + r)ᵗ"),
                Item("ref_exp_decay", "y = a(1 − r)ᵗ"),
            ),
        ),
        Group(
            "ref_group_statistics",
            listOf(
                Item("ref_mean", "sum of values ÷ number of values"),
                Item("ref_probability", "favorable outcomes ÷ total outcomes"),
                Item("ref_rate", "distance = rate · time"),
            ),
        ),
    )

    /** Null when Practice has no current question, matching the plugin's guard. */
    fun forQuestion(question: QuestionEntity?): Sheet? =
        question?.let { Sheet(questionId = it.id, groups = GROUPS) }
}
