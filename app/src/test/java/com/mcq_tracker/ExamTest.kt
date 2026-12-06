package com.mcq_tracker

import com.mcq_tracker.data.QuestionEntity
import com.mcq_tracker.domain.Codec
import com.mcq_tracker.domain.Exam
import com.mcq_tracker.domain.PackedExam
import com.mcq_tracker.domain.PackedItem
import com.mcq_tracker.domain.QuestionMode
import com.mcq_tracker.domain.SectionSpec
import com.mcq_tracker.domain.SessionMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExamTest {
    private fun question(type: String = QuestionMode.MCQ) = QuestionEntity(
        id = "q1",
        questionType = type,
        answer = if (type == QuestionMode.SELF) "" else "B",
        pairsJson = if (type == QuestionMode.MATCH) {
            Codec.pack(listOf(listOf("L1", "R1"), listOf("L2", "R2")))
        } else ""
    )

    @Test
    fun sectionsFitTheRequestedTotalsWithoutLosingTheirShape() {
        val fitted = Exam.normalizeSections(
            listOf(SectionSpec("Reading", 20, 10), SectionSpec("Writing", 20, 10)),
            totalCount = 25,
            totalMinutes = 30
        )
        assertEquals(listOf(20, 5), fitted.map { it.count })
        assertEquals(listOf(10, 20), fitted.map { it.minutes })
        assertEquals(listOf("Reading", "Writing"), fitted.map { it.name })
    }

    @Test
    fun sectionsAreLeftAloneWhenTheyAlreadyFit() {
        val fitted = Exam.normalizeSections(
            listOf(SectionSpec("A", 3, 4), SectionSpec("B", 7, 8)),
            totalCount = 10,
            totalMinutes = 12
        )
        assertEquals(listOf(3, 7), fitted.map { it.count })
        assertEquals(listOf(4, 8), fitted.map { it.minutes })
    }

    @Test
    fun sectionBoundsAndEndTimesFollowTheClock() {
        val started = 1_000_000L
        val sections = Exam.buildSections(
            12,
            listOf(SectionSpec("A", 5, 10), SectionSpec("B", 5, 5)),
            started
        )
        assertEquals(2, sections.size)
        assertEquals(0 to 5, sections[0].start to sections[0].end)
        assertEquals(5 to 12, sections[1].start to sections[1].end)
        assertEquals(started + 10 * 60_000L, sections[0].endAt)
        assertEquals(started + 15 * 60_000L, sections[1].endAt)
        assertEquals(0, Exam.sectionAt(sections, 4))
        assertEquals(1, Exam.sectionAt(sections, 5))
        assertEquals(1, Exam.sectionAt(sections, 11))
        assertEquals(1, Exam.sectionAt(sections, 99))
    }

    @Test
    fun questionRangeIsOneBasedInclusive() {
        val items = (1..10).toList()
        assertEquals(listOf(3, 4, 5), Exam.sliceRange(items, 3, 5))
        assertEquals(listOf(3, 4, 5, 6, 7, 8, 9, 10), Exam.sliceRange(items, 3, 0))
        assertEquals(emptyList<Int>(), Exam.sliceRange(items, 8, 4))
        assertEquals(emptyList<Int>(), Exam.sliceRange(items, 20, 30))
    }

    @Test
    fun blankItemsAreNotAnsweredAndMatchingNeedsEveryRow() {
        assertFalse(Exam.itemAnswered(question(), ""))
        assertTrue(Exam.itemAnswered(question(), "B"))
        val match = question(QuestionMode.MATCH)
        assertFalse(Exam.itemAnswered(match, "[0,-1]"))
        assertFalse(Exam.itemAnswered(match, "[0]"))
        assertTrue(Exam.itemAnswered(match, "[0,1]"))
        assertFalse(Exam.itemAnswered(match, ""))
    }

    @Test
    fun packedTestRoundTripsIncludingOddAnswers() {
        val packed = PackedExam(
            specs = listOf(SectionSpec("Reading | Part 1", 2, 7)),
            ends = listOf(123_456L),
            idx = 1,
            sectionIdx = 1,
            startedAt = 1000L,
            deadline = 2000L,
            allowedSeconds = 60,
            mode = SessionMode.DUE,
            from = 1,
            to = 5,
            passScore = 80,
            items = listOf(
                PackedItem("q1", "A|B\nC", 2, true, 12.5),
                PackedItem("q2", "[0,1]", 0, false, 0.0)
            )
        )
        val restored = Exam.unpack(Exam.pack(packed))
        assertEquals(packed.specs, restored?.specs)
        assertEquals(packed.ends, restored?.ends)
        assertEquals(1, restored?.idx)
        assertEquals(1, restored?.sectionIdx)
        assertEquals(SessionMode.DUE, restored?.mode)
        assertEquals(5, restored?.to)
        assertEquals(80, restored?.passScore)
        assertEquals(packed.items, restored?.items)
    }

    @Test
    fun brokenPackedTestsAreIgnored() {
        assertNull(Exam.unpack(null))
        assertNull(Exam.unpack(""))
        assertNull(Exam.unpack("v1\nbroken"))
        assertNull(Exam.unpack("v1\n0|0|1000|2000|60|1|0|MIXED"))
    }

    @Test
    fun blueprintsRoundTripSectionsWithSeparatorsInTheName() {
        val sections = listOf(SectionSpec("A | B", 3, 4), SectionSpec("Second", 7, 8))
        assertEquals(sections, Exam.decodeSections(Exam.encodeSections(sections)))
        assertEquals(emptyList<SectionSpec>(), Exam.decodeSections(""))
        assertEquals(emptyList<SectionSpec>(), Exam.decodeSections(null))
    }

    @Test
    fun sectionTotalsClampToThePluginsLimits() {
        assertEquals(200, Exam.totalCount(listOf(SectionSpec("A", 500, 1))))
        assertEquals(300, Exam.totalMinutes(listOf(SectionSpec("A", 1, 900))))
    }
}
