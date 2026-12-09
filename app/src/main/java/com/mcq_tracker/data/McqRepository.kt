package com.mcq_tracker.data

import com.mcq_tracker.domain.DailyQuiz
import com.mcq_tracker.domain.Flashcards
import com.mcq_tracker.domain.FocusTimer
import com.mcq_tracker.domain.MissReasons
import com.mcq_tracker.domain.Pomodoro
import com.mcq_tracker.domain.WhatsNew
import com.mcq_tracker.domain.Scheduler
import com.mcq_tracker.domain.StudyLog
import com.mcq_tracker.domain.StudyStatus
import com.mcq_tracker.domain.Welcome
import com.mcq_tracker.importer.NoteBodies
import com.mcq_tracker.importer.NoteImporter
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.time.LocalDateTime

/** What one import changed, in the words the import screen shows. */
data class ImportSummary(
    val imported: Int,
    val updated: Int,
    val skipped: Int,
    val issues: List<String>,
    val duplicates: List<String>,
    /** Cards found in a note's fenced blocks; the view-model saves them in the card store. */
    val cards: List<Flashcards.Card> = emptyList(),
    /** Card blocks that produced no card, one entry per block. */
    val cardIssues: Int = 0
) {
    val total: Int get() = imported + updated
}

/**
 * The app's single data entry point. Import never wipes a note's tracking:
 * content properties are refreshed, attempts and history are kept.
 */
class McqRepository(private val dao: QuestionDao) {
    fun observeQuestions(): Flow<List<QuestionEntity>> = dao.observeAll()

    fun observeAttempts(): Flow<List<AttemptEntity>> = dao.observeAttempts()

    suspend fun all(): List<QuestionEntity> = dao.all()

    suspend fun byId(id: String): QuestionEntity? = dao.byId(id)

    suspend fun saveQuestion(question: QuestionEntity) = dao.upsert(question)

    suspend fun deleteQuestion(id: String) = dao.deleteById(id)

    fun observeNoteReviews(): Flow<List<NoteReviewEntity>> = dao.observeNoteReviews()

    suspend fun pomodoroState(): Pomodoro.State? = dao.pomodoroState()?.let { row ->
        Pomodoro.normalizeState(
            row.phase, row.remainingSec, row.running, row.startedAt,
            row.workSessions, row.completed, row.skipped, row.lastCompleted
        )
    }

    suspend fun savePomodoro(state: Pomodoro.State) = dao.upsertPomodoroState(
        PomodoroStateEntity(
            phase = state.phase,
            remainingSec = state.remainingSec,
            running = state.running,
            startedAt = state.startedAt,
            workSessions = state.workSessions,
            completed = state.completed,
            skipped = state.skipped,
            lastCompleted = state.lastCompleted
        )
    )

    fun observeDailyQuiz(): Flow<DailyQuiz.Model> = dao.observeDailyQuizState().map { row ->
        if (row == null) DailyQuiz.Model() else DailyQuiz.Model(
            enabled = row.enabled,
            count = row.count,
            freezeEnabled = row.freezeEnabled,
            freezeEvery = row.freezeEvery,
            freezes = row.freezes,
            completions = row.completions,
            lastDate = row.lastDate,
            ids = row.ids.split(",").filter { it.isNotBlank() },
            streak = row.streak,
            best = row.best,
            lastCompleted = row.lastCompleted
        )
    }

    suspend fun dailyQuiz(): DailyQuiz.Model = observeDailyQuiz().first()

    suspend fun saveDailyQuiz(model: DailyQuiz.Model) = dao.upsertDailyQuizState(
        DailyQuizStateEntity(
            enabled = model.enabled,
            count = model.count,
            freezeEnabled = model.freezeEnabled,
            freezeEvery = model.freezeEvery,
            freezes = model.freezes,
            completions = model.completions,
            lastDate = model.lastDate,
            ids = model.ids.joinToString(","),
            streak = model.streak,
            best = model.best,
            lastCompleted = model.lastCompleted
        )
    )

    suspend fun completeDaily(date: String): DailyQuiz.Model {
        val next = DailyQuiz.complete(dailyQuiz(), date)
        saveDailyQuiz(next)
        return next
    }

    fun observeStudySessions(): Flow<List<StudyLog.Session>> = dao.observeStudySessions().map { rows ->
        rows.map { it.toSession() }
    }

    suspend fun addStudySession(session: StudyLog.Session) {
        dao.upsertStudySession(
            StudySessionEntity(
                id = session.id,
                date = session.date,
                minutes = session.minutes,
                seconds = session.seconds,
                course = session.course,
                note = session.note,
                source = session.source,
                startedAt = session.startedAt,
                endedAt = session.endedAt
            )
        )
        dao.trimStudySessions()
    }

    fun observeFocus(): Flow<FocusTimer.State?> = dao.observeFocusSession().map { it?.toState() }

    suspend fun focus(): FocusTimer.State? = dao.focusSession()?.toState()

    suspend fun saveFocus(state: FocusTimer.State) = dao.upsertFocusSession(
        FocusSessionEntity(
            sessionId = state.sessionId,
            course = state.course,
            task = state.task,
            targetMinutes = state.targetMinutes,
            startedAt = state.startedAt,
            runningSince = state.runningSince,
            accumulatedMs = state.accumulatedMs
        )
    )

    suspend fun clearFocus() = dao.clearFocusSession()

    private fun StudySessionEntity.toSession() = StudyLog.Session(
        id = id,
        date = date,
        minutes = minutes,
        seconds = seconds,
        course = course,
        note = note,
        source = source,
        startedAt = startedAt,
        endedAt = endedAt
    )

    private fun FocusSessionEntity.toState() = FocusTimer.State(
        sessionId = sessionId,
        course = course,
        task = task,
        targetMinutes = targetMinutes,
        startedAt = startedAt,
        runningSince = runningSince,
        accumulatedMs = accumulatedMs
    )

    suspend fun whatsNewState(): WhatsNew.State? = dao.whatsNewState()?.let { row ->
        WhatsNew.State(row.seenVersion, row.seenAt)
    }

    suspend fun saveWhatsNew(state: WhatsNew.State) = dao.upsertWhatsNewState(
        WhatsNewStateEntity(seenVersion = state.seenVersion, seenAt = state.seenAt)
    )

    fun observeWelcome(): Flow<Welcome.State> = dao.observeWelcomeState().map { row ->
        Welcome.normalize(row?.seenVersion, row?.dismissed == true, row?.completed?.split(",") ?: emptyList())
    }

    suspend fun saveWelcome(state: Welcome.State) = dao.upsertWelcomeState(
        WelcomeStateEntity(
            seenVersion = state.seenVersion,
            dismissed = state.dismissed,
            completed = state.completed.joinToString(",")
        )
    )

    /** The plugin creates one ordinary example note; the app keeps one row and reuses it. */
    suspend fun ensureWelcomeExample(): QuestionEntity {
        dao.byId(Welcome.EXAMPLE_ID)?.let { return it }
        val example = Welcome.exampleQuestion().copy(updatedAt = System.currentTimeMillis())
        dao.upsert(example)
        return example
    }

    suspend fun noteReviewByPath(path: String): NoteReviewEntity? = dao.noteReviewByPath(path)

    suspend fun saveNoteReview(note: NoteReviewEntity) = dao.upsertNoteReview(note)

    fun observePresets(): Flow<List<FilterPresetEntity>> = dao.observePresets()

    suspend fun presets(): List<FilterPresetEntity> = dao.presets()

    suspend fun upsertPreset(preset: FilterPresetEntity) = dao.upsertPreset(preset)

    suspend fun deletePreset(id: String) = dao.deletePreset(id)

    fun observeBlueprints(): Flow<List<TestBlueprintEntity>> = dao.observeBlueprints()

    suspend fun upsertBlueprint(blueprint: TestBlueprintEntity) {
        dao.upsertBlueprint(blueprint)
        dao.trimBlueprints()
    }

    suspend fun importNotes(entries: List<NoteImporter.Entry>): ImportSummary {
        val parsed = NoteImporter.import(entries)
        // The rows carry their note text, so the knowledge record can index it later.
        val withBodies = NoteBodies.attach(parsed.questions, entries)
        var imported = 0
        var updated = 0
        val merged = withBodies.map { incoming ->
            val existing = dao.byId(incoming.id)
            if (existing == null) {
                imported++
                incoming.copy(updatedAt = System.currentTimeMillis())
            } else {
                updated++
                incoming.copy(
                    attempts = existing.attempts,
                    correctCount = existing.correctCount,
                    streak = existing.streak,
                    nextReview = existing.nextReview,
                    intervalDays = existing.intervalDays,
                    timeSpentTotal = existing.timeSpentTotal,
                    lastAnswer = existing.lastAnswer,
                    lastConfidence = existing.lastConfidence,
                    lastErrorType = existing.lastErrorType,
                    skipCount = existing.skipCount,
                    lastSkipped = existing.lastSkipped,
                    dateAttempted = existing.dateAttempted,
                    result = existing.result,
                    flagged = existing.flagged,
                    needsFixing = existing.needsFixing,
                    studyStatus = existing.studyStatus,
                    knownDays = existing.knownDays,
                    knownUntil = existing.knownUntil,
                    excludedOn = existing.excludedOn,
                    excludedReason = existing.excludedReason,
                    suspendedOn = existing.suspendedOn,
                    buriedUntil = existing.buriedUntil,
                    historyJson = existing.historyJson,
                    firstAttempted = existing.firstAttempted,
                    // A paste or a sample has no URI; keep the one the note was imported with.
                    sourceUri = if (incoming.sourceUri.isNotBlank()) incoming.sourceUri else existing.sourceUri,
                    updatedAt = System.currentTimeMillis(),
                    origin = existing.origin
                )
            }
        }
        if (merged.isNotEmpty()) dao.upsertAll(merged)
        val notes = parsed.notes.map { incoming ->
            val existing = dao.noteReviewByPath(incoming.path)
            if (existing == null) incoming
            else incoming.copy(
                due = existing.due,
                attempts = existing.attempts,
                correctCount = existing.correctCount,
                streak = existing.streak,
                intervalDays = existing.intervalDays,
                timeSpentTotal = existing.timeSpentTotal,
                lastConfidence = existing.lastConfidence,
                historyJson = existing.historyJson,
                studyStatus = existing.studyStatus,
                knownUntil = existing.knownUntil,
                buriedUntil = existing.buriedUntil,
                excluded = existing.excluded,
                minutes = existing.minutes,
                updatedAt = System.currentTimeMillis()
            )
        }
        if (notes.isNotEmpty()) dao.upsertNoteReviews(notes)
        return ImportSummary(
            imported = imported,
            updated = updated,
            skipped = parsed.skipped.size + parsed.duplicates.size,
            issues = parsed.issues.map { "${it.path}: ${it.reasons.joinToString(", ")}" },
            duplicates = parsed.duplicates.map { "${it.path}: ${it.reasons.joinToString(", ")}" },
            cards = parsed.cards,
            cardIssues = parsed.cardIssues.size
        )
    }

    /** Records one graded attempt and the scheduler's new state. */
    suspend fun submit(
        question: QuestionEntity,
        correct: Boolean,
        confidence: Int,
        seconds: Int,
        chosen: String,
        now: LocalDateTime = LocalDateTime.now(),
        intervals: List<Int> = Scheduler.DEFAULT_INTERVALS
    ): QuestionEntity {
        val updated = Scheduler.apply(question, correct, confidence, seconds, chosen, now, intervals)
        dao.upsert(updated)
        dao.insertAttempt(
            AttemptEntity(
                questionId = question.id,
                picked = chosen,
                correct = correct,
                confidence = confidence,
                elapsedSec = maxOf(0, seconds),
                createdAt = System.currentTimeMillis()
            )
        )
        return updated
    }

    /**
     * Inserts one queued attempt and nothing else. The scheduler was already
     * applied when the first write failed, so a retry must not touch the
     * question again. Returns false when the row is already stored.
     */
    suspend fun recordAttempt(attempt: AttemptEntity): Boolean {
        if (dao.attemptCount(attempt.questionId, attempt.createdAt) > 0) return false
        dao.insertAttempt(attempt)
        return true
    }

    /**
     * A skip is not an attempt: counters stay, one skipped history row is
     * logged and the review is pulled forward (`src/notes.js:451`).
     */
    suspend fun skip(question: QuestionEntity, now: LocalDateTime = LocalDateTime.now()): QuestionEntity {
        val updated = Scheduler.skip(question, now)
        dao.upsert(updated)
        return updated
    }

    suspend fun setFlagged(id: String, flagged: Boolean) {
        dao.setFlagged(id, flagged, System.currentTimeMillis())
    }

    /** Tags the latest attempt with a miss reason; an empty type clears it. */
    suspend fun tagMiss(question: QuestionEntity, type: String): QuestionEntity {
        val updated = question.copy(
            lastErrorType = type,
            historyJson = MissReasons.tag(question.historyJson, "", type),
            updatedAt = System.currentTimeMillis()
        )
        dao.upsert(updated)
        return updated
    }

    /**
     * Known / Bury / Suspend / Exclude / Restore. A status change is a queue
     * control, not an attempt: counters and history are untouched.
     */
    suspend fun setStudyStatus(
        question: QuestionEntity,
        status: String,
        today: LocalDate = LocalDate.now(),
        days: Int = StudyStatus.DEFAULT_KNOWN_DAYS,
        reason: String = "manual"
    ): QuestionEntity {
        val updated = StudyStatus.set(question, status, today, days, reason)
        dao.upsert(updated)
        return updated
    }
}
