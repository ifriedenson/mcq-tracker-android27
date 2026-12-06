package com.mcq_tracker.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mcq_tracker.data.McqRepository
import com.mcq_tracker.data.ReviewStore
import com.mcq_tracker.data.SettingsStore
import com.mcq_tracker.domain.NoteReview
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

data class ReviewUi(
    val board: NoteReview.Board,
    val settings: NoteReview.Settings,
    val loading: Boolean = true
)

/** Drives the review sidebar: whole notes, their order and their row actions. */
class ReviewViewModel(
    private val repo: McqRepository,
    private val reviewStore: ReviewStore,
    private val settingsStore: SettingsStore
) : ViewModel() {
    private fun today(): String = LocalDate.now().toString()

    private val _state = MutableStateFlow(
        ReviewUi(board = NoteReview.build(emptyList(), reviewStore.settings.value, today()), settings = reviewStore.settings.value)
    )
    val state: StateFlow<ReviewUi> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            combine(repo.observeNoteReviews(), reviewStore.settings) { notes, settings ->
                val board = NoteReview.build(notes, settings, today())
                ReviewUi(board = board, settings = settings, loading = false)
            }.collect { _state.value = it }
        }
    }

    fun setSort(sort: String) = reviewStore.save(reviewStore.settings.value.copy(sort = sort))

    fun setFilter(filter: String) = reviewStore.save(reviewStore.settings.value.copy(filter = filter))

    fun setUpcomingDays(days: Int) =
        reviewStore.save(reviewStore.settings.value.copy(upcomingDays = days.coerceIn(1, 90)))

    fun setEstimates(show: Boolean) =
        reviewStore.save(reviewStore.settings.value.copy(showEstimates = show))

    fun setOverride(hours: Int, minutes: Int, mode: String) = reviewStore.save(
        reviewStore.settings.value.copy(
            overrideHours = hours.coerceIn(0, 24),
            overrideMinutes = minutes.coerceIn(0, 59),
            overrideMode = if (mode == "replace") "replace" else "add"
        )
    )

    fun grade(path: String, grade: String) {
        viewModelScope.launch {
            val note = repo.noteReviewByPath(path) ?: return@launch
            val intervals = settingsStore.settings.value.intervals
            repo.saveNoteReview(NoteReview.grade(note, grade, 0, today(), intervals))
        }
    }

    fun postpone(path: String) {
        viewModelScope.launch {
            val note = repo.noteReviewByPath(path) ?: return@launch
            repo.saveNoteReview(NoteReview.postpone(note, today()))
        }
    }

    fun remove(path: String) {
        viewModelScope.launch {
            val note = repo.noteReviewByPath(path) ?: return@launch
            repo.saveNoteReview(NoteReview.remove(note))
        }
    }
}
