package com.mcq_tracker.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mcq_tracker.data.ExamStore
import com.mcq_tracker.data.FilterStore
import com.mcq_tracker.data.McqRepository
import com.mcq_tracker.data.SettingsStore
import com.mcq_tracker.data.TestBlueprintEntity
import com.mcq_tracker.domain.Exam
import com.mcq_tracker.domain.ExamItem
import com.mcq_tracker.domain.ExamSection
import com.mcq_tracker.domain.ExamReview
import com.mcq_tracker.domain.ExamSetup
import com.mcq_tracker.domain.ExamSummary
import com.mcq_tracker.domain.Filters
import com.mcq_tracker.domain.GradedAnswer
import com.mcq_tracker.domain.Matching
import com.mcq_tracker.domain.NumericGrading
import com.mcq_tracker.domain.PackedExam
import com.mcq_tracker.domain.PackedItem
import com.mcq_tracker.domain.QuestionMode
import com.mcq_tracker.domain.QuestionQueue
import com.mcq_tracker.domain.SectionSpec
import com.mcq_tracker.domain.SessionMode
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime

enum class ExamPhase { SETUP, LOADING, RUNNING, SAVING, FINISHED }

data class ExamUi(
    val phase: ExamPhase = ExamPhase.SETUP,
    val setup: ExamSetup = ExamSetup(),
    val items: List<ExamItem> = emptyList(),
    val sections: List<ExamSection> = emptyList(),
    val sectionIdx: Int = 0,
    val idx: Int = 0,
    val startedAt: Long = 0L,
    val deadline: Long = 0L,
    val allowedSeconds: Int = 0,
    val now: Long = 0L,
    val blueprints: List<TestBlueprintEntity> = emptyList(),
    val confirmFinish: Boolean = false,
    val notice: String? = null,
    val outcome: ExamSummary? = null,
    val recorded: Int = 0,
    /** `cbt-exam.js`: the computer-based layout over the same items and clock. */
    val cbt: Boolean = false
)

/**
 * A timed test as `exam-view.js` runs it: sections with absolute end times,
 * one question at a time with a navigation grid for the current section,
 * marking for review, answer/confidence changes, manual early section advance
 * that carries the remaining time forward, and expiry at the overall deadline.
 * Only answered items are recorded; blank ones count wrong and are not logged.
 */
class ExamViewModel(
    private val repo: McqRepository,
    private val settingsStore: SettingsStore,
    private val filterStore: FilterStore,
    private val examStore: ExamStore
) : ViewModel() {
    private val _state = MutableStateFlow(ExamUi(setup = examStore.setup()))
    val state: StateFlow<ExamUi> = _state.asStateFlow()

    private var ticker: Job? = null
    private var shownAt: Long = 0L

    init {
        viewModelScope.launch {
            repo.observeBlueprints().collect { list ->
                _state.value = _state.value.copy(blueprints = list)
            }
        }
        restore()
    }

    fun start(setup: ExamSetup) {
        if (_state.value.phase == ExamPhase.RUNNING || _state.value.phase == ExamPhase.SAVING) return
        examStore.saveSetup(setup)
        _state.value = _state.value.copy(phase = ExamPhase.LOADING, setup = setup, notice = null, outcome = null)
        viewModelScope.launch {
            val settings = settingsStore.settings.value
            val today = LocalDate.now().toString()
            val all = repo.all()
            val filtered = all.filter {
                QuestionQueue.isStudyable(it, today) && Filters.matchesAny(it, filterStore.sets())
            }
            val ranged = Exam.sliceRange(filtered, setup.from, setup.to)
                .filter { it.questionType != QuestionMode.SELF }
            val wanted = Exam.totalCount(setup.sections).coerceIn(1, 200)
            val queue = QuestionQueue.build(ranged, setup.mode, today, wanted, null, 0)
            if (queue.isEmpty()) {
                _state.value = _state.value.copy(
                    phase = ExamPhase.SETUP,
                    notice = "No questions with an answer key matched this range. Check the setup or import more notes."
                )
                return@launch
            }
            val started = System.currentTimeMillis()
            // A CBT session has no section lock: one section covers the whole test,
            // so the clock runs to the summed minutes and nothing jumps the index.
            val specs = if (setup.cbt) {
                listOf(SectionSpec("CBT", queue.size, Exam.totalMinutes(setup.sections)))
            } else {
                setup.sections
            }
            val sections = Exam.buildSections(queue.size, specs, started)
            val items = queue.mapIndexed { index, question ->
                ExamItem(question, Exam.sectionAt(sections, index))
            }
            shownAt = started
            _state.value = ExamUi(
                phase = ExamPhase.RUNNING,
                setup = setup,
                items = items,
                sections = sections,
                sectionIdx = 0,
                idx = sections.first().start,
                startedAt = started,
                deadline = sections.last().endAt,
                allowedSeconds = ((sections.last().endAt - started) / 1000).toInt().coerceAtLeast(1),
                now = started,
                blueprints = _state.value.blueprints,
                notice = null,
                cbt = setup.cbt
            )
            persist()
            startTicker()
        }
    }

    fun saveBlueprint(name: String, setup: ExamSetup) {
        val clean = name.trim()
        if (clean.isEmpty()) {
            _state.value = _state.value.copy(notice = "Give the blueprint a name first.")
            return
        }
        val now = System.currentTimeMillis()
        viewModelScope.launch {
            repo.upsertBlueprint(
                TestBlueprintEntity(
                    name = clean,
                    sections = Exam.encodeSections(setup.sections),
                    fromQ = setup.from,
                    toQ = setup.to,
                    mode = setup.mode.name,
                    passScore = setup.passScore,
                    createdAt = now
                )
            )
            _state.value = _state.value.copy(notice = "Saved blueprint \"$clean\".")
        }
    }

    fun go(index: Int) {
        val current = _state.value
        val section = current.sections.getOrNull(current.sectionIdx) ?: return
        if (current.phase != ExamPhase.RUNNING) return
        if (index !in section.start until section.end || index == current.idx) return
        val now = System.currentTimeMillis()
        leave(now)
        _state.value = _state.value.copy(idx = index, now = now)
        persist()
    }

    fun select(value: String) {
        updateCurrent { it.copy(sel = value) }
        persist()
    }

    fun setConfidence(value: Int) {
        updateCurrent { it.copy(confidence = if (it.confidence == value) 0 else value) }
        persist()
    }

    fun toggleFlag() {
        updateCurrent { it.copy(flagged = !it.flagged) }
        persist()
    }

    /** The Next button at a section's last question; remaining time carries forward. */
    fun nextSection() {
        leave(System.currentTimeMillis())
        advanceSection(true)
    }

    fun requestFinish() {
        val current = _state.value
        if (current.phase != ExamPhase.RUNNING) return
        val blank = current.items.count { !Exam.itemAnswered(it.question, it.sel) }
        if (blank > 0) {
            _state.value = current.copy(confirmFinish = true)
        } else {
            finish(false)
        }
    }

    fun confirmFinish() {
        _state.value = _state.value.copy(confirmFinish = false)
        finish(false)
    }

    fun cancelFinish() {
        _state.value = _state.value.copy(confirmFinish = false)
    }

    /** Miss-reason chip on a reviewed item; the same tag tapped again clears it. */
    fun tagMiss(questionId: String, type: String) {
        val item = _state.value.items.find { it.question.id == questionId } ?: return
        viewModelScope.launch {
            val next = if (item.question.lastErrorType == type) "" else type
            val updated = repo.tagMiss(item.question, next)
            _state.value = _state.value.copy(
                items = _state.value.items.map {
                    if (it.question.id == questionId) it.copy(question = updated) else it
                }
            )
        }
    }

    fun newTest() {
        ticker?.cancel()
        examStore.clearPacked()
        _state.value = ExamUi(phase = ExamPhase.SETUP, setup = _state.value.setup, blueprints = _state.value.blueprints)
    }

    private fun updateCurrent(change: (ExamItem) -> ExamItem) {
        val current = _state.value
        if (current.phase != ExamPhase.RUNNING) return
        val item = current.items.getOrNull(current.idx) ?: return
        val items = current.items.toMutableList()
        items[current.idx] = change(item)
        _state.value = current.copy(items = items)
    }

    private fun startTicker() {
        ticker?.cancel()
        ticker = viewModelScope.launch {
            while (isActive) {
                delay(500)
                val current = _state.value
                if (current.phase != ExamPhase.RUNNING) continue
                val now = System.currentTimeMillis()
                _state.value = current.copy(now = now)
                if (now >= current.deadline) {
                    finish(true)
                    return@launch
                }
                val section = current.sections.getOrNull(current.sectionIdx) ?: continue
                if (now >= section.endAt) advanceSection(false)
            }
        }
    }

    /** `advanceSection`: manual advance shifts the remaining time onto later sections. */
    private fun advanceSection(manual: Boolean) {
        val current = _state.value
        if (current.phase != ExamPhase.RUNNING || current.sections.isEmpty()) return
        val now = System.currentTimeMillis()
        var sections = current.sections
        var deadline = current.deadline
        if (manual) {
            val section = sections[current.sectionIdx]
            if (now < section.endAt) {
                val remaining = section.endAt - now
                sections = sections.mapIndexed { index, value ->
                    if (index > current.sectionIdx) value.copy(endAt = value.endAt + remaining) else value
                }
                deadline += remaining
            }
        }
        var next = if (manual) current.sectionIdx + 1 else current.sectionIdx
        while (next < sections.size && now >= sections[next].endAt) next++
        if (next >= sections.size) {
            finish(true)
            return
        }
        if (next == current.sectionIdx) return
        _state.value = current.copy(
            sections = sections,
            sectionIdx = next,
            idx = sections[next].start,
            deadline = deadline,
            allowedSeconds = maxOf(1, ((deadline - current.startedAt) / 1000).toInt()),
            now = now
        )
        shownAt = now
        persist()
    }

    private fun leave(now: Long) {
        val current = _state.value
        if (current.phase != ExamPhase.RUNNING) return
        val item = current.items.getOrNull(current.idx) ?: return
        val spent = ((now - shownAt) / 1000.0).coerceAtLeast(0.0)
        if (spent <= 0.0) return
        val items = current.items.toMutableList()
        items[current.idx] = item.copy(seconds = item.seconds + spent)
        _state.value = current.copy(items = items, now = now)
        shownAt = now
    }

    private fun finish(timeUp: Boolean) {
        val current = _state.value
        if (current.phase != ExamPhase.RUNNING) return
        ticker?.cancel()
        val now = System.currentTimeMillis()
        leave(now)
        val snapshot = _state.value
        _state.value = snapshot.copy(phase = ExamPhase.SAVING, now = now, confirmFinish = false)
        viewModelScope.launch {
            val settings = settingsStore.settings.value
            val stamp = LocalDateTime.now()
            var recorded = 0
            for (item in snapshot.items) {
                if (!Exam.itemAnswered(item.question, item.sel)) continue
                val graded = ExamReview.grade(item.question, item.sel) ?: continue
                val wrote = runCatching {
                    repo.submit(
                        question = item.question,
                        correct = graded.correct,
                        confidence = item.confidence,
                        seconds = Math.round(item.seconds).toInt(),
                        chosen = item.sel,
                        now = stamp,
                        intervals = settings.ladder
                    )
                }.isSuccess
                if (wrote) recorded++
            }
            val used = minOf(snapshot.allowedSeconds, ((now - snapshot.startedAt) / 1000).toInt().coerceAtLeast(0))
            examStore.clearPacked()
            _state.value = snapshot.copy(
                phase = ExamPhase.FINISHED,
                now = now,
                confirmFinish = false,
                outcome = ExamReview.summarize(
                    items = snapshot.items,
                    sections = snapshot.sections,
                    usedSeconds = used,
                    allowedSeconds = snapshot.allowedSeconds,
                    timeUp = timeUp,
                    passScore = snapshot.setup.passScore
                ),
                recorded = recorded
            )
        }
    }

    private fun persist() {
        val current = _state.value
        if (current.phase != ExamPhase.RUNNING || current.items.isEmpty()) return
        examStore.savePacked(
            Exam.pack(
                PackedExam(
                    specs = current.sections.map { com.mcq_tracker.domain.SectionSpec(it.name, it.count, it.minutes) },
                    ends = current.sections.map { it.endAt },
                    idx = current.idx,
                    sectionIdx = current.sectionIdx,
                    startedAt = current.startedAt,
                    deadline = current.deadline,
                    allowedSeconds = current.allowedSeconds,
                    mode = current.setup.mode,
                    from = current.setup.from,
                    to = current.setup.to,
                    passScore = current.setup.passScore,
                    items = current.items.map {
                        PackedItem(it.question.id, it.sel, it.confidence, it.flagged, it.seconds)
                    }
                )
            )
        )
    }

    private fun restore() {
        val packed = Exam.unpack(examStore.loadPacked()) ?: return
        viewModelScope.launch {
            val all = repo.all().associateBy { it.id }
            val items = packed.items.mapNotNull { row ->
                all[row.id]?.let { question ->
                    ExamItem(question, 0, row.sel, row.confidence, row.flagged, row.seconds)
                }
            }
            if (items.isEmpty()) {
                examStore.clearPacked()
                return@launch
            }
            val sections = Exam.buildSections(items.size, packed.specs, packed.startedAt)
                .mapIndexed { index, section ->
                    section.copy(endAt = packed.ends.getOrElse(index) { section.endAt })
                }
            if (sections.isEmpty()) {
                examStore.clearPacked()
                return@launch
            }
            val assigned = items.mapIndexed { index, item ->
                item.copy(section = Exam.sectionAt(sections, index))
            }
            val sectionIdx = packed.sectionIdx.coerceIn(sections.indices)
            var idx = packed.idx.coerceIn(assigned.indices)
            if (idx !in sections[sectionIdx].start until sections[sectionIdx].end) {
                idx = sections[sectionIdx].start
            }
            val now = System.currentTimeMillis()
            shownAt = now
            _state.value = ExamUi(
                phase = ExamPhase.RUNNING,
                setup = ExamSetup(
                    packed.specs,
                    packed.from,
                    packed.to,
                    packed.mode,
                    packed.passScore,
                    cbt = _state.value.setup.cbt
                ),
                items = assigned,
                sections = sections,
                sectionIdx = sectionIdx,
                idx = idx,
                startedAt = packed.startedAt,
                deadline = packed.deadline,
                allowedSeconds = packed.allowedSeconds,
                now = now,
                blueprints = _state.value.blueprints,
                notice = "Picked your timed test back up.",
                cbt = _state.value.setup.cbt
            )
            if (now >= packed.deadline) {
                finish(true)
                return@launch
            }
            if (now >= sections[sectionIdx].endAt) {
                advanceSection(false)
                return@launch
            }
            startTicker()
        }
    }

    override fun onCleared() {
        ticker?.cancel()
        super.onCleared()
    }
}
