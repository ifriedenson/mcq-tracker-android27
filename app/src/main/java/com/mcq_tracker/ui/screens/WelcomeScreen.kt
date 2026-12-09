package com.mcq_tracker.ui.screens

import androidx.compose.ui.res.stringResource
import com.mcq_tracker.R

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.mcq_tracker.domain.Welcome
import com.mcq_tracker.ui.WelcomeUi
import com.mcq_tracker.ui.components.SectionCard
import com.mcq_tracker.ui.tokens.McqSpacing

/**
 * `src/welcome-modal.js` quick start: the explanation, the example question and
 * the three setup steps, sized for a phone with 48 dp targets. Skippable from
 * every page; skipping marks the guide seen.
 */
@Composable
fun WelcomeScreen(
    state: WelcomeUi,
    onTryExample: () -> Unit,
    onMarkAnswer: () -> Unit,
    onMarkReview: () -> Unit,
    onOpenPractice: () -> Unit,
    onOpenToday: () -> Unit,
    onFinish: () -> Unit
) {
    BackHandler { onFinish() }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier.fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(McqSpacing.s16),
            verticalArrangement = Arrangement.spacedBy(McqSpacing.s12)
        ) {
            Text("START HERE", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            Text(stringResource(R.string.welcome_title), style = MaterialTheme.typography.displayLarge)

            when (state.step) {
                0 -> QuickStart(state, onTryExample)
                1 -> AnswerStep(state, onOpenPractice, onMarkAnswer)
                else -> ReviewStep(onOpenToday, onMarkReview)
            }

            Spacer(Modifier.heightIn(min = McqSpacing.s8))
            TextButton(
                onClick = onFinish,
                modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
            ) { Text("Skip for now") }
        }
    }
}

@Composable
private fun QuickStart(state: WelcomeUi, onTryExample: () -> Unit) {
    Text(Welcome.LEAD, style = MaterialTheme.typography.bodyMedium)
    Column(verticalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
        Welcome.SETUP_STEPS.forEachIndexed { index, step ->
            Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s12)) {
                Text("${index + 1}", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                Column {
                    Text(step.title, style = MaterialTheme.typography.titleMedium)
                    Text(step.body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.outline)
                }
            }
        }
    }

    SectionCard("Example question") {
        Text(Welcome.EXAMPLE.question, style = MaterialTheme.typography.bodyMedium)
        Welcome.EXAMPLE.choices.forEachIndexed { index, choice ->
            Text(
                "${"ABCD"[index]}. $choice",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline
            )
        }
        Button(
            onClick = onTryExample,
            enabled = !state.busy,
            modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
        ) { Text(if (state.busy) "Adding…" else "Try the example question") }
        Text(
            "Adds one ordinary question and opens it in practice. You can edit or delete it like any other question.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline
        )
    }
}

@Composable
private fun AnswerStep(state: WelcomeUi, onOpenPractice: () -> Unit, onMarkAnswer: () -> Unit) {
    Text("Answer and check", style = MaterialTheme.typography.headlineSmall)
    Text(
        "Choose an answer, submit, and read the explanation. The result is saved to that question.",
        style = MaterialTheme.typography.bodyMedium
    )
    if (state.exampleId != null) {
        Button(
            onClick = {
                onMarkAnswer()
                onOpenPractice()
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
        ) { Text("Open practice") }
    }
    OutlinedButton(
        onClick = onMarkAnswer,
        modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
    ) { Text("Next: the review") }
}

@Composable
private fun ReviewStep(onOpenToday: () -> Unit, onMarkReview: () -> Unit) {
    Text("Let the review come back", style = MaterialTheme.typography.headlineSmall)
    Text(
        "MCQ Tracker schedules the next review. Today shows what is due.",
        style = MaterialTheme.typography.bodyMedium
    )
    SectionCard("Come back tomorrow") {
        Text(Welcome.TOMORROW, style = MaterialTheme.typography.bodyMedium)
    }
    Button(
        onClick = {
            onMarkReview()
            onOpenToday()
        },
        modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
    ) { Text("Open Today") }
    OutlinedButton(
        onClick = onMarkReview,
        modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
    ) { Text("Done") }
}
