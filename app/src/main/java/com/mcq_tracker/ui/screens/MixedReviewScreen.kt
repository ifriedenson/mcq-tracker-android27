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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mcq_tracker.domain.Flashcards
import com.mcq_tracker.domain.ImageOcclusion
import com.mcq_tracker.domain.MixedReview
import com.mcq_tracker.domain.TodayDashboard
import com.mcq_tracker.ui.MixedReviewViewModel
import com.mcq_tracker.ui.MixedUi
import com.mcq_tracker.ui.components.CardMarkdownText
import com.mcq_tracker.ui.tokens.McqSpacing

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
            Text(MixedReview.TITLE, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
            if (!ui.done && ui.total > 0) Text(ui.progress, style = MaterialTheme.typography.labelLarge)
            TextButton(onClick = onClose) { Text("Close") }
        }
        if (ui.loading) {
            Text("Loading the next item…")
            return@Column
        }
        if (ui.message.isNotBlank()) {
            Text(ui.message, color = MaterialTheme.colorScheme.error)
            TextButton(onClick = vm::clearMessage) { Text("Dismiss") }
        }
        if (ui.queue.isEmpty()) {
            Text(MixedReview.EMPTY_TITLE, style = MaterialTheme.typography.titleLarge)
            Text(MixedReview.EMPTY_BODY)
            OutlinedButton(onClick = vm::start, modifier = Modifier.fillMaxWidth()) { Text(MixedReview.REVIEW_AGAIN) }
            return@Column
        }
        if (ui.done) {
            Text(MixedReview.COMPLETE, style = MaterialTheme.typography.titleLarge)
            Text(MixedReview.summaryLine(ui.session.reviewed, ui.session.correct))
            Text(
                MixedReview.gradeLine(
                    ui.session.again, ui.session.hard, ui.session.good, ui.session.easy
                )
            )
            Button(onClick = vm::reviewAgain, modifier = Modifier.fillMaxWidth()) { Text(MixedReview.REVIEW_AGAIN) }
            OutlinedButton(onClick = onClose, modifier = Modifier.fillMaxWidth()) { Text("Close") }
            return@Column
        }
        val item = ui.current
        if (item == null) {
            Text(MixedReview.EMPTY_TITLE, style = MaterialTheme.typography.titleLarge)
            return@Column
        }
        val question = ui.questions.firstOrNull { it.id == item.id }
        val card = ui.cards.firstOrNull { it.id == item.id }
        Text(
            listOf(MixedReview.typeLabel(item), item.meta).filter { it.isNotBlank() }.joinToString(" · "),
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
                    if (question.hint.isNotBlank()) Text("Hint: ${question.hint}", style = MaterialTheme.typography.bodySmall)
                }
            }
        } else if (card != null) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(McqSpacing.s16), verticalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                    CardMarkdownText(card.displayFront, style = MaterialTheme.typography.headlineSmall)
                    if (card.cardType == "image-occlusion") {
                        Text(MixedReview.CARD_DIAGRAM, style = MaterialTheme.typography.bodySmall)
                        Text(ImageOcclusion.maskOf(card).describe(), style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
        if (!ui.revealed) {
            Button(onClick = vm::reveal, modifier = Modifier.fillMaxWidth()) { Text("Show answer") }
            Text(MixedReview.REVEAL_HINT, style = MaterialTheme.typography.bodySmall)
            return@Column
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(McqSpacing.s16), verticalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                Text(if (card?.isVocab == true) "Definition" else "Answer", style = MaterialTheme.typography.labelLarge)
                when {
                    question != null -> {
                        if (question.answer.isBlank()) {
                            Text(MixedReview.NO_ANSWER)
                        } else {
                            Text("Correct answer: ${question.answer}", style = MaterialTheme.typography.titleLarge)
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

                    else -> Text(MixedReview.NO_ANSWER)
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8), modifier = Modifier.fillMaxWidth()) {
            MixedReview.GRADES.forEach { grade ->
                Button(onClick = { vm.rate(grade.key) }, modifier = Modifier.weight(1f)) {
                    Text(grade.label)
                }
            }
        }
        Text(MixedReview.RATING_HINT, style = MaterialTheme.typography.bodySmall)
        Text(MixedReview.SAVE_HINT, style = MaterialTheme.typography.labelSmall)
        if (ui.deferred > 0) {
            Text("${ui.deferred} item${if (ui.deferred == 1) "" else "s"} held by the daily cap.", style = MaterialTheme.typography.labelSmall)
        }
    }
}
