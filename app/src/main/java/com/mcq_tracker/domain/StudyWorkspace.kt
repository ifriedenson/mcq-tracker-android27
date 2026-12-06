package com.mcq_tracker.domain

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Port of the local halves of `src/study-workspace.js`: Feynman cycles, the
 * topic planner, subjects/projects/absences and local study tasks.
 *
 * The plugin keeps all four in its settings object. Android keeps them in one
 * Room JSON row because they are one workspace's local records; the codec in
 * `data/StudyWorkspaceStore.kt` only serialises what is modelled here.
 */
object StudyWorkspace {
    const val MAX_TEXT = 12000
    const val MAX_TITLE = 200
    const val MAX_FEYNMAN = 100
    const val MAX_SUBJECTS = 80
    const val MAX_ABSENCES = 500
    const val MAX_PLANS = 80
    const val MAX_TOPICS = 80
    const val MAX_TASKS = 500
    const val MAX_PROJECTS = 50

    val FEYNMAN_STEPS = listOf("Explain it simply", "Find the gaps", "Simplify and connect", "Teach it back")
    val FEYNMAN_KEYS = listOf("explain", "gaps", "simplify", "teach")
    val FEYNMAN_PROMPTS = listOf(
        "Write what you already know without looking anything up.",
        "Where did you hesitate, hand-wave or use a term you cannot define?",
        "Rewrite the explanation with a concrete example or analogy.",
        "Explain it again as if teaching someone who has never seen it."
    )
    val SCORE_LABELS = listOf("Clarity", "Accuracy", "Simplicity")

    data class Scores(val clarity: Int = 0, val accuracy: Int = 0, val simplicity: Int = 0) {
        fun value(key: String): Int = when (key) {
            "clarity" -> clarity
            "accuracy" -> accuracy
            "simplicity" -> simplicity
            else -> 0
        }

        fun with(key: String, value: Int): Scores {
            val clean = value.coerceIn(0, 5)
            return when (key) {
                "clarity" -> copy(clarity = clean)
                "accuracy" -> copy(accuracy = clean)
                "simplicity" -> copy(simplicity = clean)
                else -> this
            }
        }
    }

    data class FeynmanSession(
        val id: String,
        val topic: String,
        val course: String = "",
        val step: Int = 0,
        val answers: Map<String, String> = emptyMap(),
        val scores: Scores = Scores(),
        val completed: Boolean = false,
        val createdAt: Long = 0L,
        val updatedAt: Long = 0L
    )

    data class Project(
        val id: String,
        val title: String,
        val due: String = "",
        val done: Boolean = false,
        val createdAt: Long = 0L
    )

    data class Subject(
        val id: String,
        val name: String,
        val folder: String = "",
        val color: String = "#7c9cf5",
        val projects: List<Project> = emptyList(),
        val createdAt: Long = 0L
    )

    data class Absence(
        val id: String,
        val subject: String,
        val date: String,
        val reason: String = "",
        val createdAt: Long = 0L
    )

    data class Topic(
        val id: String,
        val name: String,
        val passes: Int = 0,
        val targetPasses: Int = 3
    )

    data class Plan(
        val id: String,
        val course: String,
        val examDate: String = "",
        val bufferDays: Int = 2,
        val targetPasses: Int = 3,
        val topics: List<Topic> = emptyList(),
        val createdAt: Long = 0L
    )

    data class Task(
        val id: String,
        val title: String,
        val course: String = "",
        val tags: List<String> = emptyList(),
        val due: String = "",
        val done: Boolean = false,
        val doneAt: String = "",
        val priority: String = "",
        val source: String = "manual",
        val createdAt: Long = 0L
    )

    data class State(
        val feynman: List<FeynmanSession> = emptyList(),
        val subjects: List<Subject> = emptyList(),
        val absences: List<Absence> = emptyList(),
        val plans: List<Plan> = emptyList(),
        val tasks: List<Task> = emptyList()
    )

    data class PlanDay(val date: String, val topics: List<String>)

    data class Allocation(
        val start: String,
        val studyEnd: String,
        val examDate: String,
        val bufferDays: Int,
        val daysLeft: Long,
        val studyDays: Int,
        val days: List<PlanDay>,
        val remainingPasses: Int,
        val complete: Boolean
    )

    data class PlanProgress(val passes: Int, val target: Int, val percent: Int, val complete: Boolean)

    data class PlanSummary(
        val allocation: Allocation,
        val progress: PlanProgress,
        val nextDay: PlanDay?
    )

    data class TaskSummary(
        val total: Int,
        val open: Int,
        val done: Int,
        val overdue: Int,
        val dueToday: Int,
        val upcoming: Int,
        val next: Task?
    )

    data class SubjectRow(
        val subject: Subject,
        val openProjects: Int,
        val doneProjects: Int,
        val absences: Int,
        val nextProject: Project?
    )

    /** `util.js:hashString`, the same FNV-1a seed the plugin uses for ids. */
    fun idFor(prefix: String, parts: List<String>): String =
        "$prefix-${Attendance.hashString(parts.joinToString("|"))}"

    fun text(value: String, max: Int = MAX_TITLE): String =
        value.trim().take(max)

    fun day(value: String): String =
        runCatching { LocalDate.parse(value.trim()).toString() }.getOrDefault("")

    fun addDays(day: String, days: Int): String =
        runCatching { LocalDate.parse(day).plusDays(days.toLong()).toString() }.getOrDefault("")

    fun daysBetween(start: String, end: String): Long =
        runCatching { ChronoUnit.DAYS.between(LocalDate.parse(start), LocalDate.parse(end)) }.getOrDefault(0)

    fun color(value: String): String =
        if (Regex("^#[0-9a-fA-F]{6}$").matches(value.trim())) value.trim().lowercase() else "#7c9cf5"

    fun tagValue(raw: String): String = raw.trim()
        .replace(Regex("^#+"), "")
        .replace(Regex("[\\s,]+"), "-")
        .replace(Regex("-+"), "-")
        .replace(Regex("^-|-$"), "")
        .take(24)

    fun tags(raw: String): List<String> {
        val out = ArrayList<String>()
        val seen = HashSet<String>()
        for (item in raw.split(Regex("[\\s,]+"))) {
            val tag = tagValue(item)
            if (tag.isEmpty() || !seen.add(tag.lowercase())) continue
            out += tag
            if (out.size >= 4) break
        }
        return out
    }

    fun scores(clarity: Int, accuracy: Int, simplicity: Int): Scores =
        Scores(clarity.coerceIn(0, 5), accuracy.coerceIn(0, 5), simplicity.coerceIn(0, 5))

    fun feynmanAverage(scores: Scores): Double {
        val values = listOf(scores.clarity, scores.accuracy, scores.simplicity).filter { it > 0 }
        if (values.isEmpty()) return 0.0
        return Math.round(values.average() * 10.0) / 10.0
    }

    fun feynmanWeakPoints(scores: Scores): List<String> =
        listOf("clarity", "accuracy", "simplicity").filter { scores.value(it) in 1..3 }

    fun feynmanStepKey(step: Int): String = FEYNMAN_KEYS[step.coerceIn(0, FEYNMAN_KEYS.lastIndex)]

    fun createFeynman(topic: String, course: String, now: Long): FeynmanSession? {
        val name = text(topic)
        if (name.isEmpty()) return null
        return FeynmanSession(
            id = idFor("feynman", listOf(name, text(course), now.toString())),
            topic = name,
            course = text(course),
            createdAt = now,
            updatedAt = now
        )
    }

    fun savedFeynman(sessions: List<FeynmanSession>): List<FeynmanSession> =
        sessions.sortedWith(compareByDescending<FeynmanSession> { it.updatedAt }.thenByDescending { it.createdAt })

    fun createSubject(name: String, folder: String, colorValue: String, now: Long): Subject? {
        val clean = text(name)
        if (clean.isEmpty()) return null
        return Subject(
            id = idFor("subject", listOf(clean)),
            name = clean,
            folder = folder.trim().trim('/'),
            color = color(colorValue),
            createdAt = now
        )
    }

    fun createProject(subject: Subject?, title: String, due: String, now: Long): Project? {
        val clean = text(title)
        if (subject == null || clean.isEmpty()) return null
        val whenDue = day(due)
        return Project(
            id = idFor("project", listOf(clean, whenDue, now.toString())),
            title = clean,
            due = whenDue,
            createdAt = now
        )
    }

    fun createAbsence(subject: String, date: String, reason: String, now: Long): Absence? {
        val name = text(subject)
        val on = day(date)
        if (name.isEmpty() || on.isEmpty()) return null
        return Absence(
            id = idFor("absence", listOf(name, on, text(reason))),
            subject = name,
            date = on,
            reason = text(reason),
            createdAt = now
        )
    }

    fun createPlan(
        course: String,
        examDate: String,
        bufferDays: Int,
        targetPasses: Int,
        topicNames: List<String>,
        now: Long
    ): Plan? {
        val name = text(course)
        val exam = day(examDate)
        if (name.isEmpty() || exam.isEmpty()) return null
        val target = targetPasses.coerceIn(1, 20)
        val topics = ArrayList<Topic>()
        for (raw in topicNames) {
            val topicName = text(raw)
            if (topicName.isEmpty()) continue
            topics += Topic(
                id = idFor("topic", listOf(topicName, topics.size.toString())),
                name = topicName,
                targetPasses = target
            )
            if (topics.size >= MAX_TOPICS) break
        }
        return Plan(
            id = idFor("plan", listOf(name, exam, now.toString())),
            course = name,
            examDate = exam,
            bufferDays = bufferDays.coerceIn(0, 60),
            targetPasses = target,
            topics = topics,
            createdAt = now
        )
    }

    fun planProgress(plan: Plan): PlanProgress {
        if (plan.topics.isEmpty()) return PlanProgress(0, 0, 0, false)
        val passes = plan.topics.sumOf { it.passes }
        val target = plan.topics.sumOf { if (it.targetPasses > 0) it.targetPasses else plan.targetPasses.coerceAtLeast(1) }
        return PlanProgress(
            passes = passes,
            target = target,
            percent = if (target > 0) (passes * 100 / target).coerceIn(0, 100) else 0,
            complete = target > 0 && passes >= target
        )
    }

    /** `allocatePlan`: one remaining pass per study day, round-robin, buffer left free. */
    fun allocate(plan: Plan, today: String): Allocation {
        val start = day(today).ifEmpty { LocalDate.now().toString() }
        val exam = day(plan.examDate)
        val buffer = plan.bufferDays.coerceIn(0, 60)
        val work = plan.topics.map {
            it.name.trim() to (it.targetPasses - it.passes).coerceAtLeast(0)
        }.filter { it.first.isNotEmpty() && it.second > 0 }.toMutableList()
        val studyEnd = if (exam.isNotEmpty()) addDays(exam, -buffer) else ""
        val days = ArrayList<PlanDay>()
        if (exam.isNotEmpty() && studyEnd.isNotEmpty() && studyEnd >= start) {
            var cursor = 0
            var day = start
            while (day <= studyEnd) {
                var picked = ""
                var tries = 0
                while (tries < work.size) {
                    val index = cursor % work.size
                    val candidate = work[index]
                    cursor += 1
                    tries += 1
                    if (candidate.second > 0) {
                        picked = candidate.first
                        work[index] = candidate.first to (candidate.second - 1)
                        break
                    }
                }
                if (picked.isEmpty() && work.none { it.second > 0 }) break
                days += PlanDay(day, if (picked.isEmpty()) emptyList() else listOf(picked))
                day = addDays(day, 1)
            }
        }
        return Allocation(
            start = start,
            studyEnd = studyEnd,
            examDate = exam,
            bufferDays = buffer,
            daysLeft = if (exam.isEmpty()) 0 else daysBetween(start, exam).coerceAtLeast(0),
            studyDays = days.count { it.topics.isNotEmpty() },
            days = days,
            remainingPasses = work.sumOf { it.second },
            complete = work.isEmpty() && exam.isNotEmpty()
        )
    }

    fun planSummary(plan: Plan, today: String): PlanSummary {
        val allocation = allocate(plan, today)
        return PlanSummary(allocation, planProgress(plan), allocation.days.firstOrNull { it.topics.isNotEmpty() })
    }

    fun createTask(
        title: String,
        course: String,
        due: String,
        rawTags: String,
        now: Long
    ): Task? {
        val clean = text(title)
        if (clean.isEmpty()) return null
        return Task(
            id = idFor("task", listOf(clean, text(course), day(due), now.toString())),
            title = clean,
            course = text(course),
            tags = tags(rawTags),
            due = day(due),
            createdAt = now
        )
    }

    /** `planExamTasks`: one task per topic pass, spread evenly before the exam. */
    fun planExamTasks(
        course: String,
        examDate: String,
        topicsText: String,
        passes: Int,
        today: String,
        now: Long
    ): List<Task> {
        val name = text(course)
        val exam = day(examDate)
        val start = day(today).ifEmpty { LocalDate.now().toString() }
        if (name.isEmpty() || exam.isEmpty() || exam <= start) return emptyList()
        val topics = topicsText.split('\n', ',').map { text(it) }.filter { it.isNotEmpty() }
        if (topics.isEmpty()) return emptyList()
        val count = passes.coerceIn(1, 3)
        val last = addDays(exam, -1)
        val days = ArrayList<String>()
        var cursor = start
        while (cursor.isNotEmpty() && cursor <= last) {
            days += cursor
            cursor = addDays(cursor, 1)
        }
        if (days.isEmpty()) return emptyList()
        val total = minOf(MAX_TASKS, topics.size * count)
        val out = ArrayList<Task>()
        for (index in 0 until total) {
            val pass = index / topics.size + 1
            val topic = topics[index % topics.size]
            val due = days[minOf(days.lastIndex, index * days.size / total)]
            val title = if (count == 1) "Study $topic" else "Study $topic (pass $pass)"
            out += Task(
                id = idFor("task", listOf(title, name, due, (now + index).toString())),
                title = title,
                course = name,
                due = due,
                source = "exam",
                createdAt = now + index
            )
        }
        return out
    }

    fun isHighPriority(task: Task): Boolean = task.priority == "high"

    /** Open-task order: high priority first, then due date, then oldest. */
    fun compareTasks(a: Task, b: Task): Int {
        val priority = (if (isHighPriority(b)) 1 else 0) - (if (isHighPriority(a)) 1 else 0)
        if (priority != 0) return priority
        val due = (a.due.ifEmpty { "9999-12-31" }).compareTo(b.due.ifEmpty { "9999-12-31" })
        return if (due != 0) due else a.createdAt.compareTo(b.createdAt)
    }

    fun orderedTasks(tasks: List<Task>): List<Task> =
        tasks.sortedWith { a, b ->
            val done = (if (a.done) 1 else 0).compareTo(if (b.done) 1 else 0)
            if (done != 0) done else compareTasks(a, b)
        }

    fun taskSummary(tasks: List<Task>, today: String): TaskSummary {
        val day = day(today).ifEmpty { LocalDate.now().toString() }
        val open = tasks.filter { !it.done }.sortedWith(::compareTasks)
        return TaskSummary(
            total = tasks.size,
            open = open.size,
            done = tasks.size - open.size,
            overdue = open.count { it.due.isNotEmpty() && it.due < day },
            dueToday = open.count { it.due == day },
            upcoming = open.count { it.due.isEmpty() || it.due > day },
            next = open.firstOrNull()
        )
    }

    fun subjectRows(state: State): List<SubjectRow> = state.subjects.map { subject ->
        val absences = state.absences.count { it.subject.equals(subject.name, ignoreCase = true) }
        val open = subject.projects.filter { !it.done }
        SubjectRow(
            subject = subject,
            openProjects = open.size,
            doneProjects = subject.projects.size - open.size,
            absences = absences,
            nextProject = open.filter { it.due.isNotEmpty() }.minByOrNull { it.due }
        )
    }

    /** `normalize*`: bounded, de-duplicated records, in the plugin's caps. */
    fun normalize(state: State): State = State(
        feynman = state.feynman
            .filter { it.topic.isNotBlank() && it.id.isNotBlank() }
            .distinctBy { it.id }
            .take(MAX_FEYNMAN)
            .map {
                val completed = it.completed || it.step >= FEYNMAN_STEPS.size
                it.copy(
                    topic = text(it.topic),
                    course = text(it.course),
                    step = if (completed) FEYNMAN_STEPS.size else it.step.coerceIn(0, FEYNMAN_STEPS.size - 1),
                    answers = it.answers.mapValues { (_, value) -> value.take(MAX_TEXT) },
                    scores = scores(it.scores.clarity, it.scores.accuracy, it.scores.simplicity),
                    completed = completed
                )
            },
        subjects = state.subjects
            .filter { it.name.isNotBlank() && it.id.isNotBlank() }
            .distinctBy { it.id }
            .take(MAX_SUBJECTS)
            .map {
                it.copy(
                    name = text(it.name),
                    folder = it.folder.trim().trim('/'),
                    color = color(it.color),
                    projects = it.projects.filter { project -> project.title.isNotBlank() }
                        .distinctBy { project -> project.id }
                        .take(MAX_PROJECTS)
                )
            },
        absences = state.absences
            .filter { it.subject.isNotBlank() && day(it.date).isNotEmpty() }
            .distinctBy { it.id }
            .take(MAX_ABSENCES)
            .map { it.copy(subject = text(it.subject), date = day(it.date), reason = text(it.reason)) },
        plans = state.plans
            .filter { it.course.isNotBlank() && day(it.examDate).isNotEmpty() }
            .distinctBy { it.id }
            .take(MAX_PLANS)
            .map {
                it.copy(
                    course = text(it.course),
                    examDate = day(it.examDate),
                    bufferDays = it.bufferDays.coerceIn(0, 60),
                    targetPasses = it.targetPasses.coerceIn(1, 20),
                    topics = it.topics.filter { topic -> topic.name.isNotBlank() }
                        .distinctBy { topic -> topic.id }
                        .take(MAX_TOPICS)
                        .map { topic ->
                            val target = topic.targetPasses.coerceIn(1, 20)
                            topic.copy(
                                name = text(topic.name),
                                passes = topic.passes.coerceIn(0, target),
                                targetPasses = target
                            )
                        }
                )
            },
        tasks = state.tasks
            .filter { it.title.isNotBlank() }
            .distinctBy { it.id }
            .take(MAX_TASKS)
            .map {
                it.copy(
                    title = text(it.title),
                    course = text(it.course),
                    due = day(it.due),
                    doneAt = day(it.doneAt),
                    tags = it.tags.map(::tagValue).filter { tag -> tag.isNotEmpty() }.distinctBy { tag -> tag.lowercase() }.take(4)
                )
            }
    )
}
