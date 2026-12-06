package com.mcq_tracker

import com.mcq_tracker.data.QuestionEntity
import com.mcq_tracker.domain.ExpressionEquivalence
import com.mcq_tracker.domain.NumericGrading
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The plugin's `polynomial.js` contract: only one-variable polynomial
 * identities are accepted, and every unsupported or domain-changing expression
 * is refused rather than simplified or sampled.
 */
class ExpressionEquivalenceTest {
    private fun accepted(left: String, right: String) {
        assertTrue("$left should equal $right", ExpressionEquivalence.equivalent(left, right))
        assertTrue("$right should equal $left", ExpressionEquivalence.equivalent(right, left))
    }

    private fun refused(left: String, right: String) {
        assertFalse("$left must not equal $right", ExpressionEquivalence.equivalent(left, right))
        assertFalse("$right must not equal $left", ExpressionEquivalence.equivalent(right, left))
    }

    @Test
    fun expandedPolynomialIdentitiesAreAccepted() {
        accepted("x^2 - 1", "(x-1)(x+1)")
        accepted("x² - 1", "(x + 1)(x - 1)")
        accepted("x^2 + 2x + 1", "(x+1)^2")
        accepted("2(x + 3)", "2x + 6")
        accepted("x/2 + x/2", "x")
        accepted("(x + 1)(x + 1) - x", "x^2 + x + 1")
        accepted("3x² - 2", "-2 + 3x²")
    }

    @Test
    fun thePluginNormalisationIsExact() {
        accepted("x²", "x^2")
        accepted("x**2", "x^2")
        accepted("2×x", "2x")
        accepted("2·x", "2*x")
        accepted("x÷2", "x/2")
        accepted("\$x\$", "x")
        accepted("\\left(x+1\\right)", "x+1")
    }

    @Test
    fun aWrongPolynomialIsRefused() {
        refused("x^2 - 1", "(x-1)(x+2)")
        refused("x + 1", "x - 1")
        refused("2x", "3x")
        refused("x^2", "x^3")
    }

    @Test
    fun atLeastOneSideMustNameX() {
        refused("8", "2^3")
        refused("x", "8")
        refused("2x", "2")
        refused("0", "0")
    }

    @Test
    fun aConstantExpressionIsNotAnXAnswer() {
        refused("x^0", "1")
        refused("x - x", "0")
        refused("x/x", "1")
    }

    @Test
    fun divisionByAnExpressionContainingXIsRefused() {
        refused("x^2 - 1", "1/x")
        refused("x", "x/x")
        refused("x", "x/(x-x)")
        accepted("x", "x/(1)")
    }

    @Test
    fun divisionByZeroIsRefused() {
        refused("x", "x/0")
        refused("x", "x/(2-2)")
        refused("x", "x/0.0")
    }

    @Test
    fun unsupportedCharactersAndFunctionsAreRefused() {
        refused("x", "sin(x)")
        refused("x", "sqrt(x)")
        refused("x", "log(x)")
        refused("x", "x!")
        refused("x", "x = 1")
        refused("x", "x + y")
        refused("x", "x + π")
    }

    @Test
    fun missingOrExtraParenthesesAreRefused() {
        refused("x", "(x+1")
        refused("x", "x+1)")
        refused("x", "((x)")
        refused("x", ")x(")
    }

    @Test
    fun malformedNumbersAreRefused() {
        refused("x", "1..2x")
        refused("x", "x + 1e")
        refused("x", "x + .")
        refused("x", "x + 1e9999")
    }

    @Test
    fun negativeFractionalAndOutOfRangePowersAreRefused() {
        refused("x", "x^-1")
        refused("x⁻¹", "x^-1")
        refused("x", "x^1.5")
        refused("x", "x^(1/2)")
        refused("x", "x^13")
        refused("x", "x^(x)")
        refused("x", "x^x")
    }

    @Test
    fun expandedDegreeAboveTwelveIsRefused() {
        refused("x^12", "x^6 * x^7")
        refused("x^12", "(x^3)^5")
        refused("x", "(x^7)^2")
    }

    @Test
    fun anEmptyOrIncompleteExpressionIsRefused() {
        refused("x", "")
        refused("x", "   ")
        refused("x", "+")
        refused("x", "x +")
        refused("x", "*x")
        refused("", "")
    }

    @Test
    fun gradingAcceptsAnEquivalentTextAnswerWithThePluginWording() {
        val spec = com.mcq_tracker.domain.NumericSpec(answer = "x^2 - 1")
        val result = NumericGrading.grade("spr", spec, "(x-1)(x+1)")
        assertEquals(true, result?.correct)
        assertEquals("Equivalent to x^2 - 1: (x-1)(x+1)", result?.interpreted)
        assertEquals("The expression expands to the same polynomial.", result?.reason)
    }

    @Test
    fun gradingDoesNotPassAWrongOrUndecidableExpressionSilently() {
        val spec = com.mcq_tracker.domain.NumericSpec(answer = "x^2 - 1")
        for (bad in listOf("(x-1)(x+2)", "1/x", "sin(x)", "x/x", "x^13", "x +")) {
            val result = NumericGrading.grade("spr", spec, bad)
            assertEquals("$bad must not be accepted", false, result?.correct)
            assertFalse("$bad must explain a refusal", result?.reason.orEmpty().contains("same polynomial"))
        }
    }

    @Test
    fun aNumericAnswerIsStillReadAsANumber() {
        val spec = com.mcq_tracker.domain.NumericSpec(answer = "8")
        val result = NumericGrading.grade("spr", spec, "8")
        assertEquals(true, result?.correct)
        assertEquals("Exact match for 8.", result?.reason)
    }

    @Test
    fun textQuestionWithoutXKeepsTheStoredTextMessage() {
        val spec = com.mcq_tracker.domain.NumericSpec(answer = "mitochondria")
        val result = NumericGrading.grade("spr", spec, "nucleus")
        assertEquals(false, result?.correct)
        assertEquals("The stored answer is text, not a number.", result?.reason)
    }

    @Test
    fun theRawExpressionIsStillKeptForTheResultScreen() {
        val spec = com.mcq_tracker.domain.NumericSpec(answer = "x^2 - 1")
        val result = NumericGrading.grade("spr", spec, "(x + 1)(x - 1)")
        assertEquals("Equivalent to x^2 - 1: (x + 1)(x - 1)", result?.interpreted)
    }

    @Test
    fun questionOverloadCanUseTheSameRules() {
        val question = QuestionEntity(id = "q", answer = "x^2 + 2x + 1", questionType = "spr")
        val result = NumericGrading.grade(question.questionType, question.numericSpec(), "(x+1)^2")
        assertEquals(true, result?.correct)
    }
}
