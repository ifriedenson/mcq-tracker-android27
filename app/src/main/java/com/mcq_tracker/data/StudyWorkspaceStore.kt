package com.mcq_tracker.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.mcq_tracker.domain.StudyWorkspace
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

@Dao
interface StudyWorkspaceDao {
    @Query("SELECT * FROM study_workspace_state WHERE id = 1 LIMIT 1")
    fun observe(): Flow<StudyWorkspaceEntity?>

    @Query("SELECT * FROM study_workspace_state WHERE id = 1 LIMIT 1")
    suspend fun load(): StudyWorkspaceEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(row: StudyWorkspaceEntity)
}

/**
 * The local Study workspace's model groups. JSON mirrors the plugin's
 * settings shape; [StudyWorkspace.normalize] still bounds everything on read so
 * a hand-edited or older row cannot create out-of-range progress or duplicates.
 */
class StudyWorkspaceStore(private val dao: StudyWorkspaceDao) {
    fun observe(): Flow<StudyWorkspace.State> = dao.observe().map { row ->
        decode(row?.stateJson.orEmpty())
    }

    suspend fun load(): StudyWorkspace.State = decode(dao.load()?.stateJson.orEmpty())

    suspend fun save(state: StudyWorkspace.State) {
        dao.save(
            StudyWorkspaceEntity(
                stateJson = encode(StudyWorkspace.normalize(state)),
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    private fun encode(state: StudyWorkspace.State): String = JSONObject()
        .put("feynman", JSONArray().apply { state.feynman.forEach { put(encodeSession(it)) } })
        .put("flow", JSONArray().apply { state.flow.forEach { put(encodeFlow(it)) } })
        .put("annotations", JSONArray().apply { state.annotations.forEach { put(encodeAnnotation(it)) } })
        .put("deepNotes", JSONArray().apply { state.deepNotes.forEach { put(encodeSocratic(it)) } })
        .put("vocabulary", JSONArray().apply { state.vocabulary.forEach { put(encodeVocab(it)) } })
        .put("subjects", JSONArray().apply { state.subjects.forEach { put(encodeSubject(it)) } })
        .put("absences", JSONArray().apply { state.absences.forEach { put(encodeAbsence(it)) } })
        .put("plans", JSONArray().apply { state.plans.forEach { put(encodePlan(it)) } })
        .put("tasks", JSONArray().apply { state.tasks.forEach { put(encodeTask(it)) } })
        .put("grades", JSONArray().apply { state.grades.forEach { put(encodeGrade(it)) } })
        .put("lectures", JSONArray().apply { state.lectures.forEach { put(encodeLecture(it)) } })
        .put("blocks", JSONArray().apply { state.blocks.forEach { put(encodeBlock(it)) } })
        .put("goals", JSONArray().apply { state.goals.forEach { put(encodeGoal(it)) } })
        .put("cornellNotes", JSONArray().apply { state.cornellNotes.forEach { put(encodeCornellNote(it)) } })
        .put("recallResults", JSONArray().apply { state.recallResults.forEach { put(encodeRecallResult(it)) } })
        .put("bookmarks", JSONArray().apply { state.bookmarks.forEach { put(encodeBookmark(it)) } })
        .put("reading", JSONArray().apply { state.reading.forEach { put(encodeReading(it)) } })
        .put("citations", JSONArray().apply { state.citations.forEach { put(encodeCitation(it)) } })
        .toString()

    private fun decode(source: String): StudyWorkspace.State {
        if (source.isBlank()) return StudyWorkspace.State()
        return runCatching {
            val root = JSONObject(source)
            StudyWorkspace.normalize(
                StudyWorkspace.State(
                    feynman = decodeArray(root.optJSONArray("feynman")) { decodeSession(it) },
                    flow = decodeArray(root.optJSONArray("flow")) { decodeFlow(it) },
                    annotations = decodeArray(root.optJSONArray("annotations")) { decodeAnnotation(it) },
                    deepNotes = decodeArray(root.optJSONArray("deepNotes")) { decodeSocratic(it) },
                    vocabulary = decodeArray(root.optJSONArray("vocabulary")) { decodeVocab(it) },
                    subjects = decodeArray(root.optJSONArray("subjects")) { decodeSubject(it) },
                    absences = decodeArray(root.optJSONArray("absences")) { decodeAbsence(it) },
                    plans = decodeArray(root.optJSONArray("plans")) { decodePlan(it) },
                    tasks = decodeArray(root.optJSONArray("tasks")) { decodeTask(it) },
                    grades = decodeArray(root.optJSONArray("grades")) { decodeGrade(it) },
                    lectures = decodeArray(root.optJSONArray("lectures")) { decodeLecture(it) },
                    blocks = decodeArray(root.optJSONArray("blocks")) { decodeBlock(it) },
                    goals = decodeArray(root.optJSONArray("goals")) { decodeGoal(it) },
                    cornellNotes = decodeArray(root.optJSONArray("cornellNotes")) { decodeCornellNote(it) },
                    recallResults = decodeArray(root.optJSONArray("recallResults")) { decodeRecallResult(it) },
                    bookmarks = decodeArray(root.optJSONArray("bookmarks")) { decodeBookmark(it) },
                    reading = decodeArray(root.optJSONArray("reading")) { decodeReading(it) },
                    citations = decodeArray(root.optJSONArray("citations")) { decodeCitation(it) }
                )
            )
        }.getOrDefault(StudyWorkspace.State())
    }

    private fun <T> decodeArray(array: JSONArray?, decode: (JSONObject) -> T?): List<T> {
        if (array == null) return emptyList()
        val out = ArrayList<T>()
        for (index in 0 until array.length()) {
            val row = array.optJSONObject(index) ?: continue
            decode(row)?.let { out += it }
        }
        return out
    }

    private fun encodeSession(session: StudyWorkspace.FeynmanSession): JSONObject = JSONObject()
        .put("id", session.id)
        .put("topic", session.topic)
        .put("course", session.course)
        .put("step", session.step)
        .put("completed", session.completed)
        .put("createdAt", session.createdAt)
        .put("updatedAt", session.updatedAt)
        .put("answers", JSONObject().apply { session.answers.forEach { (key, value) -> put(key, value) } })
        .put("scores", encodeScores(session.scores))

    private fun decodeSession(source: JSONObject): StudyWorkspace.FeynmanSession? {
        val topic = source.optString("topic", "").trim()
        if (topic.isEmpty()) return null
        val answers = HashMap<String, String>()
        val raw = source.optJSONObject("answers")
        if (raw != null) {
            for (key in StudyWorkspace.FEYNMAN_KEYS) answers[key] = raw.optString(key, "")
        }
        val scores = source.optJSONObject("scores")
        return StudyWorkspace.FeynmanSession(
            id = source.optString("id", "").ifBlank {
                StudyWorkspace.idFor("feynman", listOf(topic, source.optString("course", ""), source.optLong("createdAt", 0L).toString()))
            },
            topic = topic,
            course = source.optString("course", ""),
            step = source.optInt("step", 0),
            answers = answers,
            scores = StudyWorkspace.scores(
                scores?.optInt("clarity", 0) ?: 0,
                scores?.optInt("accuracy", 0) ?: 0,
                scores?.optInt("simplicity", 0) ?: 0
            ),
            completed = source.optBoolean("completed", false),
            createdAt = source.optLong("createdAt", 0L),
            updatedAt = source.optLong("updatedAt", 0L)
        )
    }

    private fun encodeScores(scores: StudyWorkspace.Scores): JSONObject = JSONObject()
        .put("clarity", scores.clarity)
        .put("accuracy", scores.accuracy)
        .put("simplicity", scores.simplicity)

    private fun encodeFlow(excerpt: StudyWorkspace.FlowExcerpt): JSONObject = JSONObject()
        .put("id", excerpt.id)
        .put("sourcePath", excerpt.sourcePath)
        .put("quote", excerpt.quote)
        .put("understanding", excerpt.understanding)
        .put("card", excerpt.card)
        .put("status", excerpt.status)
        .put("createdAt", excerpt.createdAt)
        .put("reviewedAt", excerpt.reviewedAt)

    private fun decodeFlow(source: JSONObject): StudyWorkspace.FlowExcerpt? {
        val quote = source.optString("quote", "").trim()
        if (quote.isEmpty()) return null
        return StudyWorkspace.FlowExcerpt(
            id = source.optString("id", "").ifBlank {
                StudyWorkspace.idFor(
                    "excerpt",
                    listOf(source.optString("sourcePath", ""), quote, source.optLong("createdAt", 0L).toString())
                )
            },
            sourcePath = source.optString("sourcePath", ""),
            quote = quote,
            understanding = source.optString("understanding", ""),
            card = source.optString("card", ""),
            status = source.optString("status", "inbox"),
            createdAt = source.optLong("createdAt", 0L),
            reviewedAt = source.optLong("reviewedAt", 0L)
        )
    }

    private fun encodeAnnotation(annotation: StudyWorkspace.Annotation): JSONObject = JSONObject()
        .put("id", annotation.id)
        .put("sourcePath", annotation.sourcePath)
        .put("quote", annotation.quote)
        .put("question", annotation.question)
        .put("answer", annotation.answer)
        .put("createdAt", annotation.createdAt)

    private fun decodeAnnotation(source: JSONObject): StudyWorkspace.Annotation? {
        val quote = source.optString("quote", "").trim()
        if (quote.isEmpty()) return null
        return StudyWorkspace.Annotation(
            id = source.optString("id", "").ifBlank {
                StudyWorkspace.idFor(
                    "annotation",
                    listOf(source.optString("sourcePath", ""), quote, source.optLong("createdAt", 0L).toString())
                )
            },
            sourcePath = source.optString("sourcePath", ""),
            quote = quote,
            question = source.optString("question", ""),
            answer = source.optString("answer", ""),
            createdAt = source.optLong("createdAt", 0L)
        )
    }

    private fun encodeSocratic(session: StudyWorkspace.SocraticSession): JSONObject = JSONObject()
        .put("id", session.id)
        .put("topic", session.topic)
        .put("course", session.course)
        .put("step", session.step)
        .put("completed", session.completed)
        .put("createdAt", session.createdAt)
        .put("updatedAt", session.updatedAt)
        .put("answers", JSONObject().apply { session.answers.forEach { (key, value) -> put(key, value) } })

    private fun decodeSocratic(source: JSONObject): StudyWorkspace.SocraticSession? {
        val topic = source.optString("topic", "").trim()
        if (topic.isEmpty()) return null
        val answers = HashMap<String, String>()
        val raw = source.optJSONObject("answers")
        if (raw != null) {
            for (step in StudyWorkspace.SOCRATIC_STEPS) answers[step.key] = raw.optString(step.key, "")
        }
        return StudyWorkspace.SocraticSession(
            id = source.optString("id", "").ifBlank {
                StudyWorkspace.idFor("socratic", listOf(topic, source.optLong("createdAt", 0L).toString()))
            },
            topic = topic,
            course = source.optString("course", ""),
            step = source.optInt("step", 0),
            answers = answers,
            completed = source.optBoolean("completed", false),
            createdAt = source.optLong("createdAt", 0L),
            updatedAt = source.optLong("updatedAt", 0L)
        )
    }

    private fun encodeVocab(word: StudyWorkspace.VocabWord): JSONObject = JSONObject()
        .put("id", word.id)
        .put("term", word.term)
        .put("definition", word.definition)
        .put("example", word.example)
        .put("media", word.media)
        .put("language", word.language)
        .put("due", word.due)
        .put("interval", word.interval)
        .put("reviews", word.reviews)
        .put("correct", word.correct)
        .put("streak", word.streak)
        .put("lapses", word.lapses)
        .put("lastGrade", word.lastGrade)
        .put("last", word.last)
        .put("createdAt", word.createdAt)

    private fun decodeVocab(source: JSONObject): StudyWorkspace.VocabWord? {
        val term = source.optString("term", "").trim()
        if (term.isEmpty()) return null
        return StudyWorkspace.VocabWord(
            id = source.optString("id", "").ifBlank {
                StudyWorkspace.idFor(
                    "vocab",
                    listOf(term, source.optString("definition", ""), source.optLong("createdAt", 0L).toString())
                )
            },
            term = term,
            definition = source.optString("definition", ""),
            example = source.optString("example", ""),
            media = source.optString("media", ""),
            language = source.optString("language", ""),
            due = source.optString("due", ""),
            interval = source.optInt("interval", 0),
            reviews = source.optInt("reviews", 0),
            correct = source.optInt("correct", 0),
            streak = source.optInt("streak", 0),
            lapses = source.optInt("lapses", 0),
            lastGrade = source.optString("lastGrade", ""),
            last = source.optString("last", ""),
            createdAt = source.optLong("createdAt", 0L)
        )
    }

    private fun encodeSubject(subject: StudyWorkspace.Subject): JSONObject = JSONObject()
        .put("id", subject.id)
        .put("name", subject.name)
        .put("folder", subject.folder)
        .put("color", subject.color)
        .put("createdAt", subject.createdAt)
        .put("projects", JSONArray().apply { subject.projects.forEach { put(encodeProject(it)) } })

    private fun decodeSubject(source: JSONObject): StudyWorkspace.Subject? {
        val name = source.optString("name", "").trim()
        if (name.isEmpty()) return null
        val projects = ArrayList<StudyWorkspace.Project>()
        val array = source.optJSONArray("projects")
        if (array != null) {
            for (index in 0 until array.length()) {
                array.optJSONObject(index)?.let { decodeProject(it) }?.let { projects += it }
            }
        }
        return StudyWorkspace.Subject(
            id = source.optString("id", "").ifBlank { StudyWorkspace.idFor("subject", listOf(name)) },
            name = name,
            folder = source.optString("folder", ""),
            color = source.optString("color", "#7c9cf5"),
            projects = projects,
            createdAt = source.optLong("createdAt", 0L)
        )
    }

    private fun encodeProject(project: StudyWorkspace.Project): JSONObject = JSONObject()
        .put("id", project.id)
        .put("title", project.title)
        .put("due", project.due)
        .put("done", project.done)
        .put("createdAt", project.createdAt)

    private fun decodeProject(source: JSONObject): StudyWorkspace.Project? {
        val title = source.optString("title", "").trim()
        if (title.isEmpty()) return null
        return StudyWorkspace.Project(
            id = source.optString("id", "").ifBlank {
                StudyWorkspace.idFor("project", listOf(title, source.optString("due", ""), source.optLong("createdAt", 0L).toString()))
            },
            title = title,
            due = source.optString("due", ""),
            done = source.optBoolean("done", false),
            createdAt = source.optLong("createdAt", 0L)
        )
    }

    private fun encodeAbsence(absence: StudyWorkspace.Absence): JSONObject = JSONObject()
        .put("id", absence.id)
        .put("subject", absence.subject)
        .put("date", absence.date)
        .put("reason", absence.reason)
        .put("createdAt", absence.createdAt)

    private fun decodeAbsence(source: JSONObject): StudyWorkspace.Absence? {
        val subject = source.optString("subject", "").trim()
        val date = StudyWorkspace.day(source.optString("date", ""))
        if (subject.isEmpty() || date.isEmpty()) return null
        return StudyWorkspace.Absence(
            id = source.optString("id", "").ifBlank {
                StudyWorkspace.idFor("absence", listOf(subject, date, source.optString("reason", "")))
            },
            subject = subject,
            date = date,
            reason = source.optString("reason", ""),
            createdAt = source.optLong("createdAt", 0L)
        )
    }

    private fun encodeGrade(grade: StudyWorkspace.Grade): JSONObject = JSONObject()
        .put("id", grade.id)
        .put("course", grade.course)
        .put("title", grade.title)
        .put("score", grade.score)
        .put("weight", grade.weight)
        .put("date", grade.date)
        .put("createdAt", grade.createdAt)

    private fun decodeGrade(source: JSONObject): StudyWorkspace.Grade? {
        val course = source.optString("course", "").trim()
        val title = source.optString("title", "").trim()
        if (course.isEmpty() || title.isEmpty()) return null
        val score = source.optInt("score", 0).coerceIn(0, 100)
        val date = StudyWorkspace.day(source.optString("date", ""))
        return StudyWorkspace.Grade(
            id = source.optString("id", "").ifBlank {
                StudyWorkspace.idFor("grade", listOf(course, title, date, score.toString()))
            },
            course = course,
            title = title,
            score = score,
            weight = source.optDouble("weight", 1.0).takeIf { it.isFinite() }?.coerceIn(0.1, 100.0) ?: 1.0,
            date = date,
            createdAt = source.optLong("createdAt", 0L)
        )
    }

    private fun encodeLecture(lecture: StudyWorkspace.Lecture): JSONObject = JSONObject()
        .put("id", lecture.id)
        .put("course", lecture.course)
        .put("date", lecture.date)
        .put("title", lecture.title)
        .put("topics", lecture.topics)
        .put("topicList", JSONArray(lecture.topicList))
        .put("notePath", lecture.notePath)
        .put("processed", lecture.processed)
        .put("processedOn", lecture.processedOn)
        .put("processedPath", lecture.processedPath)
        .put("createdAt", lecture.createdAt)

    private fun decodeLecture(source: JSONObject): StudyWorkspace.Lecture? {
        val course = source.optString("course", "").trim()
        val title = source.optString("title", "").trim()
        val date = StudyWorkspace.day(source.optString("date", ""))
        if (course.isEmpty() || title.isEmpty() || date.isEmpty()) return null
        return StudyWorkspace.Lecture(
            id = source.optString("id", "").ifBlank { StudyWorkspace.idFor("lecture", listOf(course, date, title)) },
            course = course,
            date = date,
            title = title,
            topics = source.optString("topics", ""),
            topicList = decodeStrings(source.optJSONArray("topicList")),
            notePath = source.optString("notePath", ""),
            processed = source.optBoolean("processed", false),
            processedOn = source.optString("processedOn", ""),
            processedPath = source.optString("processedPath", ""),
            createdAt = source.optLong("createdAt", 0L)
        )
    }

    private fun encodeGoal(goal: StudyWorkspace.StudyGoal): JSONObject = JSONObject()
        .put("id", goal.id)
        .put("title", goal.title)
        .put("course", goal.course)
        .put("targetMinutes", goal.targetMinutes)
        .put("minutes", goal.minutes)
        .put("due", goal.due)
        .put("done", goal.done)
        .put("createdAt", goal.createdAt)

    private fun decodeGoal(source: JSONObject): StudyWorkspace.StudyGoal? {
        val title = source.optString("title", "").trim()
        if (title.isEmpty()) return null
        return StudyWorkspace.StudyGoal(
            id = source.optString("id", ""),
            title = title,
            course = source.optString("course", ""),
            targetMinutes = source.optInt("targetMinutes", 60),
            minutes = source.optInt("minutes", 0),
            due = source.optString("due", ""),
            done = source.optBoolean("done", false),
            createdAt = source.optLong("createdAt", 0L)
        )
    }

    private fun encodeCornellNote(note: StudyWorkspace.CornellNote): JSONObject = JSONObject()
        .put("id", note.id)
        .put("title", note.title)
        .put("course", note.course)
        .put("source", note.source)
        .put("createdAt", note.createdAt)

    private fun decodeCornellNote(source: JSONObject): StudyWorkspace.CornellNote? {
        val title = source.optString("title", "").trim()
        val text = source.optString("source", "")
        if (title.isEmpty() || text.isBlank()) return null
        return StudyWorkspace.CornellNote(
            id = source.optString("id", ""),
            title = title,
            course = source.optString("course", ""),
            source = text,
            createdAt = source.optLong("createdAt", 0L)
        )
    }

    private fun encodeRecallResult(row: StudyWorkspace.RecallResult): JSONObject = JSONObject()
        .put("noteId", row.noteId)
        .put("index", row.index)
        .put("grade", row.grade)
        .put("at", row.at)

    private fun decodeRecallResult(source: JSONObject): StudyWorkspace.RecallResult? {
        val noteId = source.optString("noteId", "")
        if (noteId.isBlank()) return null
        return StudyWorkspace.RecallResult(
            noteId = noteId,
            index = source.optInt("index", -1),
            grade = source.optString("grade", ""),
            at = source.optLong("at", 0L)
        )
    }

    private fun decodeStrings(array: JSONArray?): List<String> {
        if (array == null) return emptyList()
        val out = ArrayList<String>()
        for (index in 0 until array.length()) {
            val value = array.optString(index, "").trim()
            if (value.isNotEmpty()) out += value
        }
        return out
    }

    private fun encodeBlock(block: StudyWorkspace.TimeBlock): JSONObject = JSONObject()
        .put("id", block.id)
        .put("title", block.title)
        .put("date", block.date)
        .put("start", block.start)
        .put("end", block.end)
        .put("untimed", block.untimed)
        .put("type", block.type)
        .put("course", block.course)
        .put("tags", JSONArray(block.tags))
        .put("notes", block.notes)
        .put("createdAt", block.createdAt)
        .put("updatedAt", block.updatedAt)

    private fun decodeBlock(source: JSONObject): StudyWorkspace.TimeBlock? {
        val title = source.optString("title", "").trim()
        val date = StudyWorkspace.day(source.optString("date", ""))
        if (title.isEmpty() || date.isEmpty()) return null
        val untimed = source.optBoolean("untimed", false)
        val start = if (untimed) "" else source.optString("start", "")
        val end = if (untimed) "" else source.optString("end", "")
        val tags = ArrayList<String>()
        val array = source.optJSONArray("tags")
        if (array != null) for (index in 0 until array.length()) {
            val tag = array.optString(index, "")
            if (tag.isNotBlank()) tags += tag
        }
        return StudyWorkspace.TimeBlock(
            id = source.optString("id", "").ifBlank {
                StudyWorkspace.idFor("tb", listOf(date, start, end, title, source.optLong("createdAt", 0L).toString()))
            },
            title = title,
            date = date,
            start = start,
            end = end,
            untimed = untimed,
            type = source.optString("type", "study"),
            course = source.optString("course", ""),
            tags = tags,
            notes = source.optString("notes", ""),
            createdAt = source.optLong("createdAt", 0L),
            updatedAt = source.optLong("updatedAt", 0L)
        )
    }

    private fun encodePlan(plan: StudyWorkspace.Plan): JSONObject = JSONObject()
        .put("id", plan.id)
        .put("course", plan.course)
        .put("examDate", plan.examDate)
        .put("bufferDays", plan.bufferDays)
        .put("targetPasses", plan.targetPasses)
        .put("createdAt", plan.createdAt)
        .put("topics", JSONArray().apply { plan.topics.forEach { put(encodeTopic(it)) } })

    private fun decodePlan(source: JSONObject): StudyWorkspace.Plan? {
        val course = source.optString("course", "").trim()
        val exam = StudyWorkspace.day(source.optString("examDate", ""))
        if (course.isEmpty()) return null
        val topics = ArrayList<StudyWorkspace.Topic>()
        val array = source.optJSONArray("topics")
        if (array != null) {
            for (index in 0 until array.length()) {
                array.optJSONObject(index)?.let { decodeTopic(it, index) }?.let { topics += it }
            }
        }
        return StudyWorkspace.Plan(
            id = source.optString("id", "").ifBlank {
                StudyWorkspace.idFor("plan", listOf(course, exam, source.optLong("createdAt", 0L).toString()))
            },
            course = course,
            examDate = exam,
            bufferDays = source.optInt("bufferDays", 2),
            targetPasses = source.optInt("targetPasses", 3),
            topics = topics,
            createdAt = source.optLong("createdAt", 0L)
        )
    }

    private fun encodeTopic(topic: StudyWorkspace.Topic): JSONObject = JSONObject()
        .put("id", topic.id)
        .put("name", topic.name)
        .put("passes", topic.passes)
        .put("targetPasses", topic.targetPasses)

    private fun decodeTopic(source: JSONObject, index: Int): StudyWorkspace.Topic? {
        val name = source.optString("name", "").trim()
        if (name.isEmpty()) return null
        val target = source.optInt("targetPasses", 3).coerceIn(1, 20)
        return StudyWorkspace.Topic(
            id = source.optString("id", "").ifBlank { StudyWorkspace.idFor("topic", listOf(name, index.toString())) },
            name = name,
            passes = source.optInt("passes", 0).coerceIn(0, target),
            targetPasses = target
        )
    }

    private fun encodeTask(task: StudyWorkspace.Task): JSONObject = JSONObject()
        .put("id", task.id)
        .put("title", task.title)
        .put("course", task.course)
        .put("due", task.due)
        .put("done", task.done)
        .put("doneAt", task.doneAt)
        .put("time", task.time)
        .put("priority", task.priority)
        .put("repeat", task.repeat)
        .put("source", task.source)
        .put("createdAt", task.createdAt)
        .put("tags", JSONArray(task.tags))

    private fun decodeTask(source: JSONObject): StudyWorkspace.Task? {
        val title = source.optString("title", "").trim()
        if (title.isEmpty()) return null
        val tags = ArrayList<String>()
        val array = source.optJSONArray("tags")
        if (array != null) {
            for (index in 0 until array.length()) {
                val tag = array.optString(index, "")
                if (tag.isNotBlank()) tags += tag
            }
        }
        return StudyWorkspace.Task(
            id = source.optString("id", "").ifBlank {
                StudyWorkspace.idFor("task", listOf(title, source.optString("course", ""), source.optString("due", ""), source.optLong("createdAt", 0L).toString()))
            },
            title = title,
            course = source.optString("course", ""),
            tags = tags,
            due = source.optString("due", ""),
            done = source.optBoolean("done", false),
            time = source.optString("time", ""),
            doneAt = source.optString("doneAt", ""),
            priority = source.optString("priority", ""),
            repeat = source.optString("repeat", ""),
            source = source.optString("source", "manual").ifBlank { "manual" },
            createdAt = source.optLong("createdAt", 0L)
        )
    }

    private fun encodeBookmark(bookmark: StudyWorkspace.Bookmark): JSONObject = JSONObject()
        .put("id", bookmark.id)
        .put("path", bookmark.path)
        .put("note", bookmark.note)
        .put("createdAt", bookmark.createdAt)

    private fun decodeBookmark(source: JSONObject): StudyWorkspace.Bookmark? {
        val path = source.optString("path", "")
        val note = source.optString("note", "")
        if (path.isBlank() && note.isBlank()) return null
        return StudyWorkspace.Bookmark(
            id = source.optString("id", ""),
            path = path,
            note = note,
            createdAt = source.optLong("createdAt", 0L)
        )
    }

    private fun encodeReading(item: StudyWorkspace.ReadingItem): JSONObject = JSONObject()
        .put("id", item.id)
        .put("title", item.title)
        .put("source", item.source)
        .put("position", item.position)
        .put("done", item.done)
        .put("createdAt", item.createdAt)

    private fun decodeReading(source: JSONObject): StudyWorkspace.ReadingItem? {
        val title = source.optString("title", "").trim()
        if (title.isEmpty()) return null
        return StudyWorkspace.ReadingItem(
            id = source.optString("id", ""),
            title = title,
            source = source.optString("source", ""),
            position = source.optString("position", ""),
            done = source.optBoolean("done", false),
            createdAt = source.optLong("createdAt", 0L)
        )
    }

    private fun encodeCitation(citation: StudyWorkspace.Citation): JSONObject = JSONObject()
        .put("id", citation.id)
        .put("path", citation.path)
        .put("line", citation.line)
        .put("note", citation.note)
        .put("createdAt", citation.createdAt)

    private fun decodeCitation(source: JSONObject): StudyWorkspace.Citation? {
        val path = source.optString("path", "").trim()
        if (path.isEmpty()) return null
        return StudyWorkspace.Citation(
            id = source.optString("id", ""),
            path = path,
            line = source.optInt("line", 0),
            note = source.optString("note", ""),
            createdAt = source.optLong("createdAt", 0L)
        )
    }
}
