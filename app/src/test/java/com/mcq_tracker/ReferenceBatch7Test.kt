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
            listOf(
                "ref_group_area", "ref_group_volume", "ref_group_right_triangles", "ref_group_angles",
                "ref_group_quadratics", "ref_group_exponents", "ref_group_statistics"
            ),
            first.groups.map { it.group },
        )
    }

    @Test
    fun `the grouped formulas match the plugin's SAT reference sheet`() {
        val first = PracticeMiniReference.GROUPS[0]
        assertEquals("ref_area_circle", first.items[0].name)
        assertEquals("A = πr²", first.items[0].formula)
        assertEquals("ref_area_trapezoid", first.items[4].name)
        assertEquals("A = ½(b₁ + b₂)h", first.items[4].formula)
        assertEquals("ref_area_sector", first.items.last().name)
        assertEquals("A = (θ/360) · πr²", first.items.last().formula)
        assertEquals(
            listOf("V = ℓwh", "V = πr²h", "V = (4/3)πr³", "V = (1/3)πr²h", "V = (1/3)Bh"),
            PracticeMiniReference.GROUPS[1].items.map { it.formula },
        )
        assertEquals("ref_triangle_45", PracticeMiniReference.GROUPS[2].items[1].name)
        assertEquals("x, x, x√2", PracticeMiniReference.GROUPS[2].items[1].formula)
        assertEquals("ref_triangle_30", PracticeMiniReference.GROUPS[2].items[2].name)
        assertEquals("x = (−b ± √(b² − 4ac)) / 2a", PracticeMiniReference.GROUPS[4].items[0].formula)
        assertEquals("y = a(1 − r)ᵗ", PracticeMiniReference.GROUPS[5].items[3].formula)
        assertEquals("sum of values ÷ number of values", PracticeMiniReference.GROUPS[6].items[0].formula)
        assertTrue(PracticeMiniReference.GROUPS.all { group -> group.items.all { it.name.isNotBlank() && it.formula.isNotBlank() } })
        assertEquals(
            listOf(
                "ref_area_circle=A = πr²",
                "ref_circumference=C = 2πr",
                "ref_area_rectangle=A = ℓw",
                "ref_area_triangle=A = ½bh",
                "ref_area_trapezoid=A = ½(b₁ + b₂)h",
                "ref_arc_length=s = (θ/360) · 2πr",
                "ref_area_sector=A = (θ/360) · πr²",
                "ref_rect_solid=V = ℓwh",
                "ref_cylinder=V = πr²h",
                "ref_sphere=V = (4/3)πr³",
                "ref_cone=V = (1/3)πr²h",
                "ref_pyramid=V = (1/3)Bh",
                "ref_pythagoras=a² + b² = c²",
                "ref_triangle_45=x, x, x√2",
                "ref_triangle_30=x, x√3, 2x",
                "ref_triangle_angles=180°",
                "ref_circle_angles=360° = 2π radians",
                "ref_degrees_radians=radians = degrees · π/180",
                "ref_quadratic_formula=x = (−b ± √(b² − 4ac)) / 2a",
                "ref_discriminant=b² − 4ac",
                "ref_vertex=x = −b / 2a",
                "ref_product_rule=xᵃ · xᵇ = xᵃ⁺ᵇ",
                "ref_power_rule=(xᵃ)ᵇ = xᵃᵇ",
                "ref_exp_growth=y = a(1 + r)ᵗ",
                "ref_exp_decay=y = a(1 − r)ᵗ",
                "ref_mean=sum of values ÷ number of values",
                "ref_probability=favorable outcomes ÷ total outcomes",
                "ref_rate=distance = rate · time",
            ),
            PracticeMiniReference.GROUPS.flatMap { group -> group.items.map { "${it.name}=${it.formula}" } },
        )
        assertEquals("practice_reference_sheet_intro", PracticeMiniReference.INTRO)
    }
}
