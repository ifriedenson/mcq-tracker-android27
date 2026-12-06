package com.mcq_tracker

import com.mcq_tracker.parser.NoteSections
import com.mcq_tracker.parser.ObsidianParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ObsidianParserTest {
    private val note = """
        ---
        course: AP Biology
        skill: Photosynthesis
        difficulty: medium
        question_type: mcq
        choices: 3
        answer: B
        stimulus_id: P12-S01
        ---

        ## Stimulus

        Stroma pH rises to 8 during the light reactions.

        ## Question

        Which carrier is directly affected?

        ## Answer Choices

        - A. NADP+ reductase
          (thylakoid membrane)
        - B. ATP synthase
        - C. Plastocyanin

        ## Answer

        Correct Answer: B

        ATP synthase uses the proton gradient.
    """.trimIndent()

    @Test
    fun readsPropertiesSectionsAndChoices() {
        val parsed = ObsidianParser.parse("q12", note)
        assertEquals("AP Biology", parsed.course)
        assertEquals("Photosynthesis", parsed.skill)
        assertEquals("medium", parsed.difficulty)
        assertEquals("B", parsed.answer)
        assertEquals("P12-S01", parsed.stimulusId)
        assertEquals(3, parsed.choices.size)
        assertEquals("A", parsed.choices[0].letter)
        assertEquals("NADP+ reductase (thylakoid membrane)", parsed.choices[0].text)
        assertTrue(parsed.stimulus.contains("Stroma pH"))
        assertEquals("Which carrier is directly affected?", parsed.stem)
        assertFalse(parsed.explanation.contains("[!answer]"))
        assertTrue(parsed.explanation.contains("proton gradient"))
        assertEquals("mcq", parsed.questionType)
    }

    @Test
    fun readsBlockListProperties() {
        val text = """
            ---
            course: Biology
            tags:
              - exam
              - unit3
            answer: A
            question_type: mcq
            ---

            ## Question
            Pick one.

            ## Answer Choices
            - A. one
            - B. two
        """.trimIndent()
        val parsed = ObsidianParser.parseNote(text)
        assertEquals(listOf("exam", "unit3"), parsed.list("tags"))
        assertEquals("exam,unit3", parsed.text("tags"))
    }

    @Test
    fun infersSelectAllAndTrueFalseAndWritten() {
        val multi = """
            ---
            question_type: select-all-that-apply
            answer: A, C
            ---

            ## Question
            Which two?

            ## Answer Choices
            - A. one
            - B. two
            - C. three
        """.trimIndent()
        assertEquals("multi", ObsidianParser.parse("m", multi).questionType)

        val tf = """
            ---
            question_type: tf
            answer: True
            ---

            ## Question
            The sky is blue.
        """.trimIndent()
        assertEquals("tf", ObsidianParser.parse("t", tf).questionType)

        val spr = """
            ---
            question_type: spr
            answer: 3/4
            tolerance: 2
            tolerance_type: percent
            units: kg
            ---

            ## Question
            Give the mass.
        """.trimIndent()
        val written = ObsidianParser.parse("s", spr)
        assertEquals("spr", written.questionType)
        assertEquals(2.0, written.tolerance!!, 0.0001)
        assertEquals("percent", written.toleranceType)
        assertEquals("kg", written.units)
    }

    @Test
    fun readsMatchingPairs() {
        val text = """
            ---
            question_type: matching
            ---

            ## Question
            Match each term.

            ## Pairs
            - Osmosis :: water movement
            - Diffusion :: solute movement
        """.trimIndent()
        val parsed = ObsidianParser.parse("p", text)
        assertEquals("match", parsed.questionType)
        assertEquals(2, parsed.pairs.size)
        assertEquals("water movement", parsed.pairs[0].second)
    }

    @Test
    fun answerKeyFormatsAndSectionFallbacks() {
        val sectionOnly = """
            ## Question
            Pick one.

            ## Answer Choices
            - A. one
            - B. two

            ## Answer

            **Answer:** B
        """.trimIndent()
        assertEquals("B", ObsidianParser.parse("a", sectionOnly).answer)

        val setFromSection = """
            ## Question
            Which?

            ## Answer Choices
            - A. one
            - B. two
            - C. three

            ## Answer

            Answers: A, C
        """.trimIndent()
        assertEquals("A, C", ObsidianParser.parse("b", setFromSection).answer)

        val trueFalse = """
            ## Question
            True or false?

            ## Answer

            Correct Answer: False
        """.trimIndent()
        assertEquals("False", ObsidianParser.parse("c", trueFalse).answer)
    }

    @Test
    fun rejoinsHardWrappedStimulusParagraphs() {
        val text = """
            ## Stimulus
            > The first sentence runs to the edge of the page and
            >
            > continues on the next line.
            >
            > A second paragraph starts here and also runs to the edge of
            >
            > the page before it ends.
        """.trimIndent()
        val sections = NoteSections.parse(text)
        assertTrue(sections.stimulus.contains("page and continues"))
    }
}
