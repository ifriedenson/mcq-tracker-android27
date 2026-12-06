package com.mcq_tracker

import com.mcq_tracker.data.QuestionEntity
import com.mcq_tracker.domain.MissReasons
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MissReasonsTest {
    private fun fields(row: String) = row.split("|")

    @Test
    fun quantitativeSubjectsGetAllTenReasons() {
        val question = QuestionEntity(id = "q", course = "AP Calculus AB")
        assertEquals(10, MissReasons.forQuestion(question).size)
        assertEquals(MissReasons.ALL, MissReasons.forQuestion(question))
        assertTrue(MissReasons.isQuantSubject(question))
    }

    @Test
    fun humanitiesAreNarrowedToTheFiveUniversalReasons() {
        val question = QuestionEntity(id = "q", course = "AP World History", skill = "Trade routes")
        assertEquals(MissReasons.BASE, MissReasons.forQuestion(question))
        assertFalse(MissReasons.isQuantSubject(question))
    }

    @Test
    fun missingSubjectMetadataCountsAsQuantitative() {
        assertTrue(MissReasons.isQuantSubject(QuestionEntity(id = "q")))
        assertEquals(MissReasons.ALL, MissReasons.forQuestion(QuestionEntity(id = "q")))
    }

    @Test
    fun anOldTagOutsideTheNarrowedListIsKept() {
        val question = QuestionEntity(id = "q", course = "History", lastErrorType = "silly mistake")
        val types = MissReasons.forQuestion(question)
        assertEquals(6, types.size)
        assertEquals("silly mistake", types.last())
    }

    @Test
    fun tagUpdatesOnlyTheLatestRow() {
        val history = "2026-12-06T10:00:00|incorrect|30|C|2||\n2026-12-06T10:01:00|incorrect|20|A|3||"
        val tagged = MissReasons.tag(history, "", "misread")
        val rows = tagged.split("\n")
        assertEquals("", fields(rows[0])[5])
        assertEquals("misread", fields(rows[1])[5])
    }

    @Test
    fun tappingTheSameReasonAgainClearsTheTag() {
        val history = "2026-12-06T10:00:00|incorrect|30|C|2||"
        val tagged = MissReasons.tag(history, "", "guessed")
        assertEquals("guessed", fields(tagged)[5])
        val cleared = MissReasons.tag(tagged, "", "")
        assertEquals("", fields(cleared)[5])
    }

    @Test
    fun shortRowsArePaddedBeforeTagging() {
        val tagged = MissReasons.tag("2026-12-06T10:00:00|incorrect", "", "unit error")
        assertEquals("unit error", fields(tagged)[5])
    }

    @Test
    fun anAttemptIdTargetsTheRightRow() {
        val history = "2026-12-06T10:00:00|incorrect|30|C|2||abc\n2026-12-06T10:01:00|incorrect|20|A|3||def"
        val tagged = MissReasons.tag(history, "abc", "sign error")
        val rows = tagged.split("\n")
        assertEquals("sign error", fields(rows[0])[5])
        assertEquals("", fields(rows[1])[5])
    }

    @Test
    fun anUnknownAttemptIdChangesNothing() {
        val history = "2026-12-06T10:00:00|incorrect|30|C|2||abc"
        assertEquals(history, MissReasons.tag(history, "missing", "careless"))
        assertEquals("", MissReasons.tag("", "", "careless"))
    }
}
