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

    val GROUPS = listOf(
        Group(
            "Area and circumference",
            listOf(
                Item("Area of a circle", "A = πr²"),
                Item("Circumference of a circle", "C = 2πr"),
                Item("Area of a rectangle", "A = ℓw"),
                Item("Area of a triangle", "A = ½bh"),
                Item("Area of a trapezoid", "A = ½(b₁ + b₂)h"),
                Item("Arc length", "s = (θ/360) · 2πr"),
                Item("Area of a sector", "A = (θ/360) · πr²"),
            ),
        ),
        Group(
            "Volume",
            listOf(
                Item("Rectangular solid", "V = ℓwh"),
                Item("Cylinder", "V = πr²h"),
                Item("Sphere", "V = (4/3)πr³"),
                Item("Cone", "V = (1/3)πr²h"),
                Item("Pyramid", "V = (1/3)Bh"),
            ),
        ),
        Group(
            "Right triangles",
            listOf(
                Item("Pythagorean theorem", "a² + b² = c²"),
                Item("45°–45°–90° sides", "x, x, x√2"),
                Item("30°–60°–90° sides", "x, x√3, 2x"),
            ),
        ),
        Group(
            "Angles",
            listOf(
                Item("Angles in a triangle", "180°"),
                Item("Angles in a circle", "360° = 2π radians"),
                Item("Degrees to radians", "radians = degrees · π/180"),
            ),
        ),
        Group(
            "Quadratics",
            listOf(
                Item("Quadratic formula", "x = (−b ± √(b² − 4ac)) / 2a"),
                Item("Discriminant", "b² − 4ac"),
                Item("Vertex x-value", "x = −b / 2a"),
            ),
        ),
        Group(
            "Exponents and growth",
            listOf(
                Item("Product rule", "xᵃ · xᵇ = xᵃ⁺ᵇ"),
                Item("Power rule", "(xᵃ)ᵇ = xᵃᵇ"),
                Item("Exponential growth", "y = a(1 + r)ᵗ"),
                Item("Exponential decay", "y = a(1 − r)ᵗ"),
            ),
        ),
        Group(
            "Statistics",
            listOf(
                Item("Mean", "sum of values ÷ number of values"),
                Item("Probability", "favorable outcomes ÷ total outcomes"),
                Item("Rate", "distance = rate · time"),
            ),
        ),
    )

    /** Null when Practice has no current question, matching the plugin's guard. */
    fun forQuestion(question: QuestionEntity?): Sheet? =
        question?.let { Sheet(questionId = it.id, groups = GROUPS) }
}
