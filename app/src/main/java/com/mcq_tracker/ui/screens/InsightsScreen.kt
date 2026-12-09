package com.mcq_tracker.ui.screens

import androidx.compose.ui.res.stringResource
import com.mcq_tracker.R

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Tab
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.mcq_tracker.data.ImportedNoteStore
import com.mcq_tracker.data.QuestionEntity
import com.mcq_tracker.domain.Analytics
import com.mcq_tracker.domain.Insights
import com.mcq_tracker.domain.InsightsOverview
import com.mcq_tracker.domain.KnowledgeRecord
import com.mcq_tracker.domain.SessionMode
import com.mcq_tracker.ui.TrackerState
import com.mcq_tracker.ui.components.SectionCard
import com.mcq_tracker.ui.components.StatTile
import com.mcq_tracker.ui.tokens.McqSpacing
import java.time.LocalDate
import kotlin.math.roundToInt

/** `insights-view.js`: Overview, Progress, Concepts and Error log, local only. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InsightsScreen(
    state: TrackerState,
    onPracticeIds: (List<String>, String) -> Unit,
    onPracticeSkill: (String) -> Unit,
    onPracticeMode: (SessionMode, Int, String) -> Unit,
    onExport: () -> Unit,
    onBack: () -> Unit
) {
    var tab by remember { mutableStateOf(0) }
    Column(Modifier.fillMaxSize().padding(McqSpacing.s16)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.insights_title), style = MaterialTheme.typography.displayLarge)
                Text(
                    "Practice, courses, memory and the next step, calculated locally.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline
                )
            }
            TextButton(onClick = onBack) { Text("Back") }
        }
        TabRow(selectedTabIndex = tab) {
            listOf("Overview", "Progress", "Concepts", "Error log").forEachIndexed { index, label ->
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
                0 -> OverviewTab(state)
                1 -> ProgressTab(state.questions, state.today, onPracticeIds, onPracticeSkill, onPracticeMode)
                2 -> ConceptsTab(state.questions, state.importedNotes, state.today)
                else -> ErrorLogTab(state.questions, onPracticeIds, onExport)
            }
        }
    }
}

@Composable
private fun OverviewTab(state: TrackerState) {
    val overview = remember(
        state.questions, state.cards, state.assignments, state.assignmentSettings,
        state.workspace, state.readingPlans, state.studySessions, state.today, state.study.goalMinutes
    ) {
        InsightsOverview.build(
            questions = state.questions,
            cards = state.cards,
            assignments = state.assignments,
            assignmentSettings = state.assignmentSettings,
            workspace = state.workspace,
            readings = state.readingPlans,
            sessions = state.studySessions,
            today = state.today,
            goalMinutes = state.study.goalMinutes
        )
    }
    if (!overview.hasActivity) {
        SectionCard("Your study snapshot") {
            Text("A few minutes of practice fills this in", style = MaterialTheme.typography.titleMedium)
            Text(
                "Answer a question, review a card or log a focus session. Grades, memory and study trends appear here once there is something to measure.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline
            )
            val facts = listOfNotNull(
                state.questions.size.takeIf { it > 0 }?.let { "$it question${if (it == 1) "" else "s"} ready" },
                state.cards.size.takeIf { it > 0 }?.let { "$it card${if (it == 1) "" else "s"} ready" },
                state.workspace.subjects.size.takeIf { it > 0 }?.let { "$it course${if (it == 1) "" else "s"} in the workspace" }
            )
            Text(facts.ifEmpty { listOf("No notes yet") }.joinToString(" · "), style = MaterialTheme.typography.labelSmall)
        }
        return
    }

    SectionCard("At a glance") {
        Text(
            "Grades, course health, FSRS memory, the next seven days of reviews and exam readiness in one place.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline
        )
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s24)) {
            StatTile("Grades", gradeGlance(overview.grade))
            StatTile("Course health", if (overview.health.total > 0) "${overview.health.good}/${overview.health.total}" else "—")
            StatTile("FSRS depth", overview.memory.now?.let { pct(it) } ?: "—")
        }
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s24)) {
            StatTile("Due load", overview.dueLoad.total.toString())
            StatTile("Readiness", overview.exam?.readiness?.let { "$it%" } ?: "—")
        }
        Text(
            gradeGlanceHint(overview.grade),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline
        )
        Text(
            if (overview.health.total > 0) {
                "${overview.health.watch} to watch · ${overview.health.atRisk} at risk"
            } else "No courses tracked yet",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline
        )
        Text(
            if (overview.memory.cards > 0) {
                "${overview.memory.cards} FSRS card${if (overview.memory.cards == 1) "" else "s"} with a stability estimate"
            } else "No stability estimates yet",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline
        )
        Text(
            "${overview.cardsDue} card${if (overview.cardsDue == 1) "" else "s"} due now · ${overview.dueLoad.activeDays} day${if (overview.dueLoad.activeDays == 1) "" else "s"} ahead",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline
        )
        Text(
            overview.exam?.let { "${it.course} · ${if (it.daysLeft == 0) "exam today" else "${it.daysLeft} day${if (it.daysLeft == 1) "" else "s"} away"}" }
                ?: "No exam in the plan window",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline
        )
    }

    SectionCard("Courses to watch") {
        val health = overview.health
        if (health.total == 0) {
            Text(
                "Add a subject, a lecture or a grade item in Study Workspace to build course health.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline
            )
        } else if (health.watch == 0 && health.atRisk == 0) {
            Text(
                "All ${health.total} course${if (health.total == 1) "" else "s"} clear: no warning in grades, attendance, overdue tasks or upcoming exams.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline
            )
        } else {
            Text(
                "${health.good} good · ${health.watch} to watch · ${health.atRisk} at risk · ${health.warnings} warning${if (health.warnings == 1) "" else "s"}. Checks run locally.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
            health.rows.filter { it.status != "good" }.forEach { row ->
                Column(verticalArrangement = Arrangement.spacedBy(McqSpacing.s4)) {
                    Text(
                        "${row.name} · ${if (row.status == "at-risk") "At risk" else "Watch"}",
                        style = MaterialTheme.typography.bodyLarge
                    )
                    row.checks.filter { it.level == "warn" }.take(3).forEach { check ->
                        Text(check.text, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                    }
                }
            }
        }
    }

    SectionCard("Grade snapshot") {
        val grade = overview.grade
        if (!grade.hasAny) {
            Text(
                "No practice or assignment grade yet. Answer a question or add a graded assignment to start the snapshot.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline
            )
        } else {
            if (grade.hasPractice) {
                Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s24)) {
                    StatTile("Practice", grade.overallGrade)
                    StatTile("Accuracy", grade.overallAccuracy?.let { pct(it) } ?: "—")
                    StatTile("Attempts", grade.overallAttempts.toString())
                }
                Text(
                    "Practice accuracy on questions, not the weighted assignment gradebook.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline
                )
                grade.practiceCourses.take(6).forEach { row ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(row.course, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "${row.accuracy?.let { pct(it) } ?: "—"} · ${row.attempts} attempt${if (row.attempts == 1) "" else "s"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.outline
                        )
                        Spacer(Modifier.width(McqSpacing.s8))
                        Text(row.grade, style = MaterialTheme.typography.titleSmall)
                    }
                }
            }
            if (grade.hasGradebook) {
                val gpa = grade.gpa?.let { " · GPA $it" }.orEmpty()
                Text(
                    "${grade.gradedCourses} weighted course${if (grade.gradedCourses == 1) "" else "s"}$gpa",
                    style = MaterialTheme.typography.titleSmall
                )
                grade.gradebook.forEach { row ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(row.course, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "${row.current.roundToInt()}% · ${row.graded} graded",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.outline
                        )
                        Spacer(Modifier.width(McqSpacing.s8))
                        Text(row.letter, style = MaterialTheme.typography.titleSmall)
                    }
                }
                Text(
                    "Assignment categories and weights, separate from practice accuracy.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline
                )
            }
            Text(
                "Two different measures: practice accuracy checks recall; the gradebook tracks graded coursework. Neither replaces the other.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
        }
    }

    SectionCard("Study activity") {
        Text(
            "Practice volume, accuracy, focus time and review load from your local rows.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline
        )
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s24)) {
            StatTile("Attempts", state.overall.attempts.toString())
            StatTile("Accuracy", state.overall.accuracy?.let { pct(it) } ?: "—")
            StatTile("Study today", "${overview.study.todayMinutes} min")
        }
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s24)) {
            StatTile("Cards due", overview.cardsDue.toString())
            StatTile("Due next 7 days", overview.dueLoad.total.toString())
            StatTile("Assignments", overview.assignments?.open?.toString() ?: "—")
        }
        if (overview.memory.now != null) {
            Text(
                "Memory now ${overview.memory.now?.let { pct(it) }} across ${overview.memory.cards} FSRS card${if (overview.memory.cards == 1) "" else "s"}.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
        }
        Text(
            "${state.overall.attempted} of ${state.overall.total} questions tried · ${state.questions.sumOf { it.skipCount }} logged skips",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline
        )
        Text(
            "${overview.study.streak} day streak · ${overview.study.weekMinutes} min in the last 7 days · ${overview.study.sessionsToday} session${if (overview.study.sessionsToday == 1) "" else "s"} today",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline
        )
        overview.assignments?.let {
            Text(
                "${it.overdue} overdue · ${it.dueToday} due today · ${it.total} total",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
        }
    }

    SectionCard("Study heatmap") {
        Text(
            "Last 12 weeks · ${overview.activeDays} active day${if (overview.activeDays == 1) "" else "s"} · ${overview.studyMinutes} logged minute${if (overview.studyMinutes == 1) "" else "s"}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            overview.heatmap.forEach { week ->
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    week.days.forEach { day ->
                        Box(
                            Modifier.size(10.dp).clip(RoundedCornerShape(2.dp))
                                .background(if (day.future) Color(0xFFE7E0EC) else heatColor(day.level))
                        )
                    }
                }
            }
        }
        Text(
            "Less → more. A cell counts question and card reviews plus logged study minutes.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline
        )
    }

    if (overview.byCourse.isNotEmpty()) {
        SectionCard("Study time by course") {
            val max = overview.byCourse.maxOfOrNull { it.second }?.coerceAtLeast(1) ?: 1
            overview.byCourse.forEach { row ->
                Text(row.first, style = MaterialTheme.typography.bodyMedium)
                Text(
                    "${row.second} minute${if (row.second == 1) "" else "s"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline
                )
                LinearProgressIndicator(
                    progress = { row.second.toFloat() / max },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }

    SectionCard("Confidence calibration") {
        val calibration = state.calibration
        if (calibration.total == 0) {
            Text(
                "No confidence ratings yet. Pick a confidence chip when you answer and this panel fills in.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline
            )
        } else {
            Text(
                "${calibration.total} rated attempt${if (calibration.total == 1) "" else "s"} in the last 8 weeks",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
            calibration.buckets.forEach { bucket ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(bucket.label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "${bucket.accuracy?.let { pct(it) } ?: "—"} · ${bucket.attempts} attempt${if (bucket.attempts == 1) "" else "s"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
            }
            Text(
                "Unrated: ${calibration.unrated.attempts} attempt${if (calibration.unrated.attempts == 1) "" else "s"}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
        }
    }

    SectionCard("Retention trend") {
        val retention = state.retention
        if (retention.attempts == 0) {
            Text(
                "No repeat attempts yet. Answer the same question twice and the repeat accuracy appears here.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline
            )
        } else {
            Text(
                "${retention.attempts} repeat attempt${if (retention.attempts == 1) "" else "s"} · ${retention.accuracy?.let { pct(it) } ?: "—"} correct in the last 8 weeks",
                style = MaterialTheme.typography.bodyMedium
            )
            retention.weeks.filter { it.attempts > 0 }.forEach { week ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(weekLabel(week.start), modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "${week.accuracy?.let { pct(it) } ?: "—"} · ${week.attempts} attempt${if (week.attempts == 1) "" else "s"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
            }
        }
    }

    overview.exam?.let { exam ->
        SectionCard("Next exam") {
            Text(
                if (exam.daysLeft == 0) "Exam today" else "${exam.daysLeft} day${if (exam.daysLeft == 1) "" else "s"} away",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
            Text(exam.course, style = MaterialTheme.typography.titleLarge)
            Text(
                "Readiness ${exam.readiness?.let { "$it%" } ?: "—"} · ${exam.due} due · ${exam.fresh} new · ${exam.cardsDue} cards",
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                "${exam.masteredTopics}/${exam.declaredTopics} topics mastered (${exam.masteryPct}%)",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
        }
    }

    Text(
        "Everything on this page is calculated locally; nothing is uploaded.",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.outline
    )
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
            StatTile("Accuracy", progress.momentum?.current?.accuracy?.let { pct(it) } ?: "—")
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
            "Study minutes and the daily goal are on the Overview tab, from the local focus log.",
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
                        "${band.count} · ${pct(band.pct)}",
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
                        (week.accuracy?.let { pct(it) } ?: "—") +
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
                "${pct(weak.accuracy)} correct over ${weak.attempts} attempt${if (weak.attempts == 1) "" else "s"}",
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
private fun ConceptsTab(
    questions: List<QuestionEntity>,
    notes: List<ImportedNoteStore.Note>,
    today: String
) {
    KnowledgeRecordCard(notes, questions, today)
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
                    row.accuracy?.let { pct(it) } ?: "—",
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
private fun KnowledgeRecordCard(
    notes: List<ImportedNoteStore.Note>,
    questions: List<QuestionEntity>,
    today: String
) {
    val record = remember(notes, questions, today) { KnowledgeRecord.build(notes, questions, today) }
    SectionCard("Knowledge record") {
        Text(
            "What your stored notes teach, linked to the practice you have done. Built locally from headings, terms and error tags.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline
        )
        if (!record.hasConcepts) {
            Text(
                "No stored note bodies to index. Import a service export on the Data screen; the app does not keep vault source notes, so those cannot be read here.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline
            )
            return@SectionCard
        }
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s24)) {
            StatTile("Notes", record.notes.toString())
            StatTile("Concepts", record.concepts.toString())
            StatTile("Known", record.known.toString())
            StatTile("Due", record.due.toString())
        }
        if (record.noteRows.isNotEmpty()) {
            Text("Coverage by note", style = MaterialTheme.typography.titleSmall)
            record.noteRows.take(8).forEach { row ->
                Column(verticalArrangement = Arrangement.spacedBy(McqSpacing.s4)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(row.label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        Text(pct(row.coverage), style = MaterialTheme.typography.titleSmall)
                    }
                    Text(
                        "${row.known}/${row.total} concepts known · ${row.tested} tested · ${row.due} due",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                    LinearProgressIndicator(progress = { row.coverage.toFloat() }, modifier = Modifier.fillMaxWidth())
                }
            }
        }
        if (record.misconceptions.isNotEmpty()) {
            Text("Misconceptions", style = MaterialTheme.typography.titleSmall)
            record.misconceptions.forEach { row ->
                Text(row.label, style = MaterialTheme.typography.bodyMedium)
                val notesLabel = "${row.count} miss${if (row.count == 1) "" else "es"} across ${row.notes} note${if (row.notes == 1) "" else "s"}"
                val concepts = if (row.concepts.isEmpty()) "" else " · ${row.concepts.joinToString(", ")}"
                Text(notesLabel + concepts, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
            }
        }
        if (record.weak.isNotEmpty()) {
            Text("Concepts to revisit", style = MaterialTheme.typography.titleSmall)
            record.weak.forEach { concept ->
                Text(concept.label, style = MaterialTheme.typography.bodyMedium)
                Text(
                    "${concept.correct}/${concept.attempts} right" +
                        (if (concept.lastError.isNotBlank()) " · ${KnowledgeRecord.tagLabel(concept.lastError).lowercase()}" else ""),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline
                )
            }
        }
        Text(
            "This index is built from service-export notes stored on this phone, not a vault. A concept's due date is projected from its linked questions; rebuilds are deterministic.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline
        )
    }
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

private fun gradeGlance(grade: InsightsOverview.GradeSnapshot): String = when {
    grade.hasPractice -> grade.overallGrade
    grade.hasGradebook -> grade.gradebook.take(3).joinToString(" · ") { it.letter }
    else -> "—"
}

private fun gradeGlanceHint(grade: InsightsOverview.GradeSnapshot): String = when {
    grade.hasPractice -> {
        val practice = "${grade.overallAccuracy?.let { pct(it) } ?: "—"} practice"
        if (grade.gradedCourses > 0) "$practice · ${grade.gradedCourses} graded course${if (grade.gradedCourses == 1) "" else "s"}" else practice
    }
    grade.gradedCourses > 0 -> "${grade.gradedCourses} weighted gradebook course${if (grade.gradedCourses == 1) "" else "s"}"
    else -> "Nothing graded yet"
}

private fun pct(value: Double): String = "${(value * 100).roundToInt()}%"

private fun bandColor(id: String) = when (id) {
    "weak" -> Color(0xFFB3261E)
    "developing" -> Color(0xFFB26A00)
    "strong" -> Color(0xFF386A20)
    "mastered" -> Color(0xFF1B6C4A)
    else -> Color(0xFF79747E)
}

private fun heatColor(level: Int) = when (level) {
    0 -> Color(0xFFF3EDF7)
    1 -> Color(0xFFD0E4D7)
    2 -> Color(0xFF9AC7A6)
    3 -> Color(0xFF5C9E6E)
    else -> Color(0xFF386A20)
}

private fun weekLabel(start: String): String = runCatching {
    val date = LocalDate.parse(start)
    "${date.month.name.take(3).lowercase().replaceFirstChar { it.uppercase() }} ${date.dayOfMonth}"
}.getOrDefault(start)
