package com.mcq_tracker.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mcq_tracker.data.CalendarStore
import com.mcq_tracker.data.McqRepository
import com.mcq_tracker.domain.ReviewCalendar
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

data class ReviewCalendarUi(
    val forecast: ReviewCalendar.Forecast,
    val settings: ReviewCalendar.Settings,
    val loading: Boolean = true
)

/** The 400-day forecast the calendar grid reads, rebuilt when notes or settings change. */
class ReviewCalendarViewModel(
    repo: McqRepository,
    private val calendarStore: CalendarStore
) : ViewModel() {
    private fun today(): String = LocalDate.now().toString()

    private val _state = MutableStateFlow(
        ReviewCalendarUi(
            forecast = ReviewCalendar.build(emptyList(), calendarStore.settings.value, today(), 400),
            settings = calendarStore.settings.value
        )
    )
    val state: StateFlow<ReviewCalendarUi> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            combine(repo.observeNoteReviews(), calendarStore.settings) { notes, settings ->
                ReviewCalendarUi(
                    forecast = ReviewCalendar.build(notes, settings, today(), 400),
                    settings = settings,
                    loading = false
                )
            }.collect { _state.value = it }
        }
    }

    fun setWeekStart(weekStartsOn: String) =
        calendarStore.save(calendarStore.settings.value.copy(weekStartsOn = if (weekStartsOn == "sunday") "sunday" else "monday"))

    fun setNoteMinutes(minutes: Double) =
        calendarStore.save(calendarStore.settings.value.copy(noteMinutes = minutes.coerceIn(0.25, 60.0)))
}
