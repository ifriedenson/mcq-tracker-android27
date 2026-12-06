package com.mcq_tracker.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mcq_tracker.data.McqRepository
import com.mcq_tracker.data.PomodoroStore
import com.mcq_tracker.domain.Pomodoro
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class PomodoroUi(
    val state: Pomodoro.State = Pomodoro.State(),
    val settings: Pomodoro.Settings = Pomodoro.Settings(),
    val snapshot: Pomodoro.Snapshot = Pomodoro.snapshot(Pomodoro.Settings(), Pomodoro.State(), 0L),
    val loading: Boolean = true,
    /** Increments once per finished phase, so the screen can chime without guessing from counters. */
    val chimes: Int = 0
)

/**
 * The clock keeps its base time in Room. The one-second loop only recomputes the
 * display while the process is alive; after a suspend or kill the next tick uses
 * the wall clock from the saved start, so no minutes are invented.
 */
class PomodoroViewModel(
    private val repo: McqRepository,
    private val store: PomodoroStore
) : ViewModel() {
    private val _state = MutableStateFlow(PomodoroUi(settings = store.settings.value))
    val state: StateFlow<PomodoroUi> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val settings = store.settings.value
            val saved = repo.pomodoroState()
            val clock = if (saved == null) Pomodoro.State(remainingSec = Pomodoro.phaseSeconds(settings, "work"))
            else Pomodoro.normalizeSettingsState(settings, saved)
            _state.value = PomodoroUi(
                state = clock,
                settings = settings,
                snapshot = Pomodoro.snapshot(settings, clock, System.currentTimeMillis()),
                loading = false
            )
        }
        viewModelScope.launch {
            store.settings.collect { settings ->
                _state.value = _state.value.copy(
                    settings = settings,
                    snapshot = Pomodoro.snapshot(settings, _state.value.state, System.currentTimeMillis())
                )
            }
        }
        viewModelScope.launch {
            while (isActive) {
                delay(1000)
                val current = _state.value
                if (current.loading) continue
                val now = System.currentTimeMillis()
                if (!current.state.running) {
                    _state.value = current.copy(
                        snapshot = Pomodoro.snapshot(current.settings, current.state, now)
                    )
                    continue
                }
                val tick = Pomodoro.tick(current.settings, current.state, now)
                if (tick.state != current.state) {
                    _state.value = current.copy(
                        state = tick.state,
                        snapshot = Pomodoro.snapshot(current.settings, tick.state, now),
                        chimes = current.chimes + if (tick.completedPhase != null) 1 else 0
                    )
                    if (tick.completedPhase != null) repo.savePomodoro(tick.state)
                }
            }
        }
    }

    fun toggle() {
        val current = _state.value
        val now = System.currentTimeMillis()
        val next = if (current.state.running) Pomodoro.pause(current.state, now) else Pomodoro.start(current.state, now)
        persist(current.settings, next, now)
    }

    fun reset() {
        val current = _state.value
        persist(current.settings, Pomodoro.reset(current.settings), System.currentTimeMillis())
    }

    fun skip() {
        val current = _state.value
        persist(current.settings, Pomodoro.skip(current.settings, current.state, System.currentTimeMillis()).state, System.currentTimeMillis())
    }

    fun saveSettings(settings: Pomodoro.Settings) {
        store.save(settings)
        val current = _state.value
        val normalised = Pomodoro.normalizeSettingsState(settings, current.state)
        persist(settings, normalised, System.currentTimeMillis())
    }

    private fun persist(settings: Pomodoro.Settings, state: Pomodoro.State, now: Long) {
        _state.value = _state.value.copy(
            state = state,
            settings = settings,
            snapshot = Pomodoro.snapshot(settings, state, now),
            loading = false
        )
        viewModelScope.launch { repo.savePomodoro(state) }
    }
}
