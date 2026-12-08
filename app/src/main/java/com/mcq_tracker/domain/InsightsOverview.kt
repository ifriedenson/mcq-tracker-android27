package com.mcq_tracker.domain

import com.mcq_tracker.data.QuestionEntity
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.TemporalAdjusters
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * The local data behind `insights-view.js:renderOverview`. It reads the same
 * questions, cards, assignments, workspace rows and study sessions the app
 * already stores; it never invents a course, grade or review date.
 */
object InsightsOverview {
    const val GRADEBOOK_LIMIT = 6
    const val COURSE_TIME_LIMIT = 6
    const val HEATMAP_WEEKS = 12
    const val FORWARD_DAYS = 7
    const val COVERAGE_TARGET = 8
    const val KNOWN_ACCURACY = 0.8

    data class GradeRow(val course: String, val accuracy: Double?, val attempts: Int, val grade: String)
    data class GradebookRow(val course: String, val current: Double, val letter: String, val graded: Int)
    data class GradeSnapshot(
        val overallAccuracy: Double?,
        val overallAttempts: Int,
        val overallGrade: String,
        val practiceCourses: List<GradeRow>,
        val gradebook: List<GradebookRow>,
        val gpa: Double?,
        val gradedCourses: Int
    ) {
        val hasPractice: Boolean get() = overallAttempts > 0
        val hasGradebook: Boolean get() = gradebook.isNotEmpty()
        val hasAny: Boolean get() = hasPractice || hasGradebook
    }

    data class Memory(val now: Double?, val cards: Int)
    data class DueDay(val date: String, val count: Int)
    data class DueLoad(val days: List<DueDay>, val total: Int) {
        val activeDays: Int get() = days.count { it.count > 0 }
    }

    data class ExamCard(
        val course: String,
        val examDay: String,
        val daysLeft: Int,
        val readiness: Int?,
        val due: Int,
        val fresh: Int,
        val cardsDue: Int,
        val masteredTopics: Int,
        val declaredTopics: Int,
        val masteryPct: Int
    )

    data class Overview(
        val today: String,
        val grade: GradeSnapshot,
        val health: StudyWorkspace.CourseHealthReport,
        val memory: Memory,
        val dueLoad: DueLoad,
        val study: StudyLog.Summary,
        val cardsTotal: Int,
        val cardsDue: Int,
        val assignments: Assignments.Summary?,
        val heatmap: List<HeatWeek>,
        val byCourse: List<Pair<String, Int>>,
        val exam: ExamCard?
    ) {
        val activeDays: Int
            get() = heatmap.sumOf { week -> week.days.count { !it.future && (it.minutes > 0 || it.attempts > 0) } }
        val studyMinutes: Int get() = heatmap.sumOf { week -> week.days.sumOf { it.minutes } }
        val hasActivity: Boolean
            get() = grade.hasAny || health.total > 0 || cardsTotal > 0 || studyMinutes > 0 || dueLoad.total > 0
    }

    fun build(
        questions: List<QuestionEntity>,
        cards: List<Flashcards.Card>,
        assignments: List<Assignments.Assignment>,
        assignmentSettings: Assignments.Settings,
        workspace: StudyWorkspace.State,
        readings: List<ReadingPlan.Row>,
        sessions: List<StudyLog.Session>,
        today: String,
        goalMinutes: Int = StudyLog.DEFAULT_GOAL_MINUTES,
        now: LocalDateTime = LocalDateTime.now()
    ): Overview {
        val day = runCatching { LocalDate.parse(today) }.getOrDefault(LocalDate.now()).toString()
        val study = StudyLog.summary(sessions, day, goalMinutes)
        val assignmentStats = if (assignmentSettings.enabled) Assignments.stats(assignments, assignmentSettings, day) else null
        return Overview(
            today = day,
            grade = gradeSnapshot(questions, assignmentStats),
            health = StudyWorkspace.courseHealth(workspace, day),
            memory = memory(cards, day, now),
            dueLoad = dueLoad(questions, cards, day),
            study = study,
            cardsTotal = cards.size,
            cardsDue = Flashcards.stats(cards, day, now).due,
            assignments = assignmentStats?.summary?.takeIf { it.total > 0 },
            heatmap = heatmap(sessions, questions, cards, day),
            byCourse = study.byCourse.entries.sortedByDescending { it.value }.take(COURSE_TIME_LIMIT).map { it.key to it.value },
            exam = exam(workspace, questions, cards, assignments, readings, day)
        )
    }

    /** Plugin `gradeLetter`: practice accuracy on the 90/80/70/60 scale. */
    fun gradeLetter(accuracy: Double?): String = when {
        accuracy == null -> "-"
        accuracy >= 0.9 -> "A"
        accuracy >= 0.8 -> "B"
        accuracy >= 0.7 -> "C"
        accuracy >= 0.6 -> "D"
        else -> "F"
    }

    fun gradeSnapshot(questions: List<QuestionEntity>, stats: Assignments.Stats?): GradeSnapshot {
        val attempted = questions.filter { it.attempts > 0 }
        val totalAttempts = attempted.sumOf { it.attempts }
        val correct = attempted.sumOf { minOf(it.correctCount, it.attempts) }
        val overall = if (totalAttempts > 0) correct.toDouble() / totalAttempts else null
        val byCourse = LinkedHashMap<String, Pair<Int, Int>>()
        for (q in attempted) {
            val key = q.course.trim().ifEmpty { "No course" }
            val row = byCourse[key] ?: (0 to 0)
            byCourse[key] = (row.first + q.attempts) to (row.second + minOf(q.correctCount, q.attempts))
        }
        val practice = byCourse.map { (course, row) ->
            val accuracy = if (row.first > 0) row.second.toDouble() / row.first else null
            GradeRow(course, accuracy, row.first, gradeLetter(accuracy))
        }.sortedWith(compareBy<GradeRow> { it.accuracy ?: 1.0 }.thenByDescending { it.attempts }.thenBy { it.course.lowercase() })
        val graded = stats?.courses.orEmpty().filter { it.current != null }
            .sortedWith(compareBy<Assignments.CourseResult> { it.course.lowercase() })
        return GradeSnapshot(
            overallAccuracy = overall,
            overallAttempts = totalAttempts,
            overallGrade = gradeLetter(overall),
            practiceCourses = practice,
            gradebook = graded.take(GRADEBOOK_LIMIT).map {
                GradebookRow(it.course, it.current ?: 0.0, it.letter, it.graded)
            },
            gpa = stats?.gpa,
            gradedCourses = graded.size
        )
    }

    /** FSRS only: a ladder or SM-2 card has no stability estimate, so it is not counted. */
    fun memory(cards: List<Flashcards.Card>, today: String, now: LocalDateTime): Memory {
        val at = runCatching { LocalDate.parse(today).atTime(12, 0) }.getOrDefault(now)
        val values = cards.mapNotNull { CardScheduler.memoryNow(it.fsrs, at) }
        return Memory(if (values.isEmpty()) null else values.average(), values.size)
    }

    /** Review load for today plus the next six days, exactly like `buildForwardLoad`. */
    fun dueLoad(questions: List<QuestionEntity>, cards: List<Flashcards.Card>, today: String): DueLoad {
        val start = runCatching { LocalDate.parse(today) }.getOrDefault(LocalDate.now())
        val dates = (0 until FORWARD_DAYS).map { start.plusDays(it.toLong()).toString() }
        val counts = LinkedHashMap<String, Int>()
        dates.forEach { counts[it] = 0 }
        for (q in questions) {
            if (!QuestionQueue.isStudyable(q, today)) continue
            val day = q.nextReview.orEmpty().take(10)
            if (day in counts) counts[day] = (counts[day] ?: 0) + 1
        }
        for (card in cards) {
            if (!card.studyable) continue
            val day = card.nextReview.take(10)
            if (day in counts) counts[day] = (counts[day] ?: 0) + 1
        }
        val days = dates.map { DueDay(it, counts[it] ?: 0) }
        return DueLoad(days, days.sumOf { it.count })
    }

    /** Plugin `buildHeatmap`: question and card reviews plus logged study minutes. */
    fun heatmap(
        sessions: List<StudyLog.Session>,
        questions: List<QuestionEntity>,
        cards: List<Flashcards.Card>,
        today: String,
        weeks: Int = HEATMAP_WEEKS
    ): List<HeatWeek> {
        val count = weeks.coerceIn(1, 26)
        val todayDate = runCatching { LocalDate.parse(today) }.getOrDefault(LocalDate.now())
        val minutes = HashMap<String, Int>()
        for (session in StudyLog.normalize(sessions)) {
            minutes[session.date] = (minutes[session.date] ?: 0) + session.minutes
        }
        val attempts = HashMap<String, Int>()
        for (q in questions) {
            for (row in History.parse(q.historyJson)) {
                val day = row.whenText.take(10)
                if (day.length == 10) attempts[day] = (attempts[day] ?: 0) + 1
            }
        }
        val cardWhen = Regex("\"when\"\\s*:\\s*\"([^\"]+)\"")
        for (card in cards) {
            for (match in cardWhen.findAll(card.historyJson)) {
                val day = match.groupValues[1].take(10)
                if (day.length == 10) attempts[day] = (attempts[day] ?: 0) + 1
            }
        }
        val first = todayDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).minusWeeks((count - 1).toLong())
        return (0 until count).map { index ->
            val start = first.plusWeeks(index.toLong())
            val days = (0 until 7).map { offset ->
                val date = start.plusDays(offset.toLong()).toString()
                HeatDay(
                    date = date,
                    attempts = attempts[date] ?: 0,
                    minutes = minutes[date] ?: 0,
                    level = Stats.activityLevel(minutes[date] ?: 0, attempts[date] ?: 0),
                    future = date > today
                )
            }
            HeatWeek(start.toString(), days)
        }
    }

    /** The nearest topic-planner exam, with the same local readiness and queue evidence as Today. */
    fun exam(
        workspace: StudyWorkspace.State,
        questions: List<QuestionEntity>,
        cards: List<Flashcards.Card>,
        assignments: List<Assignments.Assignment>,
        readings: List<ReadingPlan.Row>,
        today: String
    ): ExamCard? {
        val plan = TodayDashboard.nextPlan(workspace.plans, today) ?: return null
        val studyPlan = TodayDashboard.studyPlan(
            workspace.plans, questions, cards, assignments, workspace.lectures, readings, today
        ) ?: return null
        val mastered = plan.topics.count { topic ->
            val target = if (topic.targetPasses > 0) topic.targetPasses else plan.targetPasses.coerceAtLeast(1)
            topic.passes >= target
        }
        val declared = plan.topics.size
        val pct = if (declared > 0) (mastered * 100.0 / declared).roundToInt() else 0
        return ExamCard(
            course = studyPlan.course,
            examDay = studyPlan.examDay,
            daysLeft = studyPlan.daysLeft,
            readiness = studyPlan.readiness,
            due = studyPlan.due,
            fresh = studyPlan.fresh,
            cardsDue = studyPlan.cardsDue,
            masteredTopics = mastered,
            declaredTopics = declared,
            masteryPct = pct
        )
    }

    fun knownCount(attempts: Int, correct: Int): Boolean =
        attempts >= 2 && correct.toDouble() / max(1, attempts) >= KNOWN_ACCURACY
}
