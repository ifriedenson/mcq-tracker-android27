package com.mcq_tracker

import com.mcq_tracker.data.QuestionEntity
import com.mcq_tracker.domain.Codec
import com.mcq_tracker.domain.MasteryPicker
import com.mcq_tracker.domain.QuestionQueue
import com.mcq_tracker.domain.SessionMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Port of the plugin's pick-mode suite (`tests/filters.test.js`,
 * `tests/mastery-picker.test.js`) plus one case for every mode predicate.
 */
class PickModesTest {
    private val today = "2026-11-03"
    private val missDate = "2026-10-30"

    private fun q(
        path: String,
        course: String = "",
        unit: String = "",
        skill: String = "",
        test: String = "",
        section: String = "",
        topic: String = "",
        subtopic: String = "",
        exam: String = "",
        tags: List<String> = emptyList(),
        difficulty: String = "",
        questionType: String = "mcq",
        declaredType: String = "",
        sourceNote: String = "",
        attempts: Int = 0,
        correct: Int = 0,
        streak: Int = 0,
        result: String = "",
        nextReview: String? = null,
        flagged: Boolean = false,
        history: List<String> = emptyList(),
        targetSeconds: Int = 0,
        skipCount: Int = 0
    ) = QuestionEntity(
        id = path.substringAfterLast('/'),
        path = path,
        course = course,
        unit = unit,
        skill = skill,
        test = test,
        section = section,
        topic = topic,
        subtopic = subtopic,
        exam = exam,
        tagsJson = Codec.pack(tags.map { listOf(it) }),
        difficulty = difficulty,
        questionType = questionType,
        declaredType = declaredType,
        sourceNote = sourceNote,
        attempts = attempts,
        correctCount = correct,
        streak = streak,
        result = result,
        nextReview = nextReview,
        flagged = flagged,
        historyJson = history.joinToString("\n"),
        targetSeconds = targetSeconds,
        skipCount = skipCount
    )

    private fun miss(path: String, skill: String, whenText: String = missDate): QuestionEntity =
        q(
            path = path,
            skill = skill,
            unit = "2",
            difficulty = "medium",
            attempts = 2,
            correct = 0,
            result = "incorrect",
            history = listOf(
                "$whenText|incorrect|20|A|2||$path-a",
                "$whenText|incorrect|20|A|2||$path-b"
            )
        )

    private fun masteredPeer(path: String, skill: String, attempts: Int = 10): QuestionEntity =
        q(
            path = path,
            skill = skill,
            unit = "2",
            difficulty = "medium",
            attempts = attempts,
            correct = attempts,
            history = (1..attempts).map {
                "2026-09-${it.toString().padStart(2, '0')}|correct|10|A|2||$path-$it"
            }
        )

    @Test
    fun thePickerOffersThePluginsEightModesInOrder() {
        assertEquals(
            listOf("SMART", "ADAPTIVE", "DUE", "UNSEEN", "MISSED", "CRAM", "FLAGGED", "RANDOM"),
            SessionMode.PICKER_MODES.map { it.name }
        )
        assertEquals(SessionMode.SMART, SessionMode.parse("MIXED"))
        assertEquals(SessionMode.UNSEEN, SessionMode.parse("NEW"))
        assertEquals(SessionMode.MISSED, SessionMode.parse("missed"))
        assertEquals(null, SessionMode.parse("nonsense"))
        assertEquals(SessionMode.SMART, SessionMode.parseOr("nonsense"))
    }

    @Test
    fun modePredicatesNarrowExactlyAsThePluginDoes() {
        val due = q("Q/due.md", attempts = 2, correct = 1, nextReview = "2026-11-01")
        val unseen = q("Q/unseen.md")
        val missed = q("Q/missed.md", attempts = 1, correct = 0, result = "incorrect")
        val correct = q("Q/correct.md", attempts = 1, correct = 1, result = "correct")
        val flagged = q("Q/flagged.md", attempts = 1, correct = 1, result = "correct", flagged = true)
        val all = listOf(due, unseen, missed, correct, flagged)

        for (mode in listOf(SessionMode.SMART, SessionMode.ADAPTIVE, SessionMode.RANDOM, SessionMode.CRAM)) {
            assertEquals(mode.name, 5, all.count { QuestionQueue.matchesMode(it, mode, today) })
        }
        assertEquals(listOf(due), all.filter { QuestionQueue.matchesMode(it, SessionMode.DUE, today) })
        assertEquals(listOf(unseen), all.filter { QuestionQueue.matchesMode(it, SessionMode.UNSEEN, today) })
        assertEquals(listOf(missed), all.filter { QuestionQueue.matchesMode(it, SessionMode.MISSED, today) })
        assertEquals(listOf(flagged), all.filter { QuestionQueue.matchesMode(it, SessionMode.FLAGGED, today) })
    }

    @Test
    fun weightsAreDueFiveUnseenFourMissedThreeAndFlaggedDoubles() {
        val due = q("Q/due.md", attempts = 2, nextReview = "2026-11-01")
        val unseen = q("Q/unseen.md")
        val missed = q("Q/missed.md", attempts = 2, result = "incorrect")
        val ordinary = q("Q/ok.md", attempts = 2, result = "correct")
        assertEquals(5, QuestionQueue.weight(due, today))
        assertEquals(4, QuestionQueue.weight(unseen, today))
        assertEquals(3, QuestionQueue.weight(missed, today))
        assertEquals(1, QuestionQueue.weight(ordinary, today))
        assertEquals(10, QuestionQueue.weight(due.copy(flagged = true), today))
    }

    @Test
    fun adaptiveDifficultyStartsAtMediumAndMovesWithPerformance() {
        val unseen = listOf(
            q("Q/easy.md", difficulty = "easy"),
            q("Q/medium.md", difficulty = "medium"),
            q("Q/hard.md", difficulty = "hard"),
            q("Q/unknown.md")
        )
        assertEquals(1, QuestionQueue.adaptiveTargetRank(unseen))
        assertEquals(5, QuestionQueue.adaptiveWeight(unseen[1], 1))
        assertEquals(2, QuestionQueue.adaptiveWeight(unseen[0], 1))
        assertEquals(2, QuestionQueue.adaptiveWeight(unseen[2], 1))
        assertEquals(1, QuestionQueue.adaptiveWeight(unseen[3], 1))

        val weak = listOf(q("Q/w.md", attempts = 10, correct = 3, streak = 0, difficulty = "hard"))
        val strong = listOf(q("Q/s.md", attempts = 10, correct = 10, streak = 3, difficulty = "easy"))
        assertEquals(0, QuestionQueue.adaptiveTargetRank(weak))
        assertEquals(2, QuestionQueue.adaptiveTargetRank(strong))
    }

    @Test
    fun smartWeightsThePickAndRecentPathsAreAvoidedWhenAnotherExists() {
        val low = q("Q/low.md", attempts = 2, result = "correct")
        val high = q("Q/high.md", attempts = 2, nextReview = "2026-11-01")
        assertEquals(low, QuestionQueue.pickQuestion(listOf(low, high), SessionMode.SMART, today, rnd = { 0.0 }))
        assertEquals(high, QuestionQueue.pickQuestion(listOf(low, high), SessionMode.SMART, today, rnd = { 0.2 }))
        assertEquals(
            high,
            QuestionQueue.pickQuestion(
                listOf(low, high), SessionMode.SMART, today, listOf(low.path), rnd = { 0.0 }
            )
        )
    }

    @Test
    fun randomIsUniformAndCramReturnsThePlannersFirstItem() {
        val a = q("Q/a.md")
        val b = q("Q/b.md")
        assertEquals(a, QuestionQueue.pickQuestion(listOf(a, b), SessionMode.RANDOM, today, rnd = { 0.0 }))
        assertEquals(b, QuestionQueue.pickQuestion(listOf(a, b), SessionMode.RANDOM, today, rnd = { 0.6 }))
        assertEquals(a, QuestionQueue.pickQuestion(listOf(a, b), SessionMode.CRAM, today, rnd = { 0.9 }))
    }

    @Test
    fun aBuiltQueueRepeatsThePickWithoutRepeatingAQuestion() {
        val pool = (1..4).map { q("Q/q$it.md") }
        val queue = QuestionQueue.build(pool, SessionMode.RANDOM, today, 4) { 0.0 }
        assertEquals(pool.map { it.id }, queue.map { it.id })
        assertEquals(4, queue.distinctBy { it.id }.size)
    }

    @Test
    fun adaptivePicksASimilarDifferentQuestionNotTheMissedOne() {
        val missed = miss("Q/missed.md", "respiration")
        val similar = q("Q/similar.md", skill = "respiration", unit = "2", difficulty = "hard")
        val other = q("Q/other.md", skill = "photosynthesis", unit = "3", difficulty = "medium")
        val result = MasteryPicker.pick(
            listOf(missed, similar, other),
            listOf(missed, similar, other),
            today,
            listOf("Q/missed.md")
        ) { 0.0 }
        assertNotNull(result)
        assertEquals("Q/similar.md", result?.question?.path)
        assertEquals("skill", result?.reason?.kind)
        assertEquals("respiration", result?.reason?.value)
    }

    @Test
    fun adaptiveDoesNotRequireAnFsrsDueDate() {
        val future = q("Q/future.md", skill = "respiration", nextReview = "2099-01-01")
        val result = MasteryPicker.pick(listOf(future), listOf(future), today) { 0.0 }
        assertEquals("Q/future.md", result?.question?.path)
    }

    @Test
    fun strictSimilarityRequiresASecondSharedProperty() {
        val missed = miss("Q/missed.md", "respiration")
        val close = q("Q/close.md", skill = "respiration", unit = "2", difficulty = "hard")
        val loose = q("Q/loose.md", skill = "respiration", unit = "3", difficulty = "easy", questionType = "spr")
        assertTrue(MasteryPicker.sharedPropertyCount(close, missed) >= MasteryPicker.MIN_SHARED_PROPERTIES)
        assertTrue(MasteryPicker.sharedPropertyCount(loose, missed) < MasteryPicker.MIN_SHARED_PROPERTIES)
        val result = MasteryPicker.pick(
            listOf(missed, close, loose),
            listOf(missed, close, loose),
            today,
            listOf("Q/missed.md")
        ) { 0.99 }
        assertEquals("Q/close.md", result?.question?.path)
    }

    @Test
    fun aMissedQuestionStaysOutWhileItsWeakAreaIsBelowMastery() {
        val missed = miss("Q/missed.md", "respiration")
        val peer = q(
            path = "Q/peer.md",
            skill = "respiration",
            unit = "2",
            difficulty = "medium",
            attempts = 4,
            correct = 2,
            history = listOf(
                "2026-10-01|correct|10|A|2||peer-1",
                "2026-10-02|incorrect|20|A|2||peer-2",
                "2026-10-03|correct|10|A|2||peer-3",
                "2026-10-04|incorrect|20|A|2||peer-4"
            )
        )
        val fresh = q("Q/fresh.md", skill = "respiration", unit = "2", difficulty = "medium")
        val result = MasteryPicker.pick(
            listOf(missed, peer, fresh),
            listOf(missed, peer, fresh),
            today,
            listOf("Q/peer.md")
        ) { 0.0 }
        assertEquals("Q/fresh.md", result?.question?.path)
    }

    @Test
    fun aMissedQuestionReturnsAfterItsWeakAreaReachesMastery() {
        val missed = miss("Q/missed.md", "respiration")
        val peer = masteredPeer("Q/peer.md", "respiration", 10)
        val result = MasteryPicker.pick(
            listOf(missed, peer),
            listOf(missed, peer),
            today,
            listOf("Q/peer.md")
        ) { 0.0 }
        assertEquals("Q/missed.md", result?.question?.path)
    }

    @Test
    fun exhaustionReturnsTheLeastRecentlyAttemptedItem() {
        val newer = miss("Q/newer.md", "respiration", "2026-11-02")
        val older = miss("Q/older.md", "respiration", "2026-11-01")
        val result = MasteryPicker.pick(
            listOf(newer, older),
            listOf(newer, older),
            today
        ) { 0.0 }
        assertEquals("Q/older.md", result?.question?.path)
        assertEquals(true, result?.reason?.exhausted)
    }

    @Test
    fun aSmallSubgroupBorrowsTheSameCourseScopedPrior() {
        val scoped = listOf(
            q(
                path = "Q/one.md",
                course = "BIO 201",
                skill = "rare skill",
                attempts = 1,
                correct = 0,
                history = listOf("2026-10-01|incorrect|10|A|2||rare-1")
            )
        )
        val global = scoped.toMutableList()
        for (i in 0 until 6) {
            val path = "Q/g$i.md"
            global.add(
                q(
                    path = path,
                    course = "BIO 201",
                    skill = "rare skill",
                    attempts = 10,
                    correct = 10,
                    history = (1..10).map {
                        "2026-09-${it.toString().padStart(2, '0')}|correct|5|A|2||$path-$it"
                    }
                )
            )
        }
        val row = MasteryPicker.rankFacets(scoped, global)
            .first { it.kind == "skill" && it.value == "rare skill" }
        assertTrue(row.effective > 0.5)
        assertTrue(row.effective < 0.9)
    }

    @Test
    fun masteryReleaseNeedsBothEvidenceAndAccuracy() {
        val missed = MasteryPicker.summaryOf(miss("Q/missed.md", "respiration"))
        val peer = MasteryPicker.summaryOf(masteredPeer("Q/peer.md", "respiration", 10))
        assertTrue(MasteryPicker.needsMastery(missed))
        assertFalse(MasteryPicker.needsMastery(peer))
        val row = MasteryPicker.rankFacets(
            listOf(miss("Q/missed.md", "respiration"), masteredPeer("Q/peer.md", "respiration", 10)),
            emptyList()
        ).first { it.kind == "skill" && it.value == "respiration" }
        assertTrue(MasteryPicker.masteryReady(row))
        assertFalse(MasteryPicker.masteryReady(row.copy(attempts = 4)))
    }

    @Test
    fun theAdaptiveMenuModeUsesTheMasterySelector() {
        val missed = miss("Q/missed.md", "respiration")
        val similar = q("Q/similar.md", skill = "respiration", unit = "2")
        val other = q("Q/other.md", skill = "photosynthesis", unit = "3")
        val picked = QuestionQueue.pickQuestion(
            listOf(missed, similar),
            SessionMode.ADAPTIVE,
            today,
            emptyList(),
            rnd = { 0.0 }
        ) ?: return
        assertEquals("Q/similar.md", picked.path)
        assertEquals("Q/similar.md", MasteryPicker.pick(
            listOf(missed, similar),
            listOf(missed, similar, other),
            today
        ) { 0.0 }?.question?.path)
    }

    @Test
    fun theSameUnitNumberInTwoCoursesIsTwoWeaknesses() {
        val strong = q(
            path = "Q/bio-unit2.md",
            course = "BIO 201",
            unit = "2",
            attempts = 4,
            correct = 4,
            history = (1..4).map { "2026-10-0$it|correct|10|A|2||bio-$it" }
        )
        val weak = q(
            path = "Q/chem-unit2.md",
            course = "CHEM 101",
            unit = "2",
            attempts = 4,
            correct = 0,
            history = (1..4).map { "2026-10-0$it|incorrect|10|A|2||chem-$it" }
        )
        val rows = MasteryPicker.rankFacets(listOf(strong, weak), listOf(strong, weak))
        val units = rows.filter { it.kind == "unit" && it.value == "2" }
        assertEquals(2, units.size)
        assertEquals(listOf("bio 201", "chem 101"), units.map { it.scope }.sorted())
        assertEquals("unit", rows[0].kind)
        assertEquals("chem 101", rows[0].scope)
        assertEquals(
            "",
            rows.first { it.kind == "course" && it.value == "chem 101" }.scope
        )
    }

    @Test
    fun aTagRepeatedInTwoCoursesIsRankedPerCourse() {
        val bio = q(
            path = "Q/b.md",
            course = "BIO 201",
            tags = listOf("unit 3"),
            attempts = 2,
            correct = 0,
            history = listOf("2026-10-01|incorrect|10|A|2||b-1", "2026-10-02|incorrect|10|A|2||b-2")
        )
        val chem = q(
            path = "Q/c.md",
            course = "CHEM 101",
            tags = listOf("unit 3"),
            attempts = 2,
            correct = 2,
            history = listOf("2026-10-01|correct|10|A|2||c-1", "2026-10-02|correct|10|A|2||c-2")
        )
        val rows = MasteryPicker.rankFacets(listOf(bio, chem), listOf(bio, chem))
            .filter { it.kind == "tags" && it.value == "unit 3" }
        assertEquals(2, rows.size)
        assertEquals(listOf("bio 201", "chem 101"), rows.map { it.scope }.sorted())
    }

    @Test
    fun notesWithoutACourseKeepTheirOwnScope() {
        val typed = q(
            path = "Q/typed.md",
            course = "BIO 201",
            unit = "2",
            attempts = 2,
            correct = 0,
            history = listOf("2026-10-01|incorrect|10|A|2||t-1", "2026-10-02|incorrect|10|A|2||t-2")
        )
        val untyped = q(
            path = "Q/untyped.md",
            unit = "2",
            attempts = 2,
            correct = 2,
            history = listOf("2026-10-01|correct|10|A|2||u-1", "2026-10-02|correct|10|A|2||u-2")
        )
        val rows = MasteryPicker.rankFacets(listOf(typed, untyped), listOf(typed, untyped))
            .filter { it.kind == "unit" && it.value == "2" }
        assertEquals(2, rows.size)
        assertEquals(listOf("", "bio 201"), rows.map { it.scope }.sorted())
    }

    @Test
    fun sharedPropertiesDoNotCrossCourses() {
        val bio = q("Q/b.md", course = "BIO 201", unit = "2", skill = "respiration")
        val chem = q("Q/c.md", course = "CHEM 101", unit = "2", skill = "respiration")
        val bioPeer = q("Q/b2.md", course = "BIO 201", unit = "2", skill = "respiration")
        assertEquals(0, MasteryPicker.sharedPropertyCount(chem, bio))
        assertTrue(MasteryPicker.sharedPropertyCount(bioPeer, bio) >= MasteryPicker.MIN_SHARED_PROPERTIES)
    }

    @Test
    fun aMissedQuestionIsReleasedOnlyByItsOwnCourse() {
        val missed = q(
            path = "Q/missed.md",
            course = "BIO 201",
            unit = "2",
            skill = "respiration",
            attempts = 2,
            correct = 0,
            history = listOf("2026-10-01|incorrect|10|A|2||m-1", "2026-10-02|incorrect|10|A|2||m-2")
        )
        val peer = q(
            path = "Q/peer.md",
            course = "BIO 201",
            unit = "2",
            skill = "respiration",
            attempts = 4,
            correct = 2,
            history = listOf(
                "2026-10-01|correct|10|A|2||p-1",
                "2026-10-02|incorrect|10|A|2||p-2",
                "2026-10-03|correct|10|A|2||p-3",
                "2026-10-04|incorrect|10|A|2||p-4"
            )
        )
        val masteredElsewhere = q(
            path = "Q/chem.md",
            course = "CHEM 101",
            unit = "2",
            skill = "respiration",
            attempts = 10,
            correct = 10,
            history = (1..10).map { "2026-09-${it.toString().padStart(2, '0')}|correct|10|A|2||chem-$it" }
        )
        val fresh = q("Q/fresh.md", course = "BIO 201", unit = "2", skill = "respiration")
        val result = MasteryPicker.pick(
            listOf(missed, peer, fresh),
            listOf(missed, peer, fresh, masteredElsewhere),
            today,
            listOf("Q/peer.md")
        ) { 0.0 }
        assertEquals("Q/fresh.md", result?.question?.path)
    }

    @Test
    fun thePickReportsTheCourseAndFacetItChose() {
        val bio = q(
            path = "Q/b.md",
            course = "BIO 201",
            unit = "2",
            attempts = 4,
            correct = 4,
            history = (1..4).map { "2026-10-0$it|correct|10|A|2||bio-$it" }
        )
        val chemMiss = q(
            path = "Q/c.md",
            course = "CHEM 101",
            unit = "2",
            attempts = 4,
            correct = 0,
            history = (1..4).map { "2026-10-0$it|incorrect|10|A|2||chem-$it" }
        )
        val chemFresh = q("Q/c2.md", course = "CHEM 101", unit = "2")
        val result = MasteryPicker.pick(
            listOf(bio, chemMiss, chemFresh),
            listOf(bio, chemMiss, chemFresh),
            today
        ) { 0.0 }
        assertEquals("Q/c2.md", result?.question?.path)
        assertEquals("unit", result?.reason?.kind)
        assertEquals("chem 101", result?.reason?.scope)
        assertEquals("2", result?.reason?.value)
    }

    @Test
    fun anEmptyAdaptivePoolReturnsNoPick() {
        assertNull(MasteryPicker.pick(emptyList(), emptyList(), today))
        assertNull(QuestionQueue.pickQuestion(emptyList(), SessionMode.ADAPTIVE, today))
    }
}
