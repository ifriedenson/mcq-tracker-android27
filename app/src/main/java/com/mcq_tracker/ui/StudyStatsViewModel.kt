package com.mcq_tracker.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mcq_tracker.data.FlashcardsStore
import com.mcq_tracker.data.McqRepository
import com.mcq_tracker.domain.StudyStats
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

data class StudyStatsUi(
    val loading: Boolean = true,
    val today: String = LocalDate.now().toString(),
    val report: StudyStats.Report = StudyStats.build(emptyList(), emptyList(), LocalDate.now().toString())
)

class StudyStatsViewModel(
    private val repository: McqRepository,
    private val flashcards: FlashcardsStore
) : ViewModel() {
    private val _state = MutableStateFlow(StudyStatsUi())
    val state: StateFlow<StudyStatsUi> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            combine(
                repository.observeQuestions(),
                repository.observeNoteReviews(),
                flashcards.observeCards()
            ) { questions, notes, cards -> Triple(questions, notes, cards) }
                .collect { (questions, notes, cards) ->
                    val today = LocalDate.now().toString()
                    _state.value = StudyStatsUi(
                        loading = false,
                        today = today,
                        report = StudyStats.build(questions, notes, today, cards = cards)
                    )
                }
        }
    }
}
