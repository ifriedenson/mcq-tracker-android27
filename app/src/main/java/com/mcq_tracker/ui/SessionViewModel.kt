package com.mcq_tracker.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mcq_tracker.data.McqRepository
import com.mcq_tracker.data.QuestionEntity
import com.mcq_tracker.domain.GradedAnswer
import com.mcq_tracker.domain.Matching
import com.mcq_tracker.domain.NumericGrading
import com.mcq_tracker.domain.QuestionMode
import com.mcq_tracker.domain.QuestionQueue
import com.mcq_tracker.domain.Scheduler
import com.mcq_tracker.domain.SessionMode
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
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
    val paused: Boolean = false,
    val answered: Int = 0,
    val correctCount: Int = 0,
    val nextReview: String? = null,
    val finished: Boolean = false,
    val empty: Boolean = false
) {
    val total: Int get() = questions.size
}

class SessionViewModel(private val repo: McqRepository) : ViewModel() {
    private val _state = kotlinx.coroutines.flow.MutableStateFlow(SessionState())
    val state: kotlinx.coroutines.flow.StateFlow<SessionState> = _state

    private var timer: Job? = null
    private var questionStartedAt: Long = System.currentTimeMillis()

    fun start(mode: SessionMode, limit: Int, minutes: Int? = null, skill: String? = null) {
        timer?.cancel()
        viewModelScope.launch {
            _state.value = SessionState(loading = true, mode = mode, label = labelFor(mode))
            val all = repo.all()
            val today = LocalDate.now().toString()
            val queue = QuestionQueue.build(all, mode, today, limit, skill)
            if (queue.isEmpty()) {
                _state.value = SessionState(mode = mode, label = labelFor(mode), empty = true, finished = true)
                return@launch
            }
            _state.value = SessionState(
                mode = mode,
                label = labelFor(mode),
                questions = queue,
                index = 0,
                current = queue.first(),
                remainingSec = minutes?.times(60)
            )
            questionStartedAt = System.currentTimeMillis()
            if (minutes != null) beginTimer(minutes * 60)
        }
    }

    private fun beginTimer(seconds: Int) {
        timer?.cancel()
        timer = viewModelScope.launch {
            var left = seconds
            while (left > 0 && isActive) {
                delay(1_000)
                if (_state.value.paused) continue
                left -= 1
                _state.value = _state.value.copy(remainingSec = left)
            }
            if (left <= 0) finish()
        }
    }

    fun togglePause() {
        _state.value = _state.value.copy(paused = !_state.value.paused)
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

    fun next() {
        val current = _state.value
        if (current.verdict == null && !current.awaitingSelfGrade) return
        val nextIndex = current.index + 1
        if (nextIndex >= current.questions.size) {
            finish()
            return
        }
        _state.value = current.copy(
            index = nextIndex,
            current = current.questions[nextIndex],
            verdict = null,
            awaitingSelfGrade = false,
            pendingChosen = "",
            pendingConfidence = 0,
            nextReview = null
        )
        questionStartedAt = System.currentTimeMillis()
    }

    fun finish() {
        timer?.cancel()
        _state.value = _state.value.copy(finished = true)
    }

    fun exit() {
        timer?.cancel()
        _state.value = SessionState()
    }

    private fun record(q: QuestionEntity, correct: Boolean, confidence: Int, chosen: String) {
        val seconds = ((System.currentTimeMillis() - questionStartedAt) / 1000).toInt().coerceAtLeast(1)
        viewModelScope.launch {
            val updated = repo.submit(q, correct, confidence, seconds, chosen, LocalDateTime.now())
            _state.value = _state.value.copy(
                current = if (_state.value.current?.id == updated.id) updated else _state.value.current,
                questions = _state.value.questions.map { if (it.id == updated.id) updated else it }
            )
        }
    }

    private fun grade(q: QuestionEntity, chosen: String): GradedAnswer? {
        if (q.questionType == QuestionMode.MATCH) return Matching.grade(q.pairs, chosen)
        return NumericGrading.grade(q.questionType, q.numericSpec(), chosen)
    }

    private fun nextReviewFor(q: QuestionEntity, correct: Boolean, confidence: Int): String {
        val outcome = Scheduler.days(q.streak, correct, confidence, Scheduler.DEFAULT_INTERVALS)
        return LocalDate.now().plusDays(outcome.nextInDays.toLong()).toString()
    }

    private fun labelFor(mode: SessionMode): String = when (mode) {
        SessionMode.DUE -> "Due review"
        SessionMode.MIXED -> "Mixed review"
        SessionMode.NEW -> "New questions"
        SessionMode.WEAK -> "Weakest skill"
        SessionMode.FLAGGED -> "Flagged"
        SessionMode.CRAM -> "Cram"
    }

    override fun onCleared() {
        timer?.cancel()
        super.onCleared()
    }
}
