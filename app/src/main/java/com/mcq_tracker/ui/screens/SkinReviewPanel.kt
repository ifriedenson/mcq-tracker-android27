package com.mcq_tracker.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.mcq_tracker.R
import com.mcq_tracker.domain.StudySkins
import com.mcq_tracker.ui.components.SectionCard
import com.mcq_tracker.ui.tokens.McqSpacing

/**
 * The five review skins over one set: flip, choice, Learn, Test and Match.
 * A skin session is local; the Learn and Choice grades go through [onGrade] so
 * the caller keeps one place where a grade is recorded.
 */
@Composable
fun SkinReviewPanel(
    items: List<StudySkins.Item>,
    seed: String,
    onGrade: (String, String) -> Unit,
    onClose: () -> Unit
) {
    var skin by remember { mutableStateOf(StudySkins.SKINS.first()) }
    var graded by remember { mutableStateOf(0) }
    var missed by remember { mutableStateOf(0) }
    val queue = remember(items, seed) { StudySkins.queue(items, seed) }

    fun record(item: StudySkins.Item, grade: String) {
        onGrade(item.id, grade)
        graded += 1
        if (grade == "again") missed += 1
    }

    SectionCard(stringResource(R.string.practice_skins_title)) {
        if (queue.isEmpty()) {
            Text(stringResource(R.string.practice_skins_empty), style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = onClose) { Text(stringResource(R.string.practice_skins_close)) }
            return@SectionCard
        }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)
        ) {
            StudySkins.SKINS.forEach { id ->
                FilterChip(
                    selected = skin == id,
                    onClick = { skin = id },
                    label = { Text(skinLabel(id)) }
                )
            }
        }
        when (skin) {
            "flip" -> FlipSkin(queue, ::record)
            "match" -> MatchSkin(queue, seed, ::record)
            else -> CardSkin(queue, seed, learn = skin == "learn", onGrade = ::record)
        }
        if (graded > 0) {
            Text(
                stringResource(R.string.practice_skins_done, graded, missed),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }
        TextButton(onClick = onClose) { Text(stringResource(R.string.practice_skins_close)) }
    }
}

@Composable
private fun skinLabel(id: String): String = when (id) {
    "flip" -> stringResource(R.string.practice_skin_flip)
    "choice" -> stringResource(R.string.practice_skin_choice)
    "learn" -> stringResource(R.string.practice_skin_learn)
    "test" -> stringResource(R.string.practice_skin_test)
    else -> stringResource(R.string.practice_skin_match)
}

@Composable
private fun FlipSkin(
    queue: List<StudySkins.Item>,
    onGrade: (StudySkins.Item, String) -> Unit
) {
    var flip by remember(queue) { mutableStateOf(StudySkins.Flip()) }
    val item = queue.getOrNull(flip.index)
    if (item == null) {
        Text(stringResource(R.string.practice_skins_done_set), style = MaterialTheme.typography.bodyMedium)
        return
    }
    Text(
        stringResource(R.string.practice_skins_progress, flip.index + 1, queue.size),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.outline
    )
    Text(item.front, style = MaterialTheme.typography.titleMedium)
    if (flip.revealed) {
        Text(item.back, style = MaterialTheme.typography.bodyMedium)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
        if (!flip.revealed) {
            Button(onClick = { flip = StudySkins.reveal(flip) }) {
                Text(stringResource(R.string.practice_skins_show))
            }
        } else {
            Button(onClick = {
                onGrade(item, "good")
                flip = StudySkins.nextFlip(flip, queue.size) ?: StudySkins.Flip(index = queue.size)
            }) { Text(stringResource(R.string.practice_skins_next)) }
        }
    }
}

@Composable
private fun CardSkin(
    queue: List<StudySkins.Item>,
    seed: String,
    learn: Boolean,
    onGrade: (StudySkins.Item, String) -> Unit
) {
    var index by remember(queue) { mutableStateOf(0) }
    var picked by remember(queue) { mutableStateOf("") }
    val item = queue.getOrNull(index)
    if (item == null) {
        Text(stringResource(R.string.practice_skins_done_set), style = MaterialTheme.typography.bodyMedium)
        return
    }
    val options = remember(item, seed) { StudySkins.options(item, queue, seed) }
    Text(
        stringResource(R.string.practice_skins_progress, index + 1, queue.size),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.outline
    )
    Text(item.front, style = MaterialTheme.typography.titleMedium)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
        options.forEach { option ->
            val chosen = picked == option
            val right = StudySkins.isRight(item, option)
            OutlinedButton(
                onClick = { if (picked.isBlank()) picked = option },
                modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
            ) {
                Text(
                    option,
                    color = when {
                        !chosen -> MaterialTheme.colorScheme.onSurface
                        right -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.error
                    }
                )
            }
        }
    }
    if (picked.isNotBlank() && !learn) {
        if (StudySkins.isRight(item, picked)) {
            Text(stringResource(R.string.practice_skins_right), color = MaterialTheme.colorScheme.primary)
        } else {
            Text(
                stringResource(R.string.practice_skins_wrong, item.back),
                color = MaterialTheme.colorScheme.error
            )
        }
    }
    if (learn) {
        Text(
            stringResource(R.string.practice_skins_learn_hint),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline
        )
    }
    Button(
        onClick = {
            val grade = if (StudySkins.isRight(item, picked)) "good" else "again"
            onGrade(item, grade)
            index = if (grade == "again" && learn) index else index + 1
            picked = ""
        },
        enabled = picked.isNotBlank(),
        modifier = Modifier.heightIn(min = McqSpacing.touchMin)
    ) {
        Text(stringResource(if (index + 1 >= queue.size) R.string.practice_skins_finish else R.string.practice_skins_next))
    }
}

@Composable
private fun MatchSkin(
    queue: List<StudySkins.Item>,
    seed: String,
    onGrade: (StudySkins.Item, String) -> Unit
) {
    var match by remember(queue, seed) { mutableStateOf(StudySkins.startMatch(queue, seed)) }
    Text(
        stringResource(R.string.practice_skins_match_hint),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.outline
    )
    Text(
        stringResource(R.string.practice_skins_match_score, match.matches, match.misses),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.primary
    )
    Column(
        Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(McqSpacing.s8)
    ) {
        match.pairs.forEach { item ->
            val cleared = item.id in match.matched
            OutlinedButton(
                onClick = { if (!cleared) match = StudySkins.pickLeft(match, item.id) },
                enabled = !cleared,
                modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
            ) {
                Text(if (match.picked == item.id) "> ${item.front}" else item.front)
            }
        }
        match.backs.forEach { back ->
            val cleared = match.pairs.any { it.back == back && it.id in match.matched }
            OutlinedButton(
                onClick = { if (!cleared) match = StudySkins.pickRight(match, back) },
                enabled = !cleared,
                modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
            ) {
                Text(back)
            }
        }
    }
    if (match.done) {
        Text(stringResource(R.string.practice_skins_match_done), color = MaterialTheme.colorScheme.primary)
        Button(
            onClick = { match.pairs.forEach { onGrade(it, "good") } },
            modifier = Modifier.heightIn(min = McqSpacing.touchMin)
        ) { Text(stringResource(R.string.practice_skins_finish)) }
    }
}
