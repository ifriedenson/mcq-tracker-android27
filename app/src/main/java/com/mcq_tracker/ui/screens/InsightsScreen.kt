package com.mcq_tracker.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Tab
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.mcq_tracker.data.QuestionEntity
import com.mcq_tracker.domain.Insights
import com.mcq_tracker.domain.SessionMode
import com.mcq_tracker.domain.Analytics
import com.mcq_tracker.ui.components.SectionCard
import com.mcq_tracker.ui.components.StatTile
import com.mcq_tracker.ui.tokens.McqSpacing
import java.time.LocalDate
import kotlin.math.roundToInt

/** `insights-view.js`: the Progress and Error log tabs, ported from `progress.js` and `stats.js`. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InsightsScreen(
    questions: List<QuestionEntity>,
    today: String,
    onPracticeIds: (List<String>, String) -> Unit,
    onPracticeSkill: (String) -> Unit,
    onPracticeMode: (SessionMode, Int, String) -> Unit,
    onExport: () -> Unit,
    onBack: () -> Unit
) {
    var tab by remember { mutableStateOf(0) }
    Column(Modifier.fillMaxSize().padding(McqSpacing.s16)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Insights", style = MaterialTheme.typography.displayLarge, modifier = Modifier.weight(1f))
            TextButton(onClick = onBack) { Text("Back") }
        }
        TabRow(selectedTabIndex = tab) {
            listOf("Progress", "Error log", "Concepts").forEachIndexed { index, label ->
                Tab(
                    selected = tab == index,
                    onClick = { tab = index },
                    modifier = Modifier.heightIn(min = McqSpacing.touchMin),
                    text = { Text(label) }
                )
            }
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = McqSpacing.s12),
            verticalArrangement = Arrangement.spacedBy(McqSpacing.s12)
        ) {
            when (tab) {
                0 -> ProgressTab(questions, today, onPracticeIds, onPracticeSkill, onPracticeMode)
                1 -> ErrorLogTab(questions, onPracticeIds, onExport)
                else -> ConceptsTab(questions)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProgressTab(
    questions: List<QuestionEntity>,
    today: String,
    onPracticeIds: (List<String>, String) -> Unit,
    onPracticeSkill: (String) -> Unit,
    onPracticeMode: (SessionMode, Int, String) -> Unit
) {
    var scope by remember { mutableStateOf("") }
    var days by remember { mutableStateOf(0) }
    var weekCount by remember { mutableStateOf(12) }
    val progress = remember(questions, today, scope, days, weekCount) {
        Insights.progress(questions, today, scope, days, weekCount)
    }

    if (questions.isEmpty()) {
        Text(
            "Nothing to chart yet. Answer a question and this page fills in.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.outline
        )
        return
    }

    SectionCard("This week") {
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s24)) {
            StatTile("Accuracy", progress.momentum?.current?.accuracy?.let { "${(it * 100).roundToInt()}%" } ?: "—")
            StatTile("Attempts", (progress.momentum?.current?.attempts ?: 0).toString())
            StatTile("Mastery", "${progress.mastery.mastered} of ${progress.mastery.total}")
        }
        val momentum = progress.momentum
        if (momentum != null) {
            Text(
                "Monday to today, next to last week. " +
                    (momentum.accuracyDelta?.let {
                        "${if (it > 0) "+" else ""}$it pts accuracy vs last week"
                    } ?: "First week"),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
            Text(
                "${momentum.current.activeDays} active day${if (momentum.current.activeDays == 1) "" else "s"} · " +
                    (momentum.attemptsDelta?.let { "${if (it > 0) "+" else ""}$it attempts vs last week" } ?: "no earlier week"),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
        }
        Text(
            "Study minutes and the daily goal are not shown: the app has no focus log yet.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline
        )
    }

    SectionCard("Question mastery") {
        if (progress.scopes.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                FilterChip(selected = scope.isBlank(), onClick = { scope = "" }, label = { Text("All questions") })
                progress.scopes.forEach { value ->
                    FilterChip(selected = scope == value, onClick = { scope = value }, label = { Text(value) })
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            listOf(0 to "All time", 7 to "Last 7 days", 30 to "Last 30 days").forEach { (value, label) ->
                FilterChip(selected = days == value, onClick = { days = value }, label = { Text(label) })
            }
        }
        val mastery = progress.mastery
        Text(
            if (mastery.total > 0) {
                "${mastery.tried} of ${mastery.total} question${if (mastery.total == 1) "" else "s"}" +
                    (if (scope.isNotBlank()) " in $scope" else "") +
                    (if (progress.days > 0) " in the last ${progress.days} days" else "") +
                    " tried. Mastery is practice accuracy on each question, weakest band first."
            } else if (scope.isNotBlank()) "No questions in $scope yet." else "No question notes yet.",
            style = MaterialTheme.typography.bodyMedium
        )
        if (mastery.total > 0) {
            Row(Modifier.fillMaxWidth().height(14.dp).clip(RoundedCornerShape(7.dp))) {
                mastery.bands.filter { it.count > 0 }.forEach { band ->
                    Box(
                        Modifier.weight(band.count.toFloat()).fillMaxSize()
                            .background(bandColor(band.id))
                    )
                }
            }
            Text(Insights.trendText(progress.trend), style = MaterialTheme.typography.labelMedium)
            mastery.bands.forEach { band ->
                if (band.count == 0) return@forEach
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(12.dp).clip(RoundedCornerShape(3.dp)).background(bandColor(band.id)))
                    Text(
                        band.label,
                        modifier = Modifier.weight(1f).padding(start = McqSpacing.s8),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        "${band.count} · ${(band.pct * 100).roundToInt()}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.outline
                    )
                    val pool = Insights.bandQuestions(
                        Insights.inScope(questions, scope),
                        band.id,
                        progress.days,
                        today
                    )
                    if (pool.isNotEmpty()) {
                        TextButton(onClick = {
                            onPracticeIds(pool.map { it.id }, "${band.label}${if (scope.isNotBlank()) " · $scope" else ""}")
                        }) { Text("Practice") }
                    }
                }
            }
            Text(
                Insights.POOL_NOTE,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
        }
    }

    SectionCard("Weekly activity") {
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            listOf(4, 8, 12).forEach { value ->
                FilterChip(
                    selected = weekCount == value,
                    onClick = { weekCount = value },
                    label = { Text("$value weeks") }
                )
            }
        }
        progress.weeks.forEach { week ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(weekLabel(week.start), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Text(
                    "${week.attempts} attempt${if (week.attempts == 1) "" else "s"} · " +
                        (week.accuracy?.let { "${(it * 100).roundToInt()}%" } ?: "—") +
                        " · ${week.activeDays} active day${if (week.activeDays == 1) "" else "s"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline
                )
            }
        }
    }

    SectionCard("Next up") {
        val next = progress.next
        val weak = next.weak
        if (weak != null) {
            Text("Weakest skill: ${weak.skill}", style = MaterialTheme.typography.titleMedium)
            Text(
                "${(weak.accuracy * 100).roundToInt()}% correct over ${weak.attempts} attempt${if (weak.attempts == 1) "" else "s"}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
            Button(
                onClick = { onPracticeSkill(weak.skill) },
                modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
            ) { Text("Practice weakest skill") }
        } else {
            Text(
                "Your weakest skill shows up once questions have a skill property and some attempts.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline
            )
        }
        Text(
            "${next.due} due · ${next.fresh} new · ${next.hidden} hidden",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline
        )
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            if (next.due > 0) {
                OutlinedButton(onClick = { onPracticeMode(SessionMode.DUE, next.due, "Due review") }) {
                    Text("Review ${next.due} due")
                }
            }
            if (next.fresh > 0) {
                OutlinedButton(onClick = { onPracticeMode(SessionMode.UNSEEN, next.fresh, "New questions") }) {
                    Text("Practice ${next.fresh} new")
                }
            }
        }
    }
}

@Composable
private fun ConceptsTab(questions: List<QuestionEntity>) {
    val rows = remember(questions) { Analytics.concepts(questions) }
    Text(
        "One row per note that generated practice items, weakest first. The meter is practice accuracy on that note's linked questions.",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.outline
    )
    if (rows.isEmpty()) {
        Text(
            "No linked practice yet. Import questions with source_note, and they are grouped here.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.outline
        )
        return
    }
    rows.forEach { row ->
        Column(verticalArrangement = Arrangement.spacedBy(McqSpacing.s4)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(row.label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                Text(
                    row.accuracy?.let { "${(it * 100).roundToInt()}%" } ?: "—",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Text(
                if (row.attempts > 0) {
                    "${row.questions} question${if (row.questions == 1) "" else "s"} · ${row.correct}/${row.attempts} right"
                } else {
                    "${row.questions} question${if (row.questions == 1) "" else "s"} · not tried yet"
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
            LinearProgressIndicator(
                progress = { (row.accuracy ?: 0.0).toFloat() },
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                Analytics.bandLabel(row.band),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
        }
    }
    Text(
        "Mastery is practice accuracy, not a grade. A note with no attempts stays visible but sits at the end. Source notes are not stored in the app, so a row cannot open one.",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.outline
    )
}

@Composable
private fun ErrorLogTab(
    questions: List<QuestionEntity>,
    onPracticeIds: (List<String>, String) -> Unit,
    onExport: () -> Unit
) {
    val groups = remember(questions) { Insights.errorLog(questions) }
    if (groups.isEmpty()) {
        Text(
            "No missed questions yet. When you miss one, pick why on the result screen and it will be grouped here.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.outline
        )
        return
    }
    Text(
        "Questions whose latest attempt was a miss, grouped by the reason you gave.",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.outline
    )
    TextButton(onClick = onExport, modifier = Modifier.heightIn(min = McqSpacing.touchMin)) {
        Text("Export due review sheet")
    }
    var showAll by remember { mutableStateOf(emptySet<String>()) }
    groups.forEach { group ->
        SectionCard(group.type.ifBlank { "No reason picked" }) {
            Text(
                if (group.type.isNotBlank()) "${group.notes.size} still missed · ${group.total} in all"
                else "${group.notes.size} still missed",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
            val key = group.type.ifBlank { "(none)" }
            val shown = if (key in showAll) group.notes else group.notes.take(8)
            shown.forEach { note ->
                Column {
                    Text(note.label, style = MaterialTheme.typography.bodyMedium)
                    val bits = listOf(note.skill, note.difficulty, note.dateAttempted)
                        .filter { it.isNotBlank() }.joinToString(" · ")
                    if (bits.isNotBlank()) {
                        Text(bits, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                    }
                }
            }
            if (group.notes.size > shown.size) {
                TextButton(onClick = { showAll = showAll + key }) {
                    Text("Show all ${group.notes.size}")
                }
            }
            OutlinedButton(
                onClick = {
                    onPracticeIds(
                        group.notes.map { it.questionId },
                        if (group.type.isNotBlank()) "Missed · ${group.type}" else "All missed"
                    )
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
            ) {
                Text(if (group.type.isNotBlank()) "Practice these (${group.notes.size})" else "Practice all missed")
            }
        }
    }
}

private fun bandColor(id: String) = when (id) {
    "weak" -> androidx.compose.ui.graphics.Color(0xFFB3261E)
    "developing" -> androidx.compose.ui.graphics.Color(0xFFB26A00)
    "strong" -> androidx.compose.ui.graphics.Color(0xFF386A20)
    "mastered" -> androidx.compose.ui.graphics.Color(0xFF1B6C4A)
    else -> androidx.compose.ui.graphics.Color(0xFF79747E)
}

private fun weekLabel(start: String): String = runCatching {
    val date = LocalDate.parse(start)
    "${date.month.name.take(3).lowercase().replaceFirstChar { it.uppercase() }} ${date.dayOfMonth}"
}.getOrDefault(start)
