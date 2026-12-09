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
            Text(
                stringResource(R.string.welcome_start_here),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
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
            ) { Text(stringResource(R.string.welcome_skip)) }
        }
    }
}

@Composable
private fun QuickStart(state: WelcomeUi, onTryExample: () -> Unit) {
    Text(stringResource(R.string.welcome_lead), style = MaterialTheme.typography.bodyMedium)
    Column(verticalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
        Welcome.SETUP_STEPS.forEachIndexed { index, step ->
            Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s12)) {
                Text("${index + 1}", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                Column {
                    Text(
                        when (step.id) {
                            "example" -> stringResource(R.string.welcome_step_example_title)
                            "answer" -> stringResource(R.string.welcome_step_answer_title)
                            "review" -> stringResource(R.string.welcome_step_review_title)
                            else -> step.title
                        },
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        when (step.id) {
                            "example" -> stringResource(R.string.welcome_step_example_body)
                            "answer" -> stringResource(R.string.welcome_step_answer_body)
                            "review" -> stringResource(R.string.welcome_step_review_body)
                            else -> step.body
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
            }
        }
    }

    SectionCard(stringResource(R.string.welcome_example_card)) {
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
        ) {
            Text(
                if (state.busy) stringResource(R.string.welcome_adding)
                else stringResource(R.string.welcome_try_example)
            )
        }
        Text(
            stringResource(R.string.welcome_example_note),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline
        )
    }
}

@Composable
private fun AnswerStep(state: WelcomeUi, onOpenPractice: () -> Unit, onMarkAnswer: () -> Unit) {
    Text(stringResource(R.string.welcome_answer_title), style = MaterialTheme.typography.headlineSmall)
    Text(
        stringResource(R.string.welcome_answer_body),
        style = MaterialTheme.typography.bodyMedium
    )
    if (state.exampleId != null) {
        Button(
            onClick = {
                onMarkAnswer()
                onOpenPractice()
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
        ) { Text(stringResource(R.string.welcome_open_practice)) }
    }
    OutlinedButton(
        onClick = onMarkAnswer,
        modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
    ) { Text(stringResource(R.string.welcome_next_review)) }
}

@Composable
private fun ReviewStep(onOpenToday: () -> Unit, onMarkReview: () -> Unit) {
    Text(stringResource(R.string.welcome_review_title), style = MaterialTheme.typography.headlineSmall)
    Text(
        stringResource(R.string.welcome_review_body),
        style = MaterialTheme.typography.bodyMedium
    )
    SectionCard(stringResource(R.string.welcome_tomorrow_card)) {
        Text(stringResource(R.string.welcome_tomorrow), style = MaterialTheme.typography.bodyMedium)
    }
    Button(
        onClick = {
            onMarkReview()
            onOpenToday()
        },
        modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
    ) { Text(stringResource(R.string.welcome_open_today)) }
    OutlinedButton(
        onClick = onMarkReview,
        modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
    ) { Text(stringResource(R.string.welcome_done)) }
}
