package com.mcq_tracker

import com.mcq_tracker.domain.AnswerTypes
import com.mcq_tracker.domain.Choice
import com.mcq_tracker.domain.Matching
import com.mcq_tracker.domain.NumericGrading
import com.mcq_tracker.domain.NumericSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GradingTest {
    private fun spec(
        answer: String,
        accepted: String = "",
        unit: String = "",
        tolerance: Double? = null,
        toleranceType: String = "",
        sigFigs: Int? = null,
        sigFigsMode: String = ""
    ) = NumericSpec(answer, accepted, "", unit, tolerance, toleranceType, sigFigs, sigFigsMode)

    @Test
    fun multipleChoiceComparesLettersIgnoringCase() {
        val result = NumericGrading.grade("mcq", spec("B"), "b")!!
        assertTrue(result.correct)
        assertFalse(NumericGrading.grade("mcq", spec("B"), "C")!!.correct)
    }

    @Test
    fun selectAllReportsMissingAndExtra() {
        val missing = NumericGrading.grade("multi", spec("A, C"), "A")!!
        assertFalse(missing.correct)
        assertTrue(missing.reason.contains("Missing C"))

        val extra = NumericGrading.grade("multi", spec("A, C"), "A, B, C")!!
        assertFalse(extra.correct)
        assertTrue(extra.reason.contains("Extra B"))

        assertTrue(NumericGrading.grade("multi", spec("A, C"), "C, A")!!.correct)
    }

    @Test
    fun trueFalseNormalizesWordsAndLetters() {
        assertTrue(NumericGrading.grade("tf", spec("True"), "T")!!.correct)
        assertTrue(NumericGrading.grade("tf", spec("False"), "no")!!.correct)
        assertFalse(NumericGrading.grade("tf", spec("True"), "false")!!.correct)
        assertEquals("True", AnswerTypes.normalizeTrueFalse("A", listOf(Choice("A", "True"), Choice("B", "False"))))
    }

    @Test
    fun writtenAnswersAcceptFractionsDecimalsAndPercent() {
        assertTrue(NumericGrading.grade("spr", spec("3/4"), "0.75")!!.correct)
        assertTrue(NumericGrading.grade("spr", spec("0.75"), "3/4")!!.correct)
        assertTrue(NumericGrading.grade("spr", spec("50%"), "0.5")!!.correct)
        assertTrue(NumericGrading.grade("spr", spec("0.5"), "50%")!!.correct)
        assertTrue(NumericGrading.grade("spr", spec("1 1/2"), "1.5")!!.correct)
        assertTrue(NumericGrading.grade("spr", spec("3.2e-3"), "0.0032")!!.correct)
    }

    @Test
    fun toleranceSupportsAbsoluteRelativeAndPercent() {
        assertTrue(NumericGrading.grade("spr", spec("100", tolerance = 2.0, toleranceType = "absolute"), "102")!!.correct)
        assertFalse(NumericGrading.grade("spr", spec("100", tolerance = 2.0, toleranceType = "absolute"), "103")!!.correct)
        assertTrue(NumericGrading.grade("spr", spec("100", tolerance = 5.0, toleranceType = "percent"), "104.9")!!.correct)
        assertFalse(NumericGrading.grade("spr", spec("100", tolerance = 5.0, toleranceType = "percent"), "106")!!.correct)
        assertTrue(NumericGrading.grade("spr", spec("2", tolerance = 0.1, toleranceType = "relative"), "2.19")!!.correct)
    }

    @Test
    fun rangesAcceptInsideAndRejectOutside() {
        assertTrue(NumericGrading.grade("spr", spec("[1.2, 1.4]"), "1.3")!!.correct)
        assertFalse(NumericGrading.grade("spr", spec("[1.2, 1.4]"), "1.5")!!.correct)
        assertTrue(NumericGrading.grade("spr", spec("1.2 to 1.4"), "1.2")!!.correct)
    }

    @Test
    fun unitsConvertOrRejectIncompatibleDimensions() {
        assertTrue(NumericGrading.grade("spr", spec("1 km"), "1000 m")!!.correct)
        assertTrue(NumericGrading.grade("spr", spec("1 m"), "100 cm")!!.correct)
        val wrongDimension = NumericGrading.grade("spr", spec("1 kg"), "5 m")!!
        assertFalse(wrongDimension.correct)
        assertTrue(wrongDimension.reason.contains("not compatible"))
    }

    @Test
    fun significantFiguresAreEnforcedWhenDeclared() {
        val required = NumericGrading.grade("spr", spec("3.20", sigFigs = 3, sigFigsMode = "at_least"), "3.2")!!
        assertFalse(required.correct)
        assertTrue(required.reason.contains("at least 3"))
        assertTrue(NumericGrading.grade("spr", spec("3.20", sigFigs = 3), "3.200")!!.correct)
    }

    @Test
    fun writtenTextAnswersIgnoreCaseArticlesAndPunctuation() {
        assertTrue(NumericGrading.grade("spr", spec("mitochondria"), "the Mitochondria.")!!.correct)
        assertTrue(NumericGrading.grade("spr", spec("NADP+ reductase"), "NADP+ reductase")!!.correct)
    }

    @Test
    fun acceptedAnswersAreAlternatives() {
        assertTrue(NumericGrading.grade("spr", spec("4", accepted = "4.0|four"), "four")!!.correct)
        assertTrue(NumericGrading.grade("spr", spec("4", accepted = "4.0|four"), "4.0")!!.correct)
    }

    @Test
    fun noAnswerKeyReturnsNullForSelfGrading() {
        assertNull(NumericGrading.grade("mcq", spec(""), "A"))
    }

    @Test
    fun matchingGradesEveryRow() {
        val pairs = listOf("Osmosis" to "water movement", "Diffusion" to "solute movement")
        assertTrue(Matching.grade(pairs, "[0,1]").correct)
        val swapped = Matching.grade(pairs, "[1,0]")
        assertFalse(swapped.correct)
        assertTrue(swapped.reason.contains("2 pairs"))
    }

    @Test
    fun matchingOptionsShuffleExactlyLikeThePluginSeed() {
        // Expected orders produced by src/matching.js shuffleForSeed.
        assertEquals(listOf(1, 3, 0, 2), Matching.shuffleForSeed(listOf(0, 1, 2, 3), "osmosis-note"))
        assertEquals(listOf(1, 3, 2, 0), Matching.shuffleForSeed(listOf(0, 1, 2, 3), "q1"))
        assertEquals(listOf(3, 1, 2, 0), Matching.shuffleForSeed(listOf(0, 1, 2, 3), "2026-12-06"))
        assertEquals(listOf(1, 0), Matching.shuffleForSeed(listOf(0, 1), "osmosis-note"))
        assertEquals(listOf(0, 1), Matching.shuffleForSeed(listOf(0, 1), "anything"))
    }

    @Test
    fun shuffleIsStableAndKeepsEveryIndex() {
        val list = listOf(0, 1, 2, 3, 4)
        assertEquals(Matching.shuffleForSeed(list, "note"), Matching.shuffleForSeed(list, "note"))
        assertEquals(list.toSet(), Matching.shuffleForSeed(list, "note").toSet())
    }

    @Test
    fun choiceSetParsesTheFormsNotesUse() {
        assertEquals(listOf("A", "C"), AnswerTypes.parseChoiceSet("A, C"))
        assertEquals(listOf("A", "C"), AnswerTypes.parseChoiceSet("A/C"))
        assertEquals(listOf("A", "C"), AnswerTypes.parseChoiceSet("A and C"))
        assertEquals(listOf("A", "C"), AnswerTypes.parseChoiceSet("AC"))
    }
}
