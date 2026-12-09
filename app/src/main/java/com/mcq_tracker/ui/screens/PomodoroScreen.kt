package com.mcq_tracker.ui.screens

import androidx.compose.ui.res.stringResource
import com.mcq_tracker.R

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import android.media.AudioManager
import android.media.ToneGenerator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.mcq_tracker.domain.Pomodoro
import com.mcq_tracker.ui.PomodoroUi
import com.mcq_tracker.ui.components.SectionCard
import com.mcq_tracker.ui.tokens.McqSpacing

/** `src/pomodoro-view.js`: phase, clock, Start/Pause, Reset, Skip and Adjust. */
@Composable
fun PomodoroScreen(
    state: PomodoroUi,
    onToggle: () -> Unit,
    onReset: () -> Unit,
    onSkip: () -> Unit,
    onSaveSettings: (Pomodoro.Settings) -> Unit,
    onBack: () -> Unit
) {
    val clock = state.snapshot
    var adjusting by remember { mutableStateOf(false) }
    var work by remember(state.settings.workMinutes) { mutableStateOf(state.settings.workMinutes.toString()) }
    var short by remember(state.settings.shortBreakMinutes) { mutableStateOf(state.settings.shortBreakMinutes.toString()) }
    var long by remember(state.settings.longBreakMinutes) { mutableStateOf(state.settings.longBreakMinutes.toString()) }
    var every by remember(state.settings.longBreakEvery) { mutableStateOf(state.settings.longBreakEvery.toString()) }
    var autoBreaks by remember(state.settings.autoStartBreaks) { mutableStateOf(state.settings.autoStartBreaks) }
    var autoWork by remember(state.settings.autoStartWork) { mutableStateOf(state.settings.autoStartWork) }
    var sound by remember(state.settings.soundEnabled) { mutableStateOf(state.settings.soundEnabled) }
    var error by remember { mutableStateOf("") }

    LaunchedEffect(state.chimes) {
        if (state.chimes > 0 && state.settings.soundEnabled) {
            val tone = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 80)
            tone.startTone(ToneGenerator.TONE_PROP_BEEP, 200)
            kotlinx.coroutines.delay(350)
            tone.release()
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(McqSpacing.s16),
        verticalArrangement = Arrangement.spacedBy(McqSpacing.s12)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.pomodoro_title), style = MaterialTheme.typography.displayLarge, modifier = Modifier.weight(1f))
            TextButton(onClick = onBack) { Text("Back") }
        }

        SectionCard(clock.label) {
            Text(clock.display, style = MaterialTheme.typography.displayLarge)
            val elapsed = (clock.phaseSeconds - clock.remaining).coerceAtLeast(0)
            LinearProgressIndicator(
                progress = { if (clock.phaseSeconds > 0) elapsed.toFloat() / clock.phaseSeconds else 0f },
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                "${clock.completed} completed · ${clock.workSessions} work session${if (clock.workSessions == 1) "" else "s"} · ${if (clock.running) "running" else "paused"}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
            Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                Button(
                    onClick = onToggle,
                    modifier = Modifier.heightIn(min = McqSpacing.touchMin)
                ) {
                    Text(if (clock.running) "Pause" else if (clock.remaining < clock.phaseSeconds) "Resume" else "Start")
                }
                OutlinedButton(onClick = onReset, modifier = Modifier.heightIn(min = McqSpacing.touchMin)) {
                    Text("Reset")
                }
                OutlinedButton(onClick = onSkip, modifier = Modifier.heightIn(min = McqSpacing.touchMin)) {
                    Text("Skip phase")
                }
            }
            Text(
                "Focus ${state.settings.workMinutes} min · short ${state.settings.shortBreakMinutes} min · long ${state.settings.longBreakMinutes} min every ${state.settings.longBreakEvery} sessions",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
            TextButton(onClick = { adjusting = !adjusting }, modifier = Modifier.heightIn(min = McqSpacing.touchMin)) {
                Text(if (adjusting) "Close" else "Adjust")
            }
        }

        if (adjusting) {
            SectionCard("Adjust") {
                Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                    DurationField("Focus", work, { work = it }, Modifier.weight(1f))
                    DurationField("Short", short, { short = it }, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                    DurationField("Long", long, { long = it }, Modifier.weight(1f))
                    DurationField("Every", every, { every = it }, Modifier.weight(1f))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Auto-start breaks", style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.weight(1f))
                    Switch(checked = autoBreaks, onCheckedChange = { autoBreaks = it })
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Auto-start focus", style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.weight(1f))
                    Switch(checked = autoWork, onCheckedChange = { autoWork = it })
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Chime when a phase ends", style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.weight(1f))
                    Switch(checked = sound, onCheckedChange = { sound = it })
                }
                if (error.isNotBlank()) {
                    Text(error, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                }
                Button(
                    onClick = {
                        val w = work.toIntOrNull()
                        val s = short.toIntOrNull()
                        val l = long.toIntOrNull()
                        val e = every.toIntOrNull()
                        if (w == null || w !in 1..180 || s == null || s !in 1..180 || l == null || l !in 1..180) {
                            error = "Focus, short and long must be whole minutes from 1 to 180."
                        } else if (e == null || e !in 2..12) {
                            error = "Long break every must be a whole number from 2 to 12."
                        } else {
                            error = ""
                            onSaveSettings(
                                Pomodoro.settings(
                                    enabled = true,
                                    workMinutes = w,
                                    shortBreakMinutes = s,
                                    longBreakMinutes = l,
                                    longBreakEvery = e,
                                    autoStartBreaks = autoBreaks,
                                    autoStartWork = autoWork,
                                    soundEnabled = sound
                                )
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
                ) { Text("Save") }
            }
        }

        SectionCard("About this timer") {
            Text(
                "The plugin's Pomodoro is independent of notes: it does not attach to a question, and completing a phase records no attempt, time spent or streak. Its session history is not part of this view; study sessions belong to the separate focus log, which the app has not ported.",
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                "The saved clock keeps its start time, so reopening the app continues from the real clock. A phase that ran out while the app was closed advances one phase, exactly like the plugin; minutes are never invented.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
        }
    }
}

@Composable
private fun DurationField(label: String, value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text("$label (min)") },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = modifier.heightIn(min = McqSpacing.touchMin)
    )
}
