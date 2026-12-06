package com.mcq_tracker.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mcq_tracker.data.FilterPresetEntity
import com.mcq_tracker.data.FilterStore
import com.mcq_tracker.data.McqRepository
import com.mcq_tracker.domain.FilterSet
import com.mcq_tracker.domain.Filters
import com.mcq_tracker.domain.SessionMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

data class FilterUi(
    val sets: List<FilterSet> = listOf(FilterSet()),
    val mode: SessionMode = SessionMode.SMART,
    val presets: List<FilterPresetEntity> = emptyList(),
    val activePreset: String = "",
    val modified: Boolean = false,
    val notice: String? = null
)

/**
 * The practice picker's working state and presets (`practice-view.js:777-930`,
 * `plugin.js:12930-12980`). A preset stores the OR'd sets and the pick mode;
 * changing anything marks it unsaved until Update.
 */
class FilterViewModel(
    private val repo: McqRepository,
    private val store: FilterStore
) : ViewModel() {
    private val _state = MutableStateFlow(
        FilterUi(
            sets = store.sets(),
            mode = store.mode(),
            activePreset = store.activePreset()
        )
    )
    val state: StateFlow<FilterUi> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            repo.observePresets().collect { presets ->
                val current = _state.value
                _state.value = current.copy(
                    presets = presets,
                    modified = isModified(current, presets)
                )
            }
        }
    }

    fun toggle(setIndex: Int, field: String, value: String) = update { ui ->
        ui.copy(
            sets = ui.sets.mapIndexed { index, set ->
                if (index == setIndex) set.toggle(field, value) else set
            },
            notice = null
        )
    }

    fun clearField(setIndex: Int, field: String) = update { ui ->
        ui.copy(
            sets = ui.sets.mapIndexed { index, set ->
                if (index == setIndex) set.clear(field) else set
            },
            notice = null
        )
    }

    fun addSet() = update { it.copy(sets = it.sets + FilterSet(), notice = null) }

    fun removeSet(index: Int) = update { ui ->
        if (ui.sets.size <= 1) ui else ui.copy(
            sets = ui.sets.filterIndexed { at, _ -> at != index },
            notice = null
        )
    }

    fun setMode(mode: SessionMode) = update { it.copy(mode = mode, notice = null) }

    fun applyPreset(id: String) {
        if (id.isBlank()) {
            update { it.copy(activePreset = "", notice = null) }
            return
        }
        val preset = _state.value.presets.find { it.id == id } ?: return
        update {
            it.copy(
                sets = Filters.decodeSets(preset.sets),
                mode = modeOf(preset),
                activePreset = preset.id,
                notice = null
            )
        }
    }

    fun savePreset(name: String) {
        val clean = name.trim()
        if (clean.isEmpty()) {
            update { it.copy(notice = "Give the preset a name first.") }
            return
        }
        val current = _state.value
        val now = System.currentTimeMillis()
        val preset = FilterPresetEntity(
            id = "p" + now.toString(36),
            name = clean,
            sets = Filters.encodeSets(current.sets),
            mode = current.mode.name,
            createdAt = now
        )
        update { it.copy(activePreset = preset.id, notice = "Saved \"$clean\".") }
        viewModelScope.launch { repo.upsertPreset(preset) }
    }

    fun updatePreset() {
        val current = _state.value
        val preset = current.presets.find { it.id == current.activePreset } ?: return
        val next = preset.copy(
            sets = Filters.encodeSets(current.sets),
            mode = current.mode.name
        )
        update { it.copy(notice = "Updated \"${preset.name}\".") }
        viewModelScope.launch { repo.upsertPreset(next) }
    }

    fun deletePreset() {
        val current = _state.value
        val preset = current.presets.find { it.id == current.activePreset } ?: return
        update { it.copy(activePreset = "", notice = "Deleted \"${preset.name}\".") }
        viewModelScope.launch { repo.deletePreset(preset.id) }
    }

    private fun update(change: (FilterUi) -> FilterUi) {
        val next = change(_state.value)
        _state.value = next.copy(modified = isModified(next, next.presets))
        store.save(next.sets, next.mode, next.activePreset)
    }

    private fun isModified(ui: FilterUi, presets: List<FilterPresetEntity>): Boolean {
        val preset = presets.find { it.id == ui.activePreset } ?: return false
        return Filters.signature(Filters.decodeSets(preset.sets), modeOf(preset)) !=
            Filters.signature(ui.sets, ui.mode)
    }

    private fun modeOf(preset: FilterPresetEntity): SessionMode =
        runCatching { SessionMode.parseOr(preset.mode) }.getOrDefault(SessionMode.SMART)
}
