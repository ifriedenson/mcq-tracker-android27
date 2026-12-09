package com.mcq_tracker.ui.screens

import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource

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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.mcq_tracker.R
import com.mcq_tracker.data.ImportedNoteStore
import com.mcq_tracker.data.QuestionEntity
import com.mcq_tracker.domain.Analytics
import com.mcq_tracker.domain.Insights
import com.mcq_tracker.domain.InsightsOverview
import com.mcq_tracker.domain.KnowledgeRecord
import com.mcq_tracker.domain.SessionMode
import com.mcq_tracker.domain.StudyWorkspace
import com.mcq_tracker.ui.TrackerState
import com.mcq_tracker.ui.components.SectionCard
import com.mcq_tracker.ui.components.StatTile
import com.mcq_tracker.ui.tokens.McqSpacing
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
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
                    stringResource(R.string.insights_subtitle),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline
                )
            }
            TextButton(onClick = onBack) { Text(stringResource(R.string.insights_back)) }
        }
        TabRow(selectedTabIndex = tab) {
            listOf(
                R.string.insights_tab_overview,
                R.string.insights_tab_progress,
                R.string.insights_tab_concepts,
                R.string.insights_tab_error_log
            ).forEachIndexed { index, label ->
                Tab(
                    selected = tab == index,
                    onClick = { tab = index },
                    modifier = Modifier.heightIn(min = McqSpacing.touchMin),
                    text = { Text(stringResource(label)) }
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
        SectionCard(stringResource(R.string.insights_snapshot_title)) {
            Text(
                stringResource(R.string.insights_snapshot_headline),
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                stringResource(R.string.insights_snapshot_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline
            )
            val facts = listOfNotNull(
                state.questions.size.takeIf { it > 0 }?.let {
                    pluralStringResource(R.plurals.insights_questions_ready, it, it)
                },
                state.cards.size.takeIf { it > 0 }?.let {
                    pluralStringResource(R.plurals.insights_cards_ready, it, it)
                },
                state.workspace.subjects.size.takeIf { it > 0 }?.let {
                    pluralStringResource(R.plurals.insights_courses_workspace, it, it)
                }
            )
            Text(
                facts.ifEmpty { listOf(stringResource(R.string.insights_no_notes)) }.joinToString(" · "),
                style = MaterialTheme.typography.labelSmall
            )
        }
        return
    }

    SectionCard(stringResource(R.string.insights_glance_title)) {
        Text(
            stringResource(R.string.insights_glance_body),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline
        )
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s24)) {
            StatTile(stringResource(R.string.insights_grades), gradeGlance(overview.grade))
            StatTile(
                stringResource(R.string.insights_course_health),
                if (overview.health.total > 0) "${overview.health.good}/${overview.health.total}" else "—"
            )
            StatTile(
                stringResource(R.string.insights_fsrs_depth),
                overview.memory.now?.let { pct(it) } ?: "—"
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s24)) {
            StatTile(stringResource(R.string.insights_due_load), overview.dueLoad.total.toString())
            StatTile(
                stringResource(R.string.insights_readiness),
                overview.exam?.readiness?.let { "$it%" } ?: "—"
            )
        }
        Text(
            gradeGlanceHint(overview.grade),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline
        )
        Text(
            if (overview.health.total > 0) {
                stringResource(
                    R.string.insights_watch_risk,
                    overview.health.watch,
                    overview.health.atRisk
                )
            } else stringResource(R.string.insights_no_courses),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline
        )
        Text(
            if (overview.memory.cards > 0) {
                pluralStringResource(
                    R.plurals.insights_stability,
                    overview.memory.cards,
                    overview.memory.cards
                )
            } else stringResource(R.string.insights_no_stability),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline
        )
        Text(
            stringResource(
                R.string.insights_cards_due_days,
                overview.cardsDue,
                overview.dueLoad.activeDays
            ),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline
        )
        Text(
            overview.exam?.let { exam ->
                if (exam.daysLeft == 0) {
                    stringResource(R.string.insights_exam_today, exam.course)
                } else {
                    pluralStringResource(
                        R.plurals.insights_exam_away,
                        exam.daysLeft,
                        exam.course,
                        exam.daysLeft
                    )
                }
            } ?: stringResource(R.string.insights_no_exam),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline
        )
    }

    SectionCard(stringResource(R.string.insights_watch_title)) {
        val health = overview.health
        if (health.total == 0) {
            Text(
                stringResource(R.string.insights_health_empty_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline
            )
        } else if (health.watch == 0 && health.atRisk == 0) {
            Text(
                pluralStringResource(R.plurals.insights_courses_clear, health.total, health.total),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline
            )
        } else {
            Text(
                stringResource(
                    R.string.insights_health_counts,
                    health.good,
                    health.watch,
                    health.atRisk,
                    health.warnings
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
            health.rows.filter { it.status != "good" }.forEach { row ->
                Column(verticalArrangement = Arrangement.spacedBy(McqSpacing.s4)) {
                    Text(
                        "${row.name} · " + stringResource(
                            if (row.status == "at-risk") R.string.insights_at_risk
                            else R.string.insights_watch
                        ),
                        style = MaterialTheme.typography.bodyLarge
                    )
                    row.checks.filter { it.level == "warn" }.take(3).forEach { check ->
                        Text(
                            healthCheckText(check),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.outline
                        )
                    }
                }
            }
        }
    }

    SectionCard(stringResource(R.string.insights_grade_title)) {
        val grade = overview.grade
        if (!grade.hasAny) {
            Text(
                stringResource(R.string.insights_no_grade_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline
            )
        } else {
            if (grade.hasPractice) {
                Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s24)) {
                    StatTile(stringResource(R.string.insights_practice), grade.overallGrade)
                    StatTile(
                        stringResource(R.string.insights_accuracy),
                        grade.overallAccuracy?.let { pct(it) } ?: "—"
                    )
                    StatTile(stringResource(R.string.insights_attempts), grade.overallAttempts.toString())
                }
                Text(
                    stringResource(R.string.insights_practice_note),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline
                )
                grade.practiceCourses.take(6).forEach { row ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(row.course, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        Text(
                            stringResource(
                                R.string.insights_accuracy_attempts,
                                row.accuracy?.let { pct(it) } ?: "—",
                                row.attempts
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.outline
                        )
                        Spacer(Modifier.width(McqSpacing.s8))
                        Text(row.grade, style = MaterialTheme.typography.titleSmall)
                    }
                }
            }
            if (grade.hasGradebook) {
                val gpa = grade.gpa?.let { stringResource(R.string.insights_gpa, it) }.orEmpty()
                Text(
                    stringResource(R.string.insights_weighted_courses, grade.gradedCourses, gpa),
                    style = MaterialTheme.typography.titleSmall
                )
                grade.gradebook.forEach { row ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(row.course, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        Text(
                            stringResource(
                                R.string.insights_grade_row,
                                row.current.roundToInt(),
                                row.graded
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.outline
                        )
                        Spacer(Modifier.width(McqSpacing.s8))
                        Text(row.letter, style = MaterialTheme.typography.titleSmall)
                    }
                }
                Text(
                    stringResource(R.string.insights_assignment_weights),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline
                )
            }
            Text(
                stringResource(R.string.insights_two_measures),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
        }
    }

    SectionCard(stringResource(R.string.insights_activity_title)) {
        Text(
            stringResource(R.string.insights_activity_body),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline
        )
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s24)) {
            StatTile(stringResource(R.string.insights_attempts), state.overall.attempts.toString())
            StatTile(
                stringResource(R.string.insights_accuracy),
                state.overall.accuracy?.let { pct(it) } ?: "—"
            )
            StatTile(
                stringResource(R.string.insights_study_today),
                stringResource(R.string.insights_minutes_value, overview.study.todayMinutes)
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s24)) {
            StatTile(stringResource(R.string.insights_cards_due), overview.cardsDue.toString())
            StatTile(stringResource(R.string.insights_due_next7), overview.dueLoad.total.toString())
            StatTile(
                stringResource(R.string.insights_assignments),
                overview.assignments?.open?.toString() ?: "—"
            )
        }
        if (overview.memory.now != null) {
            Text(
                stringResource(
                    R.string.insights_memory_now,
                    overview.memory.now?.let { pct(it) }.orEmpty(),
                    overview.memory.cards
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
        }
        Text(
            stringResource(
                R.string.insights_questions_tried,
                state.overall.attempted,
                state.overall.total,
                state.questions.sumOf { it.skipCount }
            ),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline
        )
        Text(
            stringResource(
                R.string.insights_streak,
                overview.study.streak,
                overview.study.weekMinutes,
                overview.study.sessionsToday
            ),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline
        )
        overview.assignments?.let {
            Text(
                stringResource(
                    R.string.insights_assignments_line,
                    it.overdue,
                    it.dueToday,
                    it.total
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
        }
    }

    SectionCard(stringResource(R.string.insights_heatmap_title)) {
        Text(
            stringResource(
                R.string.insights_heatmap_line,
                overview.activeDays,
                overview.studyMinutes
            ),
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
            stringResource(R.string.insights_heatmap_legend),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline
        )
    }

    if (overview.byCourse.isNotEmpty()) {
        SectionCard(stringResource(R.string.insights_by_course_title)) {
            val max = overview.byCourse.maxOfOrNull { it.second }?.coerceAtLeast(1) ?: 1
            overview.byCourse.forEach { row ->
                Text(row.first, style = MaterialTheme.typography.bodyMedium)
                Text(
                    pluralStringResource(R.plurals.insights_minutes, row.second, row.second),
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

    SectionCard(stringResource(R.string.insights_calibration_title)) {
        val calibration = state.calibration
        if (calibration.total == 0) {
            Text(
                stringResource(R.string.insights_calibration_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline
            )
        } else {
            Text(
                stringResource(R.string.insights_rated_attempts, calibration.total),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
            calibration.buckets.forEach { bucket ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        bucketText(bucket),
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        stringResource(
                            R.string.insights_accuracy_attempts,
                            bucket.accuracy?.let { pct(it) } ?: "—",
                            bucket.attempts
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
            }
            Text(
                pluralStringResource(
                    R.plurals.insights_unrated,
                    calibration.unrated.attempts,
                    calibration.unrated.attempts
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
        }
    }

    SectionCard(stringResource(R.string.insights_retention_title)) {
        val retention = state.retention
        if (retention.attempts == 0) {
            Text(
                stringResource(R.string.insights_retention_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline
            )
        } else {
            Text(
                stringResource(
                    R.string.insights_repeat_attempts,
                    retention.attempts,
                    retention.accuracy?.let { pct(it) } ?: "—"
                ),
                style = MaterialTheme.typography.bodyMedium
            )
            retention.weeks.filter { it.attempts > 0 }.forEach { week ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(weekLabel(week.start), modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    Text(
                        stringResource(
                            R.string.insights_accuracy_attempts,
                            week.accuracy?.let { pct(it) } ?: "—",
                            week.attempts
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
            }
        }
    }

    overview.exam?.let { exam ->
        SectionCard(stringResource(R.string.insights_next_exam)) {
            Text(
                if (exam.daysLeft == 0) stringResource(R.string.insights_exam_today_short)
                else pluralStringResource(R.plurals.insights_days_away, exam.daysLeft, exam.daysLeft),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
            Text(exam.course, style = MaterialTheme.typography.titleLarge)
            Text(
                stringResource(
                    R.string.insights_exam_line,
                    exam.readiness?.let { "$it%" } ?: "—",
                    exam.due,
                    exam.fresh,
                    exam.cardsDue
                ),
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                stringResource(
                    R.string.insights_topics_mastered,
                    exam.masteredTopics,
                    exam.declaredTopics,
                    exam.masteryPct.toString()
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
        }
    }

    Text(
        stringResource(R.string.insights_footer),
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
            stringResource(R.string.insights_progress_empty),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.outline
        )
        return
    }

    SectionCard(stringResource(R.string.insights_this_week)) {
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s24)) {
            StatTile(
                stringResource(R.string.insights_accuracy),
                progress.momentum?.current?.accuracy?.let { pct(it) } ?: "—"
            )
            StatTile(
                stringResource(R.string.insights_attempts),
                (progress.momentum?.current?.attempts ?: 0).toString()
            )
            StatTile(
                stringResource(R.string.insights_mastery),
                stringResource(
                    R.string.insights_mastery_of,
                    progress.mastery.mastered,
                    progress.mastery.total
                )
            )
        }
        val momentum = progress.momentum
        if (momentum != null) {
            Text(
                stringResource(
                    R.string.insights_momentum,
                    momentum.accuracyDelta?.let {
                        "${if (it > 0) "+" else ""}" +
                            stringResource(R.string.insights_points_delta, it)
                    } ?: stringResource(R.string.insights_first_week)
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
            Text(
                stringResource(
                    R.string.insights_active_days_delta,
                    momentum.current.activeDays,
                    momentum.attemptsDelta?.let {
                        "${if (it > 0) "+" else ""}" +
                            stringResource(R.string.insights_attempts_delta, it)
                    } ?: stringResource(R.string.insights_no_earlier_week)
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
        }
        Text(
            stringResource(R.string.insights_study_minutes_note),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline
        )
    }

    SectionCard(stringResource(R.string.insights_mastery_title)) {
        if (progress.scopes.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                FilterChip(selected = scope.isBlank(), onClick = { scope = "" }, label = { Text(stringResource(R.string.insights_all_questions)) })
                progress.scopes.forEach { value ->
                    FilterChip(selected = scope == value, onClick = { scope = value }, label = { Text(value) })
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            listOf(
                0 to R.string.insights_all_time,
                7 to R.string.insights_last_7,
                30 to R.string.insights_last_30
            ).forEach { (value, label) ->
                FilterChip(
                    selected = days == value,
                    onClick = { days = value },
                    label = { Text(stringResource(label)) }
                )
            }
        }
        val mastery = progress.mastery
        Text(
            if (mastery.total > 0) {
                stringResource(
                    R.string.insights_mastery_line,
                    mastery.tried,
                    mastery.total,
                    if (scope.isNotBlank()) stringResource(R.string.insights_scope_suffix, scope) else "",
                    if (progress.days > 0) stringResource(R.string.insights_days_suffix, progress.days) else ""
                )
            } else if (scope.isNotBlank()) {
                stringResource(R.string.insights_no_questions_scope, scope)
            } else stringResource(R.string.insights_no_question_notes),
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
            Text(trendLine(progress.trend), style = MaterialTheme.typography.labelMedium)
            mastery.bands.forEach { band ->
                if (band.count == 0) return@forEach
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(12.dp).clip(RoundedCornerShape(3.dp)).background(bandColor(band.id)))
                    Text(
                        bandText(band.id, progress.days > 0),
                        modifier = Modifier.weight(1f).padding(start = McqSpacing.s8),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        stringResource(R.string.insights_band_count, band.count, pct(band.pct)),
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
                        val bandLabel = bandText(band.id, progress.days > 0)
                        TextButton(onClick = {
                            onPracticeIds(
                                pool.map { it.id },
                                bandLabel + if (scope.isNotBlank()) " · $scope" else ""
                            )
                        }) { Text(stringResource(R.string.insights_practice)) }
                    }
                }
            }
            Text(
                stringResource(R.string.insights_pool_note),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
        }
    }

    SectionCard(stringResource(R.string.insights_weekly_title)) {
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            listOf(4, 8, 12).forEach { value ->
                FilterChip(
                    selected = weekCount == value,
                    onClick = { weekCount = value },
                    label = { Text(stringResource(R.string.insights_weeks_count, value)) }
                )
            }
        }
        progress.weeks.forEach { week ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(weekLabel(week.start), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Text(
                    stringResource(
                        R.string.insights_week_row,
                        week.attempts,
                        week.accuracy?.let { pct(it) } ?: "—",
                        week.activeDays
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline
                )
            }
        }
    }

    SectionCard(stringResource(R.string.insights_next_up)) {
        val next = progress.next
        val weak = next.weak
        if (weak != null) {
            Text(
                stringResource(R.string.insights_weakest_skill, weak.skill),
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                stringResource(R.string.insights_weak_accuracy, pct(weak.accuracy), weak.attempts),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
            Button(
                onClick = { onPracticeSkill(weak.skill) },
                modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
            ) { Text(stringResource(R.string.insights_practice_weakest)) }
        } else {
            Text(
                stringResource(R.string.insights_weak_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline
            )
        }
        Text(
            stringResource(R.string.insights_next_counts, next.due, next.fresh, next.hidden),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline
        )
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            if (next.due > 0) {
                OutlinedButton(onClick = { onPracticeMode(SessionMode.DUE, next.due, "Due review") }) {
                    Text(stringResource(R.string.insights_review_due, next.due))
                }
            }
            if (next.fresh > 0) {
                OutlinedButton(onClick = { onPracticeMode(SessionMode.UNSEEN, next.fresh, "New questions") }) {
                    Text(stringResource(R.string.insights_practice_new, next.fresh))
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
        stringResource(R.string.insights_concepts_note),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.outline
    )
    if (rows.isEmpty()) {
        Text(
            stringResource(R.string.insights_concepts_empty),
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
                    stringResource(
                        R.string.insights_concept_row,
                        row.questions,
                        row.correct,
                        row.attempts
                    )
                } else {
                    stringResource(R.string.insights_concept_untried, row.questions)
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
            LinearProgressIndicator(
                progress = { (row.accuracy ?: 0.0).toFloat() },
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                bandText(row.band, false),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
        }
    }
    Text(
        stringResource(R.string.insights_mastery_note),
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
    SectionCard(stringResource(R.string.insights_record_title)) {
        Text(
            stringResource(R.string.insights_record_body),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline
        )
        if (!record.hasConcepts) {
            Text(
                stringResource(R.string.insights_record_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline
            )
            return@SectionCard
        }
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s24)) {
            StatTile(stringResource(R.string.insights_notes), record.notes.toString())
            StatTile(stringResource(R.string.insights_concepts_stat), record.concepts.toString())
            StatTile(stringResource(R.string.insights_known), record.known.toString())
            StatTile(stringResource(R.string.insights_due), record.due.toString())
        }
        if (record.noteRows.isNotEmpty()) {
            Text(
                stringResource(R.string.insights_coverage_title),
                style = MaterialTheme.typography.titleSmall
            )
            record.noteRows.take(8).forEach { row ->
                Column(verticalArrangement = Arrangement.spacedBy(McqSpacing.s4)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(row.label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        Text(pct(row.coverage), style = MaterialTheme.typography.titleSmall)
                    }
                    Text(
                        stringResource(
                            R.string.insights_coverage_row,
                            row.known,
                            row.total,
                            row.tested,
                            row.due
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                    LinearProgressIndicator(progress = { row.coverage.toFloat() }, modifier = Modifier.fillMaxWidth())
                }
            }
        }
        if (record.misconceptions.isNotEmpty()) {
            Text(
                stringResource(R.string.insights_misconceptions),
                style = MaterialTheme.typography.titleSmall
            )
            record.misconceptions.forEach { row ->
                Text(row.label, style = MaterialTheme.typography.bodyMedium)
                val notesLabel = stringResource(R.string.insights_miss_line, row.count, row.notes)
                val concepts = if (row.concepts.isEmpty()) "" else " · ${row.concepts.joinToString(", ")}"
                Text(notesLabel + concepts, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
            }
        }
        if (record.weak.isNotEmpty()) {
            Text(
                stringResource(R.string.insights_revisit_title),
                style = MaterialTheme.typography.titleSmall
            )
            record.weak.forEach { concept ->
                Text(concept.label, style = MaterialTheme.typography.bodyMedium)
                if (concept.source == "question") {
                    Text(
                        stringResource(R.string.insights_from_question_note),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
                Text(
                    stringResource(R.string.insights_right, concept.correct, concept.attempts) +
                        (if (concept.lastError.isNotBlank()) " · " + tagText(concept.lastError).lowercase() else ""),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline
                )
            }
        }
        Text(
            stringResource(R.string.insights_record_note),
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
            stringResource(R.string.insights_error_empty),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.outline
        )
        return
    }
    Text(
        stringResource(R.string.insights_error_body),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.outline
    )
    TextButton(onClick = onExport, modifier = Modifier.heightIn(min = McqSpacing.touchMin)) {
        Text(stringResource(R.string.insights_export_sheet))
    }
    var showAll by remember { mutableStateOf(emptySet<String>()) }
    groups.forEach { group ->
        val groupTitle = if (group.type.isNotBlank()) group.type
        else stringResource(R.string.insights_no_reason)
        SectionCard(groupTitle) {
            Text(
                if (group.type.isNotBlank()) {
                    stringResource(R.string.insights_group_line, group.notes.size, group.total)
                } else stringResource(R.string.insights_group_line_simple, group.notes.size),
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
                    Text(stringResource(R.string.insights_show_all, group.notes.size))
                }
            }
            val sessionLabel = if (group.type.isNotBlank()) {
                stringResource(R.string.insights_missed_prefix, group.type)
            } else stringResource(R.string.insights_all_missed)
            OutlinedButton(
                onClick = {
                    onPracticeIds(group.notes.map { it.questionId }, sessionLabel)
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
            ) {
                Text(
                    if (group.type.isNotBlank()) {
                        stringResource(R.string.insights_practice_these, group.notes.size)
                    } else stringResource(R.string.insights_practice_all_missed)
                )
            }
        }
    }
}

private fun gradeGlance(grade: InsightsOverview.GradeSnapshot): String = when {
    grade.hasPractice -> grade.overallGrade
    grade.hasGradebook -> grade.gradebook.take(3).joinToString(" · ") { it.letter }
    else -> "—"
}

@Composable
private fun gradeGlanceHint(grade: InsightsOverview.GradeSnapshot): String = when {
    grade.hasPractice -> {
        val practice = stringResource(
            R.string.insights_practice_hint,
            grade.overallAccuracy?.let { pct(it) } ?: "—"
        )
        if (grade.gradedCourses > 0) {
            stringResource(R.string.insights_practice_hint_graded, practice, grade.gradedCourses)
        } else practice
    }
    grade.gradedCourses > 0 -> stringResource(R.string.insights_weighted_hint, grade.gradedCourses)
    else -> stringResource(R.string.insights_nothing_graded)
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

private val WEEK_FORMAT = DateTimeFormatter.ofPattern("MMM d", Locale.getDefault())

private fun weekLabel(start: String): String = runCatching {
    LocalDate.parse(start).format(WEEK_FORMAT)
}.getOrDefault(start)

@Composable
private fun bandText(id: String, windowed: Boolean): String = when (id) {
    "untried" -> if (windowed) stringResource(R.string.insights_band_untried_recent)
    else stringResource(R.string.insights_band_untried)
    "weak" -> stringResource(R.string.insights_band_weak)
    "developing" -> stringResource(R.string.insights_band_developing)
    "strong" -> stringResource(R.string.insights_band_strong)
    else -> stringResource(R.string.insights_band_mastered)
}

@Composable
private fun trendLine(trend: Insights.Trend): String {
    val data = Insights.trendData(trend)
    val first = data.args.getOrNull(0)?.toIntOrNull() ?: 0
    val second = data.args.getOrNull(1)?.toIntOrNull() ?: 0
    return when (data.code) {
        "none" -> stringResource(R.string.insights_trend_none, first)
        "same_window" -> stringResource(R.string.insights_trend_same_window, first)
        "same_all" -> stringResource(R.string.insights_trend_same_all, first)
        "up_window" -> stringResource(R.string.insights_trend_up_window, first, second)
        "up_all" -> stringResource(R.string.insights_trend_up_all, first, second)
        "down_window" -> stringResource(R.string.insights_trend_down_window, first, second)
        else -> stringResource(R.string.insights_trend_down_all, first, second)
    }
}

@Composable
private fun bucketText(bucket: Analytics.CalibrationBucket): String = when (bucket.id) {
    "guessing" -> stringResource(R.string.insights_bucket_guessing)
    "unsure" -> stringResource(R.string.insights_bucket_unsure)
    "confident" -> stringResource(R.string.insights_bucket_confident)
    "unrated" -> stringResource(R.string.insights_bucket_unrated)
    else -> bucket.label
}

@Composable
private fun tagText(tag: String): String {
    val res = when (KnowledgeRecord.tagKey(tag)) {
        "careless" -> R.string.insights_tag_careless
        "content_gap" -> R.string.insights_tag_content_gap
        "concept_gap" -> R.string.insights_tag_concept_gap
        "misread" -> R.string.insights_tag_misread
        "guessed" -> R.string.insights_tag_guessed
        "time" -> R.string.insights_tag_time
        "sign_error" -> R.string.insights_tag_sign_error
        "unit_error" -> R.string.insights_tag_unit_error
        "setup_error" -> R.string.insights_tag_setup_error
        "algebra_slip" -> R.string.insights_tag_algebra_slip
        "wrong_formula" -> R.string.insights_tag_wrong_formula
        "arithmetic_slip" -> R.string.insights_tag_arithmetic_slip
        "unnamed" -> R.string.insights_tag_unnamed
        else -> 0
    }
    return if (res == 0) KnowledgeRecord.tagLabel(tag) else stringResource(res)
}

@Composable
private fun healthCheckText(check: StudyWorkspace.HealthCheck): String {
    val values = check.values
    return when (check.id) {
        "grades" -> stringResource(R.string.study_check_grades)
        "lectures" -> stringResource(R.string.study_check_lectures)
        "attendance" -> if (values.size >= 4) {
            stringResource(R.string.study_check_attendance, values[0], values[1], values[2], values[3])
        } else check.text
        "tasks" -> if (values.isNotEmpty()) {
            val count = values[0].toIntOrNull() ?: 0
            pluralStringResource(R.plurals.study_check_tasks, count, count)
        } else check.text
        "exam" -> if (values.size >= 2) {
            stringResource(
                R.string.study_check_exam,
                values[0].toIntOrNull() ?: 0,
                values[1].toIntOrNull() ?: 0
            )
        } else check.text
        "folder" -> stringResource(R.string.study_check_folder)
        "clear" -> stringResource(R.string.study_check_clear)
        else -> check.text
    }
}
