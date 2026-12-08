package com.mcq_tracker.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mcq_tracker.data.FrqAttemptEntity
import com.mcq_tracker.data.FrqStore
import com.mcq_tracker.domain.Frq
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

data class FrqDraft(
    val id: String = "",
    val course: String = "",
    val title: String = "",
    val question: String = "",
    val stimulus: String = "",
    val rubricText: String = "",
    val sampleAnswer: String = ""
)

data class FrqUi(
    val loading: Boolean = true,
    val prompts: List<Frq.Prompt> = emptyList(),
    val attempts: List<FrqAttemptEntity> = emptyList(),
    val selectedId: String? = null,
    val draft: FrqDraft? = null,
    val awards: Map<String, Double> = emptyMap(),
    val answer: String = "",
    val notice: String = "",
    val warning: String = ""
) {
    val today: String get() = LocalDate.now().toString()
    val entries: List<Frq.Entry> get() = Frq.queue(prompts, today)
    val section: Frq.Section get() = Frq.section(prompts, today)
    val selected: Frq.Prompt? get() = selectedId?.let { id -> prompts.firstOrNull { it.id == id } }
    val selectedAttempts: List<FrqAttemptEntity> get() = selectedId?.let { id -> attempts.filter { it.promptId == id } } ?: emptyList()
    val scored: Frq.Scored?
        get() = selected?.let { Frq.score(it.rubric, awards) }
}

/**
 * Local AP free-response practice: prompts, rubric self-grading and the
 * plugin's 1–14 day review rule. No AI and no network are involved.
 */
class FrqViewModel(private val store: FrqStore) : ViewModel() {
    private val _state = MutableStateFlow(FrqUi())
    val state: StateFlow<FrqUi> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            combine(store.observePrompts(), store.observeAttempts()) { prompts, attempts -> prompts to attempts }
                .collect { (prompts, attempts) ->
                    _state.value = _state.value.copy(loading = false, prompts = prompts, attempts = attempts)
                }
        }
    }

    fun open(id: String) {
        val prompt = _state.value.prompts.firstOrNull { it.id == id }
        _state.value = _state.value.copy(
            selectedId = id,
            awards = prompt?.rubric?.criteria?.associate { it.id to 0.0 } ?: emptyMap(),
            answer = "",
            notice = "",
            warning = ""
        )
    }

    fun back() {
        _state.value = _state.value.copy(selectedId = null, draft = null, notice = "", warning = "")
    }

    fun startNew() {
        _state.value = _state.value.copy(
            selectedId = null,
            draft = FrqDraft(course = _state.value.selected?.course.orEmpty()),
            notice = "",
            warning = ""
        )
    }

    fun editSelected() {
        val prompt = _state.value.selected ?: return
        _state.value = _state.value.copy(
            draft = FrqDraft(
                id = prompt.id,
                course = prompt.course,
                title = prompt.title,
                question = prompt.question,
                stimulus = prompt.stimulus,
                rubricText = prompt.rubric.criteria.joinToString("\n") { criterion ->
                    "- [${Frq.number(criterion.points)}] ${criterion.label}" +
                        if (criterion.description.isBlank()) "" else ": ${criterion.description}"
                },
                sampleAnswer = prompt.sampleAnswer
            ),
            notice = "",
            warning = ""
        )
    }

    fun updateDraft(draft: FrqDraft) {
        _state.value = _state.value.copy(draft = draft)
    }

    fun cancelDraft() {
        _state.value = _state.value.copy(draft = null)
    }

    fun saveDraft() {
        val s = _state.value
        val draft = s.draft ?: return
        if (draft.title.trim().isEmpty() || draft.question.trim().isEmpty()) {
            _state.value = s.copy(notice = "A prompt needs a title and a question.")
            return
        }
        val parsed = Frq.parseRubric(draft.rubricText)
        if (parsed.rubric.criteria.isEmpty()) {
            _state.value = s.copy(notice = Frq.NEED_RUBRIC)
            return
        }
        val existing = s.prompts.firstOrNull { it.id == draft.id }
        val now = System.currentTimeMillis()
        val prompt = (existing ?: Frq.Prompt(id = Frq.newId(now), title = draft.title.trim(), createdAt = now)).copy(
            course = draft.course.trim(),
            courseId = draft.course.trim(),
            title = draft.title.trim().take(160),
            question = draft.question.trim(),
            stimulus = draft.stimulus.trim(),
            rubric = parsed.rubric,
            sampleAnswer = draft.sampleAnswer.trim(),
            updatedAt = now
        )
        viewModelScope.launch {
            store.savePrompt(prompt)
            _state.value = _state.value.copy(
                draft = null,
                selectedId = prompt.id,
                awards = prompt.rubric.criteria.associate { it.id to 0.0 },
                answer = "",
                notice = "Prompt saved.",
                warning = parsed.warnings.firstOrNull().orEmpty()
            )
        }
    }

    fun delete(id: String) {
        viewModelScope.launch {
            store.deletePrompt(id)
            _state.value = _state.value.copy(
                selectedId = if (_state.value.selectedId == id) null else _state.value.selectedId,
                draft = null,
                notice = "Prompt deleted."
            )
        }
    }

    fun setAward(criterionId: String, value: Double) {
        val prompt = _state.value.selected ?: return
        val criterion = prompt.rubric.criteria.firstOrNull { it.id == criterionId } ?: return
        val clamped = Frq.clampPoints(value, criterion.points)
        _state.value = _state.value.copy(awards = _state.value.awards + (criterionId to clamped))
    }

    fun awardAll() {
        val prompt = _state.value.selected ?: return
        _state.value = _state.value.copy(awards = prompt.rubric.criteria.associate { it.id to it.points })
    }

    fun setAnswer(answer: String) {
        _state.value = _state.value.copy(answer = answer)
    }

    fun saveAttempt() {
        val s = _state.value
        val prompt = s.selected ?: return
        if (s.answer.trim().isEmpty()) {
            _state.value = s.copy(notice = Frq.NEED_ANSWER)
            return
        }
        if (prompt.rubric.maxPoints <= 0) {
            _state.value = s.copy(notice = Frq.NEED_RUBRIC)
            return
        }
        val scored = Frq.score(prompt.rubric, s.awards)
        val today = s.today
        val updated = Frq.applyAttempt(prompt, scored, today)
        val row = FrqAttemptEntity(
            id = "frq-attempt-${System.currentTimeMillis().toString(36)}",
            promptId = prompt.id,
            takenOn = today,
            earned = scored.earned,
            maxPoints = scored.max,
            percent = scored.percent,
            rating = scored.rating,
            gradedBy = "self",
            missedJson = FrqStore.encodeStrings(scored.missed),
            scoresJson = FrqStore.encodeScores(scored.criteria),
            answer = s.answer.trim(),
            createdAt = System.currentTimeMillis()
        )
        viewModelScope.launch {
            store.saveAttempt(row)
            store.savePrompt(updated)
            _state.value = _state.value.copy(
                answer = "",
                awards = updated.rubric.criteria.associate { it.id to 0.0 },
                notice = "Saved. Next review ${updated.nextReview} (${updated.intervalDays} day${if (updated.intervalDays == 1) "" else "s"})."
            )
        }
    }

    fun clearNotice() {
        _state.value = _state.value.copy(notice = "", warning = "")
    }
}
