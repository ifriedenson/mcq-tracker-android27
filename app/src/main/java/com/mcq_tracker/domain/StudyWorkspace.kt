package com.mcq_tracker.domain

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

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
    const val MAX_EXCERPTS = 500
    const val MAX_ANNOTATIONS = 500
    const val MAX_GRADES = 500
    const val MAX_LECTURES = 300
    const val MAX_BLOCKS = 2000
    const val MAX_GOALS = 200
    const val MAX_GOAL_MINUTES = 100000
    const val MAX_LECTURE_TOPICS = 1000
    const val MAX_CORNELL = 200
    const val MAX_RECALL_RESULTS = 400
    const val MAX_SOCRATIC = 100
    const val MAX_VOCAB = 1000
    const val MAX_BOOKMARKS = 400
    const val MAX_READING = 300
    const val MAX_CITATIONS = 400

    val BLOCK_TYPES = listOf("study", "class", "personal", "review", "practice", "other")

    val VOCAB_LADDER = listOf(1, 3, 7, 21, 60, 120)

    /** Step names, prompts and score labels are string keys; the screen resolves them. */
    val FEYNMAN_STEPS = listOf(
        "study_feynman_step_1",
        "study_feynman_step_2",
        "study_feynman_step_3",
        "study_feynman_step_4"
    )
    val FEYNMAN_KEYS = listOf("explain", "gaps", "simplify", "teach")
    val FEYNMAN_PROMPTS = listOf(
        "study_feynman_prompt_1",
        "study_feynman_prompt_2",
        "study_feynman_prompt_3",
        "study_feynman_prompt_4"
    )
    val SCORE_LABELS = listOf("study_clarity", "study_accuracy", "study_simplicity")

    data class FlowExcerpt(
        val id: String,
        val sourcePath: String = "",
        val quote: String,
        val understanding: String = "",
        val card: String = "",
        val status: String = "inbox",
        val createdAt: Long = 0L,
        val reviewedAt: Long = 0L
    )

    data class Annotation(
        val id: String,
        val sourcePath: String = "",
        val quote: String,
        val question: String = "",
        val answer: String = "",
        val createdAt: Long = 0L
    )

    data class FlowStats(
        val total: Int,
        val inbox: Int,
        val review: Int,
        val understood: Int,
        val withCards: Int
    )

    data class Grade(
        val id: String,
        val course: String,
        val title: String,
        val score: Int = 0,
        val weight: Double = 1.0,
        val date: String = "",
        val createdAt: Long = 0L
    )

    data class Lecture(
        val id: String,
        val course: String,
        val date: String,
        val title: String,
        val topics: String = "",
        val topicList: List<String> = emptyList(),
        val notePath: String = "",
        val processed: Boolean = false,
        val processedOn: String = "",
        val processedPath: String = "",
        val createdAt: Long = 0L
    )

    data class StudyGoal(
        val id: String,
        val title: String,
        val course: String = "",
        val targetMinutes: Int = 60,
        val minutes: Int = 0,
        val due: String = "",
        val done: Boolean = false,
        val createdAt: Long = 0L
    )

    data class CornellNote(
        val id: String,
        val title: String,
        val course: String = "",
        val source: String,
        val createdAt: Long = 0L
    )

    /** One graded item of a Recall pass: `again` or `good`, kept per note and item. */
    data class RecallResult(
        val noteId: String,
        val index: Int,
        val grade: String,
        val at: Long = 0L
    )

    /** A saved place: a note path with the user's own label. */
    data class Bookmark(
        val id: String,
        val path: String = "",
        val note: String = "",
        val createdAt: Long = 0L
    )

    /** One item on the reading list, with the place the reader stopped at. */
    data class ReadingItem(
        val id: String,
        val title: String,
        val source: String = "",
        val position: String = "",
        val done: Boolean = false,
        val createdAt: Long = 0L
    )

    /** A citation the user keeps: a note path, a line and the line's own text. */
    data class Citation(
        val id: String,
        val path: String,
        val line: Int = 0,
        val note: String = "",
        val createdAt: Long = 0L
    )

    /** The Recall tab's totals over the graded items of every note. */
    data class RecallOverview(
        val notes: Int,
        val items: Int,
        val good: Int,
        val again: Int
    )

    data class GoalSummary(
        val total: Int,
        val open: Int,
        val done: Int,
        val minutes: Int,
        val target: Int,
        val percent: Int,
        val next: StudyGoal?
    )

    data class CourseCard(
        val name: String,
        val color: String = "#7c9cf5",
        val folder: String = "",
        val lectures: Int = 0,
        val absences: Int = 0,
        val attendance: Int? = null,
        val lastLecture: Lecture? = null,
        val grades: List<Grade> = emptyList(),
        val weighted: Double = 0.0,
        val letter: String = "—"
    ) {
        val graded: Boolean get() = grades.isNotEmpty()
    }

    data class HealthCheck(val id: String, val level: String, val text: String, val values: List<String> = emptyList())

    data class CourseHealthRow(
        val name: String,
        val status: String,
        val warnings: Int,
        val attendance: Int?,
        val lectures: Int,
        val absences: Int,
        val checks: List<HealthCheck>
    )

    data class CourseHealthReport(
        val rows: List<CourseHealthRow>,
        val total: Int,
        val good: Int,
        val watch: Int,
        val atRisk: Int,
        val warnings: Int
    )

    data class TimeBlock(
        val id: String,
        val title: String,
        val date: String,
        val start: String = "",
        val end: String = "",
        val untimed: Boolean = false,
        val type: String = "study",
        val course: String = "",
        val tags: List<String> = emptyList(),
        val notes: String = "",
        val createdAt: Long = 0L,
        val updatedAt: Long = 0L
    )

    data class BlockDaySummary(val date: String, val blocks: Int, val minutes: Int, val open: Int, val done: Int)

    data class ReviewCard(
        val path: String = "",
        val deck: String = "",
        val course: String = "",
        val due: String = "",
        val attempts: Int = 0
    )

    data class RetentionDay(val date: String, val count: Int)

    data class RetentionRow(
        val path: String,
        val deck: String,
        val course: String,
        val due: String,
        val attempts: Int,
        val fresh: Boolean
    )

    data class RetentionForecast(
        val total: Int,
        val due: Int,
        val fresh: Int,
        val scheduled: Int,
        val overdue: Int,
        val forecast: List<RetentionDay>,
        val rows: List<RetentionRow>
    )

    data class TagUsage(val tag: String, val count: Int, val open: Int)

    data class TagRenameResult(
        val ok: Boolean,
        val tasks: List<Task> = emptyList(),
        val changed: Int = 0,
        val merged: Int = 0,
        val from: String = "",
        val to: String = "",
        val message: String = ""
    )

    data class SocraticStep(val key: String, val title: String, val prompt: String)

    val SOCRATIC_STEPS = listOf(
        SocraticStep("clarify", "Clarify the claim", "State the idea in one sentence. What exactly are you trying to understand?"),
        SocraticStep("assumptions", "Surface assumptions", "What must already be true for this idea to work? Which assumptions are weakest?"),
        SocraticStep("evidence", "Find the evidence", "What observation, example or source would support this? What would contradict it?"),
        SocraticStep("counterexample", "Test a counterexample", "Invent a case where the idea breaks. What does that case reveal?"),
        SocraticStep("synthesis", "Synthesize", "Explain the idea again, including the boundary you found and how you would teach it.")
    )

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

    data class SocraticSession(
        val id: String,
        val topic: String,
        val course: String = "",
        val step: Int = 0,
        val answers: Map<String, String> = emptyMap(),
        val completed: Boolean = false,
        val createdAt: Long = 0L,
        val updatedAt: Long = 0L
    )

    data class VocabWord(
        val id: String,
        val term: String,
        val definition: String = "",
        val example: String = "",
        val media: String = "",
        val language: String = "",
        val due: String = "",
        val interval: Int = 0,
        val reviews: Int = 0,
        val correct: Int = 0,
        val streak: Int = 0,
        val lapses: Int = 0,
        val lastGrade: String = "",
        val last: String = "",
        val createdAt: Long = 0L
    )

    data class VocabSummary(
        val total: Int,
        val due: Int,
        val fresh: Int,
        val learned: Int,
        val reviews: Int,
        val correct: Int,
        val accuracy: Int,
        val withMedia: Int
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
        val time: String = "",
        val done: Boolean = false,
        val doneAt: String = "",
        val priority: String = "",
        val repeat: String = "",
        val source: String = "manual",
        val createdAt: Long = 0L
    )

    data class State(
        val feynman: List<FeynmanSession> = emptyList(),
        val flow: List<FlowExcerpt> = emptyList(),
        val annotations: List<Annotation> = emptyList(),
        val deepNotes: List<SocraticSession> = emptyList(),
        val vocabulary: List<VocabWord> = emptyList(),
        val subjects: List<Subject> = emptyList(),
        val absences: List<Absence> = emptyList(),
        val plans: List<Plan> = emptyList(),
        val tasks: List<Task> = emptyList(),
        val grades: List<Grade> = emptyList(),
        val lectures: List<Lecture> = emptyList(),
        val blocks: List<TimeBlock> = emptyList(),
        val goals: List<StudyGoal> = emptyList(),
        val cornellNotes: List<CornellNote> = emptyList(),
        val recallResults: List<RecallResult> = emptyList(),
        val bookmarks: List<Bookmark> = emptyList(),
        val reading: List<ReadingItem> = emptyList(),
        val citations: List<Citation> = emptyList()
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

    /* ---- Study Flow ------------------------------------------------------- */

    fun normalizeFlowStatus(value: String): String {
        val status = value.trim().lowercase()
        return if (status in listOf("inbox", "review", "understood")) status else "inbox"
    }

    fun createFlow(sourcePath: String, quote: String, understanding: String, card: String, now: Long): FlowExcerpt? {
        val textQuote = quote.trim().take(MAX_TEXT)
        if (textQuote.isEmpty()) return null
        val path = sourcePath.trim().take(500)
        return FlowExcerpt(
            id = idFor("excerpt", listOf(sourcePath, textQuote, now.toString())),
            sourcePath = path,
            quote = textQuote,
            understanding = understanding.trim().take(MAX_TEXT),
            card = card.trim().take(MAX_TEXT),
            status = "inbox",
            createdAt = now
        )
    }

    fun flowStats(excerpts: List<FlowExcerpt>): FlowStats = FlowStats(
        total = excerpts.size,
        inbox = excerpts.count { it.status == "inbox" },
        review = excerpts.count { it.status == "review" },
        understood = excerpts.count { it.status == "understood" },
        withCards = excerpts.count { it.card.trim().isNotEmpty() }
    )

    fun understandFlow(excerpt: FlowExcerpt, now: Long): FlowExcerpt =
        if (excerpt.status == "understood") excerpt
        else excerpt.copy(status = "understood", reviewedAt = if (excerpt.reviewedAt > 0) excerpt.reviewedAt else now)

    /* ---- Selection annotations ------------------------------------------- */

    fun createAnnotation(
        sourcePath: String,
        quote: String,
        question: String,
        answer: String,
        now: Long
    ): Annotation? {
        val textQuote = quote.trim().take(MAX_TEXT)
        if (textQuote.isEmpty()) return null
        val path = sourcePath.trim().take(500)
        return Annotation(
            id = idFor("annotation", listOf(sourcePath, textQuote, now.toString())),
            sourcePath = path,
            quote = textQuote,
            question = question.trim().take(MAX_TEXT),
            answer = answer.trim().take(MAX_TEXT),
            createdAt = now
        )
    }

    /* ---- Course hub: grades, lectures and attendance ---------------------- */

    fun letterGrade(score: Double): String = when {
        score >= 90 -> "A"
        score >= 80 -> "B"
        score >= 70 -> "C"
        score >= 60 -> "D"
        else -> "F"
    }

    fun createGrade(course: String, title: String, score: String, weight: String, date: String, now: Long): Grade? {
        val name = text(course)
        val item = text(title)
        if (name.isEmpty() || item.isEmpty()) return null
        val value = (score.trim().toDoubleOrNull() ?: 0.0).roundToInt().coerceIn(0, 100)
        val rawWeight = weight.trim().toDoubleOrNull()?.takeIf { it.isFinite() } ?: 1.0
        val cleanWeight = (rawWeight.coerceIn(0.1, 100.0) * 100).roundToInt() / 100.0
        val on = day(date)
        return Grade(
            id = idFor("grade", listOf(name, item, on, value.toString())),
            course = name,
            title = item,
            score = value,
            weight = cleanWeight,
            date = on,
            createdAt = now
        )
    }

    fun createLecture(
        course: String,
        date: String,
        title: String,
        topics: String,
        now: Long,
        notePath: String = ""
    ): Lecture? {
        val name = text(course)
        val on = day(date)
        val item = text(title)
        if (name.isEmpty() || on.isEmpty() || item.isEmpty()) return null
        val cleanTopics = topics.replace(Regex("\\s+"), " ").trim().take(MAX_LECTURE_TOPICS)
        return Lecture(
            id = idFor("lecture", listOf(name, on, item, now.toString())),
            course = name,
            date = on,
            title = item,
            topics = cleanTopics,
            topicList = parseTopicList(cleanTopics),
            notePath = notePath.trim().take(500),
            createdAt = now
        )
    }

    /**
     * Records one graded Recall item. A note and item index keep one result, the
     * newest, so grading the same item twice updates it instead of adding a row.
     */
    fun recordRecall(state: State, noteId: String, index: Int, grade: String, now: Long): State {
        val note = text(noteId, 200)
        val mark = grade.trim().lowercase()
        if (note.isEmpty() || index < 0 || mark !in setOf("again", "good")) return state
        val row = RecallResult(note, index, mark, now)
        return state.copy(
            recallResults = (state.recallResults.filterNot { it.noteId == note && it.index == index } + row)
                .takeLast(MAX_RECALL_RESULTS)
        )
    }

    /** The results of one note, by item index. */
    fun recallFor(state: State, noteId: String): Map<Int, String> =
        state.recallResults.filter { it.noteId == noteId }.associate { it.index to it.grade }

    /** The Recall tab's totals: one count per note, plus the two grades. */
    fun recallOverview(state: State): RecallOverview = RecallOverview(
        notes = state.recallResults.map { it.noteId }.distinct().size,
        items = state.recallResults.size,
        good = state.recallResults.count { it.grade == "good" },
        again = state.recallResults.count { it.grade == "again" }
    )

    /* ---- Bookmarks, reading list and kept citations ---------------------- */

    fun createBookmark(path: String, note: String, now: Long): Bookmark? {
        val target = path.trim().take(500)
        val label = text(note)
        if (target.isEmpty() && label.isEmpty()) return null
        return Bookmark(
            id = idFor("bookmark", listOf(target, label, now.toString())),
            path = target,
            note = label,
            createdAt = now
        )
    }

    fun orderedBookmarks(bookmarks: List<Bookmark>): List<Bookmark> =
        bookmarks.sortedWith(compareByDescending<Bookmark> { it.createdAt })

    fun createReadingItem(title: String, source: String, position: String, now: Long): ReadingItem? {
        val clean = text(title)
        if (clean.isEmpty()) return null
        return ReadingItem(
            id = idFor("reading", listOf(clean, source.trim(), now.toString())),
            title = clean,
            source = source.trim().take(500),
            position = text(position, 120),
            createdAt = now
        )
    }

    /** One list order: unread items first, newest first inside each group. */
    fun orderedReading(reading: List<ReadingItem>): List<ReadingItem> =
        reading.sortedWith(
            compareBy<ReadingItem> { it.done }
                .thenByDescending { it.createdAt }
        )

    fun finishReading(reading: List<ReadingItem>, id: String): List<ReadingItem> =
        reading.map { if (it.id == id) it.copy(done = true) else it }

    fun createCitation(path: String, line: String, note: String, now: Long): Citation? {
        val target = path.trim().take(500)
        if (target.isEmpty()) return null
        val number = line.trim().toIntOrNull()?.coerceIn(0, 1_000_000) ?: 0
        return Citation(
            id = idFor("citation", listOf(target, number.toString(), text(note), now.toString())),
            path = target,
            line = number,
            note = text(note, MAX_TEXT),
            createdAt = now
        )
    }

    fun orderedCitations(citations: List<Citation>): List<Citation> =
        citations.sortedWith(compareByDescending<Citation> { it.createdAt })

    /** The plugin's `[[path#Lnn]]` shape, so a kept citation can be pasted into a note. */
    fun citationText(citation: Citation): String =
        if (citation.line > 0) "[[${citation.path}#L${citation.line}]]" else "[[${citation.path}]]"

    /** The Retention tab's forecast over the vocabulary ladder, which is local card-like state. */
    fun vocabRetention(words: List<VocabWord>, today: String, days: Int = 30): RetentionForecast =
        retentionForecast(
            words.map { word ->
                ReviewCard(
                    path = word.term,
                    deck = word.language.ifBlank { "Vocabulary" },
                    course = word.language,
                    due = word.due,
                    attempts = word.reviews
                )
            },
            today,
            days
        )

    fun parseTopicList(value: String): List<String> {
        val out = ArrayList<String>()
        for (item in value.split(Regex("[,;]"))) {
            val topic = item.replace(Regex("\\s+"), " ").trim().take(200)
            if (topic.isEmpty() || out.any { it.equals(topic, ignoreCase = true) }) continue
            out += topic
            if (out.size >= 100) break
        }
        return out
    }

    /** `Study Tools` lecture lines: `Course | YYYY-MM-DD | Lecture title | Optional topics`. */
    fun parseLectureLines(text: String, now: Long = 0L): Pair<List<Lecture>, List<String>> {
        val lectures = ArrayList<Lecture>()
        val issues = ArrayList<String>()
        text.replace("\r\n", "\n").replace("\r", "\n").split("\n").forEachIndexed { index, raw ->
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#")) return@forEachIndexed
            val parts = line.split("|").map { it.trim() }
            if (parts.size < 3) {
                issues += "Line ${index + 1}: use Course | YYYY-MM-DD | Lecture title."
                return@forEachIndexed
            }
            val course = parts[0]
            val date = parts[1]
            val title = parts[2]
            val topics = parts.drop(3).joinToString(" | ")
            val lecture = createLecture(course, date, title, topics, now + index)
            if (lecture == null) {
                issues += "Line ${index + 1}: add a course, a real YYYY-MM-DD date and a title."
            } else {
                lectures += lecture.copy(
                    id = idFor("lecture", listOf(course, date, title, (now + index).toString())),
                    createdAt = if (now > 0) now + index else 0L
                )
            }
        }
        return lectures to issues
    }

    fun normalizeGoal(goal: StudyGoal): StudyGoal? {
        val title = text(goal.title)
        if (title.isEmpty()) return null
        val target = goal.targetMinutes.coerceIn(1, MAX_GOAL_MINUTES)
        val rawMinutes = goal.minutes.coerceIn(0, MAX_GOAL_MINUTES)
        val done = goal.done || rawMinutes >= target
        return goal.copy(
            title = title,
            course = text(goal.course),
            targetMinutes = target,
            minutes = if (done) maxOf(rawMinutes, target) else rawMinutes,
            due = day(goal.due),
            done = done
        )
    }

    fun createStudyGoal(
        title: String,
        course: String,
        targetMinutes: String,
        due: String,
        now: Long
    ): StudyGoal? {
        val clean = text(title)
        if (clean.isEmpty()) return null
        val target = (targetMinutes.trim().toIntOrNull() ?: 60).coerceIn(1, MAX_GOAL_MINUTES)
        val on = day(due)
        return normalizeGoal(
            StudyGoal(
                id = idFor("goal", listOf(clean, text(course), on, now.toString())),
                title = clean,
                course = text(course),
                targetMinutes = target,
                due = on,
                createdAt = now
            )
        )
    }

    fun goalPercent(goal: StudyGoal?): Int {
        if (goal == null || goal.targetMinutes <= 0) return 0
        return ((goal.minutes.toDouble() / goal.targetMinutes) * 100).roundToInt().coerceIn(0, 100)
    }

    fun openGoals(goals: List<StudyGoal>): List<StudyGoal> = goals
        .filter { !it.done }
        .sortedWith(
            compareBy<StudyGoal> { goal ->
                when {
                    goal.due.isNotEmpty() -> "0$\u0000${goal.due}"
                    else -> "1\u0000"
                }
            }.thenByDescending { it.createdAt }
        )

    fun goalSummary(goals: List<StudyGoal>): GoalSummary {
        val open = openGoals(goals)
        val done = goals.count { it.done }
        val minutes = goals.sumOf { it.minutes }
        val target = goals.sumOf { it.targetMinutes }
        return GoalSummary(
            total = goals.size,
            open = open.size,
            done = done,
            minutes = minutes,
            target = target,
            percent = if (target > 0) ((minutes.toDouble() / target) * 100).roundToInt().coerceIn(0, 100) else 0,
            next = open.firstOrNull()
        )
    }

    fun nextLecture(lectures: List<Lecture>, today: String): Lecture? {
        val on = day(today).ifEmpty { LocalDate.now().toString() }
        return lectures.filter { it.date >= on }
            .sortedWith(compareBy<Lecture> { it.date }.thenBy { it.title })
            .firstOrNull()
    }

    fun formatStudyMinutes(value: Int): String {
        val minutes = value.coerceAtLeast(0)
        val hours = minutes / 60
        val rest = minutes % 60
        return when {
            hours > 0 && rest > 0 -> "${hours}h ${rest}m"
            hours > 0 -> "${hours}h"
            else -> "${rest}m"
        }
    }

    fun examGoalFromPlan(plan: Plan, today: String, now: Long): StudyGoal? {
        val course = text(plan.course)
        if (course.isEmpty()) return null
        val days = daysBetween(day(today).ifEmpty { LocalDate.now().toString() }, plan.examDate).toInt().coerceAtLeast(0)
        return createStudyGoal("$course exam prep", course, maxOf(60, days * 45).toString(), addDays(today, days), now)
    }

    fun sameCourse(a: String, b: String): Boolean {
        val left = a.trim()
        return left.isNotEmpty() && left.equals(b.trim(), ignoreCase = true)
    }

    /** `courseDashboard`: one row per subject, lecture, absence or grade course. */
    fun courseDashboard(state: State): List<CourseCard> {
        val courses = LinkedHashMap<String, CourseCard>()
        fun ensure(name: String): String {
            val clean = text(name)
            if (clean.isEmpty()) return ""
            val key = clean.lowercase()
            if (!courses.containsKey(key)) courses[key] = CourseCard(name = clean)
            return key
        }
        state.subjects.forEach { subject ->
            val key = ensure(subject.name)
            if (key.isNotEmpty()) courses[key] = courses.getValue(key).copy(color = color(subject.color), folder = subject.folder)
        }
        state.lectures.forEach { ensure(it.course) }
        state.absences.forEach { ensure(it.subject) }
        state.grades.forEach { ensure(it.course) }
        return courses.map { (key, base) ->
            val lectures = state.lectures.filter { it.course.lowercase() == key }.sortedByDescending { it.date }
            val absences = state.absences.filter { it.subject.lowercase() == key }
            val grades = state.grades.filter { it.course.lowercase() == key }
                .sortedWith(compareByDescending<Grade> { it.date }.thenByDescending { it.createdAt })
            val weight = grades.sumOf { it.weight }
            val weighted = if (weight > 0) (grades.sumOf { it.score * it.weight } / weight * 10).roundToInt() / 10.0 else 0.0
            val sessions = lectures.size + absences.size
            base.copy(
                lectures = lectures.size,
                absences = absences.size,
                attendance = if (sessions > 0) (lectures.size * 100.0 / sessions).roundToInt() else null,
                lastLecture = lectures.firstOrNull(),
                grades = grades,
                weighted = weighted,
                letter = if (grades.isEmpty()) "—" else letterGrade(weighted)
            )
        }.sortedBy { it.name.lowercase() }
    }

    /** `courseHealthReport` with the plugin's default thresholds. */
    fun courseHealth(
        state: State,
        today: String,
        attendanceThreshold: Int = 75,
        examWindowDays: Int = 14,
        minSessions: Int = 3
    ): CourseHealthReport {
        val day = day(today).ifEmpty { LocalDate.now().toString() }
        val rows = courseDashboard(state).map { course ->
            val checks = ArrayList<HealthCheck>()
            if (!course.graded) checks += HealthCheck("grades", "warn", "No grade items yet, so the course estimate is empty.")
            if (course.lectures == 0 && course.absences == 0) {
                checks += HealthCheck("lectures", "warn", "No lectures or absences logged for this course.")
            } else if (course.attendance != null && course.lectures + course.absences >= minSessions && course.attendance < attendanceThreshold) {
                checks += HealthCheck(
                    "attendance",
                    "warn",
                    "Attendance is ${course.attendance}% (${course.lectures} of ${course.lectures + course.absences}), under the $attendanceThreshold% target.",
                    listOf(
                        course.attendance.toString(),
                        course.lectures.toString(),
                        (course.lectures + course.absences).toString(),
                        attendanceThreshold.toString()
                    )
                )
            }
            val overdue = state.tasks.filter { task ->
                !task.done && task.due.isNotEmpty() && task.due < day && sameCourse(task.course, course.name)
            }
            if (overdue.isNotEmpty()) {
                checks += HealthCheck(
                    "tasks",
                    "warn",
                    "${overdue.size} open ${if (overdue.size == 1) "task is" else "tasks are"} overdue for this course.",
                    listOf(overdue.size.toString())
                )
            }
            val plans = state.plans.filter { sameCourse(it.course, course.name) }.filter { it.examDate.isNotEmpty() && it.examDate >= day }
                .sortedBy { it.examDate }
            val plan = plans.firstOrNull()
            if (plan != null) {
                val remaining = plan.topics.sumOf { topic ->
                    (if (topic.targetPasses > 0) topic.targetPasses else plan.targetPasses.coerceAtLeast(1)).coerceAtLeast(0) -
                        topic.passes.coerceAtLeast(0)
                }.coerceAtLeast(0)
                val daysLeft = daysBetween(day, plan.examDate).toInt().coerceAtLeast(0)
                if (daysLeft <= examWindowDays && remaining > 0) {
                    checks += HealthCheck(
                        "exam",
                        "warn",
                        "Exam in $daysLeft ${if (daysLeft == 1) "day" else "days"} with $remaining topic ${if (remaining == 1) "pass" else "passes"} left.",
                        listOf(daysLeft.toString(), remaining.toString())
                    )
                }
            }
            if (course.folder.trim().isEmpty()) {
                checks += HealthCheck("folder", "ok", "No course folder set; notes are not grouped for this course.")
            }
            if (checks.isEmpty()) checks += HealthCheck("clear", "ok", "No open issue found.")
            val warnings = checks.count { it.level == "warn" }
            CourseHealthRow(
                name = course.name,
                status = if (warnings == 0) "good" else if (warnings == 1) "watch" else "at-risk",
                warnings = warnings,
                attendance = course.attendance,
                lectures = course.lectures,
                absences = course.absences,
                checks = checks
            )
        }.sortedWith { a, b ->
            if (a.status == b.status) a.name.lowercase().compareTo(b.name.lowercase())
            else if (a.status == "at-risk") -1 else if (b.status == "at-risk") 1
            else if (a.status == "watch") -1 else 1
        }
        return CourseHealthReport(
            rows = rows,
            total = rows.size,
            good = rows.count { it.status == "good" },
            watch = rows.count { it.status == "watch" },
            atRisk = rows.count { it.status == "at-risk" },
            warnings = rows.sumOf { it.warnings }
        )
    }

    /* ---- Time blocks ------------------------------------------------------ */

    fun normalizeTime(value: String): String {
        val match = Regex("^(\\d{1,2}):(\\d{2})$").find(value.trim()) ?: return ""
        val hour = match.groupValues[1].toIntOrNull() ?: return ""
        val minute = match.groupValues[2].toIntOrNull() ?: return ""
        if (hour !in 0..23 || minute !in 0..59) return ""
        return "%02d:%02d".format(hour, minute)
    }

    fun minutesOf(value: String): Int {
        val clean = normalizeTime(value)
        if (clean.isEmpty()) return -1
        val (hour, minute) = clean.split(":").map { it.toInt() }
        return hour * 60 + minute
    }

    fun durationLabel(minutes: Int): String {
        val value = minutes.coerceAtLeast(0)
        if (value < 60) return "$value min"
        val hours = value / 60
        val rest = value % 60
        return "${hours}h${if (rest > 0) " ${rest}m" else ""}"
    }

    fun blockType(value: String): String = value.trim().lowercase().takeIf { it in BLOCK_TYPES } ?: "study"

    fun createTimeBlock(
        title: String,
        date: String,
        start: String,
        end: String,
        type: String,
        course: String,
        notes: String,
        now: Long
    ): TimeBlock? {
        val clean = text(title)
        val on = day(date)
        val from = normalizeTime(start)
        val to = normalizeTime(end)
        if (clean.isEmpty() || on.isEmpty() || from.isEmpty() || to.isEmpty() || minutesOf(to) <= minutesOf(from)) return null
        return TimeBlock(
            id = idFor("tb", listOf(on, from, to, clean, now.toString())),
            title = clean,
            date = on,
            start = from,
            end = to,
            type = blockType(type),
            course = text(course),
            notes = notes.trim().take(MAX_TEXT),
            createdAt = now,
            updatedAt = now
        )
    }

    fun blocksForDate(blocks: List<TimeBlock>, date: String): List<TimeBlock> {
        val key = day(date)
        return blocks.filter { it.date == key }
            .sortedWith(compareBy<TimeBlock> { it.untimed }.thenBy { it.start }.thenBy { it.createdAt })
    }

    fun blockSummary(blocks: List<TimeBlock>, date: String): BlockDaySummary {
        val list = blocksForDate(blocks, date)
        return BlockDaySummary(
            date = day(date),
            blocks = list.size,
            minutes = list.sumOf { (minutesOf(it.end) - minutesOf(it.start)).coerceAtLeast(0) },
            open = 0,
            done = 0
        )
    }

    fun weekDates(date: String, weekStartsOn: String = "monday"): List<String> {
        val key = day(date).ifEmpty { LocalDate.now().toString() }
        val weekday = LocalDate.parse(key).dayOfWeek.value % 7
        val offset = if (weekStartsOn == "sunday") weekday else (weekday + 6) % 7
        return (0..6).map { addDays(key, it - offset) }
    }

    /* ---- Retention (pure card forecast) ---------------------------------- */

    fun retentionForecast(cards: List<ReviewCard>, today: String, days: Int = 30): RetentionForecast {
        val start = day(today).ifEmpty { LocalDate.now().toString() }
        val count = days.coerceIn(1, 90)
        val dates = (0 until count).map { addDays(start, it) }
        val counts = dates.associateWith { 0 }.toMutableMap()
        var due = 0
        var fresh = 0
        var scheduled = 0
        var overdue = 0
        val rows = cards.map { card ->
            val isNew = card.attempts == 0
            val cardDue = day(card.due)
            val isDue = isNew || cardDue.isEmpty() || cardDue <= start
            if (isNew) fresh++
            if (isDue) due++
            if (!isNew && !isDue) scheduled++
            if (cardDue.isNotEmpty() && cardDue < start && !isNew) overdue++
            if (isDue) counts[start] = (counts[start] ?: 0) + 1
            else if (cardDue.isNotEmpty() && counts.containsKey(cardDue)) counts[cardDue] = (counts[cardDue] ?: 0) + 1
            RetentionRow(
                path = card.path,
                deck = card.deck.ifBlank { "Unsorted" },
                course = card.course,
                due = if (isDue) start else cardDue,
                attempts = card.attempts,
                fresh = isNew
            )
        }.sortedWith(compareBy<RetentionRow> { it.due.ifEmpty { "9999-12-31" } }.thenBy { it.path })
        return RetentionForecast(
            total = cards.size,
            due = due,
            fresh = fresh,
            scheduled = scheduled,
            overdue = overdue,
            forecast = dates.map { RetentionDay(it, counts[it] ?: 0) },
            rows = rows
        )
    }

    /* ---- Tasks: repeats, tags and due reminders -------------------------- */

    fun repeatValue(value: String): String = when (value.trim().lowercase()) {
        "daily", "weekly" -> value.trim().lowercase()
        "weekday", "weekdays" -> "weekday"
        else -> ""
    }

    fun taskTime(value: String): String {
        val clean = value.trim()
        return if (Regex("^([01]\\d|2[0-3]):[0-5]\\d$").matches(clean)) clean else ""
    }

    fun nextWeekday(date: String): String {
        var next = addDays(date, 1)
        repeat(6) {
            val weekday = runCatching { LocalDate.parse(next).dayOfWeek.value }.getOrDefault(1)
            if (weekday != 6 && weekday != 7) return next
            next = addDays(next, 1)
        }
        return next
    }

    fun repeatFollowUp(task: Task, today: String): Task? {
        val repeat = repeatValue(task.repeat)
        if (repeat.isEmpty() || !task.done) return null
        val day = day(today).ifEmpty { LocalDate.now().toString() }
        val base = task.due.ifEmpty { day }
        val due = when (repeat) {
            "weekly" -> {
                val gap = daysBetween(base, day)
                addDays(base, (7 * (if (gap < 0) 1 else gap / 7 + 1)).toInt())
            }
            "daily" -> addDays(if (base > day) base else day, 1)
            else -> {
                val natural = nextWeekday(base)
                if (natural.isEmpty()) "" else if (natural >= day) natural else nextWeekday(day)
            }
        }
        if (due.isEmpty()) return null
        return Task(
            id = "",
            title = task.title,
            course = task.course,
            tags = task.tags,
            due = due,
            time = task.time,
            priority = task.priority,
            repeat = repeat,
            source = "repeat"
        )
    }

    fun hasFollowUp(tasks: List<Task>, followUp: Task?): Boolean {
        if (followUp == null) return false
        return tasks.any {
            !it.done && it.title == followUp.title && it.due == followUp.due && repeatValue(it.repeat) == repeatValue(followUp.repeat)
        }
    }

    fun tagUsage(tasks: List<Task>): List<TagUsage> {
        val counts = LinkedHashMap<String, TagUsage>()
        tasks.forEach { task ->
            task.tags.forEach { tag ->
                val key = tag.lowercase()
                val row = counts[key] ?: TagUsage(tag, 0, 0)
                counts[key] = row.copy(count = row.count + 1, open = row.open + if (task.done) 0 else 1)
            }
        }
        return counts.values.sortedWith(compareByDescending<TagUsage> { it.count }.thenBy { it.tag }).take(40)
    }

    fun planTagRename(tasks: List<Task>, from: String, to: String): TagRenameResult {
        val source = tagValue(from)
        val target = tagValue(to)
        if (source.isEmpty()) return TagRenameResult(false, message = "Type the tag to rename.")
        if (target.isEmpty()) return TagRenameResult(false, message = "Type the new tag name.")
        if (source.equals(target, ignoreCase = true)) return TagRenameResult(false, message = "The new tag is the same as the old one.")
        var changed = 0
        var merged = 0
        val next = tasks.map { task ->
            val index = task.tags.indexOfFirst { it.equals(source, ignoreCase = true) }
            if (index < 0) return@map task
            changed += 1
            if (task.tags.withIndex().any { (position, tag) -> position != index && tag.equals(target, ignoreCase = true) }) merged += 1
            task.copy(tags = tags(task.tags.mapIndexed { position, tag -> if (position == index) target else tag }.joinToString(" ")))
        }
        if (changed == 0) return TagRenameResult(false, message = "No task uses #$source.")
        return TagRenameResult(true, next, changed, merged, source, target)
    }

    fun renameSummary(result: TagRenameResult): String {
        if (!result.ok) return result.message
        val base = "Renamed #${result.from} to #${result.to} on ${result.changed} task${if (result.changed == 1) "" else "s"}."
        if (result.merged == 0) return base
        return "$base ${result.merged} task${if (result.merged == 1) " already had" else "s already had"} #${result.to} and ${if (result.merged == 1) "was" else "were"} merged."
    }

    fun dueTasks(tasks: List<Task>, today: String): List<Task> {
        val day = day(today).ifEmpty { LocalDate.now().toString() }
        return tasks.filter { !it.done && it.due.isNotEmpty() && it.due <= day }
            .sortedWith(compareBy<Task> { it.due }.thenBy { it.createdAt })
    }

    /* ---- Deep Notes ------------------------------------------------------- */

    fun createDeepNotes(topic: String, course: String, now: Long): SocraticSession? {
        val name = text(topic)
        if (name.isEmpty()) return null
        return SocraticSession(
            id = idFor("socratic", listOf(name, text(course), now.toString())),
            topic = name,
            course = text(course),
            createdAt = now,
            updatedAt = now
        )
    }

    fun savedDeepNotes(sessions: List<SocraticSession>): List<SocraticSession> =
        sessions.sortedWith(compareByDescending<SocraticSession> { it.updatedAt }.thenByDescending { it.createdAt })

    fun deepNotesStepKey(step: Int): String =
        SOCRATIC_STEPS[step.coerceIn(0, SOCRATIC_STEPS.lastIndex)].key

    /* ---- Vocabulary ------------------------------------------------------- */

    fun createVocab(
        term: String,
        definition: String,
        example: String,
        language: String,
        media: String,
        now: Long
    ): VocabWord? {
        val clean = text(term)
        if (clean.isEmpty()) return null
        return VocabWord(
            id = idFor("vocab", listOf(clean, definition.trim().take(MAX_TEXT), now.toString())),
            term = clean,
            definition = definition.trim().take(MAX_TEXT),
            example = example.trim().take(MAX_TEXT),
            media = media.trim().take(500),
            language = text(language),
            createdAt = now
        )
    }

    /** `reviewVocabWord`: the plugin's 1/3/7/21/60/120 ladder and scoring counters. */
    fun reviewVocab(word: VocabWord, grade: String, today: String): VocabWord? {
        if (word.id.isBlank()) return null
        val day = day(today).ifEmpty { LocalDate.now().toString() }
        val value = if (grade.lowercase() in listOf("again", "hard", "good", "easy")) grade.lowercase() else "good"
        val current = word.interval
        fun ladderAt(index: Int): Int = VOCAB_LADDER[index.coerceIn(0, VOCAB_LADDER.lastIndex)]
        val interval = when (value) {
            "hard" -> current.coerceAtLeast(1)
            "good" -> ladderAt(VOCAB_LADDER.indexOf(current) + 1)
            "easy" -> ladderAt(VOCAB_LADDER.indexOf(current) + 2)
            else -> 1
        }
        val reviews = word.reviews + 1
        val correct = if (value == "again") word.correct else (word.correct + 1).coerceAtMost(reviews)
        val streak = if (value == "again") 0 else word.streak + 1
        val lapses = word.lapses + if (value == "again") 1 else 0
        return word.copy(
            due = addDays(day, interval),
            interval = interval,
            reviews = reviews,
            correct = correct,
            streak = streak,
            lapses = lapses,
            lastGrade = value,
            last = day
        )
    }

    fun vocabSummary(words: List<VocabWord>, today: String): VocabSummary {
        val day = day(today).ifEmpty { LocalDate.now().toString() }
        val reviews = words.sumOf { it.reviews.coerceAtLeast(0) }
        val correct = words.sumOf { it.correct.coerceAtLeast(0) }
        return VocabSummary(
            total = words.size,
            due = words.count { it.due.isEmpty() || it.due <= day },
            fresh = words.count { it.reviews == 0 },
            learned = words.count { it.reviews > 0 },
            reviews = reviews,
            correct = correct,
            accuracy = if (reviews > 0) Math.round((correct.toDouble() / reviews) * 100).toInt() else 0,
            withMedia = words.count { it.media.isNotEmpty() }
        )
    }

    fun orderedVocab(words: List<VocabWord>): List<VocabWord> =
        words.sortedWith(compareBy<VocabWord> { it.due }.thenBy { it.term })

    data class VocabParse(val words: List<VocabWord>, val issues: List<String>)

    /** `parseVocabLines`: `term | definition | example | media` or `term :: definition`. */
    fun parseVocabLines(raw: String, now: Long): VocabParse {
        val words = ArrayList<VocabWord>()
        val issues = ArrayList<String>()
        val lines = raw.replace("\r\n", "\n").replace("\r", "\n").split('\n')
        lines.forEachIndexed { index, line ->
            val clean = line.trim()
            if (clean.isEmpty() || clean.startsWith("#")) return@forEachIndexed
            val parts = clean.split(Regex("\\s*\\|\\s*|\\s*::\\s*")).map { it.trim() }
            if (parts.size < 2 || parts[0].isEmpty() || parts[1].isEmpty()) {
                issues += "Line ${index + 1}: use term | definition."
                return@forEachIndexed
            }
            val example = parts.getOrElse(2) { "" }
            var media = ""
            var exampleText = example
            val third = parts.getOrElse(3) { "" }
            if (third.isNotEmpty() && looksLikeMedia(third)) {
                media = third
            } else if (parts.size > 3) {
                exampleText = parts.drop(2).filter { it.isNotEmpty() }.joinToString(" | ")
            }
            createVocab(parts[0], parts[1], exampleText, "", media, now)?.let { words += it }
        }
        return VocabParse(words, issues)
    }

    fun looksLikeMedia(value: String): Boolean =
        Regex("^(?:!?\\[\\[|https?://)", RegexOption.IGNORE_CASE).containsMatchIn(value) ||
            Regex("\\.(?:png|jpe?g|gif|webp|svg|mp3|wav|m4a|mp4|pdf)$", RegexOption.IGNORE_CASE).containsMatchIn(value)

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
    ): Task? = createTask(title, course, due, rawTags, "", "", now)

    fun createTask(
        title: String,
        course: String,
        due: String,
        rawTags: String,
        time: String,
        repeat: String,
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
            time = taskTime(time),
            repeat = repeatValue(repeat),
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
        flow = state.flow
            .filter { it.quote.isNotBlank() && it.id.isNotBlank() }
            .distinctBy { it.id }
            .take(MAX_EXCERPTS)
            .map {
                it.copy(
                    sourcePath = text(it.sourcePath, 500),
                    quote = text(it.quote, MAX_TEXT),
                    understanding = text(it.understanding, MAX_TEXT),
                    card = text(it.card, MAX_TEXT),
                    status = normalizeFlowStatus(it.status)
                )
            },
        annotations = state.annotations
            .filter { it.quote.isNotBlank() && it.id.isNotBlank() }
            .distinctBy { it.id }
            .take(MAX_ANNOTATIONS)
            .map {
                it.copy(
                    sourcePath = text(it.sourcePath, 500),
                    quote = text(it.quote, MAX_TEXT),
                    question = text(it.question, MAX_TEXT),
                    answer = text(it.answer, MAX_TEXT)
                )
            },
        deepNotes = state.deepNotes
            .filter { it.topic.isNotBlank() && it.id.isNotBlank() }
            .distinctBy { it.id }
            .take(MAX_SOCRATIC)
            .map {
                val completed = it.completed || it.step >= SOCRATIC_STEPS.size
                it.copy(
                    topic = text(it.topic),
                    course = text(it.course),
                    step = if (completed) SOCRATIC_STEPS.size else it.step.coerceIn(0, SOCRATIC_STEPS.lastIndex),
                    answers = it.answers.mapValues { (_, value) -> value.take(MAX_TEXT) },
                    completed = completed
                )
            },
        vocabulary = state.vocabulary
            .filter { it.term.isNotBlank() && it.id.isNotBlank() }
            .distinctBy { it.id }
            .take(MAX_VOCAB)
            .map {
                it.copy(
                    term = text(it.term),
                    definition = it.definition.take(MAX_TEXT),
                    example = it.example.take(MAX_TEXT),
                    media = it.media.take(500),
                    language = text(it.language),
                    due = day(it.due),
                    interval = it.interval.coerceIn(0, 3650),
                    reviews = it.reviews.coerceAtLeast(0),
                    correct = it.correct.coerceIn(0, it.reviews.coerceAtLeast(0)),
                    streak = it.streak.coerceAtLeast(0),
                    lapses = it.lapses.coerceAtLeast(0),
                    last = day(it.last)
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
                    time = taskTime(it.time),
                    doneAt = day(it.doneAt),
                    repeat = repeatValue(it.repeat),
                    tags = it.tags.map(::tagValue).filter { tag -> tag.isNotEmpty() }.distinctBy { tag -> tag.lowercase() }.take(4)
                )
            },
        grades = state.grades
            .filter { it.id.isNotBlank() && it.course.isNotBlank() && it.title.isNotBlank() }
            .distinctBy { it.id }
            .take(MAX_GRADES)
            .map {
                it.copy(
                    course = text(it.course),
                    title = text(it.title),
                    score = it.score.coerceIn(0, 100),
                    weight = ((if (it.weight.isFinite()) it.weight else 1.0).coerceIn(0.1, 100.0) * 100).roundToInt() / 100.0,
                    date = day(it.date)
                )
            },
        lectures = state.lectures
            .filter { it.id.isNotBlank() && it.course.isNotBlank() && it.title.isNotBlank() && day(it.date).isNotEmpty() }
            .distinctBy { it.id }
            .take(MAX_LECTURES)
            .map {
                val topics = it.topics.replace(Regex("\\s+"), " ").trim().take(MAX_LECTURE_TOPICS)
                val processedOn = day(it.processedOn)
                val processedPath = it.processedPath.trim().take(500)
                it.copy(
                    course = text(it.course),
                    title = text(it.title),
                    date = day(it.date),
                    topics = topics,
                    topicList = if (it.topicList.isEmpty()) parseTopicList(topics) else it.topicList.map(::text).filter { topic -> topic.isNotEmpty() }.distinctBy { topic -> topic.lowercase() }.take(100),
                    notePath = it.notePath.trim().take(500),
                    processed = it.processed || processedOn.isNotEmpty() || processedPath.isNotEmpty(),
                    processedOn = processedOn,
                    processedPath = processedPath
                )
            },
        blocks = state.blocks
            .filter { it.id.isNotBlank() && it.title.isNotBlank() && day(it.date).isNotEmpty() }
            .filter { it.untimed || (normalizeTime(it.start).isNotEmpty() && normalizeTime(it.end).isNotEmpty() && minutesOf(it.end) > minutesOf(it.start)) }
            .distinctBy { it.id }
            .take(MAX_BLOCKS)
            .map {
                it.copy(
                    title = text(it.title),
                    date = day(it.date),
                    start = if (it.untimed) "" else normalizeTime(it.start),
                    end = if (it.untimed) "" else normalizeTime(it.end),
                    type = blockType(it.type),
                    course = text(it.course),
                    tags = it.tags.map(::tagValue).filter { tag -> tag.isNotEmpty() }.distinctBy { tag -> tag.lowercase() }.take(6),
                    notes = it.notes.trim().take(MAX_TEXT)
                )
            },
        goals = state.goals
            .filter { it.title.isNotBlank() }
            .distinctBy { it.id.ifBlank { idFor("goal", listOf(it.title, it.course, it.due)) } }
            .take(MAX_GOALS)
            .mapNotNull { goal ->
                normalizeGoal(goal.copy(id = goal.id.ifBlank { idFor("goal", listOf(goal.title, goal.course, goal.due)) }))
            },
        cornellNotes = state.cornellNotes
            .filter { it.id.isNotBlank() && it.title.isNotBlank() && it.source.isNotBlank() }
            .distinctBy { it.id }
            .take(MAX_CORNELL)
            .map { note ->
                note.copy(
                    title = text(note.title),
                    course = text(note.course),
                    source = note.source.take(MAX_TEXT)
                )
            },
        recallResults = state.recallResults
            .filter { it.noteId.isNotBlank() && it.index >= 0 && it.grade in setOf("again", "good") }
            .distinctBy { it.noteId to it.index }
            .takeLast(MAX_RECALL_RESULTS),
        bookmarks = state.bookmarks
            .filter { it.id.isNotBlank() && (it.path.isNotBlank() || it.note.isNotBlank()) }
            .distinctBy { it.id }
            .take(MAX_BOOKMARKS)
            .map { it.copy(path = it.path.trim().take(500), note = text(it.note)) },
        reading = state.reading
            .filter { it.id.isNotBlank() && it.title.isNotBlank() }
            .distinctBy { it.id }
            .take(MAX_READING)
            .map { it.copy(title = text(it.title), source = it.source.trim().take(500), position = text(it.position, 120)) },
        citations = state.citations
            .filter { it.id.isNotBlank() && it.path.isNotBlank() }
            .distinctBy { it.id }
            .take(MAX_CITATIONS)
            .map { it.copy(path = it.path.trim().take(500), line = it.line.coerceIn(0, 1_000_000), note = it.note.take(MAX_TEXT)) }
    )
}
