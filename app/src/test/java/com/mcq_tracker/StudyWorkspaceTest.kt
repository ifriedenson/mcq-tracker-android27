package com.mcq_tracker

import com.mcq_tracker.domain.StudyWorkspace
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StudyWorkspaceTest {
    @Test
    fun feynmanIdsAverageAndWeakDimensionsMatchThePlugin() {
        val session = StudyWorkspace.createFeynman("Cellular respiration", "Biology", 1000L)
        assertNotNull(session)
        assertEquals("feynman-9pijcb", session!!.id)
        assertEquals(0, session.step)
        assertEquals(StudyWorkspace.Scores(0, 0, 0), session.scores)

        val scores = StudyWorkspace.scores(5, 3, 4)
        assertEquals(4.0, StudyWorkspace.feynmanAverage(scores), 0.001)
        assertEquals(listOf("accuracy"), StudyWorkspace.feynmanWeakPoints(scores))
        assertEquals("explain", StudyWorkspace.feynmanStepKey(0))
        assertEquals("teach", StudyWorkspace.feynmanStepKey(9))
        assertEquals(0.0, StudyWorkspace.feynmanAverage(StudyWorkspace.Scores()), 0.001)
    }

    @Test
    fun feynmanNeedsAConceptAndSavedCyclesSortByUpdate() {
        assertNull(StudyWorkspace.createFeynman("   ", "Biology", 1L))
        val old = StudyWorkspace.FeynmanSession(id = "a", topic = "A", updatedAt = 10, createdAt = 20)
        val newer = StudyWorkspace.FeynmanSession(id = "b", topic = "B", updatedAt = 30, createdAt = 5)
        assertEquals(listOf("b", "a"), StudyWorkspace.savedFeynman(listOf(old, newer)).map { it.id })
    }

    @Test
    fun planAllocationRoundRobinsPassesAndLeavesTheBufferFree() {
        val plan = StudyWorkspace.createPlan(
            course = "Biology",
            examDate = "2026-12-10",
            bufferDays = 2,
            targetPasses = 3,
            topicNames = listOf("A", "B"),
            now = 1L
        )!!
        val allocation = StudyWorkspace.allocate(plan, "2026-12-06")
        assertEquals("2026-12-08", allocation.studyEnd)
        assertEquals(3, allocation.days.size)
        assertEquals(listOf("A", "B", "A"), allocation.days.map { it.topics.first() })
        assertEquals(3, allocation.remainingPasses)
        assertEquals(3, allocation.studyDays)
        assertEquals(4, allocation.daysLeft)
        assertFalse(allocation.complete)

        plan.topics.forEach { topic ->
            assertEquals(0, topic.passes)
            assertEquals(3, topic.targetPasses)
        }
        val progress = StudyWorkspace.planProgress(plan)
        assertEquals(0, progress.passes)
        assertEquals(6, progress.target)
        assertEquals(0, progress.percent)
    }

    @Test
    fun planProgressAndAllocationStopWhenThePlanIsFinished() {
        val plan = StudyWorkspace.Plan(
            id = "plan",
            course = "Biology",
            examDate = "2026-12-10",
            bufferDays = 2,
            targetPasses = 3,
            topics = listOf(
                StudyWorkspace.Topic("a", "A", passes = 3, targetPasses = 3),
                StudyWorkspace.Topic("b", "B", passes = 3, targetPasses = 3)
            )
        )
        val progress = StudyWorkspace.planProgress(plan)
        assertTrue(progress.complete)
        assertEquals(100, progress.percent)
        val allocation = StudyWorkspace.allocate(plan, "2026-12-06")
        assertTrue(allocation.complete)
        assertTrue(allocation.days.isEmpty())
        assertEquals(0, allocation.remainingPasses)
    }

    @Test
    fun planNeedsCourseAndExamAndCapsProgressAtTheTarget() {
        assertNull(StudyWorkspace.createPlan("", "2026-12-10", 2, 3, listOf("A"), 1L))
        assertNull(StudyWorkspace.createPlan("Biology", "", 2, 3, listOf("A"), 1L))
        val plan = StudyWorkspace.createPlan("Biology", "2026-12-10", 200, 99, listOf("A", "  ", "B"), 1L)!!
        assertEquals(2, plan.topics.size)
        assertEquals(60, plan.bufferDays)
        assertEquals(20, plan.targetPasses)
        assertEquals(listOf(20, 20), plan.topics.map { it.targetPasses })
    }

    @Test
    fun tasksSortHighPriorityThenDueThenOldestAndDoneLast() {
        val old = StudyWorkspace.Task(id = "old", title = "Old", due = "2026-12-08", createdAt = 1)
        val high = StudyWorkspace.Task(id = "high", title = "High", due = "2026-12-12", priority = "high", createdAt = 2)
        val due = StudyWorkspace.Task(id = "due", title = "Due", due = "2026-12-07", createdAt = 3)
        val done = StudyWorkspace.Task(id = "done", title = "Done", due = "2026-12-01", done = true, createdAt = 4)
        val ordered = StudyWorkspace.orderedTasks(listOf(old, high, due, done))
        assertEquals(listOf("high", "due", "old", "done"), ordered.map { it.id })
    }

    @Test
    fun taskSummaryCountsOverdueDueTodayAndUpcoming() {
        val tasks = listOf(
            StudyWorkspace.Task("a", "A", due = "2026-12-05", createdAt = 1),
            StudyWorkspace.Task("b", "B", due = "2026-12-06", createdAt = 2),
            StudyWorkspace.Task("c", "C", due = "2026-12-09", createdAt = 3),
            StudyWorkspace.Task("d", "D", due = "", createdAt = 4),
            StudyWorkspace.Task("e", "E", due = "2026-12-05", done = true, createdAt = 5)
        )
        val summary = StudyWorkspace.taskSummary(tasks, "2026-12-06")
        assertEquals(5, summary.total)
        assertEquals(4, summary.open)
        assertEquals(1, summary.done)
        assertEquals(1, summary.overdue)
        assertEquals(1, summary.dueToday)
        assertEquals(2, summary.upcoming)
        assertEquals("a", summary.next?.id)
    }

    @Test
    fun taskIdsTagsAndDateRulesMatchThePlugin() {
        val task = StudyWorkspace.createTask("  Cells  ", "Biology", "2026-12-10", "#Math, exam, math,  ", 2000L)
        assertNotNull(task)
        assertEquals("task-qj37cn", task!!.id)
        assertEquals("Cells", task.title)
        assertEquals("2026-12-10", task.due)
        assertEquals(listOf("Math", "exam"), task.tags)
        assertEquals("", StudyWorkspace.createTask("Cells", "", "", "", 1L)!!.due)
    }

    @Test
    fun examTasksSpreadTopicPassesEvenlyBeforeTheExam() {
        val tasks = StudyWorkspace.planExamTasks(
            course = "Biology",
            examDate = "2026-12-10",
            topicsText = "Cells\nRespiration",
            passes = 2,
            today = "2026-12-06",
            now = 3000L
        )
        assertEquals(4, tasks.size)
        assertEquals(listOf("Study Cells (pass 1)", "Study Respiration (pass 1)", "Study Cells (pass 2)", "Study Respiration (pass 2)"), tasks.map { it.title })
        assertEquals(listOf("2026-12-06", "2026-12-07", "2026-12-08", "2026-12-09"), tasks.map { it.due })
        assertTrue(tasks.all { it.source == "exam" })
        assertTrue(StudyWorkspace.planExamTasks("Biology", "2026-12-06", "Cells", 2, "2026-12-06", 1L).isEmpty())
    }

    @Test
    fun deepNotesUseTheFiveSocraticPromptsAndPluginIds() {
        val session = StudyWorkspace.createDeepNotes("Natural selection", "Biology", 1000L)
        assertNotNull(session)
        assertEquals("socratic-b0r3gw", session!!.id)
        assertEquals(5, StudyWorkspace.SOCRATIC_STEPS.size)
        assertEquals("Clarify the claim", StudyWorkspace.SOCRATIC_STEPS.first().title)
        assertEquals("Synthesize", StudyWorkspace.SOCRATIC_STEPS.last().title)
        assertEquals("clarify", StudyWorkspace.deepNotesStepKey(0))
        assertEquals("synthesis", StudyWorkspace.deepNotesStepKey(9))
        assertNull(StudyWorkspace.createDeepNotes(" ", "Biology", 1L))
    }

    @Test
    fun deepNotesSortByUpdateAndCompletePastStepFive() {
        val old = StudyWorkspace.SocraticSession(id = "a", topic = "A", updatedAt = 10, createdAt = 20)
        val newer = StudyWorkspace.SocraticSession(id = "b", topic = "B", updatedAt = 30, createdAt = 5)
        assertEquals(listOf("b", "a"), StudyWorkspace.savedDeepNotes(listOf(old, newer)).map { it.id })
        val normalized = StudyWorkspace.normalize(
            StudyWorkspace.State(deepNotes = listOf(StudyWorkspace.SocraticSession("d", "Topic", step = 9)))
        ).deepNotes.single()
        assertTrue(normalized.completed)
        assertEquals(5, normalized.step)
    }

    @Test
    fun vocabularyIdsAndReviewLadderMatchThePlugin() {
        val word = StudyWorkspace.createVocab(
            term = "osmosis",
            definition = "Movement of water across a membrane",
            example = "",
            language = "Biology",
            media = "",
            now = 2000L
        )
        assertNotNull(word)
        assertEquals("vocab-1e437ok", word!!.id)
        assertEquals(1, StudyWorkspace.vocabSummary(listOf(word), "2026-12-06").fresh)
        assertEquals(1, StudyWorkspace.vocabSummary(listOf(word), "2026-12-06").due)

        val first = StudyWorkspace.reviewVocab(word, "good", "2026-12-06")!!
        assertEquals(1, first.interval)
        assertEquals("2026-12-07", first.due)
        assertEquals(1, first.reviews)
        assertEquals(1, first.correct)
        assertEquals(1, first.streak)
        assertEquals("good", first.lastGrade)

        val second = StudyWorkspace.reviewVocab(first, "good", "2026-12-07")!!
        assertEquals(3, second.interval)
        assertEquals("2026-12-10", second.due)
        val third = StudyWorkspace.reviewVocab(second, "easy", "2026-12-10")!!
        assertEquals(21, third.interval)
        val hard = StudyWorkspace.reviewVocab(third, "hard", "2026-12-10")!!
        assertEquals(21, hard.interval)
        assertEquals(4, hard.reviews)
        assertEquals(4, hard.correct)

        val lapse = StudyWorkspace.reviewVocab(hard, "again", "2026-12-11")!!
        assertEquals(1, lapse.interval)
        assertEquals("2026-12-12", lapse.due)
        assertEquals(0, lapse.streak)
        assertEquals(1, lapse.lapses)
        assertEquals(4, lapse.correct)
        assertEquals(5, lapse.reviews)

        val top = StudyWorkspace.reviewVocab(
            StudyWorkspace.VocabWord("v", "Term", interval = 120),
            "good",
            "2026-12-06"
        )!!
        assertEquals(120, top.interval)
    }

    @Test
    fun vocabularySummaryAndOrderingFollowDueThenTerm() {
        val words = listOf(
            StudyWorkspace.VocabWord("b", "beta", due = "2026-12-07", reviews = 2, correct = 1, streak = 1),
            StudyWorkspace.VocabWord("a", "alpha", due = "", reviews = 0),
            StudyWorkspace.VocabWord("c", "gamma", due = "2026-12-06", reviews = 3, correct = 3, streak = 3)
        )
        assertEquals(listOf("a", "c", "b"), StudyWorkspace.orderedVocab(words).map { it.id })
        val summary = StudyWorkspace.vocabSummary(words, "2026-12-06")
        assertEquals(3, summary.total)
        assertEquals(2, summary.due)
        assertEquals(1, summary.fresh)
        assertEquals(2, summary.learned)
        assertEquals(5, summary.reviews)
        assertEquals(4, summary.correct)
        assertEquals(80, summary.accuracy)
    }

    @Test
    fun bulkVocabularyParsingKeepsMediaAndReportsBadLines() {
        val parsed = StudyWorkspace.parseVocabLines(
            "# comment\nATP | energy currency | ATP powers the cell.\nCell membrane | boundary | example | diagram.png\nBad line\nTerm | definition | example | extra",
            3000L
        )
        assertEquals(3, parsed.words.size)
        assertEquals(listOf("Line 4: use term | definition."), parsed.issues)
        assertEquals("diagram.png", parsed.words[1].media)
        assertEquals("example | extra", parsed.words[2].example)
        assertTrue(StudyWorkspace.looksLikeMedia("![[diagram.png]]"))
        assertTrue(StudyWorkspace.looksLikeMedia("https://example.com/a.png"))
        assertFalse(StudyWorkspace.looksLikeMedia("diagram"))
        assertNull(StudyWorkspace.createVocab(" ", "definition", "", "", "", 1L))
    }

    @Test
    fun subjectsCarryProjectsAbsencesAndTheNextDueProject() {
        val subject = StudyWorkspace.Subject(
            id = "s",
            name = "Biology",
            projects = listOf(
                StudyWorkspace.Project("p1", "Lab report", due = "2026-12-12"),
                StudyWorkspace.Project("p2", "Poster", due = "2026-12-08"),
                StudyWorkspace.Project("p3", "Done", due = "2026-12-01", done = true)
            )
        )
        val state = StudyWorkspace.State(
            subjects = listOf(subject),
            absences = listOf(
                StudyWorkspace.Absence("a1", "biology", "2026-12-04"),
                StudyWorkspace.Absence("a2", "Biology", "2026-12-05")
            )
        )
        val row = StudyWorkspace.subjectRows(state).single()
        assertEquals(2, row.openProjects)
        assertEquals(1, row.doneProjects)
        assertEquals(2, row.absences)
        assertEquals("Poster", row.nextProject?.title)
        assertEquals("Biology", StudyWorkspace.createSubject("Biology", "/Courses/Biology/", "bad", 1L)!!.name)
        assertEquals("Courses/Biology", StudyWorkspace.createSubject("Biology", "/Courses/Biology/", "bad", 1L)!!.folder)
        assertEquals("#7c9cf5", StudyWorkspace.createSubject("Biology", "", "bad", 1L)!!.color)
    }

    @Test
    fun normalizeBoundsCorruptRowsAndCompletesPastStepFour() {
        val state = StudyWorkspace.State(
            feynman = listOf(
                StudyWorkspace.FeynmanSession("f", "Topic", step = 9, answers = mapOf("explain" to "answer")),
                StudyWorkspace.FeynmanSession("f", "Duplicate")
            ),
            plans = listOf(
                StudyWorkspace.Plan(
                    id = "p",
                    course = "Biology",
                    examDate = "2026-12-10",
                    topics = listOf(StudyWorkspace.Topic("t", "A", passes = 9, targetPasses = 3))
                )
            )
        )
        val normalized = StudyWorkspace.normalize(state)
        assertEquals(1, normalized.feynman.size)
        assertTrue(normalized.feynman.single().completed)
        assertEquals(4, normalized.feynman.single().step)
        assertEquals(3, normalized.plans.single().topics.single().passes)
    }

    @Test
    fun flowExcerptsNeedAQuoteAndCountStatusesLikeThePlugin() {
        assertNull(StudyWorkspace.createFlow("Readings/x.md", "   ", "meaning", "card", 1L))
        val excerpt = StudyWorkspace.createFlow(" Readings/x.md ", " Protons flow. ", " Stores energy. ", " Q :: A ", 1000L)!!
        assertEquals("Readings/x.md", excerpt.sourcePath)
        assertEquals("Protons flow.", excerpt.quote)
        assertEquals("inbox", excerpt.status)
        assertEquals(
            StudyWorkspace.idFor("excerpt", listOf(" Readings/x.md ", "Protons flow.", "1000")),
            excerpt.id
        )

        val stats = StudyWorkspace.flowStats(
            listOf(
                excerpt,
                excerpt.copy(status = "review"),
                excerpt.copy(status = "understood", card = ""),
                excerpt.copy(status = "understood", card = "Q :: A")
            )
        )
        assertEquals(4, stats.total)
        assertEquals(1, stats.inbox)
        assertEquals(1, stats.review)
        assertEquals(2, stats.understood)
        assertEquals(3, stats.withCards)

        val understood = StudyWorkspace.understandFlow(excerpt, 5000L)
        assertEquals("understood", understood.status)
        assertEquals(5000L, understood.reviewedAt)
        assertEquals(5000L, StudyWorkspace.understandFlow(understood, 9000L).reviewedAt)
        assertEquals("inbox", StudyWorkspace.normalizeFlowStatus("not-a-status"))
    }

    @Test
    fun annotationsNeedAQuoteAndNormalizeDropsDuplicates() {
        assertNull(StudyWorkspace.createAnnotation("Biology/Cells.md", "  ", "Why?", "Because.", 1L))
        val annotation = StudyWorkspace.createAnnotation(
            " Biology/Cells.md ",
            " Cells are small. ",
            " Why? ",
            " Surface area. ",
            2000L
        )!!
        assertEquals("Biology/Cells.md", annotation.sourcePath)
        assertEquals("Cells are small.", annotation.quote)
        assertEquals("Why?", annotation.question)
        assertEquals("Surface area.", annotation.answer)
        assertEquals(
            StudyWorkspace.idFor("annotation", listOf(" Biology/Cells.md ", "Cells are small.", "2000")),
            annotation.id
        )

        val normalized = StudyWorkspace.normalize(
            StudyWorkspace.State(
                flow = listOf(StudyWorkspace.FlowExcerpt("f", quote = "Quote", status = "weird")),
                annotations = listOf(annotation, annotation.copy(question = "Duplicate"))
            )
        )
        assertEquals("inbox", normalized.flow.single().status)
        assertEquals(1, normalized.annotations.size)
    }
}
