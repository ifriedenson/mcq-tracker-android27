package com.mcq_tracker.ui.screens

import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.mcq_tracker.R

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.mcq_tracker.domain.AnswerTypes
import com.mcq_tracker.domain.GradedAnswer
import com.mcq_tracker.domain.Matching
import com.mcq_tracker.domain.MissReasons
import com.mcq_tracker.domain.PracticeTools
import com.mcq_tracker.domain.QuestionMode
import com.mcq_tracker.domain.QuickPractice
import com.mcq_tracker.domain.ResultDetail
import com.mcq_tracker.domain.ResultDetails
import com.mcq_tracker.domain.SessionMode
import com.mcq_tracker.domain.StudyStatus
import com.mcq_tracker.ui.A11y
import com.mcq_tracker.ui.SessionState
import com.mcq_tracker.ui.components.ConfidenceRow
import com.mcq_tracker.ui.components.SectionCard
import com.mcq_tracker.ui.text.choiceTag
import com.mcq_tracker.ui.text.gradingReason
import com.mcq_tracker.ui.text.missReasonLabel
import com.mcq_tracker.ui.text.modeLabel
import com.mcq_tracker.ui.text.sessionLabel
import com.mcq_tracker.ui.text.summaryLine
import com.mcq_tracker.ui.text.trueFalseLabel
import com.mcq_tracker.data.SkinGradeStore
import com.mcq_tracker.data.VisitedQuestionsStore
import com.mcq_tracker.domain.StudySkins
import com.mcq_tracker.ui.tokens.McqSpacing
import kotlin.math.roundToInt

/**
 * Obsidian parity: passage/question tabs, one input per question type, the
 * answer-and-confidence gate, skip, the cross-out toggle that brings a choice
 * back, the verdict with the plugin's per-choice tags and the session summary.
 */
@Composable
fun PracticeScreen(
    state: SessionState,
    onStart: (SessionMode, Int, Int?, String?) -> Unit,
    onQuickStart: (Int?, Int?) -> Unit,
    onSubmit: (String, Int) -> Unit,
    onSelfGrade: (Boolean) -> Unit,
    onNext: () -> Unit,
    onSkip: () -> Unit,
    onSetStatus: (String) -> Unit,
    onTagMiss: (String) -> Unit,
    onFlag: () -> Unit,
    onPause: () -> Unit,
    onExit: () -> Unit,
    onJump: (Int) -> Unit,
    onImport: () -> Unit,
    onFilters: () -> Unit,
    onTimedTest: () -> Unit,
    pendingWrites: Int,
    onRetryWrites: () -> Unit
) {
    when {
        state.mode == null && !state.finished ->
            StartPanel(state, onStart, onQuickStart, onImport, onFilters, onTimedTest, pendingWrites, onRetryWrites)
        state.empty -> EmptyPanel(onStart, onImport, onExit)
        state.finished -> SummaryPanel(state, onStart, onExit, pendingWrites, onRetryWrites)
        else -> ActivePanel(
            state = state,
            onSubmit = onSubmit,
            onSelfGrade = onSelfGrade,
            onNext = onNext,
            onSkip = onSkip,
            onSetStatus = onSetStatus,
            onTagMiss = onTagMiss,
            onFlag = onFlag,
            onPause = onPause,
            onExit = onExit,
            onJump = onJump,
            pendingWrites = pendingWrites,
            onRetryWrites = onRetryWrites
        )
    }
}

/**
 * A graded answer whose write threw is kept and shown here, with the manual
 * retry from `offline.js`. The count is a plural, so Spanish gets both forms.
 */
@Composable
private fun PendingWritesLine(count: Int, onRetry: () -> Unit) {
    if (count <= 0) return
    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        Text(
            pluralStringResource(R.plurals.practice_pending_writes, count, count),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error
        )
        TextButton(onClick = onRetry) { Text(stringResource(R.string.practice_pending_retry)) }
    }
}

@Composable
private fun StartPanel(
    state: SessionState,
    onStart: (SessionMode, Int, Int?, String?) -> Unit,
    onQuickStart: (Int?, Int?) -> Unit,
    onImport: () -> Unit,
    onFilters: () -> Unit,
    onTimedTest: () -> Unit,
    pendingWrites: Int,
    onRetryWrites: () -> Unit
) {
    var byTime by remember { mutableStateOf(true) }
    var minutes by remember { mutableStateOf(5) }
    var count by remember { mutableStateOf(10) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(McqSpacing.s16),
        verticalArrangement = Arrangement.spacedBy(McqSpacing.s12)
    ) {
        Text(stringResource(R.string.practice_title), style = MaterialTheme.typography.displayLarge)
        Text(
            stringResource(R.string.practice_start_intro),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.outline
        )
        state.notice?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
        }
        PendingWritesLine(pendingWrites, onRetryWrites)

        SectionCard(stringResource(R.string.practice_quick_title)) {
            Text(
                stringResource(R.string.practice_quick_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline
            )
            Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                FilterChip(
                    selected = byTime,
                    onClick = { byTime = true },
                    label = { Text(stringResource(R.string.practice_by_time)) }
                )
                FilterChip(
                    selected = !byTime,
                    onClick = { byTime = false },
                    label = { Text(stringResource(R.string.practice_by_count)) }
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                if (byTime) {
                    QuickPractice.TIME_OPTIONS.forEach { option ->
                        FilterChip(
                            selected = minutes == option,
                            onClick = { minutes = option },
                            label = { Text(stringResource(R.string.practice_minutes_option, option)) }
                        )
                    }
                } else {
                    QuickPractice.COUNT_OPTIONS.forEach { option ->
                        FilterChip(
                            selected = count == option,
                            onClick = { count = option },
                            label = { Text(option.toString()) }
                        )
                    }
                }
            }
            Button(
                onClick = { onQuickStart(if (byTime) minutes else null, if (byTime) null else count) },
                modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
            ) { Text(stringResource(R.string.practice_start_quick)) }
        }

        OutlinedButton(
            onClick = onFilters,
            modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
        ) { Text(stringResource(R.string.practice_filters)) }
        OutlinedButton(
            onClick = onTimedTest,
            modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
        ) { Text(stringResource(R.string.practice_timed_test)) }

        Text(stringResource(R.string.practice_fixed_set), style = MaterialTheme.typography.labelLarge)
        OutlinedButton(
            onClick = { onStart(SessionMode.SMART, 10, null, null) },
            modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
        ) { Text(stringResource(R.string.practice_ten_mixed)) }
        OutlinedButton(
            onClick = { onStart(SessionMode.DUE, 50, null, null) },
            modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
        ) { Text(stringResource(R.string.practice_due_review)) }
        OutlinedButton(
            onClick = { onStart(SessionMode.UNSEEN, 10, null, null) },
            modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
        ) { Text(stringResource(R.string.practice_new_questions)) }
        OutlinedButton(
            onClick = { onStart(SessionMode.WEAK, 10, null, null) },
            modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
        ) { Text(stringResource(R.string.practice_weakest)) }
        TextButton(onClick = onImport, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.practice_import_notes))
        }
    }
}

@Composable
private fun EmptyPanel(
    onStart: (SessionMode, Int, Int?, String?) -> Unit,
    onImport: () -> Unit,
    onExit: () -> Unit
) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(McqSpacing.s16),
        verticalArrangement = Arrangement.spacedBy(McqSpacing.s12)
    ) {
        Text(stringResource(R.string.practice_nothing_due_title), style = MaterialTheme.typography.displayLarge)
        Text(
            stringResource(R.string.practice_empty_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.outline
        )
        Button(
            onClick = { onStart(SessionMode.SMART, 10, null, null) },
            modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
        ) { Text(stringResource(R.string.practice_practise_anyway)) }
        OutlinedButton(
            onClick = onImport,
            modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
        ) { Text(stringResource(R.string.practice_import_notes)) }
        TextButton(onClick = onExit, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.practice_back))
        }
    }
}

@Composable
private fun SummaryPanel(
    state: SessionState,
    onStart: (SessionMode, Int, Int?, String?) -> Unit,
    onExit: () -> Unit,
    pendingWrites: Int,
    onRetryWrites: () -> Unit
) {
    val accuracy = if (state.answered == 0) null else state.correctCount.toDouble() / state.answered
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(McqSpacing.s16),
        verticalArrangement = Arrangement.spacedBy(McqSpacing.s12)
    ) {
        Text(stringResource(R.string.practice_session_complete_title), style = MaterialTheme.typography.displayLarge)
        state.notice?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
        }
        PendingWritesLine(pendingWrites, onRetryWrites)
        SectionCard(sessionLabel(state.label).ifBlank { stringResource(R.string.practice_session) }) {
            Text(
                stringResource(R.string.practice_summary_counts, state.answered, state.correctCount),
                style = MaterialTheme.typography.bodyLarge
            )
            Text(
                accuracy?.let { stringResource(R.string.practice_accuracy_pct, (it * 100).roundToInt()) }
                    ?: stringResource(R.string.practice_no_answers),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline
            )
        }
        Button(
            onClick = onExit,
            modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
        ) { Text(stringResource(R.string.practice_done)) }
        OutlinedButton(
            onClick = { onExit(); onStart(SessionMode.SMART, 10, null, null) },
            modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
        ) { Text(stringResource(R.string.practice_start_another)) }
    }
}

@Composable
private fun ActivePanel(
    state: SessionState,
    onSubmit: (String, Int) -> Unit,
    onSelfGrade: (Boolean) -> Unit,
    onNext: () -> Unit,
    onSkip: () -> Unit,
    onSetStatus: (String) -> Unit,
    onTagMiss: (String) -> Unit,
    onFlag: () -> Unit,
    onPause: () -> Unit,
    onExit: () -> Unit,
    onJump: (Int) -> Unit,
    pendingWrites: Int,
    onRetryWrites: () -> Unit
) {
    val q = state.current ?: return
    val focusRequester = remember { FocusRequester() }
    var sheetOpen by rememberSaveable { mutableStateOf(false) }
    var activeTool by rememberSaveable { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val visitedStore = remember(context) { VisitedQuestionsStore(context) }
    val skinGrades = remember(context) { SkinGradeStore(context) }
    var skinsOpen by rememberSaveable { mutableStateOf(false) }
    var visited by remember { mutableStateOf(visitedStore.load()) }
    var showAllQuestions by rememberSaveable { mutableStateOf(false) }
    var breaking by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(q.id) {
        if (!visited.contains(q.id)) {
            visitedStore.add(q.id)
            visited = visited + q.id
        }
    }
    var timerHidden by rememberSaveable { mutableStateOf(false) }
    var eliminator by rememberSaveable { mutableStateOf(false) }
    var zoom by rememberSaveable { mutableStateOf(100) }
    var contrast by rememberSaveable { mutableStateOf(false) }
    var expandPassage by rememberSaveable { mutableStateOf(false) }
    var lineReader by rememberSaveable { mutableStateOf(false) }
    var lineBand by remember(q.id) { mutableFloatStateOf(0.35f) }
    var textEntryFocused by remember { mutableStateOf(false) }
    val calculator = remember { PracticeCalculatorState() }
    var confirmExclude by remember(q.id) { mutableStateOf(false) }
    var showSetAside by remember(q.id) { mutableStateOf(false) }
    var picked by remember(q.id) { mutableStateOf(emptySet<String>()) }
    var typed by remember(q.id) { mutableStateOf("") }
    var picks by remember(q.id) { mutableStateOf(emptyMap<Int, Int>()) }
    var crossed by remember(q.id) { mutableStateOf(emptySet<String>()) }
    var confidence by remember(q.id) { mutableStateOf(0) }
    var tab by remember(q.id) { mutableStateOf(if (q.stimulus.isNotBlank()) 0 else 1) }
    var showHint by remember(q.id) { mutableStateOf(false) }
    val submitted = state.verdict != null || state.awaitingSelfGrade
    val target = state.targetSeconds
    val overTarget = target > 0 && state.elapsedSec > target
    val optionOrder = remember(q.id) { Matching.shuffleForSeed(q.pairs.indices.toList(), q.id) }

    fun chosen(): String = when (q.questionType) {
        QuestionMode.MCQ, QuestionMode.TF -> picked.firstOrNull().orEmpty()
        QuestionMode.MULTI -> picked.sorted().joinToString(",")
        QuestionMode.MATCH -> q.pairs.indices.joinToString(",", "[", "]") { (picks[it] ?: -1).toString() }
        else -> typed.trim()
    }

    val contentScroll = rememberScrollState()
    val motionEnabled = A11y.motionEnabled(context)
    LaunchedEffect(state.verdict, state.awaitingSelfGrade, q.id) {
        if (state.verdict == null && !state.awaitingSelfGrade) return@LaunchedEffect
        // The feedback card renders below the question; after grading, scroll it
        // above the fixed Submit/Next footer instead of leaving it half hidden.
        repeat(3) { withFrameNanos { } }
        if (motionEnabled) contentScroll.animateScrollTo(contentScroll.maxValue)
        else contentScroll.scrollTo(contentScroll.maxValue)
    }

    val matchingComplete = q.questionType != QuestionMode.MATCH || (q.pairs.isNotEmpty() && picks.size == q.pairs.size)
    val canSubmit = !submitted && confidence > 0 && chosen().isNotBlank() && matchingComplete

    // An unscheduled break pauses the clock and keeps the queue where it is.
    fun takeBreak() {
        breaking = true
        if (!state.paused) onPause()
    }

    fun runShortcut(action: String) {
        when (action) {
            "help" -> {
                activeTool = if (sheetOpen && activeTool == "help") null else "help"
                sheetOpen = true
            }
            "calculator", "reference", "navigator", "highlights" -> {
                activeTool = if (sheetOpen && activeTool == action) null else action
                sheetOpen = true
            }
            "timer" -> timerHidden = !timerHidden
            "review" -> onFlag()
            "eliminator" -> {
                eliminator = !eliminator
                activeTool = if (eliminator) "eliminator" else null
            }
            "line-reader" -> lineReader = !lineReader
            "zoom-in" -> zoom = PracticeTools.zoomIn(zoom)
            "zoom-out" -> zoom = PracticeTools.zoomOut(zoom)
            "zoom-reset" -> zoom = 100
        }
    }


    fun pickTool(id: String) {
        when (id) {
            "break" -> takeBreak()
            "timer" -> timerHidden = !timerHidden
            "review" -> onFlag()
            "contrast" -> contrast = !contrast
            "lineReader" -> lineReader = !lineReader
            "expand" -> if (q.stimulus.isNotBlank()) {
                expandPassage = !expandPassage
                if (expandPassage) tab = 0
            }
            "eliminator" -> {
                eliminator = !eliminator
                if (eliminator) {
                    activeTool = "eliminator"
                    sheetOpen = true
                } else if (activeTool == "eliminator") {
                    activeTool = null
                }
            }
            else -> activeTool = if (activeTool == id) null else id
        }
    }

    LaunchedEffect(q.id) { focusRequester.requestFocus() }
    LaunchedEffect(sheetOpen) { if (!sheetOpen) focusRequester.requestFocus() }

    Column(
        Modifier.fillMaxSize()
            .focusRequester(focusRequester)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val name = when (event.key) {
                    Key.F1 -> "f1"
                    Key.A -> "a"
                    Key.C -> "c"
                    Key.D -> "d"
                    Key.G -> "g"
                    Key.H -> "h"
                    Key.L -> "l"
                    Key.O -> "o"
                    Key.R -> "r"
                    Key.T -> "t"
                    Key.V -> "v"
                    Key.Equals, Key.Plus -> "+"
                    Key.Minus -> "-"
                    Key.Zero -> "0"
                    else -> null
                } ?: return@onPreviewKeyEvent false
                val action = PracticeTools.shortcut(
                    name,
                    ctrl = event.isCtrlPressed,
                    meta = event.isMetaPressed,
                    alt = event.isAltPressed,
                    shift = event.isShiftPressed
                ) ?: return@onPreviewKeyEvent false
                runShortcut(action)
                true
            }
            .onKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                if (event.nativeKeyEvent.repeatCount > 0) return@onKeyEvent false
                val name = when (event.key) {
                    Key.Spacebar -> " "
                    Key.Enter -> "enter"
                    Key.Escape -> "escape"
                    else -> return@onKeyEvent false
                }
                val action = PracticeTools.practiceAction(
                    key = name,
                    ctrl = event.isCtrlPressed,
                    meta = event.isMetaPressed,
                    alt = event.isAltPressed,
                    shift = event.isShiftPressed,
                    question = state.verdict == null && !state.awaitingSelfGrade,
                    result = state.verdict != null,
                    submitReady = canSubmit,
                    textEntry = textEntryFocused
                ) ?: return@onKeyEvent false
                when (action) {
                    "submit" -> onSubmit(chosen(), confidence)
                    "next" -> onNext()
                    "end" -> onExit()
                }
                true
            }
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = McqSpacing.s16, vertical = McqSpacing.s8),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("${state.index + 1} / ${state.total}", style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.weight(1f))
            if (PracticeTools.timerVisible(timerHidden, state.remainingSec?.toLong())) {
                Text(
                    ResultDetails.clock(state.elapsedSec),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (overTarget) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                )
                state.remainingSec?.let { left ->
                    Text(
                        stringResource(R.string.practice_time_left, ResultDetails.clock(left)),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
            }
            IconButton(onClick = onPause) {
                Icon(
                    if (state.paused) Icons.Outlined.PlayArrow else Icons.Outlined.Pause,
                    contentDescription = if (state.paused) stringResource(R.string.practice_resume_timer)
                    else stringResource(R.string.practice_pause_timer)
                )
            }
            IconButton(onClick = onFlag) {
                Icon(
                    Icons.Outlined.Flag,
                    contentDescription = if (q.flagged) stringResource(R.string.practice_unflag)
                    else stringResource(R.string.practice_flag),
                    tint = if (q.flagged) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                )
            }
            IconButton(onClick = { sheetOpen = true }) {
                Icon(Icons.Outlined.Tune, contentDescription = stringResource(R.string.practice_tools_title))
            }
            TextButton(onClick = { skinsOpen = true }) { Text(stringResource(R.string.practice_skins_open)) }
            TextButton(onClick = onExit) { Text(stringResource(R.string.practice_end)) }
        }

        state.notice?.let {
            Text(
                it,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = McqSpacing.s16)
            )
        }
        PendingWritesLine(pendingWrites, onRetryWrites)

        if (skinsOpen) {
            val skinItems = remember(state.questions) { StudySkins.fromQuestions(state.questions) }
            SkinReviewPanel(
                items = skinItems,
                seed = state.label.ifBlank { "skins" },
                onGrade = { id, grade -> skinGrades.record(id, grade) },
                onClose = { skinsOpen = false }
            )
        }

        if (breaking) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = McqSpacing.s16),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.practice_break_title), style = MaterialTheme.typography.titleSmall)
                    Text(
                        stringResource(R.string.practice_break_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
                TextButton(onClick = {
                    breaking = false
                    if (state.paused) onPause()
                }) { Text(stringResource(R.string.practice_break_resume)) }
            }
        }

        if (q.stimulus.isNotBlank() && !expandPassage) {
            TabRow(selectedTabIndex = tab) {
                Tab(
                    selected = tab == 0,
                    onClick = { tab = 0 },
                    text = { Text(stringResource(R.string.practice_passage)) }
                )
                Tab(
                    selected = tab == 1,
                    onClick = { tab = 1 },
                    text = { Text(stringResource(R.string.practice_question_tab)) }
                )
            }
        }

        val baseDensity = LocalDensity.current
        val contentColor = if (contrast) Color.Black else LocalContentColor.current
        CompositionLocalProvider(
            LocalDensity provides Density(baseDensity.density, baseDensity.fontScale * zoom / 100f)
        ) {
            CompositionLocalProvider(LocalContentColor provides contentColor) {
                Box(
                    Modifier.weight(1f).background(if (contrast) Color.White else Color.Unspecified)
                ) {
                    Column(
                        Modifier.fillMaxSize().verticalScroll(contentScroll).padding(McqSpacing.s16),
                        verticalArrangement = Arrangement.spacedBy(McqSpacing.s12)
                    ) {
            if (q.stimulus.isNotBlank() && (tab == 0 || expandPassage)) {
                Text(q.stimulus, style = MaterialTheme.typography.bodyLarge)
            } else {
                Text(
                    listOf(
                        modeLabel(q.questionType),
                        q.skill.ifBlank { stringResource(R.string.practice_untagged) },
                        q.difficulty
                    )
                        .filter { it.isNotBlank() }
                        .joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline
                )
                Text(
                    q.stem.ifBlank { stringResource(R.string.practice_question_id, q.id) },
                    style = MaterialTheme.typography.titleMedium
                )

                if (q.hint.isNotBlank()) {
                    TextButton(onClick = { showHint = !showHint }) {
                        Text(
                            if (showHint) stringResource(R.string.practice_hide_hint)
                            else stringResource(R.string.practice_show_hint)
                        )
                    }
                    if (showHint) Text(q.hint, style = MaterialTheme.typography.bodyMedium)
                }

                when (q.questionType) {
                    QuestionMode.MCQ, QuestionMode.MULTI -> {
                        if (q.choices.isEmpty()) {
                            OutlinedTextField(
                                value = typed,
                                onValueChange = { typed = it },
                                enabled = !submitted,
                                singleLine = true,
                                label = { Text(stringResource(R.string.practice_your_answer)) },
                                modifier = Modifier.fillMaxWidth()
                                    .onFocusChanged { textEntryFocused = it.isFocused }
                            )
                        } else {
                            q.choices.forEach { choice ->
                                val crossedOut = choice.letter in crossed
                                Row(
                                    Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        Modifier.weight(1f)
                                            .heightIn(min = McqSpacing.touchMin)
                                            .selectable(
                                                selected = choice.letter in picked,
                                                enabled = !submitted && (!crossedOut || eliminator),
                                                onClick = {
                                                    if (eliminator) {
                                                        crossed = if (crossedOut) crossed - choice.letter else crossed + choice.letter
                                                        if (!crossedOut) picked = picked - choice.letter
                                                    } else {
                                                        picked = if (q.questionType == QuestionMode.MULTI) {
                                                            if (choice.letter in picked) picked - choice.letter
                                                            else picked + choice.letter
                                                        } else {
                                                            setOf(choice.letter)
                                                        }
                                                    }
                                                }
                                            ),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (q.questionType == QuestionMode.MULTI) {
                                            Checkbox(
                                                checked = choice.letter in picked,
                                                onCheckedChange = null,
                                                enabled = !submitted && !crossedOut
                                            )
                                        } else {
                                            RadioButton(
                                                selected = choice.letter in picked,
                                                onClick = null,
                                                enabled = !submitted && !crossedOut
                                            )
                                        }
                                        Text(
                                            "${choice.letter} · ${choice.text}",
                                            modifier = Modifier.padding(start = McqSpacing.s8),
                                            color = if (crossedOut) MaterialTheme.colorScheme.outline else Color.Unspecified
                                        )
                                    }
                                    if (!submitted) {
                                        TextButton(
                                            onClick = {
                                                crossed = if (crossedOut) crossed - choice.letter else crossed + choice.letter
                                                if (!crossedOut) picked = picked - choice.letter
                                            }
                                        ) {
                                            Text(
                                                if (crossedOut) stringResource(R.string.practice_undo)
                                                else stringResource(R.string.practice_cross_out),
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    QuestionMode.TF -> {
                        val labels = AnswerTypes.trueFalseLabels(q.choices)
                        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                            labels.forEach { label ->
                                FilterChip(
                                    selected = label.letter in picked,
                                    enabled = !submitted,
                                    onClick = { picked = setOf(label.letter) },
                                    label = { Text(trueFalseLabel(label.text)) }
                                )
                            }
                        }
                    }
                    QuestionMode.MATCH -> {
                        q.pairs.forEachIndexed { index, pair ->
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)
                            ) {
                                Text(pair.first, modifier = Modifier.weight(1f))
                                var open by remember(q.id, index) { mutableStateOf(false) }
                                Box {
                                    OutlinedButton(
                                        onClick = { open = true },
                                        enabled = !submitted,
                                        modifier = Modifier.heightIn(min = McqSpacing.touchMin)
                                    ) {
                                        Text(
                                            picks[index]?.let { q.pairs.getOrNull(it)?.second }
                                                ?: stringResource(R.string.practice_choose),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                                        // The plugin shuffles only the option list, seeded by the note path.
                                        optionOrder.forEach { optionIndex ->
                                            val option = q.pairs.getOrNull(optionIndex) ?: return@forEach
                                            DropdownMenuItem(
                                                text = { Text(option.second) },
                                                onClick = {
                                                    picks = picks + (index to optionIndex)
                                                    open = false
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    else -> {
                        OutlinedTextField(
                            value = typed,
                            onValueChange = { typed = it },
                            enabled = !submitted,
                            singleLine = true,
                            label = {
                                Text(
                                    if (q.answer.isBlank()) stringResource(R.string.practice_your_answer_no_key)
                                    else stringResource(R.string.practice_your_answer)
                                )
                            },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.fillMaxWidth()
                                .onFocusChanged { textEntryFocused = it.isFocused }
                        )
                    }
                }

                ConfidenceRow(
                    selected = confidence,
                    enabled = !submitted,
                    labels = state.settings.labels,
                    title = stringResource(R.string.exam_how_sure),
                    onSelect = { confidence = it }
                )

                if (!submitted) {
                    TextButton(onClick = { showSetAside = !showSetAside }) {
                        Text(
                            if (showSetAside) stringResource(R.string.practice_hide_set_aside)
                            else stringResource(R.string.practice_set_aside)
                        )
                    }
                    if (showSetAside) {
                        SetAsideCard(onSetStatus) { confirmExclude = true }
                    }
                }

                state.verdict?.let { verdict ->
                    val detail = ResultDetails.of(
                        question = q,
                        graded = verdict,
                        chosen = state.pendingChosen.ifBlank { chosen() },
                        seconds = state.elapsedSec,
                        targetSeconds = target
                    )
                    VerdictCard(verdict, detail, q.explanation, state.nextReview)
                    if (!verdict.correct) {
                        SectionCard(stringResource(R.string.practice_why_miss)) {
                            MissReasons.forQuestion(q).chunked(2).forEach { pair ->
                                Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                                    pair.forEach { reason ->
                                        FilterChip(
                                            selected = q.lastErrorType == reason,
                                            onClick = { onTagMiss(reason) },
                                            label = {
                                                Text(
                                                    missReasonLabel(reason),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                    SetAsideCard(onSetStatus) { confirmExclude = true }
                }
                if (state.awaitingSelfGrade) {
                    SectionCard(stringResource(R.string.practice_no_key_title)) {
                        Text(
                            stringResource(R.string.practice_no_key_body),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                            Button(onClick = { onSelfGrade(true) }) {
                                Text(stringResource(R.string.practice_i_was_right))
                            }
                            OutlinedButton(onClick = { onSelfGrade(false) }) {
                                Text(stringResource(R.string.practice_i_was_wrong))
                            }
                        }
                    }
                }
                    }
                    }
                    if (lineReader) {
                        Box(
                            Modifier.fillMaxSize()
                                .pointerInput(q.id) {
                                    detectDragGestures { change, dragAmount ->
                                        change.consume()
                                        val height = size.height.toFloat().coerceAtLeast(1f)
                                        lineBand = (lineBand + dragAmount.y / height).coerceIn(0.08f, 0.92f)
                                    }
                                }
                                .drawWithContent {
                                    drawContent()
                                    val band = size.height * 0.12f
                                    val top = (size.height * lineBand - band / 2f).coerceIn(0f, size.height)
                                    val bottom = (top + band).coerceAtMost(size.height)
                                    drawRect(Color.Black.copy(alpha = 0.45f), size = Size(size.width, top))
                                    drawRect(
                                        Color.Black.copy(alpha = 0.45f),
                                        topLeft = Offset(0f, bottom),
                                        size = Size(size.width, (size.height - bottom).coerceAtLeast(0f))
                                    )
                                }
                        )
                    }
                }
            }
        }

        Column(Modifier.padding(McqSpacing.s16)) {
            when {
                state.awaitingSelfGrade -> Unit
                state.verdict == null -> {
                    TextButton(
                        onClick = onSkip,
                        enabled = !state.paused,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(stringResource(R.string.practice_skip)) }
                    Button(
                        onClick = { onSubmit(chosen(), confidence) },
                        enabled = canSubmit,
                        modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
                    ) {
                        Text(
                            if (confidence == 0) stringResource(R.string.practice_choose_confidence)
                            else stringResource(R.string.practice_submit)
                        )
                    }
                }
                else -> Button(
                    onClick = onNext,
                    modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
                ) {
                    Text(
                        if (state.index + 1 >= state.total) stringResource(R.string.practice_finish)
                        else stringResource(R.string.practice_next)
                    )
                }
            }
        }
    }

    if (sheetOpen) {
        PracticeToolsSheet(
            question = q,
            tool = activeTool,
            onSelectTool = ::pickTool,
            onClose = {
                sheetOpen = false
                activeTool = null
            },
            timerHidden = timerHidden,
            eliminator = eliminator,
            onClearCrossed = { crossed = emptySet() },
            crossed = crossed,
            zoom = zoom,
            onZoomIn = { zoom = PracticeTools.zoomIn(zoom) },
            onZoomOut = { zoom = PracticeTools.zoomOut(zoom) },
            onZoomReset = { zoom = 100 },
            contrast = contrast,
            expand = expandPassage,
            lineReader = lineReader,
            flagged = q.flagged,
            questions = state.questions,
            currentIndex = state.index,
            onJump = { index ->
                onJump(index)
                sheetOpen = false
                activeTool = null
            },
            calculator = calculator,
            onBreak = {
                sheetOpen = false
                activeTool = null
                takeBreak()
            },
            visited = visited,
            showAllQuestions = showAllQuestions,
            onToggleAllQuestions = { showAllQuestions = !showAllQuestions }
        )
    }

    if (confirmExclude) {
        AlertDialog(
            onDismissRequest = { confirmExclude = false },
            title = { Text(stringResource(R.string.practice_exclude_title)) },
            text = {
                Text(
                    stringResource(R.string.practice_exclude_body)
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmExclude = false
                    onSetStatus("excluded")
                }) { Text(stringResource(R.string.practice_exclude)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmExclude = false }) {
                    Text(stringResource(R.string.practice_cancel))
                }
            }
        )
    }
}

@Composable
private fun SetAsideCard(onSetStatus: (String) -> Unit, onExclude: () -> Unit) {
    SectionCard(stringResource(R.string.practice_set_aside_title)) {
        Text(
            stringResource(R.string.practice_set_aside_body),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline
        )
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            OutlinedButton(onClick = { onSetStatus("known") }) {
                Text(stringResource(R.string.practice_known_days, StudyStatus.DEFAULT_KNOWN_DAYS))
            }
            OutlinedButton(onClick = { onSetStatus("buried") }) {
                Text(stringResource(R.string.practice_bury))
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            OutlinedButton(onClick = { onSetStatus("suspended") }) {
                Text(stringResource(R.string.practice_suspend))
            }
            OutlinedButton(onClick = onExclude) { Text(stringResource(R.string.practice_exclude)) }
        }
    }
}

@Composable
private fun VerdictCard(
    verdict: GradedAnswer,
    detail: ResultDetail,
    explanation: String,
    nextReview: String?
) {
    val container = if (verdict.correct) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.errorContainer
    }
    Card(colors = CardDefaults.cardColors(containerColor = container), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(McqSpacing.s16), verticalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            Text(
                if (verdict.correct) stringResource(R.string.practice_correct)
                else stringResource(R.string.practice_incorrect),
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                stringResource(
                    R.string.practice_time_line,
                    detail.targetClock?.let {
                        stringResource(R.string.result_time_target, detail.timeLine, it)
                    } ?: detail.timeLine
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )

            detail.choices.forEach { choice ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "${choice.letter} · ${choice.text}",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                        color = when {
                            choice.isKey -> Color.Unspecified
                            choice.isMine -> MaterialTheme.colorScheme.error
                            else -> MaterialTheme.colorScheme.outline
                        }
                    )
                    if (choice.tag.isNotBlank()) {
                        Text(
                            choiceTag(choice.tag),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (choice.isKey) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            detail.matches.forEach { row ->
                Column {
                    Text(row.left, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        stringResource(R.string.practice_match_correct, row.correctRight),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (!row.right) {
                        Text(
                            stringResource(
                                R.string.practice_match_you,
                                row.picked.ifBlank { stringResource(R.string.practice_blank) }
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            detail.summary?.let { Text(summaryLine(it), style = MaterialTheme.typography.bodyMedium) }
            detail.numericNote?.let {
                Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
            }
            if (!detail.hasAnswer && verdict.expected.isNotBlank()) {
                Text(
                    stringResource(R.string.practice_answer, verdict.expected),
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            if (verdict.reason.isNotBlank() && verdict.mode != "match") {
                Text(gradingReason(verdict), style = MaterialTheme.typography.bodyMedium)
            }
            if (explanation.isNotBlank()) {
                Text(explanation, style = MaterialTheme.typography.bodyMedium)
            }
            nextReview?.let {
                Text(
                    stringResource(R.string.practice_next_review, it),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline
                )
            }
        }
    }
}
