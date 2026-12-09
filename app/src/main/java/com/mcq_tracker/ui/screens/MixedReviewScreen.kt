package com.mcq_tracker.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mcq_tracker.R
import com.mcq_tracker.domain.Flashcards
import com.mcq_tracker.domain.ImageOcclusion
import com.mcq_tracker.domain.MixedReview
import com.mcq_tracker.domain.TodayDashboard
import com.mcq_tracker.ui.MixedReviewViewModel
import com.mcq_tracker.ui.MixedUi
import com.mcq_tracker.ui.components.CardMarkdownText
import com.mcq_tracker.ui.tokens.McqSpacing

@Composable
private fun typeText(type: TodayDashboard.ItemType): String = when (type) {
    TodayDashboard.ItemType.QUESTION -> stringResource(R.string.mixed_review_type_question)
    TodayDashboard.ItemType.VOCAB -> stringResource(R.string.mixed_review_type_vocabulary)
    TodayDashboard.ItemType.CARD -> stringResource(R.string.mixed_review_type_flashcard)
}

@Composable
private fun gradeText(key: String): String = when (key) {
    "again" -> stringResource(R.string.mixed_review_grade_again)
    "hard" -> stringResource(R.string.mixed_review_grade_hard)
    "good" -> stringResource(R.string.mixed_review_grade_good)
    else -> stringResource(R.string.mixed_review_grade_easy)
}

/**
 * `src/mixed-review.js`: one session over due questions, flashcards and
 * vocabulary, woven so the families alternate. Every rating goes to the module's
 * own scheduler; this screen only presents the queue.
 */
@Composable
fun MixedReviewScreen(vm: MixedReviewViewModel, onClose: () -> Unit) {
    val ui by vm.state.collectAsState()
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(McqSpacing.s16),
        verticalArrangement = Arrangement.spacedBy(McqSpacing.s12)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8), modifier = Modifier.fillMaxWidth()) {
            Text(
                stringResource(R.string.mixed_review_title),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.weight(1f)
            )
            if (!ui.done && ui.total > 0) Text(ui.progress, style = MaterialTheme.typography.labelLarge)
            TextButton(onClick = onClose) { Text(stringResource(R.string.mixed_review_close)) }
        }
        if (ui.loading) {
            Text(stringResource(R.string.mixed_review_loading))
            return@Column
        }
        if (ui.message.isNotBlank()) {
            Text(ui.message, color = MaterialTheme.colorScheme.error)
            TextButton(onClick = vm::clearMessage) { Text(stringResource(R.string.mixed_review_dismiss)) }
        }
        if (ui.queue.isEmpty()) {
            Text(
                stringResource(R.string.mixed_review_empty_title),
                style = MaterialTheme.typography.titleLarge
            )
            Text(stringResource(R.string.mixed_review_empty_body))
            OutlinedButton(onClick = vm::start, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.mixed_review_review_again))
            }
            return@Column
        }
        if (ui.done) {
            Text(
                stringResource(R.string.mixed_review_complete),
                style = MaterialTheme.typography.titleLarge
            )
            Text(
                stringResource(
                    R.string.mixed_review_summary,
                    ui.session.reviewed,
                    ui.session.correct
                )
            )
            Text(
                stringResource(
                    R.string.mixed_review_grade_line,
                    ui.session.again,
                    ui.session.hard,
                    ui.session.good,
                    ui.session.easy
                )
            )
            Button(onClick = vm::reviewAgain, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.mixed_review_review_again))
            }
            OutlinedButton(onClick = onClose, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.mixed_review_close))
            }
            return@Column
        }
        val item = ui.current
        if (item == null) {
            Text(
                stringResource(R.string.mixed_review_empty_title),
                style = MaterialTheme.typography.titleLarge
            )
            return@Column
        }
        val question = ui.questions.firstOrNull { it.id == item.id }
        val card = ui.cards.firstOrNull { it.id == item.id }
        Text(
            listOf(typeText(item.type), item.meta).filter { it.isNotBlank() }.joinToString(" · "),
            style = MaterialTheme.typography.labelMedium
        )
        Text(item.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        if (item.type == TodayDashboard.ItemType.QUESTION && question != null) {
            if (question.stimulus.isNotBlank()) {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(McqSpacing.s12)) {
                        Text(question.stimulus, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(McqSpacing.s16), verticalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                    Text(question.stem, style = MaterialTheme.typography.headlineSmall)
                    if (question.hint.isNotBlank()) {
                        Text(
                            stringResource(R.string.mixed_review_hint, question.hint),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        } else if (card != null) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(McqSpacing.s16), verticalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                    CardMarkdownText(card.displayFront, style = MaterialTheme.typography.headlineSmall)
                    if (card.cardType == "image-occlusion") {
                        Text(
                            stringResource(R.string.mixed_review_card_diagram),
                            style = MaterialTheme.typography.bodySmall
                        )
                        val mask = ImageOcclusion.maskOf(card)
                        val maskParts = mask.describeData()
                        Text(
                            stringResource(
                                R.string.flashcards_mask_desc,
                                maskParts[0],
                                maskParts[1],
                                maskParts[2],
                                maskParts[3]
                            ),
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
            }
        }
        if (!ui.revealed) {
            Button(onClick = vm::reveal, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.mixed_review_show_answer))
            }
            Text(stringResource(R.string.mixed_review_reveal_hint), style = MaterialTheme.typography.bodySmall)
            return@Column
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(McqSpacing.s16), verticalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                Text(
                    if (card?.isVocab == true) stringResource(R.string.mixed_review_definition)
                    else stringResource(R.string.mixed_review_answer),
                    style = MaterialTheme.typography.labelLarge
                )
                when {
                    question != null -> {
                        if (question.answer.isBlank()) {
                            Text(stringResource(R.string.mixed_review_no_answer))
                        } else {
                            Text(
                                stringResource(R.string.mixed_review_correct_answer, question.answer),
                                style = MaterialTheme.typography.titleLarge
                            )
                        }
                        if (question.explanation.isNotBlank()) {
                            Text(question.explanation, style = MaterialTheme.typography.bodyMedium)
                        }
                    }

                    card != null -> {
                        CardMarkdownText(card.displayBack, style = MaterialTheme.typography.titleLarge)
                        if (card.cardType == "image-occlusion") {
                            Text(ImageOcclusion.revealLabel(card), style = MaterialTheme.typography.titleMedium)
                        }
                    }

                    else -> Text(stringResource(R.string.mixed_review_no_answer))
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8), modifier = Modifier.fillMaxWidth()) {
            MixedReview.GRADES.forEach { grade ->
                Button(onClick = { vm.rate(grade.key) }, modifier = Modifier.weight(1f)) {
                    Text(gradeText(grade.key))
                }
            }
        }
        Text(stringResource(R.string.mixed_review_rating_hint), style = MaterialTheme.typography.bodySmall)
        Text(stringResource(R.string.mixed_review_save_hint), style = MaterialTheme.typography.labelSmall)
        if (ui.deferred > 0) {
            Text(
                pluralStringResource(R.plurals.mixed_review_deferred, ui.deferred, ui.deferred),
                style = MaterialTheme.typography.labelSmall
            )
        }
    }
}
