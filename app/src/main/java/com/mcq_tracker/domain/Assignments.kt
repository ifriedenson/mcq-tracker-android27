package com.mcq_tracker.domain

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Port of `src/assignments.js`: assignment records, weighted course grades,
 * workload, the credit-weighted GPA and the final-score target. Android keeps
 * the records in Room instead of Obsidian notes; the grade arithmetic is the
 * same and is tested without a vault.
 */
object Assignments {
    const val MAX_TITLE = 200
    const val MAX_ASSIGNMENTS = 2000
    const val MAX_COURSES = 100
    const val MAX_TOPICS = 50
    const val MAX_ESTIMATE = 10080

    data class Type(val id: String, val label: String, val category: String)
    data class Category(val id: String, val label: String, val weight: Double)
    data class Status(val id: String, val label: String)
    data class CourseConfig(
        val name: String,
        val courseId: String = "",
        val aliases: List<String> = emptyList(),
        val credits: Double = 3.0,
        val target: Double? = null,
        val finalWeight: Double? = null
    )

    data class Settings(
        val enabled: Boolean = true,
        val folder: String = "Assignments",
        val targetGrade: Double = 90.0,
        val finalWeight: Double = 20.0,
        val categories: List<Category> = DEFAULT_CATEGORIES,
        val courses: List<CourseConfig> = emptyList()
    )

    data class Assignment(
        val id: String,
        val title: String,
        val course: String,
        val type: String,
        val category: String,
        val due: String = "",
        val examTime: String = "",
        val topics: List<String> = emptyList(),
        val estimate: Int = 0,
        val weight: Double = 1.0,
        val status: String = "todo",
        val points: Double? = null,
        val earned: Double? = null,
        val percentInput: Double? = null,
        val percent: Double? = null,
        val createdAt: Long = 0L,
        val updatedAt: Long = 0L
    ) {
        val typeLabel: String get() = Assignments.typeLabel(type)
        val categoryLabel: String get() = CATEGORIES.firstOrNull { it.id == category }?.label ?: category
        val statusLabel: String get() = Assignments.statusLabel(status)
        val done: Boolean get() = Assignments.isDone(status)
        val open: Boolean get() = Assignments.isOpen(status)
        val graded: Boolean get() = status != "excused" && percent != null
    }

    data class DueState(val id: String, val label: String, val days: Int?)

    data class CategoryResult(
        val id: String,
        val label: String,
        val weight: Double,
        val percent: Double?,
        val assignments: Int,
        val graded: Int
    )

    data class CourseResult(
        val course: String,
        val credits: Double,
        val current: Double?,
        val letter: String,
        val gpaPoints: Double?,
        val target: Double,
        val finalWeight: Double,
        val neededFinal: Double?,
        val total: Int,
        val open: Int,
        val graded: Int,
        val categories: List<CategoryResult>
    )

    data class Workload(
        val today: String,
        val days: Int,
        val todayMinutes: Int,
        val tomorrowMinutes: Int,
        val weekMinutes: Int,
        val overdueMinutes: Int,
        val total: Int,
        val byDay: List<DayLoad>
    )

    data class DayLoad(val date: String, val minutes: Int)

    data class Summary(
        val total: Int,
        val open: Int,
        val overdue: Int,
        val dueToday: Int,
        val graded: Int
    )

    data class Stats(
        val today: String,
        val assignments: List<Assignment>,
        val workload: Workload,
        val courses: List<CourseResult>,
        val gpa: Double?,
        val unweightedGpa: Double?,
        val credits: Double,
        val gradedCourses: Int,
        val summary: Summary
    )

    data class TaskRow(val assignment: Assignment, val state: DueState)

    val TYPES = listOf(
        Type("homework", "Homework", "homework"),
        Type("quiz", "Quiz", "quiz"),
        Type("test", "Test", "test"),
        Type("exam", "Exam", "exam"),
        Type("project", "Project or paper", "project"),
        Type("other", "Other", "other")
    )

    val DEFAULT_CATEGORIES = listOf(
        Category("homework", "Homework", 25.0),
        Category("quiz", "Quizzes", 20.0),
        Category("test", "Tests", 25.0),
        Category("exam", "Exams", 20.0),
        Category("project", "Projects and papers", 10.0),
        Category("other", "Other", 0.0)
    )

    val CATEGORIES = DEFAULT_CATEGORIES

    val STATUSES = listOf(
        Status("todo", "To do"),
        Status("in-progress", "In progress"),
        Status("submitted", "Submitted"),
        Status("graded", "Graded"),
        Status("missing", "Missing"),
        Status("excused", "Excused")
    )

    private val TYPE_ALIASES = mapOf(
        "assignment" to "homework",
        "hw" to "homework",
        "reading" to "homework",
        "worksheet" to "homework",
        "problem-set" to "homework",
        "problemset" to "homework",
        "quiz" to "quiz",
        "check" to "quiz",
        "check-in" to "quiz",
        "test" to "test",
        "midterm" to "test",
        "mid-term" to "test",
        "exam" to "exam",
        "final" to "exam",
        "project" to "project",
        "paper" to "project",
        "essay" to "project",
        "lab" to "project",
        "report" to "project"
    )

    private val LETTER_POINTS = linkedMapOf(
        "A+" to 4.0, "A" to 4.0, "A-" to 3.7,
        "B+" to 3.3, "B" to 3.0, "B-" to 2.7,
        "C+" to 2.3, "C" to 2.0, "C-" to 1.7,
        "D+" to 1.3, "D" to 1.0, "D-" to 0.7,
        "F" to 0.0
    )

    private val LETTER_PERCENT = linkedMapOf(
        "A+" to 98.0, "A" to 95.0, "A-" to 90.0,
        "B+" to 87.0, "B" to 83.0, "B-" to 80.0,
        "C+" to 77.0, "C" to 73.0, "C-" to 70.0,
        "D+" to 67.0, "D" to 63.0, "D-" to 60.0,
        "F" to 50.0
    )

    private fun num(value: Double?, fallback: Double): Double = value?.takeIf { it.isFinite() } ?: fallback
    private fun pct(value: Double?): Double? = value?.takeIf { it.isFinite() }?.let { (it * 10).roundToInt() / 10.0 }

    fun normalizeType(value: String): String {
        val raw = value.trim().lowercase().replace(Regex("\\s+"), "-")
        if (raw.isEmpty()) return "homework"
        if (TYPES.any { it.id == raw }) return raw
        return TYPE_ALIASES[raw] ?: "other"
    }

    fun typeLabel(type: String): String = TYPES.firstOrNull { it.id == normalizeType(type) }?.label ?: "Assignment"

    fun categoryFor(type: String, explicit: String = ""): String {
        val wanted = explicit.trim().lowercase()
        if (DEFAULT_CATEGORIES.any { it.id == wanted }) return wanted
        return TYPES.firstOrNull { it.id == normalizeType(type) }?.category ?: "other"
    }

    fun normalizeStatus(value: String, checked: Boolean = false): String {
        val raw = value.trim().lowercase().replace(Regex("\\s+"), "-")
        if (raw.isEmpty()) return if (checked) "submitted" else "todo"
        if (raw == "done" || raw == "complete" || raw == "completed") return "submitted"
        if (raw == "not-started" || raw == "notstarted" || raw == "open") return "todo"
        if (raw == "in-progress" || raw == "inprogress" || raw == "doing") return "in-progress"
        if (STATUSES.any { it.id == raw }) return raw
        return if (checked) "submitted" else "todo"
    }

    fun statusLabel(status: String): String = STATUSES.firstOrNull { it.id == status }?.label ?: "To do"

    fun isDone(status: String): Boolean = status in setOf("submitted", "graded", "missing", "excused")

    fun isOpen(status: String): Boolean = status == "todo" || status == "in-progress"

    fun normalizeDate(value: String): String {
        val raw = value.trim()
        Regex("(\\d{4}-\\d{2}-\\d{2})").find(raw)?.let { return it.groupValues[1] }
        Regex("^(\\d{4})/(\\d{1,2})/(\\d{1,2})$").find(raw)?.let { match ->
            return "${match.groupValues[1]}-${match.groupValues[2].padStart(2, '0')}-${match.groupValues[3].padStart(2, '0')}"
        }
        return ""
    }

    fun normalizeTime(value: String): String {
        val match = Regex("^([01]\\d|2[0-3]):([0-5]\\d)$").find(value.trim()) ?: return ""
        return "${match.groupValues[1]}:${match.groupValues[2]}"
    }

    fun topics(value: String): List<String> {
        val out = ArrayList<String>()
        for (item in value.split(Regex("[,;]"))) {
            val clean = item.replace(Regex("\\s+"), " ").trim().take(200)
            if (clean.isEmpty() || out.any { it.equals(clean, ignoreCase = true) }) continue
            out += clean
            if (out.size >= MAX_TOPICS) break
        }
        return out
    }

    fun estimateMinutes(value: String): Int {
        val raw = value.trim().lowercase()
        if (raw.isEmpty()) return 0
        raw.toDoubleOrNull()?.let { return it.roundToInt().coerceIn(0, MAX_ESTIMATE) }
        var total = 0.0
        var matched = false
        Regex("(\\d+(?:\\.\\d+)?)\\s*(?:hours?|hrs?|h)(?![a-z])").find(raw)?.let {
            total += it.groupValues[1].toDouble() * 60
            matched = true
        }
        Regex("(\\d+(?:\\.\\d+)?)\\s*(?:minutes?|mins?|m)(?![a-z])").find(raw)?.let {
            total += it.groupValues[1].toDouble()
            matched = true
        }
        return if (matched) total.roundToInt().coerceIn(0, MAX_ESTIMATE) else 0
    }

    fun formatEstimate(minutes: Int): String {
        val value = minutes.coerceAtLeast(0)
        if (value == 0) return ""
        val hours = value / 60
        val mins = value % 60
        return when {
            hours == 0 -> "${mins}m"
            mins == 0 -> "${hours}h"
            else -> "${hours}h ${mins}m"
        }
    }

    fun scoreOf(points: Double?, earned: Double?, percentInput: Double?): Triple<Double?, Double?, Double?> {
        val possible = points?.takeIf { it > 0 }
        val direct = percentInput?.takeIf { it.isFinite() }
        var percent = direct
        if (percent == null && earned != null && possible != null && possible > 0) {
            percent = earned / possible * 100
        }
        return Triple(possible, earned, percent?.coerceIn(0.0, 100.0))
    }

    fun normalizeAssignment(source: Assignment): Assignment? {
        val title = source.title.trim().take(MAX_TITLE)
        val course = source.course.trim().take(MAX_TITLE)
        if (title.isEmpty() || course.isEmpty()) return null
        val type = normalizeType(source.type)
        val status = normalizeStatus(source.status)
        val (points, earned, rawPercent) = scoreOf(source.points, source.earned, source.percentInput)
        val percent = when (status) {
            "missing" -> 0.0
            "excused" -> null
            else -> rawPercent
        }
        return source.copy(
            title = title,
            course = course,
            type = type,
            category = categoryFor(type, source.category),
            due = normalizeDate(source.due),
            examTime = normalizeTime(source.examTime),
            topics = source.topics.map { it.trim().take(200) }.filter { it.isNotEmpty() }
                .distinctBy { it.lowercase() }.take(MAX_TOPICS),
            estimate = source.estimate.coerceIn(0, MAX_ESTIMATE),
            weight = max(0.01, num(source.weight, 1.0)),
            status = status,
            points = points,
            earned = earned,
            percentInput = source.percentInput,
            percent = percent
        )
    }

    fun createAssignment(
        title: String,
        course: String,
        type: String,
        due: String,
        status: String,
        points: String,
        earned: String,
        weight: String,
        estimate: String,
        id: String,
        now: Long
    ): Assignment? {
        val cleanTitle = title.trim().take(MAX_TITLE)
        val cleanCourse = course.trim().take(MAX_TITLE)
        if (cleanTitle.isEmpty() || cleanCourse.isEmpty()) return null
        return normalizeAssignment(
            Assignment(
                id = id,
                title = cleanTitle,
                course = cleanCourse,
                type = normalizeType(type),
                category = categoryFor(type),
                due = normalizeDate(due),
                status = normalizeStatus(status),
                points = points.trim().toDoubleOrNull(),
                earned = earned.trim().toDoubleOrNull(),
                weight = weight.trim().toDoubleOrNull() ?: 1.0,
                estimate = estimateMinutes(estimate),
                createdAt = now,
                updatedAt = now
            )
        )
    }

    fun updateAssignment(
        existing: Assignment,
        title: String,
        course: String,
        type: String,
        due: String,
        status: String,
        points: String,
        earned: String,
        weight: String,
        estimate: String,
        now: Long
    ): Assignment? {
        val cleanTitle = title.trim().take(MAX_TITLE)
        val cleanCourse = course.trim().take(MAX_TITLE)
        if (cleanTitle.isEmpty() || cleanCourse.isEmpty()) return null
        return normalizeAssignment(
            existing.copy(
                title = cleanTitle,
                course = cleanCourse,
                type = normalizeType(type),
                category = categoryFor(type),
                due = normalizeDate(due),
                status = normalizeStatus(status),
                points = points.trim().toDoubleOrNull(),
                earned = earned.trim().toDoubleOrNull(),
                percentInput = null,
                weight = weight.trim().toDoubleOrNull() ?: existing.weight,
                estimate = estimateMinutes(estimate),
                updatedAt = now
            )
        )
    }

    fun dueState(assignment: Assignment, today: String): DueState {
        val day = normalizeDate(today)
        if (assignment.due.isEmpty()) return DueState("no-date", "No date", null)
        val days = daysBetween(day, assignment.due)
        if (days == null) return DueState("no-date", assignment.due, null)
        return when {
            days < 0 -> DueState("overdue", "${-days} day${if (-days == 1) "" else "s"} overdue", days)
            days == 0 -> DueState("today", "Due today", days)
            days == 1 -> DueState("soon", "Due tomorrow", days)
            days <= 7 -> DueState("soon", "Due in $days days", days)
            else -> DueState("upcoming", assignment.due, days)
        }
    }

    private fun daysBetween(from: String, to: String): Int? {
        return runCatching {
            ChronoUnit.DAYS.between(LocalDate.parse(from), LocalDate.parse(to)).toInt()
        }.getOrNull()
    }

    fun workload(assignments: List<Assignment>, today: String, days: Int = 7): Workload {
        val start = normalizeDate(today).ifEmpty { LocalDate.now().toString() }
        val span = days.coerceAtLeast(0)
        val rows = assignments.filter { it.open && it.due.isNotEmpty() && it.estimate > 0 }
        val byDay = LinkedHashMap<String, Int>()
        var todayMinutes = 0
        var tomorrowMinutes = 0
        var weekMinutes = 0
        var overdueMinutes = 0
        rows.forEach { assignment ->
            val diff = daysBetween(start, assignment.due) ?: return@forEach
            if (diff < 0) {
                overdueMinutes += assignment.estimate
                return@forEach
            }
            if (diff == 0) todayMinutes += assignment.estimate
            if (diff == 1) tomorrowMinutes += assignment.estimate
            if (diff <= span) {
                weekMinutes += assignment.estimate
                byDay[assignment.due] = (byDay[assignment.due] ?: 0) + assignment.estimate
            }
        }
        return Workload(
            today = start,
            days = span,
            todayMinutes = todayMinutes,
            tomorrowMinutes = tomorrowMinutes,
            weekMinutes = weekMinutes,
            overdueMinutes = overdueMinutes,
            total = rows.sumOf { it.estimate },
            byDay = byDay.entries.sortedBy { it.key }.map { DayLoad(it.key, it.value) }
        )
    }

    fun letterForPercent(percent: Double?): String {
        if (percent == null) return "-"
        return when {
            percent >= 93 -> "A"
            percent >= 90 -> "A-"
            percent >= 87 -> "B+"
            percent >= 83 -> "B"
            percent >= 80 -> "B-"
            percent >= 77 -> "C+"
            percent >= 73 -> "C"
            percent >= 70 -> "C-"
            percent >= 67 -> "D+"
            percent >= 63 -> "D"
            percent >= 60 -> "D-"
            else -> "F"
        }
    }

    fun gpaPointsFor(percent: Double?): Double? = if (percent == null) null else LETTER_POINTS[letterForPercent(percent)] ?: 0.0

    fun letterToPercent(value: String): Double? = LETTER_PERCENT[value.trim().uppercase()]

    fun neededOnFinal(current: Double?, target: Double?, finalWeight: Double?): Double? {
        if (current == null || target == null || finalWeight == null) return null
        if (finalWeight <= 0 || finalWeight >= 100) return null
        return pct((target - current * (1 - finalWeight / 100)) / (finalWeight / 100))
    }

    fun courseConfig(settings: Settings, course: String): CourseConfig? {
        val key = course.trim().lowercase()
        if (key.isEmpty()) return null
        return settings.courses.firstOrNull { it.name.trim().lowercase() == key }
    }

    fun courseTarget(settings: Settings, course: String): Double = courseConfig(settings, course)?.target ?: settings.targetGrade

    fun courseFinalWeight(settings: Settings, course: String): Double =
        courseConfig(settings, course)?.finalWeight ?: settings.finalWeight

    fun courseCredits(settings: Settings, course: String): Double = courseConfig(settings, course)?.credits ?: 3.0

    private fun weightedAverage(rows: List<Pair<Double, Double>>): Pair<Double?, Double> {
        var total = 0.0
        var weight = 0.0
        rows.forEach { (value, rowWeight) ->
            val w = rowWeight.coerceAtLeast(0.0)
            if (!value.isFinite() || w <= 0) return@forEach
            total += value * w
            weight += w
        }
        return if (weight > 0) total / weight to weight else null to 0.0
    }

    fun courseRow(settings: Settings, course: String, assignments: List<Assignment>): CourseResult {
        val list = assignments.filter { it.course.equals(course, ignoreCase = true) }
        val categories = settings.categories.map { category ->
            val rows = list.filter { it.category == category.id && it.status != "excused" }
            val graded = rows.filter { it.percent != null }
            val average = weightedAverage(graded.map { it.percent!! to it.weight })
            CategoryResult(
                id = category.id,
                label = category.label,
                weight = category.weight,
                percent = pct(average.first),
                assignments = rows.size,
                graded = graded.size
            )
        }
        val counted = categories.filter { it.percent != null && it.weight > 0 }
        var current = if (counted.isNotEmpty()) {
            pct(weightedAverage(counted.map { it.percent!! to it.weight }).first)
        } else null
        if (current == null) {
            val graded = list.filter { it.percent != null && it.status != "excused" }
            current = pct(weightedAverage(graded.map { it.percent!! to it.weight }).first)
        }
        val target = courseTarget(settings, course)
        val finalWeight = courseFinalWeight(settings, course)
        return CourseResult(
            course = course,
            credits = courseCredits(settings, course),
            current = current,
            letter = letterForPercent(current),
            gpaPoints = gpaPointsFor(current),
            target = target,
            finalWeight = finalWeight,
            neededFinal = if (current == null) null else neededOnFinal(current, target, finalWeight),
            total = list.size,
            open = list.count { it.open },
            graded = list.count { it.percent != null },
            categories = categories
        )
    }

    fun stats(assignments: List<Assignment>, settings: Settings, today: String): Stats {
        val day = normalizeDate(today).ifEmpty { LocalDate.now().toString() }
        val names = ArrayList<String>()
        val seen = HashSet<String>()
        fun add(name: String) {
            val clean = name.trim()
            if (clean.isEmpty()) return
            val key = clean.lowercase()
            if (!seen.add(key)) return
            names += clean
        }
        settings.courses.forEach { add(it.name) }
        assignments.forEach { add(it.course) }
        val courses = names.map { courseRow(settings, it, assignments) }.sortedBy { it.course.lowercase() }
        val gradedCourses = courses.filter { it.current != null && it.credits > 0 }
        val credits = gradedCourses.sumOf { it.credits }
        val points = gradedCourses.sumOf { (it.gpaPoints ?: 0.0) * it.credits }
        return Stats(
            today = day,
            assignments = assignments,
            workload = workload(assignments, day),
            courses = courses,
            gpa = if (credits > 0) (points / credits * 100).roundToInt() / 100.0 else null,
            unweightedGpa = if (gradedCourses.isNotEmpty()) {
                (gradedCourses.sumOf { it.gpaPoints ?: 0.0 } / gradedCourses.size * 100).roundToInt() / 100.0
            } else null,
            credits = credits,
            gradedCourses = gradedCourses.size,
            summary = Summary(
                total = assignments.size,
                open = assignments.count { it.open },
                overdue = assignments.count { it.open && it.due.isNotEmpty() && it.due < day },
                dueToday = assignments.count { it.open && it.due == day },
                graded = assignments.count { it.percent != null }
            )
        )
    }

    fun assignmentTasks(assignments: List<Assignment>, today: String, days: Int = 14): List<TaskRow> {
        val day = normalizeDate(today).ifEmpty { LocalDate.now().toString() }
        val span = days.coerceAtLeast(0)
        return assignments.filter { it.open && it.due.isNotEmpty() }
            .map { TaskRow(it, dueState(it, day)) }
            .filter {
                it.state.id == "overdue" || it.state.id == "today" ||
                    (it.state.days != null && it.state.days >= 0 && it.state.days <= span)
            }
            .sortedWith(compareBy<TaskRow> { it.assignment.due }.thenBy { it.assignment.title })
    }

    fun tasksForFilter(assignments: List<Assignment>, filter: String): List<Assignment> {
        val rows = assignments.filter {
            when (filter) {
                "all" -> true
                "graded" -> it.percent != null
                else -> it.open
            }
        }
        return rows.sortedWith(
            compareBy<Assignment> { if (it.open) 0 else 1 }
                .thenBy { it.due.ifEmpty { "9999-99-99" } }
                .thenBy { it.title }
        )
    }

    fun normalizeSettings(source: Settings): Settings {
        val categories = DEFAULT_CATEGORIES.map { def ->
            val row = source.categories.firstOrNull { it.id == def.id }
            Category(def.id, def.label, num(row?.weight, def.weight).coerceIn(0.0, 100.0))
        }
        val courses = ArrayList<CourseConfig>()
        val seen = HashSet<String>()
        source.courses.forEach { raw ->
            val name = raw.name.trim().take(MAX_TITLE)
            if (name.isEmpty() || !seen.add(name.lowercase())) return@forEach
            courses += CourseConfig(
                name = name,
                courseId = raw.courseId.trim().take(160),
                aliases = raw.aliases.map { it.trim().take(200) }.filter { it.isNotEmpty() }
                    .distinctBy { it.lowercase() }.take(50),
                credits = num(raw.credits, 3.0).coerceIn(0.0, 30.0),
                target = raw.target?.takeIf { it.isFinite() }?.coerceIn(0.0, 100.0),
                finalWeight = raw.finalWeight?.takeIf { it.isFinite() }?.coerceIn(0.0, 100.0)
            )
            if (courses.size >= MAX_COURSES) return@forEach
        }
        return Settings(
            enabled = source.enabled,
            folder = source.folder.trim().ifEmpty { "Assignments" },
            targetGrade = num(source.targetGrade, 90.0).coerceIn(0.0, 100.0),
            finalWeight = num(source.finalWeight, 20.0).coerceIn(0.0, 100.0),
            categories = categories,
            courses = courses
        )
    }
}
