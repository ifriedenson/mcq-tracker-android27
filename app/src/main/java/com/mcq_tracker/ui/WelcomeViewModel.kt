package com.mcq_tracker.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mcq_tracker.data.McqRepository
import com.mcq_tracker.domain.Welcome
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

data class WelcomeUi(
    val state: Welcome.State = Welcome.State(),
    val hasQuestions: Boolean = false,
    val loading: Boolean = true,
    val step: Int = 0,
    val exampleId: String? = null,
    val busy: Boolean = false
) {
    val show: Boolean get() = Welcome.shouldShow(state, hasQuestions, loading)
}

/** The first-run guide: seen state, the example row and the three setup steps. */
class WelcomeViewModel(private val repo: McqRepository) : ViewModel() {
    private val _state = MutableStateFlow(WelcomeUi())
    val state: StateFlow<WelcomeUi> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            combine(repo.observeQuestions(), repo.observeWelcome()) { questions, welcome ->
                questions.isNotEmpty() to welcome
            }.collect { (hasQuestions, welcome) ->
                _state.value = _state.value.copy(
                    state = welcome,
                    hasQuestions = hasQuestions,
                    loading = false
                )
            }
        }
    }

    fun tryExample() {
        if (_state.value.busy) return
        viewModelScope.launch {
            _state.value = _state.value.copy(busy = true)
            val question = repo.ensureWelcomeExample()
            val next = Welcome.markStep(_state.value.state, "example")
            repo.saveWelcome(next)
            _state.value = _state.value.copy(
                state = next,
                step = 1,
                exampleId = question.id,
                busy = false
            )
        }
    }

    fun markAnswer() {
        viewModelScope.launch {
            val next = Welcome.markStep(_state.value.state, "answer")
            repo.saveWelcome(next)
            _state.value = _state.value.copy(state = next, step = 2)
        }
    }

    fun markReview() {
        viewModelScope.launch {
            val next = Welcome.markStep(_state.value.state, "review")
            repo.saveWelcome(next)
            _state.value = _state.value.copy(state = next)
        }
    }

    /** Closing, skipping or finishing marks the guide seen; it never shows again. */
    fun finish() {
        viewModelScope.launch {
            repo.saveWelcome(Welcome.markSeen(_state.value.state))
        }
    }
}
