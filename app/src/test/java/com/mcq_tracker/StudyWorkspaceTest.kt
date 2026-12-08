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
    fun gradesClampWeightAndBuildWeightedCourseDashboard() {
        val grade = StudyWorkspace.createGrade(" Biology ", " Midterm ", "85.6", "2", "2026-12-01", 1L)!!
        assertEquals("Biology", grade.course)
        assertEquals("Midterm", grade.title)
        assertEquals(86, grade.score)
        assertEquals(2.0, grade.weight, 0.001)
        assertEquals("2026-12-01", grade.date)

        val low = StudyWorkspace.createGrade("Biology", "Quiz", "-20", "0", "not-a-day", 2L)!!
        assertEquals(0, low.score)
        assertEquals(0.1, low.weight, 0.001)
        assertEquals("", low.date)
        assertEquals(1.0, StudyWorkspace.createGrade("Biology", "NaN", "80", "NaN", "2026-12-01", 3L)!!.weight, 0.001)
        assertNull(StudyWorkspace.createGrade("", "Midterm", "80", "1", "2026-12-01", 1L))
        assertEquals("A", StudyWorkspace.letterGrade(90.0))
        assertEquals("F", StudyWorkspace.letterGrade(12.0))

        val biology = StudyWorkspace.Subject(id = "s", name = "Biology", folder = "School/Bio", color = "#123456")
        val dashboard = StudyWorkspace.courseDashboard(
            StudyWorkspace.State(
                subjects = listOf(biology),
                lectures = listOf(
                    StudyWorkspace.Lecture("l1", "Biology", "2026-12-05", "Cells"),
                    StudyWorkspace.Lecture("l2", "biology", "2026-12-06", "ATP")
                ),
                absences = listOf(StudyWorkspace.Absence("a1", "BIOLOGY", "2026-12-04", "Sick")),
                grades = listOf(grade, low.copy(score = 90, weight = 1.0), low.copy(score = 90, weight = 1.0, id = "second"))
            )
        )
        assertEquals(1, dashboard.size)
        val course = dashboard.single()
        assertEquals(2, course.lectures)
        assertEquals(1, course.absences)
        assertEquals(67, course.attendance)
        assertEquals("ATP", course.lastLecture?.title)
        assertEquals("#123456", course.color)
        assertEquals("School/Bio", course.folder)
        assertEquals(3, course.grades.size)
        assertEquals(88.0, course.weighted, 0.001)
        assertEquals("B", course.letter)
        assertTrue(course.graded)
    }

    @Test
    fun courseHealthUsesAttendanceTasksPlansAndFolder() {
        val warn = StudyWorkspace.courseHealth(
            StudyWorkspace.State(
                subjects = listOf(StudyWorkspace.Subject("s", "Biology", folder = "School/Bio")),
                lectures = listOf(StudyWorkspace.Lecture("l1", "Biology", "2026-12-04", "Cells")),
                absences = listOf(
                    StudyWorkspace.Absence("a1", "Biology", "2026-12-05", "Sick"),
                    StudyWorkspace.Absence("a2", "Biology", "2026-12-06", "Sick")
                ),
                grades = listOf(StudyWorkspace.Grade("g", "Biology", "Midterm", 80, 1.0, "2026-12-01"))
            ),
            "2026-12-06"
        )
        assertEquals(1, warn.total)
        assertEquals("watch", warn.rows.single().status)
        assertEquals(1, warn.warnings)
        assertEquals("attendance", warn.rows.single().checks.single().id)
        assertEquals(
            "Attendance is 33% (1 of 3), under the 75% target.",
            warn.rows.single().checks.single().text
        )

        val atRisk = StudyWorkspace.courseHealth(
            StudyWorkspace.State(
                subjects = listOf(StudyWorkspace.Subject("s", "Chemistry")),
                tasks = listOf(StudyWorkspace.Task("t", "Problem set", course = "Chemistry", due = "2026-12-01")),
                plans = listOf(
                    StudyWorkspace.Plan(
                        id = "p",
                        course = "Chemistry",
                        examDate = "2026-12-10",
                        topics = listOf(StudyWorkspace.Topic("tp", "Bonds", passes = 0, targetPasses = 3))
                    )
                )
            ),
            "2026-12-06"
        )
        val row = atRisk.rows.single()
        assertEquals("at-risk", row.status)
        assertEquals(4, row.warnings)
        assertEquals(listOf("grades", "lectures", "tasks", "exam"), row.checks.filter { it.level == "warn" }.map { it.id })
        assertEquals(1, atRisk.atRisk)
        assertEquals(4, atRisk.warnings)
    }

    @Test
    fun timeBlocksNormalizeSortSummarizeAndStartWeeksOnMonday() {
        val block = StudyWorkspace.createTimeBlock(
            " Deep work ", "2026-12-06", "9:05", "10:35", "Study", "Biology", " Read cells ", 1L
        )!!
        assertEquals("09:05", block.start)
        assertEquals("10:35", block.end)
        assertEquals("study", block.type)
        assertEquals("Read cells", block.notes)
        assertNull(StudyWorkspace.createTimeBlock("Late", "2026-12-06", "10:00", "09:00", "study", "", "", 1L))
        assertNull(StudyWorkspace.createTimeBlock("Bad", "2026-13-01", "10:00", "11:00", "study", "", "", 1L))

        val untimed = StudyWorkspace.TimeBlock("u", "Backlog", "2026-12-06", untimed = true, createdAt = 2L)
        val earlier = block.copy(id = "e", title = "Earlier", start = "08:00", end = "08:30")
        val day = StudyWorkspace.blocksForDate(listOf(untimed, block, earlier), "2026-12-06")
        assertEquals(listOf("e", block.id, "u"), day.map { it.id })
        val summary = StudyWorkspace.blockSummary(listOf(untimed, block, earlier), "2026-12-06")
        assertEquals(3, summary.blocks)
        assertEquals(120, summary.minutes)
        assertEquals("2h", StudyWorkspace.durationLabel(120))
        assertEquals("1h 30m", StudyWorkspace.durationLabel(90))
        assertEquals("45 min", StudyWorkspace.durationLabel(45))
        assertEquals(
            listOf("2026-11-30", "2026-12-01", "2026-12-02", "2026-12-03", "2026-12-04", "2026-12-05", "2026-12-06"),
            StudyWorkspace.weekDates("2026-12-06")
        )
        assertEquals("2026-12-05", StudyWorkspace.weekDates("2026-12-02", weekStartsOn = "sunday").last())
    }

    @Test
    fun retentionForecastCountsFreshScheduledOverdueAndForecastDays() {
        val report = StudyWorkspace.retentionForecast(
            listOf(
                StudyWorkspace.ReviewCard("a.md", deck = "", attempts = 0, due = ""),
                StudyWorkspace.ReviewCard("b.md", deck = "Bio", attempts = 2, due = "2026-12-07"),
                StudyWorkspace.ReviewCard("c.md", deck = "Bio", attempts = 1, due = "2026-12-01")
            ),
            "2026-12-06",
            days = 3
        )
        assertEquals(3, report.total)
        assertEquals(2, report.due)
        assertEquals(1, report.fresh)
        assertEquals(1, report.scheduled)
        assertEquals(1, report.overdue)
        assertEquals(listOf(2, 1, 0), report.forecast.map { it.count })
        assertEquals(listOf("a.md", "c.md", "b.md"), report.rows.map { it.path })
        assertEquals("Unsorted", report.rows.first().deck)
    }

    @Test
    fun repeatRulesAndFollowUpDeduplicationMatchThePlugin() {
        val base = StudyWorkspace.Task(
            id = "t", title = "Review", course = "Biology", tags = listOf("exam"),
            due = "2026-12-04", time = "18:00", done = true, repeat = "weekday"
        )
        assertEquals("2026-12-07", StudyWorkspace.repeatFollowUp(base, "2026-12-06")?.due)
        assertEquals("2026-12-07", StudyWorkspace.repeatFollowUp(base.copy(repeat = "daily", due = "2026-12-06"), "2026-12-06")?.due)
        assertEquals("2026-12-08", StudyWorkspace.repeatFollowUp(base.copy(repeat = "weekly", due = "2026-12-01"), "2026-12-06")?.due)
        assertEquals("2026-12-13", StudyWorkspace.repeatFollowUp(base.copy(repeat = "weekly", due = "2026-11-01"), "2026-12-06")?.due)
        assertNull(StudyWorkspace.repeatFollowUp(base.copy(done = false), "2026-12-06"))
        assertNull(StudyWorkspace.repeatFollowUp(base.copy(repeat = ""), "2026-12-06"))
        assertEquals("weekday", StudyWorkspace.repeatValue("Weekdays"))
        assertEquals("", StudyWorkspace.repeatValue("monthly"))
        assertEquals("", StudyWorkspace.taskTime("6pm"))
        assertEquals("18:00", StudyWorkspace.taskTime("18:00"))

        val followUp = StudyWorkspace.repeatFollowUp(base.copy(repeat = "daily"), "2026-12-06")!!
        assertTrue(StudyWorkspace.hasFollowUp(listOf(followUp.copy(id = "next")), followUp))
        assertFalse(StudyWorkspace.hasFollowUp(listOf(followUp.copy(id = "next", done = true)), followUp))
    }

    @Test
    fun tagRenameMergesCaseInsensitivelyAndRemindListsDueTasks() {
        val tasks = listOf(
            StudyWorkspace.Task("1", "A", tags = listOf("math", "exam")),
            StudyWorkspace.Task("2", "B", tags = listOf("Math")),
            StudyWorkspace.Task("3", "C", tags = listOf("bio"), due = "2026-12-01"),
            StudyWorkspace.Task("4", "D", tags = listOf("bio"), due = "2026-12-05", done = true)
        )
        val usage = StudyWorkspace.tagUsage(tasks)
        assertEquals(2, usage.first { it.tag == "math" }.count)
        assertEquals(2, usage.first { it.tag == "bio" }.count)

        val result = StudyWorkspace.planTagRename(tasks, "#MATH", "#exam")
        assertTrue(result.ok)
        assertEquals(2, result.changed)
        assertEquals(1, result.merged)
        assertEquals(listOf("exam"), result.tasks[0].tags)
        assertEquals(listOf("exam"), result.tasks[1].tags)
        assertEquals("Renamed #MATH to #exam on 2 tasks. 1 task already had #exam and was merged.", StudyWorkspace.renameSummary(result))
        assertFalse(StudyWorkspace.planTagRename(tasks, "math", "math").ok)
        assertFalse(StudyWorkspace.planTagRename(tasks, "nope", "exam").ok)
        assertEquals(listOf("C"), StudyWorkspace.dueTasks(tasks, "2026-12-06").map { it.title })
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
