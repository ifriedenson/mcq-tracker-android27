package com.mcq_tracker.domain

import com.mcq_tracker.data.QuestionEntity
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

/**
 * The local halves of `src/today-view.js`, `src/due-queue.js` and
 * `src/study-plan.js`. Everything here reads questions, cards, assignments,
 * lectures, topic-planner plans and reading plans already stored on the
 * device. Calendar events and vault notes are deliberately not invented.
 */
object TodayDashboard {
    const val MAX_PAGES = 1_000_000

    data class Header(
        val total: Int,
        val visible: Int,
        val hidden: Int,
        val due: Int,
        val fresh: Int
    ) {
        val text: String
            get() = "$due due · $fresh new · $visible question${if (visible == 1) "" else "s"}" +
                if (hidden > 0) " · $hidden hidden" else ""
    }

    data class CardCounts(
        val enabled: Boolean,
        val total: Int,
        val due: Int,
        val fresh: Int
    ) {
        val dueOrNew: Int get() = due + fresh
    }

    enum class ItemType { QUESTION, CARD, VOCAB }

    data class DueItem(
        val type: ItemType,
        val id: String,
        val title: String,
        val meta: String,
        val course: String,
        val deck: String,
        val isNew: Boolean,
        val dueDate: String
    )

    data class DueCounts(val questions: Int = 0, val cards: Int = 0, val vocab: Int = 0) {
        val cardTotal: Int get() = cards + vocab
        val total: Int get() = questions + cards + vocab
    }

    data class DueQueue(
        val items: List<DueItem>,
        val all: List<DueItem>,
        val overflow: List<DueItem>,
        val counts: DueCounts,
        val shown: DueCounts,
        val dailyCap: Int
    ) {
        val deferred: Int get() = overflow.size
    }

    data class Task(
        val id: String,
        val kind: String,
        val title: String,
        val meta: String,
        val minutes: Int,
        val assignmentId: String = ""
    )

    data class StudyPlan(
        val examDay: String,
        val daysLeft: Int,
        val course: String,
        val total: Int,
        val due: Int,
        val fresh: Int,
        val attempted: Int,
        val accuracy: Double?,
        val weakSkill: String,
        val cardsDue: Int,
        val readiness: Int?,
        val evidence: List<String>,
        val workItems: List<String>,
        val poolIds: List<String>,
        val cramIds: List<String>
    )

    data class NextExam(
        val course: String,
        val examDay: String,
        val daysLeft: Int,
        val resourceTitle: String,
        val resourceUrl: String
    )

    /** One resource the user attached to a dated exam, like `ap-resources.js`. */
    data class ExamResource(val title: String, val url: String)

    /**
     * The attach store's pure half: a map keyed by course and exam day. The
     * official AP link is shown whether or not anything is attached, so this
     * never replaces it.
     */
    object ExamResources {
        const val MAX_PER_EXAM = 8
        private const val SEP = "\t"

        fun key(course: String, examDay: String): String =
            course.trim().lowercase() + "|" + examDay.trim().take(10)

        fun forExam(map: Map<String, List<ExamResource>>, course: String, examDay: String): List<ExamResource> =
            map[key(course, examDay)].orEmpty()

        fun add(
            map: Map<String, List<ExamResource>>,
            course: String,
            examDay: String,
            resource: ExamResource
        ): Map<String, List<ExamResource>> {
            val title = resource.title.trim()
            val url = resource.url.trim()
            if (title.isEmpty() && url.isEmpty()) return map
            val k = key(course, examDay)
            val current = map[k].orEmpty()
            val withoutSame = current.filterNot { it.url.trim().equals(url, ignoreCase = true) && url.isNotEmpty() }
            val next = (withoutSame + ExamResource(title.ifEmpty { url }, url)).takeLast(MAX_PER_EXAM)
            return map + (k to next)
        }

        fun remove(
            map: Map<String, List<ExamResource>>,
            course: String,
            examDay: String,
            url: String
        ): Map<String, List<ExamResource>> {
            val k = key(course, examDay)
            val current = map[k].orEmpty()
            val next = current.filterNot { it.url == url }
            if (next.size == current.size) return map
            return if (next.isEmpty()) map - k else map + (k to next)
        }

        /** Resources already attached to other exams, so an attach can be reused. */
        fun suggestions(map: Map<String, List<ExamResource>>, course: String, examDay: String): List<ExamResource> {
            val own = key(course, examDay)
            val seen = HashSet<String>()
            val out = ArrayList<ExamResource>()
            for ((k, list) in map) {
                if (k == own) continue
                for (item in list) {
                    val mark = item.title.lowercase() + "|" + item.url.lowercase()
                    if (seen.add(mark)) out += item
                }
            }
            return out
        }

        fun encode(map: Map<String, List<ExamResource>>): String = map.entries
            .sortedBy { it.key }
            .joinToString("\n") { (k, list) ->
                list.joinToString("\n") { item ->
                    k + SEP + clean(item.title) + SEP + clean(item.url)
                }
            }

        fun decode(text: String?): Map<String, List<ExamResource>> {
            if (text.isNullOrBlank()) return emptyMap()
            val out = LinkedHashMap<String, MutableList<ExamResource>>()
            for (line in text.lineSequence()) {
                val parts = line.split(SEP)
                if (parts.size < 3) continue
                val k = parts[0].trim()
                val title = parts[1].trim()
                val url = parts[2].trim()
                if (k.isEmpty() || (title.isEmpty() && url.isEmpty())) continue
                val list = out.getOrPut(k) { ArrayList() }
                if (list.size < MAX_PER_EXAM) list += ExamResource(title.ifEmpty { url }, url)
            }
            return out.mapValues { it.value.toList() }
        }

        private fun clean(value: String): String = value.replace(SEP, " ").replace("\n", " ").replace("\r", " ")
    }

    /**
     * Cards that were answered but never rated, so a grade is still owed. This
     * reads stored fields only: this build has no AI grader, so an AI-graded
     * answer cannot be pending, and the screen says that separately.
     */
    fun pendingGrades(cards: List<Flashcards.Card>): List<Flashcards.Card> = cards.filter {
        it.attempts > 0 && it.lastRating.isBlank() && it.studyStatus != "suspended"
    }

    fun header(questions: List<QuestionEntity>, today: String): Header {
        val visible = questions.filter { QuestionQueue.isStudyable(it, today) }
        return Header(
            total = questions.size,
            visible = visible.size,
            hidden = questions.size - visible.size,
            due = visible.count { QuestionQueue.isDue(it, today) },
            fresh = visible.count { QuestionQueue.isNew(it) }
        )
    }

    fun flashcardCounts(cards: List<Flashcards.Card>, enabled: Boolean, today: String, now: LocalDateTime): CardCounts =
        CardCounts(
            enabled = enabled,
            total = cards.size,
            due = if (enabled) cards.count { it.studyable && Flashcards.isDue(it, today, now) } else 0,
            fresh = if (enabled) cards.count { it.studyable && Flashcards.isNew(it) } else 0
        )

    /**
     * `buildDueQueue`: due before new, oldest review first, then type/title/id.
     * The plugin's daily cap applies to the merged list, not only questions.
     */
    fun dueQueue(
        questions: List<QuestionEntity>,
        cards: List<Flashcards.Card>,
        cardsEnabled: Boolean,
        today: String,
        dailyCap: Int,
        limit: Int = 5,
        now: LocalDateTime = LocalDateTime.now()
    ): DueQueue {
        val rows = ArrayList<DueItem>()
        for (question in questions) {
            if (!QuestionQueue.isStudyable(question, today)) continue
            val isNew = question.attempts <= 0
            val date = question.nextReview.orEmpty().take(10)
            if (!isNew && !QuestionQueue.isDue(question, today)) continue
            rows += DueItem(
                type = ItemType.QUESTION,
                id = question.id,
                title = question.officialId.ifBlank { question.id },
                meta = listOf("Question", question.course).filter { it.isNotBlank() }.joinToString(" · "),
                course = question.course,
                deck = "",
                isNew = isNew,
                dueDate = date
            )
        }
        if (cardsEnabled) {
            for (card in cards) {
                if (!card.studyable) continue
                val isNew = card.attempts <= 0
                val due = Flashcards.isDue(card, today, now)
                if (!isNew && !due) continue
                rows += DueItem(
                    type = if (card.kind == "vocab") ItemType.VOCAB else ItemType.CARD,
                    id = card.id,
                    title = card.title.ifBlank { if (card.isVocab) card.front else "Flashcard" },
                    meta = listOf(
                        if (card.isVocab) "Vocabulary" else "Flashcard",
                        card.course,
                        card.deck
                    ).filter { it.isNotBlank() }.joinToString(" · "),
                    course = card.course,
                    deck = card.deck,
                    isNew = isNew,
                    dueDate = card.nextReview.take(10)
                )
            }
        }
        rows.sortWith(
            compareBy<DueItem> { if (it.isNew) 1 else 0 }
                .thenBy { it.dueDate }
                .thenBy { it.type.name.lowercase() }
                .thenBy { it.title.lowercase() }
                .thenBy { it.id }
        )
        val counts = counts(rows)
        val cap = dailyCap.coerceIn(0, 500)
        val capped = if (cap > 0) rows.take(cap) else rows
        val overflow = if (cap > 0) rows.drop(cap) else emptyList()
        val take = limit.coerceAtLeast(0)
        return DueQueue(
            items = if (take > 0) capped.take(take) else emptyList(),
            all = capped,
            overflow = overflow,
            counts = counts,
            shown = counts(capped),
            dailyCap = cap
        )
    }

    private fun counts(rows: List<DueItem>): DueCounts = DueCounts(
        questions = rows.count { it.type == ItemType.QUESTION },
        cards = rows.count { it.type == ItemType.CARD },
        vocab = rows.count { it.type == ItemType.VOCAB }
    )

    /** `buildDailyTasks`: one review task, then the nearest three assignment deadlines. */
    fun tasks(
        questions: List<QuestionEntity>,
        cards: List<Flashcards.Card>,
        cardsEnabled: Boolean,
        assignments: List<Assignments.Assignment>,
        today: String,
        now: LocalDateTime = LocalDateTime.now()
    ): List<Task> {
        val dueQuestions = questions.count { QuestionQueue.isDue(it, today) }
        val dueCards = if (cardsEnabled) {
            cards.count { it.studyable && (Flashcards.isNew(it) || Flashcards.isDue(it, today, now)) }
        } else 0
        val review = dueQuestions + dueCards
        val rows = ArrayList<Task>()
        if (review > 0) {
            rows += Task(
                id = "review",
                kind = "review",
                title = "Review $review due item${if (review == 1) "" else "s"}",
                meta = "Questions and flashcards due today",
                minutes = 5
            )
        }
        Assignments.assignmentTasks(assignments, today, 7).take(3).forEach { row ->
            val meta = listOf(
                row.assignment.course,
                row.state.label,
                if (row.assignment.estimate > 0) "~${Assignments.formatEstimate(row.assignment.estimate)}" else ""
            ).filter { it.isNotBlank() }.joinToString(" · ")
            rows += Task(
                id = "assignment-${row.assignment.id}",
                kind = "assignment",
                title = row.assignment.title,
                meta = meta,
                minutes = row.assignment.estimate,
                assignmentId = row.assignment.id
            )
        }
        return rows
    }

    fun workload(assignments: List<Assignments.Assignment>, today: String): Assignments.Workload =
        Assignments.workload(assignments, today)

    fun studyPlan(
        plans: List<StudyWorkspace.Plan>,
        questions: List<QuestionEntity>,
        cards: List<Flashcards.Card>,
        assignments: List<Assignments.Assignment>,
        lectures: List<StudyWorkspace.Lecture>,
        readings: List<ReadingPlan.Row>,
        today: String,
        cramLimit: Int = 40
    ): StudyPlan? {
        val plan = nextPlan(plans, today) ?: return null
        val examDay = plan.examDate.take(10)
        val daysLeft = daysBetween(today, examDay) ?: 0
        val course = plan.course.trim().ifEmpty { "Your exam" }
        val courseQuestions = questions.filter {
            QuestionQueue.isStudyable(it, today) && (sameCourse(it.course, course) || sameCourse(it.test, course))
        }
        val courseCards = cards.filter { it.studyable && sameCourse(it.course, course) }
        val due = courseQuestions.count { it.attempts > 0 && !it.nextReview.isNullOrBlank() && it.nextReview.orEmpty().take(10) <= today }
        val fresh = courseQuestions.count { it.attempts <= 0 }
        val attempted = courseQuestions.filter { it.attempts > 0 }
        val accuracy = if (courseQuestions.sumOf { it.attempts } == 0) null else {
            val attempts = courseQuestions.sumOf { it.attempts }
            val correct = courseQuestions.sumOf { minOf(it.correctCount, it.attempts) }
            correct.toDouble() / attempts
        }
        val weak = Stats.weakest(courseQuestions)?.skill.orEmpty()
        val cardsDue = courseCards.count {
            it.attempts <= 0 || (it.nextReview.isNotBlank() && it.nextReview.take(10) <= today)
        }
        val coverage = if (courseQuestions.isEmpty()) 0.0 else attempted.size.toDouble() / courseQuestions.size
        val readiness = readiness(courseQuestions, due, daysLeft)
        val evidence = ArrayList<String>()
        evidence += "Accuracy: ${accuracy?.let { (it * 100).roundToInt().toString() + "%" } ?: "—"} (${attempted.size} attempted)"
        evidence += "Question coverage: ${attempted.size}/${courseQuestions.size} questions practised"
        evidence += "Due backlog: $due due question${if (due == 1) "" else "s"}"
        if (daysLeft <= 2) evidence += "Exam urgency applies (${if (daysLeft == 0) "exam today" else "two days or less"})"
        val work = ArrayList<String>()
        val courseLectures = lectures.filter { sameCourse(it.course, course) }
        if (courseLectures.isNotEmpty()) {
            work += "Review ${courseLectures.size} lecture${if (courseLectures.size == 1) "" else "s"}"
        }
        val pages = readings.filter { it.course.isBlank() || sameCourse(it.course, course) }
            .sumOf { it.pagesRemaining }
        if (pages > 0) work += "Read $pages page${if (pages == 1) "" else "s"}"
        val openAssignments = assignments.filter {
            it.open && sameCourse(it.course, course) && it.type !in setOf("exam", "test") &&
                (it.due.isBlank() || it.due <= examDay)
        }
        if (openAssignments.isNotEmpty()) {
            work += "Finish ${openAssignments.size} assignment${if (openAssignments.size == 1) "" else "s"}"
        }
        return StudyPlan(
            examDay = examDay,
            daysLeft = daysLeft,
            course = course,
            total = courseQuestions.size,
            due = due,
            fresh = fresh,
            attempted = attempted.size,
            accuracy = accuracy,
            weakSkill = weak,
            cardsDue = cardsDue,
            readiness = if (courseQuestions.isEmpty()) null else readiness,
            evidence = evidence,
            workItems = work,
            poolIds = courseQuestions.map { it.id },
            cramIds = cramPool(courseQuestions, today, cramLimit).map { it.id }
        )
    }

    fun nextExam(
        plans: List<StudyWorkspace.Plan>,
        today: String
    ): NextExam? = upcomingExams(plans, today).firstOrNull()

    /** The exam carousel from `study-plan.js`: the nearest exams, each with its resource. */
    fun upcomingExams(
        plans: List<StudyWorkspace.Plan>,
        today: String,
        limit: Int = 3
    ): List<NextExam> = plans
        .filter { it.examDate.length >= 10 && it.examDate.take(10) >= today }
        .sortedWith(compareBy<StudyWorkspace.Plan> { it.examDate.take(10) }.thenBy { it.course.lowercase() })
        .map { plan ->
            val examDay = plan.examDate.take(10)
            val course = plan.course.trim().ifEmpty { "Your exam" }
            val resource = apResourceForCourse(course)
            NextExam(
                course = course,
                examDay = examDay,
                daysLeft = daysBetween(today, examDay) ?: 0,
                resourceTitle = resource?.title.orEmpty(),
                resourceUrl = resource?.url.orEmpty()
            )
        }
        .take(limit.coerceAtLeast(0))

    fun nextPlan(plans: List<StudyWorkspace.Plan>, today: String): StudyWorkspace.Plan? =
        plans.filter { it.examDate.length >= 10 && it.examDate.take(10) >= today }
            .sortedWith(compareBy<StudyWorkspace.Plan> { it.examDate.take(10) }.thenBy { it.course.lowercase() })
            .firstOrNull()

    fun apResourceForCourse(course: String): ReferenceApResources.Resource? {
        val match = ReferenceApResources.COURSES.firstOrNull {
            course.contains(it.name, ignoreCase = true) || it.name.contains(course, ignoreCase = true) ||
                course.contains(it.id, ignoreCase = true)
        } ?: return null
        return ReferenceApResources.resourcesForCourse(match.id).resources.firstOrNull { it.type == "practice" }
            ?: ReferenceApResources.resourcesForCourse(match.id).resources.firstOrNull()
    }

    /** `readinessScore` from study-plan.js, including the two-day urgency penalty. */
    fun readiness(questions: List<QuestionEntity>, due: Int, daysLeft: Int): Int {
        val total = questions.size
        if (total == 0) return 0
        val seen = questions.count { it.attempts > 0 }
        val attempts = questions.sumOf { it.attempts }
        val correct = questions.sumOf { minOf(it.correctCount, it.attempts) }
        val accuracy = if (attempts == 0) 0.0 else correct.toDouble() / attempts
        val coverage = seen.toDouble() / total
        val backlog = due.toDouble() / maxOf(1, total)
        val urgency = if (daysLeft <= 2) 0.04 else 0.0
        return (100 * (0.5 * accuracy + 0.32 * coverage + 0.18 * (1 - backlog)) - urgency * 100)
            .roundToInt().coerceIn(0, 100)
    }

    /** `buildCramPool`: missed and due first; skip far-future reviews unless missed or flagged. */
    fun cramPool(questions: List<QuestionEntity>, today: String, limit: Int = 40): List<QuestionEntity> {
        val horizon = runCatching { LocalDate.parse(today).plusDays(30).toString() }.getOrDefault(today)
        val scored = ArrayList<Pair<QuestionEntity, Int>>()
        for (question in questions) {
            val future = question.nextReview.orEmpty().take(10)
            if (future.isNotEmpty() && future > horizon && !question.result.equals("incorrect") && !question.flagged) continue
            var score = 0
            if (question.result.equals("incorrect")) score += 50
            if (QuestionQueue.isDue(question, today)) score += 30
            if (question.attempts <= 0) score += 15
            if (question.flagged) score += 10
            if (question.attempts > 0) {
                val accuracy = minOf(question.correctCount, question.attempts).toDouble() / question.attempts
                score += ((1 - accuracy) * 20).roundToInt()
            }
            scored += question to score
        }
        return scored.sortedWith(
            compareByDescending<Pair<QuestionEntity, Int>> { it.second }
                .thenBy { it.first.id }
        ).take(limit.coerceIn(1, 200)).map { it.first }
    }

    fun daysBetween(from: String, to: String): Int? = runCatching {
        ChronoUnit.DAYS.between(LocalDate.parse(from.take(10)), LocalDate.parse(to.take(10))).toInt()
    }.getOrNull()

    private fun sameCourse(a: String, b: String): Boolean =
        a.trim().isNotEmpty() && a.trim().equals(b.trim(), ignoreCase = true)
}
