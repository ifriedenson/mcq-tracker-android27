package com.mcq_tracker

import com.mcq_tracker.data.QuestionEntity
import com.mcq_tracker.domain.FilterSet
import com.mcq_tracker.domain.Filters
import com.mcq_tracker.domain.SessionMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FiltersTest {
    private val today = "2026-12-06"

    private fun question(
        id: String,
        path: String = "bio/$id.md",
        course: String = "Biology",
        skill: String = "Cells",
        attempts: Int = 0,
        correct: Int = 0,
        result: String = "",
        nextReview: String? = null,
        flagged: Boolean = false,
        error: String = ""
    ) = QuestionEntity(
        id = id,
        path = path,
        course = course,
        skill = skill,
        questionType = "mcq",
        attempts = attempts,
        correctCount = correct,
        result = result,
        nextReview = nextReview,
        flagged = flagged,
        lastErrorType = error
    )

    @Test
    fun folderChainsIncludeEveryParentAndTheVaultRoot() {
        assertEquals(listOf("A", "A/B"), Filters.folderChain("A/B/c.md"))
        assertEquals(listOf("/"), Filters.folderChain("c.md"))
        assertEquals(listOf("/"), Filters.folderChain(""))
    }

    @Test
    fun folderLabelsAreRelativeToTheQuestionFolder() {
        assertEquals("B", Filters.folderLabel("A/B", "A"))
        assertEquals("A/B", Filters.folderLabel("A/B", ""))
        assertEquals("(vault root)", Filters.folderLabel("/", "A"))
    }

    @Test
    fun valuesComeFromPropertiesThePathAndTheLastErrorType() {
        val q = question("q1", path = "A/q1.md", error = "misread")
        assertEquals(listOf("A"), Filters.values(q, "folder"))
        assertEquals(listOf("Biology"), Filters.values(q, "course"))
        assertEquals(listOf("misread"), Filters.values(q, "last_error_type"))
        assertEquals(emptyList<String>(), Filters.values(q, "unit"))
    }

    @Test
    fun valuesInOneFieldAreOrAndFieldsAreAnd() {
        val set = FilterSet(mapOf("course" to listOf("Biology", "Chemistry"), "skill" to listOf("Cells")))
        assertTrue(Filters.matches(question("q1", course = "Biology"), set))
        assertTrue(Filters.matches(question("q2", course = "Chemistry"), set))
        assertFalse(Filters.matches(question("q3", course = "Biology", skill = "Genes"), set))
        assertFalse(Filters.matches(question("q4", course = "Physics"), set))
    }

    @Test
    fun aFolderChoiceIncludesSubfoldersAndTheRootChoice() {
        val folder = FilterSet(mapOf("folder" to listOf("A")))
        assertTrue(Filters.matches(question("q1", path = "A/B/q1.md"), folder))
        assertFalse(Filters.matches(question("q2", path = "C/q2.md"), folder))
        val root = FilterSet(mapOf("folder" to listOf("/")))
        assertTrue(Filters.matches(question("q3", path = "q3.md"), root))
        assertFalse(Filters.matches(question("q4", path = "A/q4.md"), root))
    }

    @Test
    fun emptySetsMatchEverythingAndEmptyExtraSetsAreIgnored() {
        val q = question("q1")
        assertTrue(Filters.matchesAny(q, listOf(FilterSet())))
        assertFalse(Filters.matchesAny(q, listOf(FilterSet(), FilterSet(mapOf("course" to listOf("Nope"))))))
        assertFalse(Filters.matchesAny(q, listOf(FilterSet(mapOf("course" to listOf("Nope"))))))
    }

    @Test
    fun setsAreOrdTogether() {
        val sets = listOf(
            FilterSet(mapOf("course" to listOf("Biology"))),
            FilterSet(mapOf("skill" to listOf("Genes")))
        )
        assertTrue(Filters.matchesAny(question("q1", skill = "Genes"), sets))
        assertTrue(Filters.matchesAny(question("q2", course = "Biology", skill = "Other"), sets))
        assertFalse(Filters.matchesAny(question("q3", course = "Physics", skill = "Other"), sets))
    }

    @Test
    fun optionCountsApplyTheOtherFieldsAndSortNaturally() {
        val questions = listOf(
            question("q1", course = "Course 10"),
            question("q2", course = "Course 2"),
            question("q3", course = "Course 1"),
            question("q4", course = "Course 2", skill = "Genes")
        )
        val all = Filters.optionCounts(questions, FilterSet(), "course")
        assertEquals(listOf("Course 1", "Course 2", "Course 10"), all.map { it.value })
        assertEquals(2, all.first { it.value == "Course 2" }.count)

        val cellsOnly = FilterSet(mapOf("skill" to listOf("Cells")))
        val filtered = Filters.optionCounts(questions, cellsOnly, "course")
        assertEquals(listOf("Course 1", "Course 2", "Course 10"), filtered.map { it.value })
        assertEquals(1, filtered.first { it.value == "Course 2" }.count)
    }

    @Test
    fun togglingAValueAddsThenRemovesItAndDropsEmptyFields() {
        val once = FilterSet().toggle("course", "Biology")
        assertEquals(listOf("Biology"), once.of("course"))
        val twice = once.toggle("course", "Biology")
        assertTrue(twice.isEmpty)
        assertTrue(twice.values.isEmpty())
    }

    @Test
    fun poolSummaryCountsMatchDueNewAndMode() {
        val questions = listOf(
            question("due", attempts = 2, correct = 1, nextReview = "2026-12-05", result = "incorrect"),
            question("new"),
            question("later", attempts = 1, correct = 1, nextReview = "2026-12-20", flagged = true)
        )
        val summary = Filters.summary(questions, listOf(FilterSet()), SessionMode.SMART, today)
        assertEquals(3, summary.match)
        assertEquals(1, summary.due)
        assertEquals(1, summary.newCount)
        assertEquals(3, summary.inMode)

        assertEquals(1, Filters.summary(questions, listOf(FilterSet()), SessionMode.UNSEEN, today).inMode)
        assertEquals(1, Filters.summary(questions, listOf(FilterSet()), SessionMode.DUE, today).inMode)
        assertEquals(1, Filters.summary(questions, listOf(FilterSet()), SessionMode.FLAGGED, today).inMode)
    }

    @Test
    fun summaryHonoursTheFilters() {
        val questions = listOf(
            question("q1", course = "Biology"),
            question("q2", course = "Chemistry")
        )
        val summary = Filters.summary(
            questions,
            listOf(FilterSet(mapOf("course" to listOf("Biology")))),
            SessionMode.SMART,
            today
        )
        assertEquals(1, summary.match)
        assertEquals(1, summary.newCount)
    }

    @Test
    fun encodedSetsRoundTrip() {
        val sets = listOf(
            FilterSet(mapOf("course" to listOf("Biology", "Chemistry"), "folder" to listOf("A"))),
            FilterSet(mapOf("skill" to listOf("Cells")))
        )
        val decoded = Filters.decodeSets(Filters.encodeSets(sets))
        assertEquals(sets, decoded)
        assertEquals(listOf(FilterSet()), Filters.decodeSets(""))
        assertEquals(listOf(FilterSet()), Filters.decodeSets(null))
    }

    @Test
    fun decodingIgnoresUnknownFieldsAndRestoresAtLeastOneSet() {
        val decoded = Filters.decodeSets("course\tBiology\nnonsense\tx")
        assertEquals(1, decoded.size)
        assertEquals(listOf("Biology"), decoded[0].of("course"))
        assertEquals(emptyList<String>(), decoded[0].of("nonsense"))
    }

    @Test
    fun signaturesIgnoreValueAndSetOrderButNotMode() {
        val a = listOf(
            FilterSet(mapOf("course" to listOf("Biology", "Chemistry"))),
            FilterSet(mapOf("skill" to listOf("Cells")))
        )
        val b = listOf(
            FilterSet(mapOf("skill" to listOf("Cells"))),
            FilterSet(mapOf("course" to listOf("Chemistry", "Biology")))
        )
        assertEquals(Filters.signature(a, SessionMode.SMART), Filters.signature(b, SessionMode.SMART))
        assertFalse(Filters.signature(a, SessionMode.SMART) == Filters.signature(a, SessionMode.DUE))
    }
}
