package com.mcq_tracker.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mcq_tracker.data.AttemptEntity
import com.mcq_tracker.data.McqRepository
import com.mcq_tracker.data.PendingAttemptStore
import com.mcq_tracker.data.QuestionEntity
import com.mcq_tracker.data.SessionStore
import com.mcq_tracker.data.SettingsStore
import com.mcq_tracker.domain.PendingAttempts
import com.mcq_tracker.domain.AppSettings
import com.mcq_tracker.domain.FilterSet
import com.mcq_tracker.domain.Filters
import com.mcq_tracker.domain.GradedAnswer
import com.mcq_tracker.domain.Matching
import com.mcq_tracker.domain.NumericGrading
import com.mcq_tracker.domain.QuestionMode
import com.mcq_tracker.domain.QuestionQueue
import com.mcq_tracker.domain.QuickPractice
import com.mcq_tracker.domain.Scheduler
import com.mcq_tracker.domain.SessionMode
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime

data class SessionState(
    val loading: Boolean = false,
    val label: String = "",
    val mode: SessionMode? = null,
    val questions: List<QuestionEntity> = emptyList(),
    val index: Int = 0,
    val current: QuestionEntity? = null,
    val verdict: GradedAnswer? = null,
    val awaitingSelfGrade: Boolean = false,
    val pendingChosen: String = "",
    val pendingConfidence: Int = 0,
    val remainingSec: Int? = null,
    val elapsedSec: Int = 0,
    val paused: Boolean = false,
    val answered: Int = 0,
    val correctCount: Int = 0,
    val nextReview: String? = null,
    val finished: Boolean = false,
    val empty: Boolean = false,
    val settings: AppSettings = AppSettings(),
    val notice: String? = null
) {
    val total: Int get() = questions.size

    /** The note's own target wins; the saved default fills in when it has none. */
    val targetSeconds: Int
        get() = current?.targetSeconds?.takeIf { it > 0 } ?: settings.targetSeconds
}

/**
 * The practice session: queue, one graded attempt at a time, the plugin's
 * per-question clock, skips, and a session packed into preferences so the app
 * can pick it back up after a restart (`src/practice-view.js:165-190`).
 */
class SessionViewModel(
    private val repo: McqRepository,
    private val settingsStore: SettingsStore,
    private val sessionStore: SessionStore,
    private val pendingStore: PendingAttemptStore
) : ViewModel() {
    private val _state = MutableStateFlow(SessionState(settings = settingsStore.settings.value))
    val state: StateFlow<SessionState> = _state

    /** Graded answers whose write threw, waiting for a retry. */
    private var pending: List<PendingAttempts.Pending> = PendingAttempts.decode(pendingStore.load())
    private val _pendingWrites = MutableStateFlow(pending.size)
    val pendingWrites: StateFlow<Int> = _pendingWrites

    private var ticker: Job? = null
    private var startedAt: Long = 0L
    private var minutes: Int? = null
    private var limit: Int = 0
    private var skill: String? = null
    private var dailyDate: String? = null

    init {
        viewModelScope.launch {
            settingsStore.settings.collect { saved ->
                _state.value = _state.value.copy(settings = saved)
            }
        }
        restore()
        // An attempt that could not be written last time is retried on launch.
        viewModelScope.launch { flushPending() }
    }

    /** Due pool when anything is due, else the whole studyable pool (Today hero). */
    fun startQuick(minutes: Int?, count: Int?) {
        ticker?.cancel()
        viewModelScope.launch {
            val settings = settingsStore.settings.value
            val today = LocalDate.now().toString()
            val all = repo.all()
            val pool = QuickPractice.pool(all, today)
            val wanted = count ?: 50
            val queue = QuestionQueue.build(all, pool.mode, today, wanted, null, settings.dailyCap)
            if (queue.isEmpty()) {
                _state.value = SessionState(
                    mode = pool.mode,
                    label = pool.label,
                    empty = true,
                    finished = true,
                    settings = settings
                )
                return@launch
            }
            begin(queue, pool.mode, pool.label, wanted, minutes, null, settings)
        }
    }

    /**
     * The picker's session: studyable notes matching any active filter set,
     * then the chosen pick mode (`plugin.js:11460-11472` + `filters.js:101-113`).
     */
    fun startFiltered(mode: SessionMode, limit: Int, minutes: Int? = null, sets: List<FilterSet>) {
        ticker?.cancel()
        viewModelScope.launch {
            val settings = settingsStore.settings.value
            _state.value = SessionState(loading = true, mode = mode, label = FILTERED, settings = settings)
            val today = LocalDate.now().toString()
            val filtered = repo.all().filter {
                QuestionQueue.isStudyable(it, today) && Filters.matchesAny(it, sets)
            }
            val queue = QuestionQueue.build(filtered, mode, today, limit, null, settings.dailyCap)
            if (queue.isEmpty()) {
                _state.value = SessionState(
                    mode = mode,
                    label = FILTERED,
                    empty = true,
                    finished = true,
                    settings = settings
                )
                return@launch
            }
            begin(queue, mode, FILTERED, limit, minutes, null, settings)
        }
    }

    /** A fixed pool, used by the mastery band and error-log practice buttons. */
    fun startIds(ids: List<String>, label: String, dailyDate: String? = null) {
        ticker?.cancel()
        this.dailyDate = dailyDate
        viewModelScope.launch {
            val settings = settingsStore.settings.value
            val byId = repo.all().associateBy { it.id }
            val today = LocalDate.now().toString()
            val questions = ids.mapNotNull { byId[it] }
                .filter { QuestionQueue.isStudyable(it, today) }
            if (questions.isEmpty()) {
                _state.value = SessionState(label = label, empty = true, finished = true, settings = settings)
                return@launch
            }
            begin(questions, SessionMode.SMART, label, questions.size, null, null, settings)
        }
    }

    /** The welcome guide's example: one known question, opened in practice. */
    fun startQuestion(id: String) {
        ticker?.cancel()
        dailyDate = null
        viewModelScope.launch {
            val settings = settingsStore.settings.value
            val question = repo.byId(id) ?: return@launch
            begin(listOf(question), SessionMode.SMART, "Example question", 1, null, null, settings)
        }
    }

    fun start(mode: SessionMode, limit: Int, minutes: Int? = null, skill: String? = null) {
        ticker?.cancel()
        dailyDate = null
        viewModelScope.launch {
            val settings = settingsStore.settings.value
            _state.value = SessionState(
                loading = true,
                mode = mode,
                label = labelFor(mode),
                settings = settings
            )
            val today = LocalDate.now().toString()
            val queue = QuestionQueue.build(repo.all(), mode, today, limit, skill, settings.dailyCap)
            if (queue.isEmpty()) {
                _state.value = SessionState(
                    mode = mode,
                    label = labelFor(mode),
                    empty = true,
                    finished = true,
                    settings = settings
                )
                return@launch
            }
            begin(queue, mode, labelFor(mode), limit, minutes, skill, settings)
        }
    }

    private fun begin(
        questions: List<QuestionEntity>,
        mode: SessionMode,
        label: String,
        limit: Int,
        minutes: Int?,
        skill: String?,
        settings: AppSettings,
        notice: String? = null
    ) {
        this.minutes = minutes
        this.limit = limit
        this.skill = skill
        this.startedAt = System.currentTimeMillis()
        _state.value = SessionState(
            mode = mode,
            label = label,
            questions = questions,
            index = 0,
            current = questions.first(),
            remainingSec = minutes?.times(60),
            settings = settings,
            notice = notice
        )
        startTicker()
        persist()
    }

    /**
     * Restores the packed session on launch. A timed session that ran out while
     * the app was closed is dropped with the plugin's wording; a counted one
     * waits indefinitely.
     */
    private fun restore() {
        val restored = QuickPractice.unpack(sessionStore.load()) ?: return
        if (restored.expired) {
            sessionStore.clear()
            _state.value = _state.value.copy(
                notice = "Your Quick Practice time ran out while the app was closed."
            )
            return
        }
        viewModelScope.launch {
            val all = repo.all().associateBy { it.id }
            val questions = restored.session.ids.mapNotNull { all[it] }
            if (questions.size != restored.session.ids.size || questions.isEmpty()) {
                sessionStore.clear()
                return@launch
            }
            if (_state.value.mode != null || _state.value.finished) return@launch
            val index = restored.session.index.coerceIn(questions.indices)
            this@SessionViewModel.minutes = restored.session.minutes
            this@SessionViewModel.limit = restored.session.limit
            this@SessionViewModel.startedAt = restored.session.startedAt
            this@SessionViewModel.dailyDate = restored.session.dailyDate.ifBlank { null }
            _state.value = SessionState(
                mode = restored.session.mode,
                label = restored.session.label,
                questions = questions,
                index = index,
                current = questions[index],
                remainingSec = restored.session.remainingSec,
                paused = restored.session.paused,
                settings = settingsStore.settings.value,
                notice = "Picked Quick Practice back up."
            )
            startTicker()
        }
    }

    private fun startTicker() {
        ticker?.cancel()
        ticker = viewModelScope.launch {
            while (isActive) {
                delay(1_000)
                val current = _state.value
                if (current.paused || current.finished || current.mode == null) continue
                // The clock stops on a result until the next question starts.
                if (current.verdict != null || current.awaitingSelfGrade) continue
                val elapsed = current.elapsedSec + 1
                val remaining = current.remainingSec?.minus(1)
                if (remaining != null && remaining <= 0) {
                    _state.value = current.copy(elapsedSec = elapsed, remainingSec = 0)
                    finish("Time is up.")
                    return@launch
                }
                _state.value = current.copy(elapsedSec = elapsed, remainingSec = remaining)
            }
        }
    }

    fun togglePause() {
        _state.value = _state.value.copy(paused = !_state.value.paused)
        persist()
    }

    fun toggleFlag() {
        val q = _state.value.current ?: return
        val flagged = !q.flagged
        val updated = q.copy(flagged = flagged)
        _state.value = _state.value.copy(
            current = updated,
            questions = _state.value.questions.map { if (it.id == q.id) updated else it }
        )
        viewModelScope.launch { repo.setFlagged(q.id, flagged) }
    }

    fun submit(chosen: String, confidence: Int) {
        val current = _state.value
        val q = current.current ?: return
        if (chosen.isBlank() || confidence !in 1..3 || current.verdict != null) return
        val graded = grade(q, chosen)
        if (graded == null) {
            _state.value = current.copy(
                awaitingSelfGrade = true,
                pendingChosen = chosen,
                pendingConfidence = confidence
            )
            return
        }
        record(q, graded.correct, confidence, chosen)
        _state.value = current.copy(
            verdict = graded,
            answered = current.answered + 1,
            correctCount = current.correctCount + if (graded.correct) 1 else 0,
            nextReview = nextReviewFor(q, graded.correct, confidence)
        )
    }

    fun selfGrade(correct: Boolean) {
        val current = _state.value
        val q = current.current ?: return
        if (!current.awaitingSelfGrade) return
        record(q, correct, current.pendingConfidence, current.pendingChosen)
        _state.value = current.copy(
            verdict = GradedAnswer(
                correct = correct,
                mode = "self",
                interpreted = current.pendingChosen,
                reason = "Marked by you",
                expected = q.answer
            ),
            awaitingSelfGrade = false,
            answered = current.answered + 1,
            correctCount = current.correctCount + if (correct) 1 else 0,
            nextReview = nextReviewFor(q, correct, current.pendingConfidence)
        )
    }

    /**
     * Known / Bury / Suspend / Exclude the current question, then move on, as
     * `setCurrentStudyStatus` does (`practice-view.js:520-541`). Counters and
     * history are untouched; the queue hides the item from here on.
     */
    fun setStudyStatus(status: String) {
        val current = _state.value
        val q = current.current ?: return
        viewModelScope.launch {
            val updated = repo.setStudyStatus(q, status, LocalDate.now())
            val questions = _state.value.questions.map { if (it.id == updated.id) updated else it }
            advance(questions)
        }
    }

    /**
     * A miss-reason chip: the same reason tapped again clears the tag, as the
     * plugin's chips do (`practice-view.js:3365-3390`). Misses only.
     */
    fun tagMiss(type: String) {
        val current = _state.value
        val question = current.current ?: return
        val verdict = current.verdict ?: return
        if (verdict.correct) return
        val next = if (question.lastErrorType == type) "" else type
        viewModelScope.launch {
            val updated = repo.tagMiss(question, next)
            _state.value = _state.value.copy(
                current = updated,
                questions = _state.value.questions.map { if (it.id == updated.id) updated else it }
            )
        }
    }

    /** A deliberate "don't know": counters stay, the skip is logged, review moves. */
    fun skip() {
        val current = _state.value
        val q = current.current ?: return
        if (current.verdict != null || current.awaitingSelfGrade) return
        viewModelScope.launch {
            val updated = repo.skip(q, LocalDateTime.now())
            val questions = _state.value.questions.map { if (it.id == updated.id) updated else it }
            advance(questions)
        }
    }

    fun next() {
        val current = _state.value
        if (current.verdict == null && !current.awaitingSelfGrade) return
        advance(current.questions)
    }

    /** Jump from the question menu without counting, grading or reordering anything. */
    fun jumpTo(index: Int) {
        val current = _state.value
        if (index !in current.questions.indices || index == current.index) return
        _state.value = current.copy(
            index = index,
            current = current.questions[index],
            verdict = null,
            awaitingSelfGrade = false,
            pendingChosen = "",
            pendingConfidence = 0,
            nextReview = null,
            elapsedSec = 0,
            paused = false
        )
        persist()
    }

    private fun advance(questions: List<QuestionEntity>) {
        val current = _state.value
        val nextIndex = current.index + 1
        if (nextIndex >= questions.size) {
            finish()
            return
        }
        _state.value = current.copy(
            questions = questions,
            index = nextIndex,
            current = questions[nextIndex],
            verdict = null,
            awaitingSelfGrade = false,
            pendingChosen = "",
            pendingConfidence = 0,
            nextReview = null,
            elapsedSec = 0,
            paused = false
        )
        persist()
    }

    fun finish(notice: String? = null) {
        ticker?.cancel()
        sessionStore.clear()
        val daily = dailyDate
        dailyDate = null
        if (daily != null) viewModelScope.launch { repo.completeDaily(daily) }
        _state.value = _state.value.copy(finished = true, notice = notice ?: _state.value.notice)
    }

    fun exit() {
        ticker?.cancel()
        dailyDate = null
        sessionStore.clear()
        val settings = settingsStore.settings.value
        _state.value = SessionState(settings = settings)
    }

    private fun record(q: QuestionEntity, correct: Boolean, confidence: Int, chosen: String) {
        val seconds = _state.value.elapsedSec.coerceAtLeast(1)
        val intervals = settingsStore.settings.value.ladder
        val createdAt = System.currentTimeMillis()
        viewModelScope.launch {
            try {
                val updated = repo.submit(q, correct, confidence, seconds, chosen, LocalDateTime.now(), intervals)
                _state.value = _state.value.copy(
                    current = if (_state.value.current?.id == updated.id) updated else _state.value.current,
                    questions = _state.value.questions.map { if (it.id == updated.id) updated else it }
                )
                // A working write is the moment to retry the ones that failed.
                if (pending.isNotEmpty()) flushPending()
            } catch (e: Exception) {
                enqueue(
                    PendingAttempts.Pending(
                        questionId = q.id,
                        picked = chosen,
                        correct = correct,
                        confidence = confidence.coerceIn(1, 3),
                        seconds = seconds,
                        createdAt = createdAt
                    )
                )
            }
        }
    }

    /** The manual Retry now action next to the pending count. */
    fun retryPending() {
        viewModelScope.launch { flushPending() }
    }

    /**
     * Inserts each queued attempt row and drops the ones that land. A row that
     * throws again stays queued; the scheduler is not applied a second time.
     */
    private suspend fun flushPending() {
        val rows = pending
        if (rows.isEmpty()) return
        var left = rows
        for (row in rows) {
            val attempt = AttemptEntity(
                questionId = row.questionId,
                picked = row.picked,
                correct = row.correct,
                confidence = row.confidence,
                elapsedSec = row.seconds,
                createdAt = row.createdAt
            )
            val stored = try {
                repo.recordAttempt(attempt)
            } catch (e: Exception) {
                false
            }
            if (stored) left = PendingAttempts.remove(left, row.key)
        }
        savePending(left)
    }

    private fun enqueue(row: PendingAttempts.Pending) {
        savePending(PendingAttempts.enqueue(pending, row))
    }

    private fun savePending(rows: List<PendingAttempts.Pending>) {
        pending = rows
        if (rows.isEmpty()) pendingStore.clear() else pendingStore.save(PendingAttempts.encode(rows))
        _pendingWrites.value = rows.size
    }

    private fun grade(q: QuestionEntity, chosen: String): GradedAnswer? {
        if (q.questionType == QuestionMode.MATCH) return Matching.grade(q.pairs, chosen)
        return NumericGrading.grade(q.questionType, q.numericSpec(), chosen)
    }

    private fun nextReviewFor(q: QuestionEntity, correct: Boolean, confidence: Int): String {
        val outcome = Scheduler.days(q.streak, correct, confidence, settingsStore.settings.value.ladder)
        return LocalDate.now().plusDays(outcome.nextInDays.toLong()).toString()
    }

    private companion object {
        const val FILTERED = "Filtered practice"
    }

    private fun labelFor(mode: SessionMode): String = mode.label

    /** Packs the live session so a process death does not lose the run. */
    private fun persist() {
        val current = _state.value
        val mode = current.mode ?: return
        if (current.finished || current.questions.isEmpty()) return
        sessionStore.save(
            QuickPractice.pack(
                QuickPractice.SavedSession(
                    ids = current.questions.map { it.id },
                    index = current.index,
                    mode = mode,
                    label = current.label,
                    minutes = minutes,
                    limit = limit,
                    startedAt = startedAt,
                    remainingSec = current.remainingSec,
                    paused = current.paused,
                    dailyDate = dailyDate.orEmpty()
                )
            )
        )
    }

    override fun onCleared() {
        persist()
        ticker?.cancel()
        super.onCleared()
    }
}
