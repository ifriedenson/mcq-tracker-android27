package com.mcq_tracker.ui.screens

import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.mcq_tracker.R

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mcq_tracker.domain.StudyWorkspace
import com.mcq_tracker.ui.StudyTab
import com.mcq_tracker.ui.StudyUi
import com.mcq_tracker.ui.StudyViewModel
import com.mcq_tracker.ui.components.SectionCard
import com.mcq_tracker.ui.tokens.McqSpacing
import java.time.LocalDate
import kotlin.math.roundToInt

/**
 * The core of the plugin's 21-tab Study workspace: the section picker and all
 * 21 tabs. Eleven were local from the start (Feynman, topic planner, study flow,
 * subjects, courses, tasks, time blocks, annotations, deep notes, vocabulary and
 * course health). Lectures, bookmarks, reading, recall, retention and citations
 * are local too; the quiz index, read aloud, AI feedback and PDF annotations are
 * stated boundaries, each with its own sentence, never a dead control.
 * Study Tools and Study statistics are separate screens, matching the plugin's
 * separate views, and are reachable here.
 */
private val STEP_KEYS = mapOf(
    "study_feynman_step_1" to R.string.study_feynman_step_1,
    "study_feynman_step_2" to R.string.study_feynman_step_2,
    "study_feynman_step_3" to R.string.study_feynman_step_3,
    "study_feynman_step_4" to R.string.study_feynman_step_4,
)

private val PROMPT_KEYS = mapOf(
    "study_feynman_prompt_1" to R.string.study_feynman_prompt_1,
    "study_feynman_prompt_2" to R.string.study_feynman_prompt_2,
    "study_feynman_prompt_3" to R.string.study_feynman_prompt_3,
    "study_feynman_prompt_4" to R.string.study_feynman_prompt_4,
)

private val SCORE_KEYS = mapOf(
    "study_clarity" to R.string.study_clarity,
    "study_accuracy" to R.string.study_accuracy,
    "study_simplicity" to R.string.study_simplicity,
)

private val TAB_KEYS = mapOf(
    "study_tab_feynman" to R.string.study_tab_feynman,
    "study_tab_planner" to R.string.study_tab_planner,
    "study_tab_flow" to R.string.study_tab_flow,
    "study_tab_subjects" to R.string.study_tab_subjects,
    "study_tab_courses" to R.string.study_tab_courses,
    "study_tab_tasks" to R.string.study_tab_tasks,
    "study_tab_time_blocks" to R.string.study_tab_time_blocks,
    "study_tab_annotations" to R.string.study_tab_annotations,
    "study_tab_deep_notes" to R.string.study_tab_deep_notes,
    "study_tab_vocabulary" to R.string.study_tab_vocabulary,
    "study_tab_health" to R.string.study_tab_health,
    "study_tab_lectures" to R.string.study_tab_lectures,
    "study_tab_quiz_index" to R.string.study_tab_quiz_index,
    "study_tab_bookmarks" to R.string.study_tab_bookmarks,
    "study_tab_reading" to R.string.study_tab_reading,
    "study_tab_recall" to R.string.study_tab_recall,
    "study_tab_retention" to R.string.study_tab_retention,
    "study_tab_citations" to R.string.study_tab_citations,
    "study_tab_read_aloud" to R.string.study_tab_read_aloud,
    "study_tab_ai_feedback" to R.string.study_tab_ai_feedback,
    "study_tab_pdf_annotations" to R.string.study_tab_pdf_annotations,
)

@Composable
private fun tabLabel(tab: StudyTab): String = stringResource(TAB_KEYS.getValue(tab.label))

@Composable
fun StudyScreen(state: StudyUi, vm: StudyViewModel, onOpenTools: () -> Unit, onOpenStats: () -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(McqSpacing.s16),
        verticalArrangement = Arrangement.spacedBy(McqSpacing.s12)
    ) {
        Text(stringResource(R.string.study_workspace_title), style = MaterialTheme.typography.displayLarge)
        Text(
            stringResource(R.string.study_intro),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.outline
        )
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            OutlinedButton(onClick = onOpenTools, modifier = Modifier.weight(1f).heightIn(min = McqSpacing.touchMin)) {
                Text(stringResource(R.string.study_open_tools))
            }
            OutlinedButton(onClick = onOpenStats, modifier = Modifier.weight(1f).heightIn(min = McqSpacing.touchMin)) {
                Text(stringResource(R.string.study_open_stats))
            }
        }
        if (state.message.isNotBlank()) {
            Card(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(McqSpacing.s12), verticalAlignment = Alignment.CenterVertically) {
                    Text(state.message, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    TextButton(onClick = vm::clearMessage) { Text(stringResource(R.string.study_dismiss)) }
                }
            }
        }
        ScrollableTabRow(selectedTabIndex = state.tab.ordinal, edgePadding = 0.dp) {
            StudyTab.entries.forEach { tab ->
                Tab(
                    selected = state.tab == tab,
                    onClick = { vm.selectTab(tab) },
                    text = { Text(tabLabel(tab)) }
                )
            }
        }
        when (state.tab) {
            StudyTab.FEYNMAN -> FeynmanSection(state, vm)
            StudyTab.PLANNER -> PlannerSection(state, vm)
            StudyTab.FLOW -> FlowSection(state, vm)
            StudyTab.SUBJECTS -> SubjectsSection(state, vm)
            StudyTab.COURSES -> CoursesSection(state, vm)
            StudyTab.TASKS -> TasksSection(state, vm)
            StudyTab.TIME_BLOCKS -> TimeBlocksSection(state, vm)
            StudyTab.ANNOTATIONS -> AnnotationsSection(state, vm)
            StudyTab.DEEP_NOTES -> DeepNotesSection(state, vm)
            StudyTab.VOCABULARY -> VocabularySection(state, vm)
            StudyTab.HEALTH -> CourseHealthSection(state, vm)
            StudyTab.LECTURES -> LecturesSection(state)
            StudyTab.QUIZ_INDEX -> QuizIndexSection()
            StudyTab.BOOKMARKS -> BookmarksSection(state, vm)
            StudyTab.READING -> ReadingSection(state, vm)
            StudyTab.RECALL -> RecallSection(state)
            StudyTab.RETENTION -> RetentionSection(state)
            StudyTab.CITATIONS -> CitationsSection(state, vm)
            StudyTab.READ_ALOUD -> BoundarySection(R.string.study_read_aloud_card, R.string.study_read_aloud_body)
            StudyTab.AI_FEEDBACK -> BoundarySection(R.string.study_ai_feedback_card, R.string.study_ai_feedback_body)
            StudyTab.PDF_ANNOTATIONS -> BoundarySection(
                R.string.study_pdf_annotations_card,
                R.string.study_pdf_annotations_body
            )
        }
    }
}

@Composable
private fun FeynmanSection(state: StudyUi, vm: StudyViewModel) {
    val topic = state.draft("feynman.topic")
    val course = state.draft("feynman.course")
    SectionCard(stringResource(R.string.study_feynman_start_title)) {
        Text(
            stringResource(R.string.study_feynman_start_body),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.outline
        )
        OutlinedTextField(topic, { vm.setDraft("feynman.topic", it) }, label = { Text(stringResource(R.string.study_concept)) }, placeholder = { Text(stringResource(R.string.study_concept_hint)) }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(course, { vm.setDraft("feynman.course", it) }, label = { Text(stringResource(R.string.study_course)) }, placeholder = { Text(stringResource(R.string.study_course_hint)) }, modifier = Modifier.fillMaxWidth())
        Button(
            onClick = { vm.startFeynman(topic, course) },
            modifier = Modifier.heightIn(min = McqSpacing.touchMin)
        ) { Text(stringResource(R.string.study_start_cycle)) }
    }

    val sessions = StudyWorkspace.savedFeynman(state.workspace.feynman)
    if (sessions.isEmpty()) {
        EmptyState(
            stringResource(R.string.study_feynman_empty_title),
            listOf(
                stringResource(R.string.study_feynman_empty_1),
                stringResource(R.string.study_feynman_empty_2),
                stringResource(R.string.study_feynman_empty_3)
            )
        )
        return
    }
    val active = sessions.firstOrNull { it.id == state.activeSessionId } ?: sessions.first()
    val scores = active.scores
    val clarityKey = "feynman.score.${active.id}.clarity"
    val accuracyKey = "feynman.score.${active.id}.accuracy"
    val simplicityKey = "feynman.score.${active.id}.simplicity"
    val clarity = state.drafts[clarityKey]?.toIntOrNull() ?: if (scores.clarity > 0) scores.clarity else 3
    val accuracy = state.drafts[accuracyKey]?.toIntOrNull() ?: if (scores.accuracy > 0) scores.accuracy else 3
    val simplicity = state.drafts[simplicityKey]?.toIntOrNull() ?: if (scores.simplicity > 0) scores.simplicity else 3

    if (active.completed) {
        val average = StudyWorkspace.feynmanAverage(active.scores)
        val weak = StudyWorkspace.feynmanWeakPoints(active.scores)
        SectionCard(active.topic) {
            Text(
                stringResource(
                    R.string.study_course_complete,
                    active.course.ifBlank { stringResource(R.string.study_no_course) }
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
            Text(
                stringResource(R.string.study_average_score, formatOne(average)),
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                if (weak.isEmpty()) stringResource(R.string.study_no_weak)
                else {
                    val names = ArrayList<String>()
                    for (dimension in weak) {
                        val at = listOf("clarity", "accuracy", "simplicity").indexOf(dimension)
                        names += stringResource(SCORE_KEYS.getValue(StudyWorkspace.SCORE_LABELS[at]))
                    }
                    stringResource(R.string.study_review_weak, names.joinToString(", "))
                },
                style = MaterialTheme.typography.bodyMedium
            )
            OutlinedButton(onClick = { vm.reopenFeynman(active.id) }) {
                Text(stringResource(R.string.study_open_editing))
            }
        }
    } else {
        val step = active.step.coerceIn(0, StudyWorkspace.FEYNMAN_STEPS.lastIndex)
        val key = StudyWorkspace.feynmanStepKey(step)
        val answerKey = "feynman.answer.${active.id}.$step"
        val answer = state.drafts[answerKey] ?: active.answers[key].orEmpty()
        SectionCard(active.topic) {
            Text(
                stringResource(
                    R.string.study_step_line,
                    active.course.ifBlank { stringResource(R.string.study_no_course) },
                    step + 1,
                    StudyWorkspace.FEYNMAN_STEPS.size
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
            Text(
                stringResource(
                    R.string.study_step_title,
                    step + 1,
                    stringResource(STEP_KEYS.getValue(StudyWorkspace.FEYNMAN_STEPS[step]))
                ),
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                stringResource(PROMPT_KEYS.getValue(StudyWorkspace.FEYNMAN_PROMPTS[step])),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline
            )
            OutlinedTextField(
                answer,
                { vm.setDraft(answerKey, it) },
                label = { Text(stringResource(R.string.study_feynman_answer)) },
                placeholder = { Text(stringResource(R.string.study_feynman_answer_hint)) },
                minLines = 6,
                modifier = Modifier.fillMaxWidth()
            )
            if (step == StudyWorkspace.FEYNMAN_STEPS.lastIndex) {
                Text(stringResource(R.string.study_score_title), style = MaterialTheme.typography.titleSmall)
                ScorePicker(stringResource(R.string.study_clarity), clarity) { vm.setDraft(clarityKey, it.toString()) }
                ScorePicker(stringResource(R.string.study_accuracy), accuracy) {
                    vm.setDraft(accuracyKey, it.toString())
                }
                ScorePicker(stringResource(R.string.study_simplicity), simplicity) {
                    vm.setDraft(simplicityKey, it.toString())
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                if (step > 0) {
                    OutlinedButton(onClick = { vm.goBackFeynman(active.id, answer) }) {
                        Text(stringResource(R.string.study_back))
                    }
                }
                Button(
                    onClick = {
                        vm.advanceFeynman(
                            active.id,
                            answer,
                            StudyWorkspace.scores(clarity, accuracy, simplicity)
                        )
                    },
                    modifier = Modifier.heightIn(min = McqSpacing.touchMin)
                ) {
                    Text(
                        if (step == StudyWorkspace.FEYNMAN_STEPS.lastIndex) stringResource(R.string.study_finish_score)
                        else stringResource(R.string.study_next_step)
                    )
                }
            }
        }
    }

    SectionCard(stringResource(R.string.study_saved_cycles)) {
        sessions.forEach { session ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(session.topic, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                    val average = StudyWorkspace.feynmanAverage(session.scores)
                    Text(
                        (if (session.course.isBlank()) "" else session.course + " · ") +
                            (if (session.completed) stringResource(R.string.study_complete)
                            else stringResource(
                                R.string.study_step_short,
                                session.step + 1,
                                StudyWorkspace.FEYNMAN_STEPS.size
                            )) +
                            if (average > 0) stringResource(R.string.study_score_suffix, formatOne(average)) else "",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
                TextButton(onClick = { vm.openSession(session.id) }) {
                    Text(
                        if (session.id == active.id) stringResource(R.string.study_open)
                        else stringResource(R.string.study_review)
                    )
                }
                TextButton(onClick = { vm.deleteFeynman(session.id) }) {
                    Text(stringResource(R.string.study_delete))
                }
            }
        }
    }
}

@Composable
private fun ScorePicker(label: String, value: Int, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s4)) {
            for (score in 1..5) {
                FilterChip(
                    selected = value == score,
                    onClick = { onChange(score) },
                    label = { Text("$score") }
                )
            }
        }
    }
}

@Composable
private fun PlannerSection(state: StudyUi, vm: StudyViewModel) {
    val course = state.draft("planner.course")
    val exam = state.draft("planner.exam")
    val buffer = state.drafts["planner.buffer"] ?: "2"
    val target = state.drafts["planner.target"] ?: "3"
    val topics = state.draft("planner.topics")
    val plans = state.workspace.plans.sortedBy { it.examDate.ifEmpty { "9999-12-31" } }
    SectionCard(stringResource(R.string.study_new_plan)) {
        Text(
            stringResource(R.string.study_plan_body),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.outline
        )
        OutlinedTextField(course, { vm.setDraft("planner.course", it) }, label = { Text(stringResource(R.string.study_course)) }, placeholder = { Text(stringResource(R.string.study_course_hint)) }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(
            exam,
            { vm.setDraft("planner.exam", it) },
            label = { Text(stringResource(R.string.study_exam_date)) },
            modifier = Modifier.fillMaxWidth()
        )
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            OutlinedTextField(buffer, { vm.setDraft("planner.buffer", it) }, label = { Text(stringResource(R.string.study_buffer_days)) }, modifier = Modifier.weight(1f))
            OutlinedTextField(target, { vm.setDraft("planner.target", it) }, label = { Text(stringResource(R.string.study_passes_per_topic)) }, modifier = Modifier.weight(1f))
        }
        OutlinedTextField(
            topics,
            { vm.setDraft("planner.topics", it) },
            label = { Text(stringResource(R.string.study_topics_label)) },
            placeholder = { Text(stringResource(R.string.study_topics_hint)) },
            minLines = 4,
            modifier = Modifier.fillMaxWidth()
        )
        Button(
            onClick = { vm.createPlan(course, exam, buffer, target, topics) },
            modifier = Modifier.heightIn(min = McqSpacing.touchMin)
        ) { Text(stringResource(R.string.study_create_plan)) }
    }

    if (plans.isEmpty()) {
        EmptyState(
            stringResource(R.string.study_plan_empty_title),
            listOf(
                stringResource(R.string.study_plan_empty_1),
                stringResource(R.string.study_plan_empty_2),
                stringResource(R.string.study_plan_empty_3)
            )
        )
        return
    }
    val plan = plans.firstOrNull { it.id == state.activePlanId } ?: plans.first()
    val summary = StudyWorkspace.planSummary(plan, LocalDate.now().toString())
    SectionCard(plan.course) {
        Text(
            pluralStringResource(
                R.plurals.study_days_left,
                summary.allocation.daysLeft.toInt(),
                summary.allocation.daysLeft
            ) +
                if (summary.allocation.examDate.isNotEmpty()) {
                    stringResource(R.string.study_exam_suffix, summary.allocation.examDate)
                } else "",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline
        )
        Text(
            stringResource(
                R.string.study_passes_line,
                summary.progress.passes,
                summary.progress.target,
                summary.allocation.bufferDays
            ),
            style = MaterialTheme.typography.titleMedium
        )
        LinearProgressIndicator(
            progress = { summary.progress.percent / 100f },
            modifier = Modifier.fillMaxWidth()
        )
        if (summary.allocation.examDate.isNotEmpty() && summary.progress.percent < 100) {
            Text(
                summary.nextDay?.let {
                    stringResource(R.string.study_next_allocation, it.date, it.topics.joinToString(", "))
                } ?: stringResource(R.string.study_no_day),
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }

    val newTopic = state.draft("planner.newTopic")
    val newTarget = state.drafts["planner.newTarget"] ?: plan.targetPasses.toString()
    SectionCard(stringResource(R.string.study_add_topic_title)) {
        OutlinedTextField(
            newTopic,
            { vm.setDraft("planner.newTopic", it) },
            label = { Text(stringResource(R.string.study_add_topic)) },
            placeholder = { Text(stringResource(R.string.study_add_topic_hint)) },
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            newTarget,
            { vm.setDraft("planner.newTarget", it) },
            label = { Text(stringResource(R.string.study_target_passes)) },
            modifier = Modifier.fillMaxWidth()
        )
        Button(onClick = { vm.addTopic(plan.id, newTopic, newTarget) }) {
            Text(stringResource(R.string.study_add_topic))
        }
    }

    SectionCard(stringResource(R.string.study_topics)) {
        if (plan.topics.isEmpty()) {
            Text(stringResource(R.string.study_no_topics), style = MaterialTheme.typography.bodyMedium)
        }
        plan.topics.forEach { topic ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(topic.name, style = MaterialTheme.typography.bodyLarge)
                    Text(
                        stringResource(R.string.study_topic_passes, topic.passes, topic.targetPasses),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                    LinearProgressIndicator(
                        progress = { if (topic.targetPasses > 0) topic.passes.toFloat() / topic.targetPasses else 0f },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (topic.passes < topic.targetPasses) {
                    TextButton(onClick = { vm.addPass(plan.id, topic.id) }) {
                        Text(stringResource(R.string.study_add_pass))
                    }
                }
                TextButton(onClick = { vm.removeTopic(plan.id, topic.id) }) {
                    Text(stringResource(R.string.study_remove))
                }
            }
        }
    }

    SectionCard(stringResource(R.string.study_allocation)) {
        if (summary.allocation.days.isEmpty()) {
            Text(stringResource(R.string.study_no_days), style = MaterialTheme.typography.bodyMedium)
        } else {
            summary.allocation.days.take(14).forEach { day ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(McqSpacing.s12)) {
                    Text(day.date, style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
                    Text(
                        if (day.topics.isEmpty()) stringResource(R.string.study_free)
                        else day.topics.joinToString(", "),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(2f)
                    )
                }
            }
            if (summary.allocation.days.size > 14) {
                Text(
                    stringResource(R.string.study_more_days, summary.allocation.days.size - 14),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline
                )
            }
        }
    }

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(McqSpacing.s12), verticalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            Text(stringResource(R.string.study_switch_plan), style = MaterialTheme.typography.titleSmall)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                plans.forEach { entry ->
                    FilterChip(
                        selected = entry.id == plan.id,
                        onClick = { vm.openPlan(entry.id) },
                        label = {
                            Text(
                                if (entry.id == plan.id) stringResource(R.string.study_plan_open, entry.course)
                                else entry.course
                            )
                        }
                    )
                }
            }
            TextButton(onClick = { vm.deletePlan(plan.id) }) {
                Text(stringResource(R.string.study_delete_plan))
            }
        }
    }
}

@Composable
private fun SubjectsSection(state: StudyUi, vm: StudyViewModel) {
    val name = state.draft("subjects.name")
    val folder = state.draft("subjects.folder")
    val color = state.drafts["subjects.color"] ?: "#7c9cf5"
    SectionCard(stringResource(R.string.study_add_subject_title)) {
        OutlinedTextField(
            name,
            { vm.setDraft("subjects.name", it) },
            label = { Text(stringResource(R.string.study_subject)) },
            placeholder = { Text(stringResource(R.string.study_course_hint)) },
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            folder,
            { vm.setDraft("subjects.folder", it) },
            label = { Text(stringResource(R.string.study_folder)) },
            placeholder = { Text(stringResource(R.string.study_folder_hint)) },
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            color,
            { vm.setDraft("subjects.color", it) },
            label = { Text(stringResource(R.string.study_color)) },
            placeholder = { Text("#7c9cf5") },
            modifier = Modifier.fillMaxWidth()
        )
        Button(onClick = { vm.addSubject(name, folder, color) }) {
            Text(stringResource(R.string.study_add_subject))
        }
    }

    val subjects = state.workspace.subjects
    if (subjects.isEmpty()) {
        EmptyState(
            stringResource(R.string.study_subjects_empty_title),
            listOf(
                stringResource(R.string.study_subjects_empty_1),
                stringResource(R.string.study_subjects_empty_2),
                stringResource(R.string.study_subjects_empty_3)
            )
        )
        return
    }

    val filter = state.draft("subjects.filter")
    SectionCard(stringResource(R.string.study_subjects)) {
        OutlinedTextField(
            filter,
            { vm.setDraft("subjects.filter", it) },
            label = { Text(stringResource(R.string.study_search_subjects)) },
            modifier = Modifier.fillMaxWidth()
        )
        val rows = StudyWorkspace.subjectRows(state.workspace).filter {
            "${it.subject.name} ${it.subject.folder} ${it.subject.projects.joinToString(" ") { project -> project.title }}"
                .lowercase()
                .contains(filter.lowercase())
        }
        if (rows.isEmpty()) {
            Text(stringResource(R.string.study_no_match), style = MaterialTheme.typography.bodyMedium)
        }
        rows.forEach { row ->
            val subject = row.subject
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(12.dp).background(parseColor(subject.color), CircleShape))
                Text(subject.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f).padding(start = McqSpacing.s8))
                TextButton(onClick = { vm.deleteSubject(subject.id) }) { Text(stringResource(R.string.study_delete)) }
            }
            Text(
                stringResource(R.string.study_subject_line, row.absences, row.openProjects) +
                    if (subject.folder.isNotBlank()) {
                        stringResource(R.string.study_folder_suffix, subject.folder)
                    } else "",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
            row.nextProject?.let {
                Text(
                    stringResource(R.string.study_next_project, it.title, it.due),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline
                )
            }
            subject.projects.take(8).forEach { project ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        (if (project.done) "✓" else "○") + " " + project.title +
                            if (project.due.isNotBlank()) stringResource(R.string.study_project_due, project.due) else "",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = { vm.toggleProject(subject.id, project.id) }) {
                        Text(
                            if (project.done) stringResource(R.string.study_reopen)
                            else stringResource(R.string.study_done)
                        )
                    }
                    TextButton(onClick = { vm.deleteProject(subject.id, project.id) }) { Text(stringResource(R.string.study_delete)) }
                }
            }
        }
    }

    var projectSubject by remember(subjects) { mutableStateOf(subjects.first().id) }
    val projectTitle = state.draft("subjects.projectTitle")
    val projectDue = state.draft("subjects.projectDue")
    SectionCard(stringResource(R.string.study_add_project_title)) {
        Text(
            stringResource(R.string.study_project_body),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.outline
        )
        SubjectChoice(subjects, projectSubject) { projectSubject = it }
        OutlinedTextField(
            projectTitle,
            { vm.setDraft("subjects.projectTitle", it) },
            label = { Text(stringResource(R.string.study_project)) },
            placeholder = { Text(stringResource(R.string.study_project_hint)) },
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            projectDue,
            { vm.setDraft("subjects.projectDue", it) },
            label = { Text(stringResource(R.string.study_due_optional)) },
            modifier = Modifier.fillMaxWidth()
        )
        Button(onClick = { vm.addProject(projectSubject, projectTitle, projectDue) }) {
            Text(stringResource(R.string.study_add_project))
        }
    }

    var absenceSubject by remember(subjects) { mutableStateOf(subjects.first().name) }
    val absenceDate = state.drafts["subjects.absenceDate"] ?: LocalDate.now().toString()
    val absenceReason = state.draft("subjects.absenceReason")
    SectionCard(stringResource(R.string.study_log_absence_title)) {
        SubjectChoice(subjects, absenceSubject, useName = true) { absenceSubject = it }
        OutlinedTextField(
            absenceDate,
            { vm.setDraft("subjects.absenceDate", it) },
            label = { Text(stringResource(R.string.study_date_iso)) },
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            absenceReason,
            { vm.setDraft("subjects.absenceReason", it) },
            label = { Text(stringResource(R.string.study_reason_optional)) },
            modifier = Modifier.fillMaxWidth()
        )
        Button(onClick = { vm.addAbsence(absenceSubject, absenceDate, absenceReason) }) {
            Text(stringResource(R.string.study_add_absence))
        }
    }

    val absences = state.workspace.absences.sortedByDescending { it.date }
    if (absences.isNotEmpty()) {
        SectionCard(stringResource(R.string.study_absences)) {
            absences.take(12).forEach { absence ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("${absence.subject} · ${absence.date}", style = MaterialTheme.typography.bodyMedium)
                        if (absence.reason.isNotBlank()) {
                            Text(absence.reason, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                        }
                    }
                    TextButton(onClick = { vm.deleteAbsence(absence.id) }) { Text(stringResource(R.string.study_delete)) }
                }
            }
        }
    }
    Text(
        stringResource(R.string.study_lecture_boundary),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.outline
    )
}

@Composable
private fun SubjectChoice(
    subjects: List<StudyWorkspace.Subject>,
    selected: String,
    useName: Boolean = false,
    onSelect: (String) -> Unit
) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
        subjects.forEach { subject ->
            val value = if (useName) subject.name else subject.id
            FilterChip(
                selected = selected == value,
                onClick = { onSelect(value) },
                label = { Text(subject.name) }
            )
        }
    }
}

@Composable
private fun CoursesSection(state: StudyUi, vm: StudyViewModel) {
    val gradeCourse = state.draft("courses.gradeCourse")
    val gradeTitle = state.draft("courses.gradeTitle")
    val gradeScore = state.draft("courses.gradeScore")
    val gradeWeight = state.drafts["courses.gradeWeight"] ?: "1"
    val gradeDate = state.drafts["courses.gradeDate"] ?: LocalDate.now().toString()
    SectionCard(stringResource(R.string.study_add_grade_title)) {
        Text(
            stringResource(R.string.study_grade_body),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.outline
        )
        OutlinedTextField(
            gradeCourse,
            { vm.setDraft("courses.gradeCourse", it) },
            label = { Text(stringResource(R.string.study_course)) },
            placeholder = { Text(stringResource(R.string.study_course_hint)) },
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            gradeTitle,
            { vm.setDraft("courses.gradeTitle", it) },
            label = { Text(stringResource(R.string.study_grade_item)) },
            placeholder = { Text(stringResource(R.string.study_grade_item_hint)) },
            modifier = Modifier.fillMaxWidth()
        )
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            OutlinedTextField(
                gradeScore,
                { vm.setDraft("courses.gradeScore", it) },
                label = { Text(stringResource(R.string.study_score)) },
                placeholder = { Text("85") },
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                gradeWeight,
                { vm.setDraft("courses.gradeWeight", it) },
                label = { Text(stringResource(R.string.study_weight)) },
                placeholder = { Text("1") },
                modifier = Modifier.weight(1f)
            )
        }
        OutlinedTextField(
            gradeDate,
            { vm.setDraft("courses.gradeDate", it) },
            label = { Text(stringResource(R.string.study_date)) },
            modifier = Modifier.fillMaxWidth()
        )
        Button(onClick = { vm.addGrade(gradeCourse, gradeTitle, gradeScore, gradeWeight, gradeDate) }) {
            Text(stringResource(R.string.study_add_grade))
        }
    }

    val lectureCourse = state.draft("courses.lectureCourse")
    val lectureDate = state.drafts["courses.lectureDate"] ?: LocalDate.now().toString()
    val lectureTitle = state.draft("courses.lectureTitle")
    val lectureTopics = state.draft("courses.lectureTopics")
    SectionCard(stringResource(R.string.study_log_lecture_title)) {
        Text(
            stringResource(R.string.study_lecture_body),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.outline
        )
        OutlinedTextField(
            lectureCourse,
            { vm.setDraft("courses.lectureCourse", it) },
            label = { Text(stringResource(R.string.study_course)) },
            placeholder = { Text(stringResource(R.string.study_course_hint)) },
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            lectureDate,
            { vm.setDraft("courses.lectureDate", it) },
            label = { Text(stringResource(R.string.study_date)) },
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            lectureTitle,
            { vm.setDraft("courses.lectureTitle", it) },
            label = { Text(stringResource(R.string.study_lecture_title)) },
            placeholder = { Text(stringResource(R.string.study_lecture_hint)) },
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            lectureTopics,
            { vm.setDraft("courses.lectureTopics", it) },
            label = { Text(stringResource(R.string.study_topics_optional)) },
            minLines = 2,
            modifier = Modifier.fillMaxWidth()
        )
        Button(onClick = { vm.addLecture(lectureCourse, lectureDate, lectureTitle, lectureTopics) }) {
            Text(stringResource(R.string.study_add_lecture))
        }
    }

    val dashboard = StudyWorkspace.courseDashboard(state.workspace)
    if (dashboard.isEmpty()) {
        EmptyState(
            stringResource(R.string.study_courses_empty_title),
            listOf(
                stringResource(R.string.study_courses_empty_1),
                stringResource(R.string.study_courses_empty_2),
                stringResource(R.string.study_courses_empty_3)
            )
        )
        Text(stringResource(R.string.study_courses_empty_body), style = MaterialTheme.typography.bodyMedium)
        return
    }
    val grades = state.workspace.grades
    val totalWeight = grades.sumOf { it.weight }
    val overall = if (totalWeight > 0) (grades.sumOf { it.score * it.weight } / totalWeight * 10).roundToInt() / 10.0 else 0.0
    Card(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(McqSpacing.s12), horizontalArrangement = Arrangement.spacedBy(McqSpacing.s16)) {
            CourseStat(dashboard.size.toString(), stringResource(R.string.study_stat_courses))
            CourseStat(grades.size.toString(), stringResource(R.string.study_stat_grades))
            CourseStat(
                if (totalWeight > 0) stringResource(R.string.study_percent, overall.toString()) else "—",
                stringResource(R.string.study_stat_average)
            )
            CourseStat(
                dashboard.count { it.graded }.toString(),
                stringResource(R.string.study_stat_graded)
            )
        }
    }
    dashboard.forEach { course ->
        SectionCard(course.name) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(12.dp).background(parseColor(course.color), CircleShape))
                Text(
                    if (course.graded) stringResource(R.string.study_letter_pct, course.letter, course.weighted)
                    else stringResource(R.string.study_no_grades),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(start = McqSpacing.s8)
                )
            }
            Text(
                stringResource(R.string.study_course_line, course.lectures, course.absences) +
                    (course.attendance?.let { stringResource(R.string.study_attendance_suffix, it) } ?: "") +
                    if (course.folder.isNotBlank()) {
                        stringResource(R.string.study_folder_suffix, course.folder)
                    } else "",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
            course.lastLecture?.let {
                Text(
                    stringResource(R.string.study_last_lecture, it.date, it.title),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline
                )
            }
            course.grades.take(8).forEach { grade ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            stringResource(R.string.study_grade_row, grade.title, grade.score),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            stringResource(
                                R.string.study_grade_meta,
                                grade.date.ifBlank { stringResource(R.string.study_no_date) },
                                grade.weight
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.outline
                        )
                    }
                    TextButton(onClick = { vm.deleteGrade(grade.id) }) { Text(stringResource(R.string.study_delete)) }
                }
            }
        }
    }
    val lectures = state.workspace.lectures.sortedByDescending { it.date }
    if (lectures.isNotEmpty()) {
        SectionCard(stringResource(R.string.study_lecture_log)) {
            lectures.take(12).forEach { lecture ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("${lecture.course} · ${lecture.date}", style = MaterialTheme.typography.bodyMedium)
                        Text(lecture.title, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                    }
                    TextButton(onClick = { vm.deleteLecture(lecture.id) }) { Text(stringResource(R.string.study_delete)) }
                }
            }
        }
    }
    Text(
        stringResource(R.string.study_class_boundary),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.outline
    )
}

@Composable
private fun CourseStat(value: String, label: String) {
    Column {
        Text(value, style = MaterialTheme.typography.titleMedium)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
    }
}

@Composable
private fun TasksSection(state: StudyUi, vm: StudyViewModel) {
    val title = state.draft("tasks.title")
    val course = state.draft("tasks.course")
    val due = state.drafts["tasks.due"] ?: LocalDate.now().toString()
    val time = state.draft("tasks.time")
    val repeat = state.draft("tasks.repeat")
    val tags = state.draft("tasks.tags")
    SectionCard(stringResource(R.string.study_add_task_title)) {
        Text(
            stringResource(R.string.study_task_body),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.outline
        )
        OutlinedTextField(
            title,
            { vm.setDraft("tasks.title", it) },
            label = { Text(stringResource(R.string.study_task)) },
            placeholder = { Text(stringResource(R.string.study_task_hint)) },
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(course, { vm.setDraft("tasks.course", it) }, label = { Text(stringResource(R.string.study_course)) }, placeholder = { Text(stringResource(R.string.study_course_hint)) }, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            OutlinedTextField(
                due,
                { vm.setDraft("tasks.due", it) },
                label = { Text(stringResource(R.string.study_due)) },
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                time,
                { vm.setDraft("tasks.time", it) },
                label = { Text(stringResource(R.string.study_time_hhmm)) },
                modifier = Modifier.weight(1f)
            )
        }
        OutlinedTextField(
            repeat,
            { vm.setDraft("tasks.repeat", it) },
            label = { Text(stringResource(R.string.study_repeat)) },
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            tags,
            { vm.setDraft("tasks.tags", it) },
            label = { Text(stringResource(R.string.study_tags_optional)) },
            placeholder = { Text(stringResource(R.string.study_tags_hint)) },
            modifier = Modifier.fillMaxWidth()
        )
        Button(onClick = { vm.addTask(title, course, due, tags, time, repeat) }) {
            Text(stringResource(R.string.study_add_task))
        }
    }

    val tagFrom = state.draft("tasks.tagFrom")
    val tagTo = state.draft("tasks.tagTo")
    val usage = StudyWorkspace.tagUsage(state.workspace.tasks)
    SectionCard(stringResource(R.string.study_rename_tag_title)) {
        Text(
            stringResource(R.string.study_rename_tag_body),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.outline
        )
        Text(
            if (usage.isEmpty()) stringResource(R.string.study_no_tags)
            else {
                val parts = ArrayList<String>()
                for (entry in usage.take(12)) {
                    parts += stringResource(R.string.study_tag_count, entry.tag, entry.count)
                }
                stringResource(R.string.study_tags_in_use, parts.joinToString(" · "))
            },
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline
        )
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            OutlinedTextField(
                tagFrom,
                { vm.setDraft("tasks.tagFrom", it) },
                label = { Text(stringResource(R.string.study_tag_from)) },
                placeholder = {
                    Text(
                        if (usage.isEmpty()) stringResource(R.string.study_tag_from_hint)
                        else "#${usage.first().tag}"
                    )
                },
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                tagTo,
                { vm.setDraft("tasks.tagTo", it) },
                label = { Text(stringResource(R.string.study_tag_to)) },
                placeholder = { Text(stringResource(R.string.study_tag_to_hint)) },
                modifier = Modifier.weight(1f)
            )
        }
        Button(onClick = { vm.renameTaskTag(tagFrom, tagTo) }) {
            Text(stringResource(R.string.study_rename_tag))
        }
    }

    val genOpen = state.drafts["tasks.genOpen"] == "1"
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(McqSpacing.s12), verticalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.study_gen_title),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = { vm.setDraft("tasks.genOpen", if (genOpen) "0" else "1") }) {
                    Text(
                        if (genOpen) stringResource(R.string.study_close)
                        else stringResource(R.string.study_open)
                    )
                }
            }
            if (genOpen) {
                val genCourse = state.draft("tasks.genCourse")
                val genExam = state.draft("tasks.genExam")
                val genTopics = state.draft("tasks.genTopics")
                val genPasses = state.drafts["tasks.genPasses"] ?: "2"
                Text(
                    stringResource(R.string.study_gen_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline
                )
                OutlinedTextField(
                    genCourse,
                    { vm.setDraft("tasks.genCourse", it) },
                    label = { Text(stringResource(R.string.study_course)) },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    genExam,
                    { vm.setDraft("tasks.genExam", it) },
                    label = { Text(stringResource(R.string.study_exam_date)) },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    genTopics,
                    { vm.setDraft("tasks.genTopics", it) },
                    label = { Text(stringResource(R.string.study_topics_label)) },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    genPasses,
                    { vm.setDraft("tasks.genPasses", it) },
                    label = { Text(stringResource(R.string.study_passes)) },
                    modifier = Modifier.fillMaxWidth()
                )
                Button(onClick = { vm.generateExamTasks(genCourse, genExam, genTopics, genPasses) }) {
                    Text(stringResource(R.string.study_gen_tasks))
                }
            }
        }
    }

    val tasks = state.workspace.tasks
    if (tasks.isEmpty()) {
        EmptyState(
            stringResource(R.string.study_tasks_empty_title),
            listOf(
                stringResource(R.string.study_tasks_empty_1),
                stringResource(R.string.study_tasks_empty_2),
                stringResource(R.string.study_tasks_empty_3)
            )
        )
        return
    }
    val summary = StudyWorkspace.taskSummary(tasks, LocalDate.now().toString())
    SectionCard(stringResource(R.string.study_task_queue)) {
        Text(
            stringResource(R.string.study_task_stats, summary.open, summary.overdue, summary.dueToday, summary.done),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline
        )
        Button(onClick = { vm.remindTasks() }) { Text(stringResource(R.string.study_remind)) }
        StudyWorkspace.orderedTasks(tasks).forEach { task ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(task.title, style = MaterialTheme.typography.bodyLarge)
                    Text(
                        (if (task.course.isNotBlank()) "${task.course} · " else "") +
                            task.due.ifBlank { stringResource(R.string.study_no_due_date) } +
                            (if (task.time.isNotBlank()) " ${task.time}" else "") +
                            when (task.source) {
                                "exam" -> stringResource(R.string.study_source_exam)
                                "repeat" -> stringResource(R.string.study_source_repeat)
                                else -> ""
                            } +
                            if (task.repeat.isNotBlank()) {
                                if (task.repeat == "weekday") stringResource(R.string.study_repeat_weekdays)
                                else " · ${task.repeat}"
                            } else "",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                    if (task.tags.isNotEmpty()) {
                        Text(task.tags.joinToString(" ") { "#$it" }, style = MaterialTheme.typography.labelSmall)
                    }
                }
                TextButton(onClick = { vm.toggleTask(task.id) }) {
                    Text(
                        if (task.done) stringResource(R.string.study_reopen)
                        else stringResource(R.string.study_done)
                    )
                }
                TextButton(onClick = { vm.deleteTask(task.id) }) {
                    Text(stringResource(R.string.study_delete))
                }
            }
        }
    }
    Text(
        stringResource(R.string.study_tasks_boundary),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.outline
    )
}

@Composable
private fun FlowSection(state: StudyUi, vm: StudyViewModel) {
    val sourcePath = state.draft("flow.source")
    val quote = state.draft("flow.quote")
    val understanding = state.draft("flow.understanding")
    val card = state.draft("flow.card")
    SectionCard(stringResource(R.string.study_flow_capture_title)) {
        Text(
            stringResource(R.string.study_flow_capture_body),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.outline
        )
        OutlinedTextField(
            sourcePath,
            { vm.setDraft("flow.source", it) },
            label = { Text(stringResource(R.string.study_source_path)) },
            placeholder = { Text(stringResource(R.string.study_source_path_hint)) },
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            quote,
            { vm.setDraft("flow.quote", it) },
            label = { Text(stringResource(R.string.study_excerpt)) },
            placeholder = { Text(stringResource(R.string.study_excerpt_hint)) },
            minLines = 4,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            understanding,
            { vm.setDraft("flow.understanding", it) },
            label = { Text(stringResource(R.string.study_meaning)) },
            placeholder = { Text(stringResource(R.string.study_meaning_hint)) },
            minLines = 3,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            card,
            { vm.setDraft("flow.card", it) },
            label = { Text(stringResource(R.string.study_card_draft)) },
            placeholder = { Text(stringResource(R.string.study_card_draft_hint)) },
            minLines = 2,
            modifier = Modifier.fillMaxWidth()
        )
        Button(
            onClick = { vm.addFlow(sourcePath, quote, understanding, card) },
            modifier = Modifier.heightIn(min = McqSpacing.touchMin)
        ) { Text(stringResource(R.string.study_add_to_inbox)) }
    }

    val excerpts = state.workspace.flow
    if (excerpts.isEmpty()) {
        EmptyState(
            stringResource(R.string.study_flow_empty_title),
            listOf(
                stringResource(R.string.study_flow_empty_1),
                stringResource(R.string.study_flow_empty_2),
                stringResource(R.string.study_flow_empty_3)
            )
        )
        Text(
            stringResource(R.string.study_flow_empty_body),
            style = MaterialTheme.typography.bodyMedium
        )
        Text(
            stringResource(R.string.study_flow_boundary),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline
        )
        return
    }

    val stats = StudyWorkspace.flowStats(excerpts)
    val filter = state.drafts["flow.filter"] ?: "all"
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(McqSpacing.s12), verticalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            Text(
                stringResource(
                    R.string.study_flow_stats,
                    stats.inbox,
                    stats.review,
                    stats.understood,
                    stats.withCards
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline
            )
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                listOf(
                    "all" to stringResource(R.string.study_filter_all),
                    "inbox" to stringResource(R.string.study_filter_inbox),
                    "review" to stringResource(R.string.study_filter_reviewing),
                    "understood" to stringResource(R.string.study_filter_understood)
                ).forEach { (value, label) ->
                    FilterChip(
                        selected = filter == value,
                        onClick = { vm.setDraft("flow.filter", value) },
                        label = { Text(label) }
                    )
                }
            }
        }
    }

    SectionCard(stringResource(R.string.study_source_review)) {
        val visible = excerpts
            .filter { filter == "all" || it.status == filter }
            .sortedByDescending { it.createdAt }
        if (visible.isEmpty()) {
            Text(stringResource(R.string.study_no_excerpt_match), style = MaterialTheme.typography.bodyMedium)
        }
        visible.forEach { excerpt ->
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(McqSpacing.s4)) {
                    Text(
                        excerpt.sourcePath.ifBlank { stringResource(R.string.study_unlinked_source) },
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium
                    )
                    Text(excerpt.quote, style = MaterialTheme.typography.bodyMedium)
                    if (excerpt.understanding.isNotBlank()) {
                        Text(excerpt.understanding, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                    }
                    if (excerpt.card.isNotBlank()) {
                        Text(
                            stringResource(R.string.study_card_draft_line, excerpt.card),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.outline
                        )
                    }
                }
                Column {
                    if (excerpt.status != "understood") {
                        TextButton(onClick = { vm.understandFlow(excerpt.id) }) {
                            Text(stringResource(R.string.study_understood))
                        }
                    }
                    TextButton(onClick = { vm.deleteFlow(excerpt.id) }) {
                        Text(stringResource(R.string.study_delete))
                    }
                }
            }
        }
    }
    Text(
        stringResource(R.string.study_flow_boundary),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.outline
    )
}

@Composable
private fun TimeBlocksSection(state: StudyUi, vm: StudyViewModel) {
    val date = state.drafts["blocks.date"] ?: LocalDate.now().toString()
    val anchorDate = StudyWorkspace.day(date).ifEmpty { LocalDate.now().toString() }
    val view = state.drafts["blocks.view"] ?: "day"
    val summary = StudyWorkspace.blockSummary(state.workspace.blocks, date)
    Text(
        stringResource(
            R.string.study_blocks_summary,
            summary.blocks,
            StudyWorkspace.durationLabel(summary.minutes)
        ),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.outline
    )
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
        listOf(
            "day" to stringResource(R.string.study_day),
            "week" to stringResource(R.string.study_week)
        ).forEach { (value, label) ->
            FilterChip(selected = view == value, onClick = { vm.setDraft("blocks.view", value) }, label = { Text(label) })
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(McqSpacing.s4)) {
        TextButton(onClick = { vm.setDraft("blocks.date", StudyWorkspace.addDays(anchorDate, -1)) }) {
            Text(stringResource(R.string.study_previous_day))
        }
        OutlinedTextField(
            date,
            { vm.setDraft("blocks.date", it) },
            label = { Text(stringResource(R.string.study_block_day)) },
            modifier = Modifier.weight(1f)
        )
        TextButton(onClick = { vm.setDraft("blocks.date", LocalDate.now().toString()) }) {
            Text(stringResource(R.string.study_today))
        }
        TextButton(onClick = { vm.setDraft("blocks.date", StudyWorkspace.addDays(anchorDate, 1)) }) {
            Text(stringResource(R.string.study_next_day))
        }
    }

    val title = state.draft("blocks.title")
    val start = state.drafts["blocks.start"] ?: "07:00"
    val end = state.drafts["blocks.end"] ?: "08:00"
    val type = state.drafts["blocks.type"] ?: "study"
    val course = state.draft("blocks.course")
    val notes = state.draft("blocks.notes")
    SectionCard(stringResource(R.string.study_add_block_title)) {
        OutlinedTextField(
            title,
            { vm.setDraft("blocks.title", it) },
            label = { Text(stringResource(R.string.study_block)) },
            placeholder = { Text(stringResource(R.string.study_block_hint)) },
            modifier = Modifier.fillMaxWidth()
        )
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            OutlinedTextField(
                start,
                { vm.setDraft("blocks.start", it) },
                label = { Text(stringResource(R.string.study_start)) },
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                end,
                { vm.setDraft("blocks.end", it) },
                label = { Text(stringResource(R.string.study_end)) },
                modifier = Modifier.weight(1f)
            )
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            StudyWorkspace.BLOCK_TYPES.forEach { value ->
                FilterChip(
                    selected = type == value,
                    onClick = { vm.setDraft("blocks.type", value) },
                    label = { Text(blockTypeLabel(value)) }
                )
            }
        }
        OutlinedTextField(
            course,
            { vm.setDraft("blocks.course", it) },
            label = { Text(stringResource(R.string.study_course_optional)) },
            placeholder = { Text(stringResource(R.string.study_course_hint)) },
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            notes,
            { vm.setDraft("blocks.notes", it) },
            label = { Text(stringResource(R.string.study_notes_optional)) },
            placeholder = { Text(stringResource(R.string.study_notes_hint)) },
            minLines = 2,
            modifier = Modifier.fillMaxWidth()
        )
        Button(onClick = { vm.addBlock(title, date, start, end, type, course, notes) }) {
            Text(stringResource(R.string.study_add_block))
        }
    }

    if (view == "week") {
        SectionCard(stringResource(R.string.study_week_title)) {
            StudyWorkspace.weekDates(date).forEach { day ->
                val row = StudyWorkspace.blockSummary(state.workspace.blocks, day)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(day, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    Text(
                        stringResource(
                            R.string.study_blocks_row,
                            row.blocks,
                            StudyWorkspace.durationLabel(row.minutes)
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
            }
        }
    } else {
        val blocks = StudyWorkspace.blocksForDate(state.workspace.blocks, date)
        SectionCard(stringResource(R.string.study_day_plan)) {
            Text(
                stringResource(R.string.study_block_body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline
            )
            if (blocks.isEmpty()) {
                Text(stringResource(R.string.study_no_blocks), style = MaterialTheme.typography.bodyMedium)
            }
            blocks.forEach { block ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("${block.start}–${block.end}  ${block.title}", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            blockTypeLabel(block.type) + if (block.course.isNotBlank()) " · ${block.course}" else "",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.outline
                        )
                        if (block.notes.isNotBlank()) Text(block.notes, style = MaterialTheme.typography.labelSmall)
                    }
                    TextButton(onClick = { vm.deleteBlock(block.id) }) {
                        Text(stringResource(R.string.study_delete))
                    }
                }
            }
        }
        if (blocks.isEmpty()) {
            EmptyState(
                stringResource(R.string.study_blocks_empty_title),
                listOf(
                    stringResource(R.string.study_blocks_empty_1),
                    stringResource(R.string.study_blocks_empty_2),
                    stringResource(R.string.study_blocks_empty_3)
                )
            )
        }
    }
    Text(
        stringResource(R.string.study_blocks_boundary),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.outline
    )
}

@Composable
private fun AnnotationsSection(state: StudyUi, vm: StudyViewModel) {
    val sourcePath = state.draft("annotations.source")
    val quote = state.draft("annotations.quote")
    val question = state.draft("annotations.question")
    val answer = state.draft("annotations.answer")
    SectionCard(stringResource(R.string.study_annotations_capture_title)) {
        Text(
            stringResource(R.string.study_annotations_capture_body),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.outline
        )
        OutlinedTextField(
            sourcePath,
            { vm.setDraft("annotations.source", it) },
            label = { Text(stringResource(R.string.study_source_path)) },
            placeholder = { Text(stringResource(R.string.study_source_path_hint2)) },
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            quote,
            { vm.setDraft("annotations.quote", it) },
            label = { Text(stringResource(R.string.study_quote)) },
            placeholder = { Text(stringResource(R.string.study_quote_hint)) },
            minLines = 4,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            question,
            { vm.setDraft("annotations.question", it) },
            label = { Text(stringResource(R.string.study_your_question)) },
            placeholder = { Text(stringResource(R.string.study_your_question_hint)) },
            minLines = 2,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            answer,
            { vm.setDraft("annotations.answer", it) },
            label = { Text(stringResource(R.string.study_your_answer)) },
            placeholder = { Text(stringResource(R.string.study_your_answer_hint)) },
            minLines = 3,
            modifier = Modifier.fillMaxWidth()
        )
        Button(
            onClick = { vm.addAnnotation(sourcePath, quote, question, answer) },
            modifier = Modifier.heightIn(min = McqSpacing.touchMin)
        ) { Text(stringResource(R.string.study_add_annotation)) }
        Text(
            stringResource(R.string.study_selection_boundary),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline
        )
    }

    val annotations = state.workspace.annotations
    if (annotations.isEmpty()) {
        EmptyState(
            stringResource(R.string.study_annotations_empty_title),
            listOf(
                stringResource(R.string.study_annotations_empty_1),
                stringResource(R.string.study_annotations_empty_2),
                stringResource(R.string.study_annotations_empty_3)
            )
        )
        Text(
            stringResource(R.string.study_annotations_empty_body),
            style = MaterialTheme.typography.bodyMedium
        )
        return
    }

    val filter = state.draft("annotations.filter")
    SectionCard(stringResource(R.string.study_annotation_index)) {
        OutlinedTextField(
            filter,
            { vm.setDraft("annotations.filter", it) },
            label = { Text(stringResource(R.string.study_search_annotations)) },
            placeholder = { Text(stringResource(R.string.study_search_annotations_hint)) },
            modifier = Modifier.fillMaxWidth()
        )
        val entries = annotations
            .filter {
                filter.isEmpty() || "${it.quote} ${it.question} ${it.answer} ${it.sourcePath}".lowercase().contains(filter.lowercase())
            }
            .sortedByDescending { it.createdAt }
        if (entries.isEmpty()) {
            Text(stringResource(R.string.study_no_annotation_match), style = MaterialTheme.typography.bodyMedium)
        }
        entries.forEach { entry ->
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(McqSpacing.s4)) {
                    Text(
                        entry.sourcePath.ifBlank { stringResource(R.string.study_unlinked_source) },
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium
                    )
                    Text(entry.quote, style = MaterialTheme.typography.bodyMedium)
                    if (entry.question.isNotBlank()) {
                        Text(
                            stringResource(R.string.study_question_line, entry.question),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.outline
                        )
                    }
                    if (entry.answer.isNotBlank()) {
                        Text(
                            stringResource(R.string.study_answer_line, entry.answer),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.outline
                        )
                    }
                }
                TextButton(onClick = { vm.deleteAnnotation(entry.id) }) {
                    Text(stringResource(R.string.study_delete))
                }
            }
        }
    }
    Text(
        stringResource(R.string.study_open_source_boundary),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.outline
    )
}

@Composable
private fun DeepNotesSection(state: StudyUi, vm: StudyViewModel) {
    val topic = state.draft("deep.topic")
    val course = state.draft("deep.course")
    SectionCard(stringResource(R.string.study_deep_start_title)) {
        Text(
            stringResource(R.string.study_deep_start_body),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.outline
        )
        OutlinedTextField(
            topic,
            { vm.setDraft("deep.topic", it) },
            label = { Text(stringResource(R.string.study_topic)) },
            placeholder = { Text(stringResource(R.string.study_topic_hint)) },
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(course, { vm.setDraft("deep.course", it) }, label = { Text(stringResource(R.string.study_course)) }, placeholder = { Text(stringResource(R.string.study_course_hint)) }, modifier = Modifier.fillMaxWidth())
        Button(onClick = { vm.startDeepNotes(topic, course) }) {
            Text(stringResource(R.string.study_start_session))
        }
    }

    val sessions = StudyWorkspace.savedDeepNotes(state.workspace.deepNotes)
    if (sessions.isEmpty()) {
        EmptyState(
            stringResource(R.string.study_deep_empty_title),
            listOf(
                stringResource(R.string.study_deep_empty_1),
                stringResource(R.string.study_deep_empty_2),
                stringResource(R.string.study_deep_empty_3)
            )
        )
        return
    }
    val active = sessions.firstOrNull { it.id == state.activeDeepNotesId } ?: sessions.first()
    if (active.completed) {
        SectionCard(active.topic) {
            Text(
                (if (active.course.isNotBlank()) "${active.course} · " else "") +
                    stringResource(R.string.study_complete),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
            Text(stringResource(R.string.study_deep_done), style = MaterialTheme.typography.bodyMedium)
            StudyWorkspace.SOCRATIC_STEPS.forEach { step ->
                val answer = active.answers[step.key].orEmpty()
                if (answer.isNotBlank()) {
                    Text(step.title, style = MaterialTheme.typography.titleSmall)
                    Text(answer, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    } else {
        val step = active.step.coerceIn(0, StudyWorkspace.SOCRATIC_STEPS.lastIndex)
        val current = StudyWorkspace.SOCRATIC_STEPS[step]
        val answerKey = "deep.answer.${active.id}.$step"
        val answer = state.drafts[answerKey] ?: active.answers[current.key].orEmpty()
        SectionCard(active.topic) {
            Text(
                (if (active.course.isNotBlank()) "${active.course} · " else "") +
                    stringResource(
                        R.string.study_step_line,
                        step + 1,
                        StudyWorkspace.SOCRATIC_STEPS.size
                    ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
            Text(
                stringResource(R.string.study_step_title, step + 1, current.title),
                style = MaterialTheme.typography.titleMedium
            )
            Text(current.prompt, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.outline)
            OutlinedTextField(
                answer,
                { vm.setDraft(answerKey, it) },
                label = { Text(stringResource(R.string.study_deep_answer)) },
                placeholder = { Text(stringResource(R.string.study_deep_answer_hint)) },
                minLines = 6,
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                if (step > 0) {
                    OutlinedButton(onClick = { vm.goBackDeepNotes(active.id, answer) }) {
                        Text(stringResource(R.string.study_back))
                    }
                }
                Button(onClick = { vm.advanceDeepNotes(active.id, answer) }) {
                    Text(
                        if (step == StudyWorkspace.SOCRATIC_STEPS.lastIndex) stringResource(R.string.study_finish_session)
                        else stringResource(R.string.study_next_prompt)
                    )
                }
            }
        }
    }

    SectionCard(stringResource(R.string.study_saved_sessions)) {
        sessions.forEach { session ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(session.topic, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                    Text(
                        (if (session.course.isNotBlank()) "${session.course} · " else "") +
                            if (session.completed) stringResource(R.string.study_complete)
                            else stringResource(
                                R.string.study_step_line,
                                session.step + 1,
                                StudyWorkspace.SOCRATIC_STEPS.size
                            ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
                TextButton(onClick = { vm.openDeepNotes(session.id) }) {
                    Text(
                        if (session.id == active.id) stringResource(R.string.study_open)
                        else stringResource(R.string.study_review)
                    )
                }
                TextButton(onClick = { vm.deleteDeepNotes(session.id) }) { Text(stringResource(R.string.study_delete)) }
            }
        }
    }
}

@Composable
private fun VocabularySection(state: StudyUi, vm: StudyViewModel) {
    val term = state.draft("vocabulary.term")
    val definition = state.draft("vocabulary.definition")
    val example = state.draft("vocabulary.example")
    val language = state.draft("vocabulary.language")
    val media = state.draft("vocabulary.media")
    SectionCard(stringResource(R.string.study_add_word_title)) {
        Text(
            stringResource(R.string.study_vocab_body),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.outline
        )
        OutlinedTextField(
            term,
            { vm.setDraft("vocabulary.term", it) },
            label = { Text(stringResource(R.string.study_term)) },
            placeholder = { Text(stringResource(R.string.study_term_hint)) },
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            definition,
            { vm.setDraft("vocabulary.definition", it) },
            label = { Text(stringResource(R.string.study_definition)) },
            placeholder = { Text(stringResource(R.string.study_definition_hint)) },
            minLines = 2,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            example,
            { vm.setDraft("vocabulary.example", it) },
            label = { Text(stringResource(R.string.study_example_optional)) },
            placeholder = { Text(stringResource(R.string.study_example_hint)) },
            minLines = 2,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            language,
            { vm.setDraft("vocabulary.language", it) },
            label = { Text(stringResource(R.string.study_language_optional)) },
            placeholder = { Text(stringResource(R.string.study_course_hint)) },
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            media,
            { vm.setDraft("vocabulary.media", it) },
            label = { Text(stringResource(R.string.study_media_optional)) },
            placeholder = { Text("![[diagram.png]]") },
            modifier = Modifier.fillMaxWidth()
        )
        Button(onClick = { vm.addVocab(term, definition, example, language, media) }) {
            Text(stringResource(R.string.study_add_word))
        }
    }

    val words = state.workspace.vocabulary
    if (words.isEmpty()) {
        EmptyState(
            stringResource(R.string.study_vocab_empty_title),
            listOf(
                stringResource(R.string.study_vocab_empty_1),
                stringResource(R.string.study_vocab_empty_2),
                stringResource(R.string.study_vocab_empty_3)
            )
        )
    }

    val bulkOpen = state.drafts["vocabulary.bulkOpen"] == "1"
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(McqSpacing.s12), verticalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.study_bulk_title),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = { vm.setDraft("vocabulary.bulkOpen", if (bulkOpen) "0" else "1") }) {
                    Text(
                        if (bulkOpen) stringResource(R.string.study_close)
                        else stringResource(R.string.study_open)
                    )
                }
            }
            if (bulkOpen) {
                val lines = state.draft("vocabulary.bulk")
                Text(
                    stringResource(R.string.study_bulk_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline
                )
                OutlinedTextField(
                    lines,
                    { vm.setDraft("vocabulary.bulk", it) },
                    label = { Text(stringResource(R.string.study_words)) },
                    placeholder = { Text(stringResource(R.string.study_words_hint)) },
                    minLines = 5,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(onClick = { vm.importVocab(lines) }) {
                    Text(stringResource(R.string.study_import_words))
                }
            }
        }
    }

    if (words.isEmpty()) {
        Text(
            stringResource(R.string.study_vocab_boundary),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline
        )
        return
    }

    val summary = StudyWorkspace.vocabSummary(words, LocalDate.now().toString())
    Card(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(McqSpacing.s12), horizontalArrangement = Arrangement.spacedBy(McqSpacing.s12)) {
            VocabStat(summary.total.toString(), stringResource(R.string.study_stat_words))
            VocabStat(summary.due.toString(), stringResource(R.string.study_stat_due))
            VocabStat(summary.fresh.toString(), stringResource(R.string.study_stat_new))
            VocabStat(summary.learned.toString(), stringResource(R.string.study_stat_reviewed))
            VocabStat(
                if (summary.accuracy > 0) "${summary.accuracy}%" else "—",
                stringResource(R.string.study_stat_accuracy)
            )
        }
    }

    val filter = state.draft("vocabulary.filter")
    SectionCard(stringResource(R.string.study_dictionary)) {
        OutlinedTextField(
            filter,
            { vm.setDraft("vocabulary.filter", it) },
            label = { Text(stringResource(R.string.study_search_vocab)) },
            placeholder = { Text(stringResource(R.string.study_search_vocab_hint)) },
            modifier = Modifier.fillMaxWidth()
        )
        val visible = StudyWorkspace.orderedVocab(words).filter {
            "${it.term} ${it.definition} ${it.example} ${it.language} ${it.media}".lowercase().contains(filter.lowercase())
        }
        if (visible.isEmpty()) {
            Text(stringResource(R.string.study_no_word_match), style = MaterialTheme.typography.bodyMedium)
        }
        visible.forEach { word ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(McqSpacing.s2)) {
                    Text(word.term, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                    if (word.definition.isNotBlank()) {
                        Text(word.definition, style = MaterialTheme.typography.bodySmall)
                    }
                    if (word.example.isNotBlank()) {
                        Text(
                            stringResource(R.string.study_example_line, word.example),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.outline
                        )
                    }
                    if (word.media.isNotBlank()) {
                        Text(
                            stringResource(R.string.study_media_line, word.media),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.outline
                        )
                    }
                    val statsText = if (word.reviews > 0) {
                        stringResource(
                            R.string.study_vocab_stats,
                            word.reviews,
                            word.correct,
                            word.reviews,
                            word.streak
                        ) +
                            (if (word.lapses > 0) " · ${word.lapses}" else "") +
                            stringResource(
                                R.string.study_vocab_due,
                                word.due.ifBlank { stringResource(R.string.study_due_now) }
                            )
                    } else {
                        stringResource(R.string.study_new_word)
                    }
                    Text(
                        (if (word.language.isNotBlank()) "${word.language} · " else "") + statsText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
                Column {
                    Row {
                        TextButton(onClick = { vm.reviewVocab(word.id, "again") }) {
                            Text(stringResource(R.string.study_again))
                        }
                        TextButton(onClick = { vm.reviewVocab(word.id, "good") }) {
                            Text(stringResource(R.string.study_good))
                        }
                        TextButton(onClick = { vm.reviewVocab(word.id, "easy") }) {
                            Text(stringResource(R.string.study_easy))
                        }
                    }
                    TextButton(onClick = { vm.deleteVocab(word.id) }) {
                        Text(stringResource(R.string.study_delete))
                    }
                }
            }
        }
    }
    Text(
        stringResource(R.string.study_vocab_boundary),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.outline
    )
}

@Composable
private fun VocabStat(value: String, label: String) {
    Column {
        Text(value, style = MaterialTheme.typography.titleMedium)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
    }
}

@Composable
private fun CourseHealthSection(state: StudyUi, vm: StudyViewModel) {
    val report = StudyWorkspace.courseHealth(state.workspace, LocalDate.now().toString())
            SectionCard(stringResource(R.string.study_health_title)) {
        Text(
            stringResource(R.string.study_health_body),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.outline
        )
        if (report.rows.isEmpty()) {
            Text(stringResource(R.string.study_health_empty_body), style = MaterialTheme.typography.bodyMedium)
        } else {
            Text(
                stringResource(
                    R.string.study_health_stats,
                    report.total,
                    report.good,
                    report.watch,
                    report.atRisk,
                    report.warnings
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
            report.rows.forEach { row ->
                Text(
                    stringResource(R.string.study_health_row, row.name, healthStatusLabel(row.status)),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    stringResource(R.string.study_lecture_line, row.lectures, row.absences) +
                        (row.attendance?.let { " · $it% attendance" } ?: ""),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline
                )
                row.checks.forEach { check ->
                    Text(
                        "${if (check.level == "warn") "⚠" else "·"} ${healthCheckText(check)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (check.level == "warn") MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outline
                    )
                }
                if (row.warnings > 0) {
                    Text(
                        stringResource(R.string.study_warnings_to_clear, row.warnings),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
            }
        }
    }
    if (report.rows.isEmpty()) {
                    EmptyState(
                stringResource(R.string.study_health_empty_title),
                listOf(
                    stringResource(R.string.study_health_empty_1),
                    stringResource(R.string.study_health_empty_2),
                    stringResource(R.string.study_health_empty_3)
                )
            )
    }
    Text(
        stringResource(R.string.study_health_boundary),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.outline
    )
}

private fun StudyUi.draft(key: String): String = drafts[key].orEmpty()

@Composable
private fun blockTypeLabel(value: String): String = when (value) {
    "study" -> stringResource(R.string.study_block_type_study)
    "class" -> stringResource(R.string.study_block_type_class)
    "personal" -> stringResource(R.string.study_block_type_personal)
    "review" -> stringResource(R.string.study_block_type_review)
    "practice" -> stringResource(R.string.study_block_type_practice)
    "other" -> stringResource(R.string.study_block_type_other)
    else -> value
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
            stringResource(R.string.study_check_exam, values[0].toIntOrNull() ?: 0, values[1].toIntOrNull() ?: 0)
        } else check.text
        "folder" -> stringResource(R.string.study_check_folder)
        "clear" -> stringResource(R.string.study_check_clear)
        else -> check.text
    }
}

@Composable
private fun healthStatusLabel(value: String): String = when (value) {
    "at-risk" -> stringResource(R.string.study_status_at_risk)
    "watch" -> stringResource(R.string.study_status_watch)
    else -> stringResource(R.string.study_status_good)
}

@Composable
private fun EmptyState(title: String, steps: List<String>) {
    SectionCard(title) {
        steps.forEachIndexed { index, step ->
            Text("${index + 1}. $step", style = MaterialTheme.typography.bodyMedium)
        }
    }
}

private fun parseColor(value: String): Color =
    runCatching { Color(android.graphics.Color.parseColor(value)) }.getOrDefault(Color(0xFF7C9CF5))

private fun formatOne(value: Double): String =
    if (value == value.toLong().toDouble()) value.toLong().toString() else String.format("%.1f", value)

/* ---- Batch 6 tabs: lectures, index boundary, bookmarks, reading, recall,
   retention, citations and the three stated boundaries. -------------------- */

@Composable
private fun LecturesSection(state: StudyUi) {
    val lectures = state.workspace.lectures
        .sortedWith(compareByDescending<StudyWorkspace.Lecture> { it.date }.thenBy { it.title })
    SectionCard(stringResource(R.string.study_lectures_card)) {
        if (lectures.isEmpty()) {
            Text(
                stringResource(R.string.study_lectures_empty_title),
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                stringResource(R.string.study_lectures_empty_1),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline
            )
            return@SectionCard
        }
        Text(
            pluralStringResource(R.plurals.study_lectures_count, lectures.size, lectures.size),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.outline
        )
        lectures.forEach { lecture ->
            Column(
                Modifier.fillMaxWidth().padding(vertical = McqSpacing.s4),
                verticalArrangement = Arrangement.spacedBy(McqSpacing.s2)
            ) {
                Text(
                    "${lecture.date} · ${lecture.course}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline
                )
                Text(lecture.title, style = MaterialTheme.typography.titleMedium)
                Text(
                    if (lecture.topicList.isEmpty()) stringResource(R.string.study_lectures_no_topics)
                    else stringResource(R.string.study_lectures_topics, lecture.topicList.joinToString(", ")),
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    if (lecture.notePath.isBlank()) stringResource(R.string.study_lectures_no_note)
                    else stringResource(R.string.study_lectures_note, lecture.notePath),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline
                )
                Text(
                    stringResource(if (lecture.processed) R.string.study_lectures_done else R.string.study_lectures_pending),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline
                )
            }
        }
    }
}

@Composable
private fun QuizIndexSection() {
    SectionCard(stringResource(R.string.study_quiz_index_card)) {
        Text(
            stringResource(R.string.study_quiz_index_body),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.outline
        )
    }
}

@Composable
private fun BookmarksSection(state: StudyUi, vm: StudyViewModel) {
    val path = state.draft("bookmarks.path")
    val note = state.draft("bookmarks.note")
    val bookmarks = StudyWorkspace.orderedBookmarks(state.workspace.bookmarks)
    SectionCard(stringResource(R.string.study_bookmarks_card)) {
        OutlinedTextField(
            path,
            { vm.setDraft("bookmarks.path", it) },
            label = { Text(stringResource(R.string.study_bookmarks_path)) },
            placeholder = { Text(stringResource(R.string.study_bookmarks_path_hint)) },
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            note,
            { vm.setDraft("bookmarks.note", it) },
            label = { Text(stringResource(R.string.study_bookmarks_label)) },
            placeholder = { Text(stringResource(R.string.study_bookmarks_label_hint)) },
            modifier = Modifier.fillMaxWidth()
        )
        Button(
            onClick = { vm.addBookmark(path, note) },
            enabled = path.isNotBlank() || note.isNotBlank(),
            modifier = Modifier.heightIn(min = McqSpacing.touchMin)
        ) { Text(stringResource(R.string.study_bookmarks_add)) }
        if (bookmarks.isEmpty()) {
            Text(
                stringResource(R.string.study_bookmarks_empty),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline
            )
            return@SectionCard
        }
        bookmarks.forEach { bookmark ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        bookmark.note.ifBlank { bookmark.path },
                        style = MaterialTheme.typography.bodyMedium
                    )
                    if (bookmark.note.isNotBlank() && bookmark.path.isNotBlank()) {
                        Text(
                            bookmark.path,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.outline
                        )
                    }
                }
                TextButton(
                    onClick = { vm.removeBookmark(bookmark.id) },
                    modifier = Modifier.heightIn(min = McqSpacing.touchMin)
                ) { Text(stringResource(R.string.study_bookmarks_remove)) }
            }
        }
    }
}

@Composable
private fun ReadingSection(state: StudyUi, vm: StudyViewModel) {
    val title = state.draft("reading.title")
    val source = state.draft("reading.source")
    val position = state.draft("reading.position")
    val reading = StudyWorkspace.orderedReading(state.workspace.reading)
    SectionCard(stringResource(R.string.study_reading_card)) {
        OutlinedTextField(
            title,
            { vm.setDraft("reading.title", it) },
            label = { Text(stringResource(R.string.study_reading_title)) },
            placeholder = { Text(stringResource(R.string.study_reading_title_hint)) },
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            source,
            { vm.setDraft("reading.source", it) },
            label = { Text(stringResource(R.string.study_reading_source)) },
            placeholder = { Text(stringResource(R.string.study_reading_source_hint)) },
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            position,
            { vm.setDraft("reading.position", it) },
            label = { Text(stringResource(R.string.study_reading_position)) },
            placeholder = { Text(stringResource(R.string.study_reading_position_hint)) },
            modifier = Modifier.fillMaxWidth()
        )
        Button(
            onClick = { vm.addReading(title, source, position) },
            enabled = title.isNotBlank(),
            modifier = Modifier.heightIn(min = McqSpacing.touchMin)
        ) { Text(stringResource(R.string.study_reading_add)) }
        if (reading.isEmpty()) {
            Text(
                stringResource(R.string.study_reading_empty),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline
            )
            return@SectionCard
        }
        reading.forEach { item ->
            val place = if (item.position.isBlank()) "" else stringResource(R.string.study_reading_place, item.position)
            val meta = listOf(item.source, place).filter { it.isNotBlank() }.joinToString(" · ")
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(item.title, style = MaterialTheme.typography.bodyMedium)
                    if (meta.isNotBlank()) {
                        Text(
                            meta,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.outline
                        )
                    }
                }
                if (item.done) {
                    Text(
                        stringResource(R.string.study_reading_done),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                } else {
                    TextButton(
                        onClick = { vm.finishReadingItem(item.id) },
                        modifier = Modifier.heightIn(min = McqSpacing.touchMin)
                    ) { Text(stringResource(R.string.study_reading_mark_done)) }
                }
            }
        }
    }
}

@Composable
private fun RecallSection(state: StudyUi) {
    val overview = StudyWorkspace.recallOverview(state.workspace)
    SectionCard(stringResource(R.string.study_recall_card)) {
        if (overview.items == 0) {
            Text(
                stringResource(R.string.study_recall_empty),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline
            )
            return@SectionCard
        }
        Text(
            stringResource(R.string.study_recall_summary, overview.notes, overview.items),
            style = MaterialTheme.typography.bodyMedium
        )
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s12)) {
            Text(
                stringResource(R.string.study_recall_good, overview.good),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                stringResource(R.string.study_recall_again, overview.again),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.error
            )
        }
    }
}

@Composable
private fun RetentionSection(state: StudyUi) {
    val today = LocalDate.now().toString()
    val words = state.workspace.vocabulary
    val forecast = StudyWorkspace.vocabRetention(words, today)
    SectionCard(stringResource(R.string.study_retention_card)) {
        if (words.isEmpty()) {
            Text(
                stringResource(R.string.study_retention_empty),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline
            )
            return@SectionCard
        }
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s24)) {
            Text(stringResource(R.string.study_retention_due, forecast.due), style = MaterialTheme.typography.bodyMedium)
            Text(stringResource(R.string.study_retention_soon, forecast.scheduled), style = MaterialTheme.typography.bodyMedium)
        }
        forecast.forecast.take(7).forEach { day ->
            Text(
                stringResource(R.string.study_retention_day, day.date, day.count),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
        }
        Text(
            stringResource(R.string.study_retention_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.outline
        )
    }
}

@Composable
private fun CitationsSection(state: StudyUi, vm: StudyViewModel) {
    val path = state.draft("citations.path")
    val line = state.draft("citations.line")
    val quote = state.draft("citations.quote")
    val citations = StudyWorkspace.orderedCitations(state.workspace.citations)
    SectionCard(stringResource(R.string.study_citations_card)) {
        OutlinedTextField(
            path,
            { vm.setDraft("citations.path", it) },
            label = { Text(stringResource(R.string.study_citations_path)) },
            placeholder = { Text(stringResource(R.string.study_citations_path_hint)) },
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            line,
            { vm.setDraft("citations.line", it) },
            label = { Text(stringResource(R.string.study_citations_line)) },
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            quote,
            { vm.setDraft("citations.quote", it) },
            label = { Text(stringResource(R.string.study_citations_quote)) },
            modifier = Modifier.fillMaxWidth()
        )
        Button(
            onClick = { vm.addCitation(path, line, quote) },
            enabled = path.isNotBlank(),
            modifier = Modifier.heightIn(min = McqSpacing.touchMin)
        ) { Text(stringResource(R.string.study_citations_add)) }
        if (citations.isEmpty()) {
            Text(
                stringResource(R.string.study_citations_empty),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline
            )
            return@SectionCard
        }
        citations.forEach { citation ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(StudyWorkspace.citationText(citation), style = MaterialTheme.typography.bodyMedium)
                    if (citation.note.isNotBlank()) {
                        Text(
                            citation.note,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.outline
                        )
                    }
                }
                TextButton(
                    onClick = { vm.removeCitation(citation.id) },
                    modifier = Modifier.heightIn(min = McqSpacing.touchMin)
                ) { Text(stringResource(R.string.study_citations_remove)) }
            }
        }
    }
}

@Composable
private fun BoundarySection(titleRes: Int, bodyRes: Int) {
    SectionCard(stringResource(titleRes)) {
        Text(
            stringResource(bodyRes),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.outline
        )
    }
}
