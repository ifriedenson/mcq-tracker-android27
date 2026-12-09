package com.mcq_tracker.ui.screens

import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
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
    val context = LocalContext.current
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
            TextButton(onClick = onBack) { Text(stringResource(R.string.pomodoro_back)) }
        }

        SectionCard(phaseTitle(clock.label)) {
            Text(clock.display, style = MaterialTheme.typography.displayLarge)
            val elapsed = (clock.phaseSeconds - clock.remaining).coerceAtLeast(0)
            LinearProgressIndicator(
                progress = { if (clock.phaseSeconds > 0) elapsed.toFloat() / clock.phaseSeconds else 0f },
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                pluralStringResource(
                    R.plurals.pomodoro_status,
                    clock.workSessions,
                    clock.completed,
                    clock.workSessions
                ) + " · " + if (clock.running) stringResource(R.string.pomodoro_running)
                else stringResource(R.string.pomodoro_paused),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
            Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                Button(
                    onClick = onToggle,
                    modifier = Modifier.heightIn(min = McqSpacing.touchMin)
                ) {
                    Text(
                        if (clock.running) stringResource(R.string.pomodoro_pause)
                        else if (clock.remaining < clock.phaseSeconds) stringResource(R.string.pomodoro_resume)
                        else stringResource(R.string.pomodoro_start)
                    )
                }
                OutlinedButton(onClick = onReset, modifier = Modifier.heightIn(min = McqSpacing.touchMin)) {
                    Text(stringResource(R.string.pomodoro_reset))
                }
                OutlinedButton(onClick = onSkip, modifier = Modifier.heightIn(min = McqSpacing.touchMin)) {
                    Text(stringResource(R.string.pomodoro_skip))
                }
            }
            Text(
                stringResource(
                    R.string.pomodoro_plan,
                    state.settings.workMinutes,
                    state.settings.shortBreakMinutes,
                    state.settings.longBreakMinutes,
                    state.settings.longBreakEvery
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
            TextButton(onClick = { adjusting = !adjusting }, modifier = Modifier.heightIn(min = McqSpacing.touchMin)) {
                Text(
                    if (adjusting) stringResource(R.string.pomodoro_close)
                    else stringResource(R.string.pomodoro_adjust)
                )
            }
        }

        if (adjusting) {
            SectionCard(stringResource(R.string.pomodoro_adjust)) {
                Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                    DurationField(
                        stringResource(R.string.pomodoro_focus),
                        work,
                        { work = it },
                        Modifier.weight(1f)
                    )
                    DurationField(
                        stringResource(R.string.pomodoro_short),
                        short,
                        { short = it },
                        Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                    DurationField(
                        stringResource(R.string.pomodoro_long),
                        long,
                        { long = it },
                        Modifier.weight(1f)
                    )
                    DurationField(
                        stringResource(R.string.pomodoro_every),
                        every,
                        { every = it },
                        Modifier.weight(1f)
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.pomodoro_auto_breaks), style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.weight(1f))
                    Switch(checked = autoBreaks, onCheckedChange = { autoBreaks = it })
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.pomodoro_auto_focus), style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.weight(1f))
                    Switch(checked = autoWork, onCheckedChange = { autoWork = it })
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.pomodoro_chime), style = MaterialTheme.typography.bodyMedium)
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
                            error = context.getString(R.string.pomodoro_error_duration)
                        } else if (e == null || e !in 2..12) {
                            error = context.getString(R.string.pomodoro_error_every)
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
                ) { Text(stringResource(R.string.pomodoro_save)) }
            }
        }

        SectionCard(stringResource(R.string.pomodoro_about)) {
            Text(
                stringResource(R.string.pomodoro_about_body),
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                stringResource(R.string.pomodoro_about_clock),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
        }
    }
}

@Composable
private fun phaseTitle(label: String): String = when (label) {
    "Short break" -> stringResource(R.string.pomodoro_short_break)
    "Long break" -> stringResource(R.string.pomodoro_long_break)
    else -> stringResource(R.string.pomodoro_focus)
}

@Composable
private fun DurationField(label: String, value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(stringResource(R.string.pomodoro_minutes, label)) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = modifier.heightIn(min = McqSpacing.touchMin)
    )
}
