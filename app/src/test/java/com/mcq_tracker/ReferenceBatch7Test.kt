package com.mcq_tracker

import com.mcq_tracker.data.QuestionEntity
import com.mcq_tracker.domain.PracticeMiniReference
import com.mcq_tracker.ui.SessionState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReferenceBatch7Test {
    private val question = QuestionEntity(
        id = "q1",
        course = "SAT Math",
        skill = "Quadratics",
        stem = "Solve x² - 5x + 6 = 0.",
    )

    @Test
    fun `the sheet is unavailable without a current Practice question`() {
        assertNull(PracticeMiniReference.forQuestion(null))
        assertNull(PracticeMiniReference.forQuestion(SessionState().current))
    }

    @Test
    fun `the Practice hook uses the live current question`() {
        val state = SessionState(current = question, questions = listOf(question))
        val sheet = PracticeMiniReference.forQuestion(state.current)
        assertNotNull(sheet)
        assertEquals("q1", sheet!!.questionId)
        assertEquals(PracticeMiniReference.GROUPS, sheet.groups)
    }

    @Test
    fun `the sheet is static for every question and blank context still gets it`() {
        val blank = question.copy(id = "q2", course = "", skill = "", domain = "", unit = "")
        val first = PracticeMiniReference.forQuestion(question)!!
        val second = PracticeMiniReference.forQuestion(blank)!!
        assertEquals(first.groups, second.groups)
        assertEquals(7, first.groups.size)
        assertEquals(28, first.groups.sumOf { it.items.size })
        assertEquals(listOf(7, 5, 3, 3, 3, 4, 3), first.groups.map { it.items.size })
        assertEquals(
            listOf("Area and circumference", "Volume", "Right triangles", "Angles", "Quadratics", "Exponents and growth", "Statistics"),
            first.groups.map { it.group },
        )
    }

    @Test
    fun `the grouped formulas match the plugin's SAT reference sheet`() {
        val first = PracticeMiniReference.GROUPS[0]
        assertEquals("Area of a circle", first.items[0].name)
        assertEquals("A = πr²", first.items[0].formula)
        assertEquals("Area of a trapezoid", first.items[4].name)
        assertEquals("A = ½(b₁ + b₂)h", first.items[4].formula)
        assertEquals("Area of a sector", first.items.last().name)
        assertEquals("A = (θ/360) · πr²", first.items.last().formula)
        assertEquals(
            listOf("V = ℓwh", "V = πr²h", "V = (4/3)πr³", "V = (1/3)πr²h", "V = (1/3)Bh"),
            PracticeMiniReference.GROUPS[1].items.map { it.formula },
        )
        assertEquals("45°–45°–90° sides", PracticeMiniReference.GROUPS[2].items[1].name)
        assertEquals("x, x, x√2", PracticeMiniReference.GROUPS[2].items[1].formula)
        assertEquals("30°–60°–90° sides", PracticeMiniReference.GROUPS[2].items[2].name)
        assertEquals("x = (−b ± √(b² − 4ac)) / 2a", PracticeMiniReference.GROUPS[4].items[0].formula)
        assertEquals("y = a(1 − r)ᵗ", PracticeMiniReference.GROUPS[5].items[3].formula)
        assertEquals("sum of values ÷ number of values", PracticeMiniReference.GROUPS[6].items[0].formula)
        assertTrue(PracticeMiniReference.GROUPS.all { group -> group.items.all { it.name.isNotBlank() && it.formula.isNotBlank() } })
        assertEquals(
            listOf(
                "Area of a circle=A = πr²",
                "Circumference of a circle=C = 2πr",
                "Area of a rectangle=A = ℓw",
                "Area of a triangle=A = ½bh",
                "Area of a trapezoid=A = ½(b₁ + b₂)h",
                "Arc length=s = (θ/360) · 2πr",
                "Area of a sector=A = (θ/360) · πr²",
                "Rectangular solid=V = ℓwh",
                "Cylinder=V = πr²h",
                "Sphere=V = (4/3)πr³",
                "Cone=V = (1/3)πr²h",
                "Pyramid=V = (1/3)Bh",
                "Pythagorean theorem=a² + b² = c²",
                "45°–45°–90° sides=x, x, x√2",
                "30°–60°–90° sides=x, x√3, 2x",
                "Angles in a triangle=180°",
                "Angles in a circle=360° = 2π radians",
                "Degrees to radians=radians = degrees · π/180",
                "Quadratic formula=x = (−b ± √(b² − 4ac)) / 2a",
                "Discriminant=b² − 4ac",
                "Vertex x-value=x = −b / 2a",
                "Product rule=xᵃ · xᵇ = xᵃ⁺ᵇ",
                "Power rule=(xᵃ)ᵇ = xᵃᵇ",
                "Exponential growth=y = a(1 + r)ᵗ",
                "Exponential decay=y = a(1 − r)ᵗ",
                "Mean=sum of values ÷ number of values",
                "Probability=favorable outcomes ÷ total outcomes",
                "Rate=distance = rate · time",
            ),
            PracticeMiniReference.GROUPS.flatMap { group -> group.items.map { "${it.name}=${it.formula}" } },
        )
        assertEquals(
            "Standard SAT math reference formulas, available offline. The Reference module has longer sheets.",
            PracticeMiniReference.INTRO,
        )
    }
}
