package com.mcq_tracker.ui.screens

import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.mcq_tracker.R

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.mcq_tracker.domain.CardFormats
import com.mcq_tracker.domain.CardGenerator
import com.mcq_tracker.domain.CardMarkdown
import com.mcq_tracker.domain.CardScheduler
import com.mcq_tracker.domain.Flashcards
import com.mcq_tracker.domain.ImageOcclusion
import com.mcq_tracker.ui.CardDraft
import com.mcq_tracker.ui.FlashcardsMode
import com.mcq_tracker.ui.FlashcardsUi
import com.mcq_tracker.ui.FlashcardsViewModel
import com.mcq_tracker.ui.components.CardMarkdownText
import com.mcq_tracker.ui.components.OcclusionDiagram
import com.mcq_tracker.ui.components.SectionCard
import com.mcq_tracker.ui.components.StatTile
import com.mcq_tracker.ui.tokens.McqSpacing

/** `cards-view.js`: the local deck library, review loop, summary and settings. */
/** Shows the translated sentence for a card error code; the exact English text stays on the value. */
private fun cardFormatText(context: android.content.Context, message: String): String {
    val res = when (CardFormats.codeFor(message)) {
        "format" -> R.string.flashcards_err_format
        "archive_limit" -> R.string.flashcards_err_archive_limit
        "json" -> R.string.flashcards_err_json
        "cards_array" -> R.string.flashcards_err_cards_array
        "schema" -> R.string.flashcards_err_schema
        "path" -> R.string.flashcards_err_path
        "no_text" -> R.string.flashcards_err_no_text
        "separator" -> R.string.flashcards_err_separator
        "plain" -> R.string.flashcards_err_plain
        "prompt_answer" -> R.string.flashcards_err_prompt_answer
        "type" -> R.string.flashcards_err_type
        "front" -> R.string.flashcards_err_front
        "back" -> R.string.flashcards_err_back
        "cloze_text" -> R.string.flashcards_err_cloze_text
        "cloze_blank" -> R.string.flashcards_err_cloze_blank
        "essay_prompt" -> R.string.flashcards_err_essay_prompt
        "essay_criterion" -> R.string.flashcards_err_essay_criterion
        "worked_problem" -> R.string.flashcards_err_worked_problem
        "worked_step" -> R.string.flashcards_err_worked_step
        "sprint_question" -> R.string.flashcards_err_sprint_question
        "sprint_choices" -> R.string.flashcards_err_sprint_choices
        "sprint_answer" -> R.string.flashcards_err_sprint_answer
        "source_prompt" -> R.string.flashcards_err_source_prompt
        "source_answer" -> R.string.flashcards_err_source_answer
        else -> 0
    }
    if (res == 0) return message
    val value = CardFormats.valueFor(message)
    val needsValue = when (CardFormats.codeFor(message)) {
        "format", "prompt_answer", "type", "front", "back", "cloze_text", "cloze_blank",
        "essay_prompt", "essay_criterion", "worked_problem", "worked_step", "sprint_question",
        "sprint_choices", "sprint_answer", "source_prompt", "source_answer"
        -> value.isNotEmpty()
        else -> false
    }
    return if (needsValue) context.getString(res, value) else context.getString(res)
}

@Composable
fun FlashcardsScreen(vm: FlashcardsViewModel, onBack: () -> Unit) {
    val ui by vm.state.collectAsState()
    var settingsOpen by rememberSaveable { mutableStateOf(false) }
    var transferOpen by rememberSaveable { mutableStateOf(false) }
    var generateOpen by rememberSaveable { mutableStateOf(false) }
    if (transferOpen) {
        CardTransferScreen(ui, vm, onBack = { transferOpen = false })
        return
    }
    if (generateOpen) {
        CardGenerateScreen(ui, vm, onBack = { generateOpen = false; vm.clearGenerated() })
        return
    }
    if (settingsOpen) {
        FlashcardSettingsScreen(ui, updater = vm::saveSettings, onBack = { settingsOpen = false })
        return
    }
    ui.draft?.let { draft ->
        FlashcardEditor(ui, draft, vm, onBack = vm::cancelDraft)
        return
    }
    when (ui.mode) {
        FlashcardsMode.REVIEW -> FlashcardReview(ui, vm, onBack = vm::backToBrowse)
        FlashcardsMode.SUMMARY -> FlashcardSummary(ui, vm, onBack = vm::backToBrowse)
        else -> FlashcardBrowse(
            ui,
            vm,
            onBack,
            onSettings = { settingsOpen = true },
            onTransfer = { transferOpen = true },
            onGenerate = { generateOpen = true }
        )
    }
}

@Composable
private fun FlashcardBrowse(
    ui: FlashcardsUi,
    vm: FlashcardsViewModel,
    onBack: () -> Unit,
    onSettings: () -> Unit,
    onTransfer: () -> Unit,
    onGenerate: () -> Unit
) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(McqSpacing.s16),
        verticalArrangement = Arrangement.spacedBy(McqSpacing.s12)
    ) {
        TopRow(stringResource(R.string.flashcards_title), onBack)
        Text(
            stringResource(R.string.flashcards_intro),
            style = MaterialTheme.typography.bodyMedium
        )
        ui.message.takeIf { it.isNotBlank() }?.let {
            Text(it, color = MaterialTheme.colorScheme.primary)
            TextButton(onClick = vm::clearMessage) { Text(stringResource(R.string.flashcards_dismiss)) }
        }
        if (ui.cards.isEmpty()) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(McqSpacing.s16), verticalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                    Text(
                        stringResource(R.string.flashcards_none_title),
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(stringResource(R.string.flashcards_none_body))
                    Button(onClick = vm::startNew, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.flashcards_create_first))
                    }
                    Text(
                        stringResource(R.string.flashcards_boundary),
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
            return@Column
        }
        val due = ui.dueHere
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(McqSpacing.s16), verticalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                Text(
                    when {
                        due > 0 -> stringResource(R.string.flashcards_heading_queue)
                        ui.visibleCards.isNotEmpty() -> stringResource(R.string.flashcards_heading_library)
                        else -> stringResource(R.string.flashcards_heading_filtered)
                    },
                    style = MaterialTheme.typography.labelLarge
                )
                Text(
                    when {
                        due > 0 -> "$due flashcard${if (due == 1) "" else "s"} ready to review"
                        ui.visibleCards.isNotEmpty() -> "${ui.visibleCards.size} flashcard${if (ui.visibleCards.size == 1) "" else "s"} in this view"
                        else -> stringResource(R.string.flashcards_empty_none)
                    },
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    when {
                        due > 0 -> stringResource(R.string.flashcards_body_queue)
                        ui.visibleCards.isNotEmpty() -> stringResource(R.string.flashcards_body_scheduled)
                        else -> stringResource(R.string.flashcards_body_filter)
                    },
                    style = MaterialTheme.typography.bodySmall
                )
                Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                    Button(onClick = { vm.startReview(if (due > 0) "due" else "all") }, enabled = ui.visibleCards.isNotEmpty()) {
                        Text(
                            if (due > 0) stringResource(R.string.flashcards_start_review_due, due)
                            else stringResource(R.string.flashcards_review_all)
                        )
                    }
                    OutlinedButton(onClick = { vm.startReview("all", cram = true) }, enabled = ui.visibleCards.isNotEmpty()) {
                        Text(stringResource(R.string.flashcards_cram))
                    }
                }
                OutlinedButton(onClick = { vm.startReview("all", mother = true) }, enabled = ui.visibleCards.isNotEmpty()) {
                    Text(stringResource(R.string.flashcards_cram_mode))
                }
                Text(
                    stringResource(R.string.flashcards_cram_ratings),
                    style = MaterialTheme.typography.labelSmall
                )
                Text(
                    stringResource(R.string.flashcards_cram_note),
                    style = MaterialTheme.typography.labelSmall
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8), modifier = Modifier.fillMaxWidth()) {
            Button(onClick = vm::startNew) { Text(stringResource(R.string.flashcards_new)) }
            OutlinedButton(onClick = onTransfer) { Text(stringResource(R.string.flashcards_transfer)) }
            OutlinedButton(onClick = onGenerate) { Text(stringResource(R.string.flashcards_generate_open)) }
            OutlinedButton(onClick = onSettings) { Text(stringResource(R.string.flashcards_settings)) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s16)) {
            StatTile("${ui.stats.total}", "flashcards")
            StatTile("${ui.stats.due}", "due")
            StatTile("${ui.stats.fresh}", "new")
        }
        OutlinedTextField(
            value = ui.query,
            onValueChange = vm::setQuery,
            label = { Text(stringResource(R.string.flashcards_search)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Text(stringResource(R.string.flashcards_deck), style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8), modifier = Modifier.fillMaxWidth()) {
            FilterChip(
                selected = ui.deckFilter.isBlank(),
                onClick = { vm.selectDeck("") },
                label = { Text(stringResource(R.string.flashcards_all_decks)) }
            )
            ui.decks.take(8).forEach { deck ->
                FilterChip(
                    selected = ui.deckFilter == deck.name,
                    onClick = { vm.selectDeck(deck.name) },
                    label = { Text(stringResource(R.string.flashcards_deck_chip, deck.name, deck.total)) }
                )
            }
        }
        if (ui.courses.isNotEmpty()) {
            Text(stringResource(R.string.flashcards_course), style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8), modifier = Modifier.fillMaxWidth()) {
                FilterChip(
                    selected = ui.courseFilter.isBlank(),
                    onClick = { vm.selectCourse("") },
                    label = { Text(stringResource(R.string.flashcards_all_courses)) }
                )
                ui.courses.take(8).forEach { course ->
                    FilterChip(selected = ui.courseFilter == course, onClick = { vm.selectCourse(course) }, label = { Text(course) })
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            FilterChip(
                selected = ui.triageOnly,
                onClick = vm::toggleTriage,
                label = { Text(stringResource(R.string.flashcards_triage_chip, ui.triage.size)) }
            )
            if (ui.triage.isEmpty()) {
                Text(
                    stringResource(R.string.flashcards_triage_none),
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
        if (ui.triageOnly) {
            Text(stringResource(R.string.flashcards_triage_title), style = MaterialTheme.typography.titleMedium)
            ui.triage.forEach { row ->
                val card = ui.visibleCards.firstOrNull { it.id == row.id }
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(McqSpacing.s12), verticalArrangement = Arrangement.spacedBy(McqSpacing.s4)) {
                        Text(row.title, fontWeight = FontWeight.SemiBold)
                        Text(row.reasons.joinToString(" · ") { it.label }, style = MaterialTheme.typography.bodySmall)
                        TextButton(onClick = { card?.let(vm::edit) }) {
                            Text(stringResource(R.string.flashcards_fix))
                        }
                        TextButton(onClick = { vm.delete(row.id) }) {
                            Text(stringResource(R.string.flashcards_delete))
                        }
                    }
                }
            }
        } else if (ui.visibleCards.isEmpty()) {
            Text(stringResource(R.string.flashcards_no_match))
        } else {
            Text(stringResource(R.string.flashcards_in_view), style = MaterialTheme.typography.titleMedium)
            ui.visibleCards.take(100).forEach { card ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(McqSpacing.s12), verticalArrangement = Arrangement.spacedBy(McqSpacing.s4)) {
                        Text(card.title, fontWeight = FontWeight.SemiBold)
                        Text(
                            listOf(card.deck, card.course, card.typeLabel).filter { it.isNotBlank() }.joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            CardMarkdown.plain(card.displayBack).take(180),
                            style = MaterialTheme.typography.bodySmall
                        )
                        if (card.sourcePath.isNotBlank()) {
                            Text(
                                stringResource(R.string.flashcards_source, card.sourcePath),
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                        Text(
                            when {
                                card.attempts == 0 -> stringResource(R.string.flashcards_status_new)
                                Flashcards.isDue(card, ui.today, ui.now) -> stringResource(R.string.flashcards_status_due)
                                else -> stringResource(R.string.flashcards_status_due_on, card.nextReview)
                            },
                            style = MaterialTheme.typography.labelMedium
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                            TextButton(onClick = { vm.edit(card) }) {
                                Text(stringResource(R.string.flashcards_edit))
                            }
                            TextButton(onClick = { vm.delete(card.id) }) {
                                Text(stringResource(R.string.flashcards_delete))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CardTransferScreen(ui: FlashcardsUi, vm: FlashcardsViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    var mode by rememberSaveable { mutableStateOf("import") }
    var format by rememberSaveable { mutableStateOf("spaced") }
    var deck by rememberSaveable { mutableStateOf(ui.settings.defaultDeck.ifBlank { "Imported" }) }
    var text by rememberSaveable { mutableStateOf("") }
    var overwrite by rememberSaveable { mutableStateOf(false) }
    var notice by rememberSaveable { mutableStateOf("") }
    val formats = if (mode == "import") CardFormats.IMPORT_FORMATS else CardFormats.EXPORT_FORMATS
    val exported = remember(ui.cards, format, mode) {
        if (mode == "export") CardFormats.export(format, ui.cards, ui.today) else ""
    }
    val saveArchive = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            notice = runCatching {
                context.contentResolver.openOutputStream(uri)?.use { it.write(exported.toByteArray()) }
                    ?: error(context.getString(R.string.flashcards_open_failed))
                context.getString(R.string.flashcards_archive_saved)
            }.getOrElse {
                context.getString(R.string.flashcards_archive_save_failed, it.message.orEmpty())
            }
        }
    }
    val openArchive = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            text = runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    ?: error(context.getString(R.string.flashcards_read_failed))
            }.getOrElse {
                notice = context.getString(R.string.flashcards_archive_read_failed, it.message.orEmpty())
                ""
            }
            if (text.isNotBlank()) {
                mode = "import"
                format = "archive"
                notice = context.getString(R.string.flashcards_archive_loaded)
            }
        }
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(McqSpacing.s16),
        verticalArrangement = Arrangement.spacedBy(McqSpacing.s12)
    ) {
        TopRow(stringResource(R.string.flashcards_transfer_title), onBack)
        Text(
            stringResource(R.string.flashcards_transfer_intro),
            style = MaterialTheme.typography.bodyMedium
        )
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            FilterChip(selected = mode == "import", onClick = { mode = "import"; format = "spaced"; notice = "" }, label = { Text(stringResource(R.string.flashcards_import)) })
            FilterChip(selected = mode == "export", onClick = { mode = "export"; format = "quizlet"; notice = "" }, label = { Text(stringResource(R.string.flashcards_export)) })
        }
        Text(stringResource(R.string.flashcards_format), style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8), modifier = Modifier.fillMaxWidth()) {
            formats.forEach { option ->
                FilterChip(selected = format == option, onClick = { format = option; notice = "" }, label = { Text(formatLabel(option)) })
            }
        }
        when (format) {
            "spaced" -> Text(stringResource(R.string.flashcards_help_spaced), style = MaterialTheme.typography.bodySmall)
            "anki" -> Text(stringResource(R.string.flashcards_help_anki), style = MaterialTheme.typography.bodySmall)
            "quizlet" -> Text(stringResource(R.string.flashcards_help_quizlet), style = MaterialTheme.typography.bodySmall)
            "csv", "mdtable" -> Text(stringResource(R.string.flashcards_help_csv), style = MaterialTheme.typography.bodySmall)
            "plain" -> Text(stringResource(R.string.flashcards_help_plain), style = MaterialTheme.typography.bodySmall)
            "sfc" -> Text(stringResource(R.string.flashcards_help_sfc), style = MaterialTheme.typography.bodySmall)
            "archive" -> Text(stringResource(R.string.flashcards_help_archive), style = MaterialTheme.typography.bodySmall)
            "mochi" -> Text(stringResource(R.string.flashcards_help_mochi), style = MaterialTheme.typography.bodySmall)
            "gift" -> Text(stringResource(R.string.flashcards_help_gift), style = MaterialTheme.typography.bodySmall)
            "moodle" -> Text(stringResource(R.string.flashcards_help_moodle), style = MaterialTheme.typography.bodySmall)
            "json" -> Text(stringResource(R.string.flashcards_help_json), style = MaterialTheme.typography.bodySmall)
            "zip" -> Text(stringResource(R.string.flashcards_help_zip), style = MaterialTheme.typography.bodySmall)
        }
        if (format == "archive") {
            if (mode == "import") {
                OutlinedButton(onClick = { openArchive.launch(arrayOf("application/json", "text/plain")) }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.flashcards_open_archive))
                }
            } else {
                OutlinedButton(onClick = { saveArchive.launch(CardFormats.archiveFileName(ui.today)) }, enabled = exported.isNotBlank(), modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.flashcards_save_archive))
                }
            }
        }
        if (mode == "import") {
            OutlinedTextField(
                value = deck,
                onValueChange = { deck = it },
                label = { Text(stringResource(R.string.flashcards_fallback_deck)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            if (format == "archive") {
                FilterChip(selected = overwrite, onClick = { overwrite = !overwrite }, label = { Text(stringResource(R.string.flashcards_overwrite)) })
            }
        }
        OutlinedTextField(
            value = if (mode == "export") exported else text,
            onValueChange = { if (mode == "import") text = it },
            label = {
                Text(
                    if (mode == "export") {
                        stringResource(R.string.flashcards_exported, formatName(context, format))
                    } else {
                        stringResource(R.string.flashcards_paste, formatName(context, format))
                    }
                )
            },
            minLines = 10,
            readOnly = mode == "export",
            modifier = Modifier.fillMaxWidth()
        )
        if (notice.isNotBlank()) Text(notice, color = MaterialTheme.colorScheme.primary)
        if (mode == "import") {
            Text(
                stringResource(R.string.flashcards_pasted_stats, text.length, ui.cards.size),
                style = MaterialTheme.typography.labelSmall
            )
            Button(
                onClick = {
                    if (text.isBlank()) {
                        notice = context.getString(R.string.flashcards_paste_first)
                    } else if (format == "archive") {
                        val parsed = CardFormats.parseArchive(text)
                        val archive = parsed.archive
                        if (archive == null) {
                            notice = parsed.error
                        } else {
                            val plan = CardFormats.planArchive(archive, ui.cards, overwrite)
                            val cards = CardFormats.cardsFromArchive(plan.cardsToSave)
                            if (cards.isEmpty()) {
                                notice = buildString {
                                    append(
                                        context.getString(
                                            R.string.flashcards_nothing_restore,
                                            plan.skip.size
                                        )
                                    )
                                    if (plan.invalid.isNotEmpty()) {
                                        append(
                                            context.getString(
                                                R.string.flashcards_unreadable_suffix,
                                                plan.invalid.size
                                            )
                                        )
                                    }
                                    append(context.getString(R.string.flashcards_dot))
                                    if (archive.issues.isNotEmpty()) {
                                        append(" " + cardFormatText(context, archive.issues.first()))
                                    }
                                }
                            } else {
                                val success = context.getString(
                                    R.string.flashcards_archive_result,
                                    plan.create.size,
                                    plan.update.size,
                                    plan.skip.size
                                ) + if (plan.invalid.isEmpty()) {
                                    context.getString(R.string.flashcards_dot)
                                } else {
                                    context.getString(
                                        R.string.flashcards_unreadable_suffix,
                                        plan.invalid.size
                                    )
                                }
                                vm.importCards(cards, overwrite = true, success = success)
                                onBack()
                            }
                        }
                    } else {
                        val parsed = CardFormats.parse(format, text, "Imported $format", deck, ui.today)
                        if (parsed.cards.isEmpty()) {
                            notice = parsed.errors.firstOrNull()?.let { cardFormatText(context, it) }
                                ?: context.getString(R.string.flashcards_no_cards_found)
                        } else {
                            val suffix = when {
                                parsed.skipped > 0 -> context.getString(
                                    R.string.flashcards_skipped_suffix,
                                    parsed.skipped
                                )
                                parsed.errors.isNotEmpty() ->
                                    " " + cardFormatText(context, parsed.errors.first())
                                else -> context.getString(R.string.flashcards_dot)
                            }
                            vm.importCards(
                                parsed.cards,
                                overwrite = false,
                                success = context.getString(
                                    R.string.flashcards_import_result,
                                    parsed.cards.size,
                                    formatName(context, format)
                                ) + suffix
                            )
                            onBack()
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text(stringResource(R.string.flashcards_import_cards)) }
        } else {
            Text(
                stringResource(R.string.flashcards_cards_chars, ui.cards.size, exported.length),
                style = MaterialTheme.typography.labelSmall
            )
            Button(
                onClick = {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("MCQ cards", exported))
                    notice = context.getString(R.string.flashcards_copied, formatName(context, format))
                },
                enabled = exported.isNotBlank(),
                modifier = Modifier.fillMaxWidth()
            ) { Text(stringResource(R.string.flashcards_copy_export)) }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.MaskField(label: String, value: Double, update: (Double) -> Unit) {
    OutlinedTextField(
        value = ImageOcclusion.number(value),
        onValueChange = { text -> text.toDoubleOrNull()?.let(update) },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier.weight(1f)
    )
}

private fun formatLabel(format: String): String = when (format) {
    "spaced" -> "Spaced Repetition"
    "anki" -> "Anki text"
    "quizlet" -> "Quizlet"
    "csv" -> "CSV"
    "mdtable" -> "Markdown table"
    "plain" -> "Plain Markdown"
    "sfc" -> "SFC block"
    "archive" -> "Archive JSON"
    "mochi" -> "Mochi"
    "gift" -> "GIFT"
    "moodle" -> "Moodle XML"
    "json" -> "JSON questions"
    "zip" -> "ZIP of card files"
    else -> format
}

/** The shown format name; `formatLabel` keeps the English name for stored values. */
private fun formatName(context: Context, format: String): String = when (format) {
    "spaced" -> context.getString(R.string.flashcards_format_spaced)
    "anki" -> context.getString(R.string.flashcards_format_anki)
    "quizlet" -> context.getString(R.string.flashcards_format_quizlet)
    "mdtable" -> context.getString(R.string.flashcards_format_mdtable)
    "plain" -> context.getString(R.string.flashcards_format_plain)
    "archive" -> context.getString(R.string.flashcards_format_archive)
    "mochi" -> context.getString(R.string.flashcards_format_mochi)
    "gift" -> context.getString(R.string.flashcards_format_gift)
    "moodle" -> context.getString(R.string.flashcards_format_moodle)
    "json" -> context.getString(R.string.flashcards_format_json)
    "zip" -> context.getString(R.string.flashcards_format_zip)
    else -> formatLabel(format)
}


@Composable
private fun FlashcardReview(ui: FlashcardsUi, vm: FlashcardsViewModel, onBack: () -> Unit) {
    val card = ui.current
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(McqSpacing.s16),
        verticalArrangement = Arrangement.spacedBy(McqSpacing.s12)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8), modifier = Modifier.fillMaxWidth()) {
            TextButton(onClick = onBack) { Text(stringResource(R.string.flashcards_decks)) }
            Text(
                if (ui.mother) {
                    stringResource(R.string.flashcards_known, ui.motherTotal - ui.queue.size, ui.motherTotal)
                } else {
                    stringResource(R.string.flashcards_index, ui.index + 1, ui.queue.size)
                }
            )
        }
        if (ui.mother) {
            Text(stringResource(R.string.flashcards_cram_mode))
        } else if (ui.cram) {
            Text(stringResource(R.string.flashcards_cram_three))
        }
        if (card == null) {
            Text(stringResource(R.string.flashcards_loading_card))
            return@Column
        }
        Text(listOf(card.deck, card.course, card.typeLabel).filter { it.isNotBlank() }.joinToString(" · "), style = MaterialTheme.typography.labelMedium)
        if (card.cardType == "image-occlusion") {
            OcclusionDiagram(
                path = card.image,
                mask = ImageOcclusion.maskOf(card),
                revealed = ui.revealed,
                label = ImageOcclusion.revealLabel(card),
                modifier = Modifier.fillMaxWidth()
            )
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(McqSpacing.s16), verticalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                CardMarkdownText(card.displayFront, style = MaterialTheme.typography.headlineSmall)
            }
        }
        if (!ui.revealed) {
            val mode = if (card.cardType == "image-occlusion") "flip" else Flashcards.resolveAnswerMode(
                Flashcards.effectiveAnswerMode(card, ui.settings), true
            )
            if (!ui.mother && mode != "flip") {
                OutlinedTextField(
                    value = ui.typedAnswer,
                    onValueChange = { vm.updateTypedAnswer(it) },
                    label = { Text(stringResource(R.string.flashcards_your_answer)) },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(onClick = { vm.checkTyped(ui.typedAnswer) }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.flashcards_check_answer))
                }
                Text(stringResource(R.string.flashcards_exact_note))
                TextButton(onClick = vm::showAnswer) {
                    Text(stringResource(R.string.flashcards_show_and_grade))
                }
            } else {
                Button(onClick = vm::showAnswer, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.flashcards_show_answer))
                }
                Text(
                    if (ui.mother) stringResource(R.string.flashcards_flip_cram)
                    else stringResource(R.string.flashcards_flip)
                )
            }
        } else {
            ui.verdict?.let { verdict ->
                val label = when (verdict.verdict) {
                    "correct" -> stringResource(R.string.flashcards_result_correct)
                    "partial" -> stringResource(R.string.flashcards_result_partial)
                    else -> stringResource(R.string.flashcards_result_else)
                }
                Text(label, style = MaterialTheme.typography.titleMedium)
                Text(verdict.reason, style = MaterialTheme.typography.bodySmall)
                if (ui.typedAnswer.isNotBlank()) {
                    Text(stringResource(R.string.flashcards_you_wrote, ui.typedAnswer))
                }
            }
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(McqSpacing.s16), verticalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                    Text(
                        if (card.isVocab) stringResource(R.string.flashcards_definition)
                        else stringResource(R.string.flashcards_answer),
                        style = MaterialTheme.typography.labelLarge
                    )
                    CardMarkdownText(card.displayBack, style = MaterialTheme.typography.titleLarge)
                    if (card.example.isNotBlank()) {
                        Text(stringResource(R.string.flashcards_example), style = MaterialTheme.typography.labelLarge)
                        CardMarkdownText(card.example, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            if (ui.mother) {
                Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                    Button(onClick = { vm.rateMother(false) }) {
                        Text(stringResource(R.string.flashcards_dont_know))
                    }
                    Button(onClick = { vm.rateMother(true) }) {
                        Text(stringResource(R.string.flashcards_know))
                    }
                }
                Text(stringResource(R.string.flashcards_practice_only))
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8), modifier = Modifier.fillMaxWidth()) {
                    listOf("again", "hard", "good", "easy").forEach { grade ->
                        Button(onClick = { vm.rate(grade) }, modifier = Modifier.weight(1f)) {
                            Column {
                                Text(Flashcards.GRADE_LABELS.getValue(grade))
                                Text(if (ui.cram) CardScheduler.cramLabel(grade) else CardScheduler.formatInterval(ui.previews[grade] ?: 0))
                            }
                        }
                    }
                }
                Text(stringResource(R.string.flashcards_rate_hint))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                TextButton(onClick = { vm.setStatus(card.id, "suspended") }) {
                    Text(stringResource(R.string.flashcards_suspend))
                }
                TextButton(onClick = { vm.setStatus(card.id, "excluded") }) {
                    Text(stringResource(R.string.flashcards_exclude))
                }
                TextButton(onClick = { vm.setStatus(card.id, "active") }) {
                    Text(stringResource(R.string.flashcards_keep_active))
                }
            }
        }
    }
}

@Composable
private fun FlashcardSummary(ui: FlashcardsUi, vm: FlashcardsViewModel, onBack: () -> Unit) {
    val session = ui.session
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(McqSpacing.s16),
        verticalArrangement = Arrangement.spacedBy(McqSpacing.s12)
    ) {
        TopRow(
            if (ui.mother) stringResource(R.string.flashcards_cram_complete)
            else if (ui.cram) stringResource(R.string.flashcards_cram_session_complete)
            else stringResource(R.string.flashcards_review_complete),
            onBack
        )
        Text(
            if (ui.mother) {
                "${ui.motherTotal} card${if (ui.motherTotal == 1) "" else "s"} cleared in ${session.reviewed} answer${if (session.reviewed == 1) "" else "s"}" +
                    if (session.motherUnknown > 0) " · ${session.motherUnknown} marked Do not know along the way." else "."
            } else {
                "${session.reviewed} card${if (session.reviewed == 1) "" else "s"} reviewed · ${session.correct} recalled."
            }
        )
        Text(
            if (ui.mother) {
                stringResource(R.string.flashcards_cram_summary, session.correct, session.motherUnknown)
            } else {
                stringResource(
                    R.string.flashcards_review_summary,
                    session.again,
                    session.hard,
                    session.good,
                    session.easy
                )
            }
        )
        Button(onClick = { vm.startReview("all", cram = ui.cram, mother = ui.mother) }, modifier = Modifier.fillMaxWidth()) {
            Text(
                if (ui.cram || ui.mother) stringResource(R.string.flashcards_cram_again)
                else stringResource(R.string.flashcards_review_again)
            )
        }
        OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.flashcards_back_to_decks))
        }
    }
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
private fun FlashcardEditor(ui: FlashcardsUi, draft: CardDraft, vm: FlashcardsViewModel, onBack: () -> Unit) {
    var local by remember(draft) { mutableStateOf(draft) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(McqSpacing.s16),
        verticalArrangement = Arrangement.spacedBy(McqSpacing.s8)
    ) {
        TopRow(
            if (draft.id.isBlank()) stringResource(R.string.flashcards_new_card)
            else stringResource(R.string.flashcards_edit_card),
            onBack
        )
        if (ui.message.isNotBlank()) Text(ui.message, color = MaterialTheme.colorScheme.error)
        OutlinedTextField(local.title, { local = local.copy(title = it) }, label = { Text(stringResource(R.string.flashcards_title_optional)) }, modifier = Modifier.fillMaxWidth())
        Text(stringResource(R.string.flashcards_type), style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            FilterChip(selected = local.kind == "card", onClick = { local = local.copy(kind = "card") }, label = { Text(stringResource(R.string.flashcards_flashcard)) })
            FilterChip(selected = local.kind == "vocab", onClick = { local = local.copy(kind = "vocab") }, label = { Text(stringResource(R.string.flashcards_vocabulary)) })
        }
        if (local.kind == "card") {
            Text(stringResource(R.string.flashcards_card_style), style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                Flashcards.CARD_TYPES.forEach { type ->
                    FilterChip(selected = local.cardType == type, onClick = { local = local.copy(cardType = type) }, label = { Text(Flashcards.CARD_TYPE_LABELS.getValue(type)) })
                }
            }
        }
        OutlinedTextField(
            local.front, { local = local.copy(front = it) },
            label = {
                Text(
                    if (local.kind == "vocab") stringResource(R.string.flashcards_term)
                    else stringResource(R.string.flashcards_front)
                )
            },
            minLines = 3, modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            local.back, { local = local.copy(back = it) },
            label = {
                Text(
                    if (local.kind == "vocab") stringResource(R.string.flashcards_definition)
                    else stringResource(R.string.flashcards_back)
                )
            },
            minLines = 3, modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(local.deck, { local = local.copy(deck = it) }, label = { Text(stringResource(R.string.flashcards_deck)) }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(local.course, { local = local.copy(course = it) }, label = { Text(stringResource(R.string.flashcards_course_optional)) }, modifier = Modifier.fillMaxWidth())
        if (local.cardType == "image-occlusion") {
            val context = LocalContext.current
            val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                if (uri != null) {
                    runCatching {
                        context.contentResolver.takePersistableUriPermission(
                            uri,
                            android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                        )
                    }
                    local = local.copy(image = uri.toString())
                }
            }
            Text(stringResource(R.string.flashcards_diagram), style = MaterialTheme.typography.labelLarge)
            OutlinedButton(onClick = { pickImage.launch(arrayOf("image/*")) }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.flashcards_pick_image))
            }
            OutlinedTextField(local.image, { local = local.copy(image = it) }, label = { Text(stringResource(R.string.flashcards_image_path)) }, modifier = Modifier.fillMaxWidth())
            OcclusionDiagram(
                path = local.image,
                mask = ImageOcclusion.Mask(local.maskX, local.maskY, local.maskW, local.maskH, local.maskLabel),
                revealed = true,
                label = local.maskLabel,
                editable = true,
                onMaskChange = { mask ->
                    local = local.copy(maskX = mask.x, maskY = mask.y, maskW = mask.w, maskH = mask.h)
                }
            )
            Text(
                stringResource(R.string.flashcards_occlusion_hint),
                style = MaterialTheme.typography.labelSmall
            )
            Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                MaskField("x %", local.maskX) { local = local.copy(maskX = it) }
                MaskField("y %", local.maskY) { local = local.copy(maskY = it) }
                MaskField("width %", local.maskW) { local = local.copy(maskW = it) }
                MaskField("height %", local.maskH) { local = local.copy(maskH = it) }
            }
            OutlinedTextField(local.maskLabel, { local = local.copy(maskLabel = it) }, label = { Text(stringResource(R.string.flashcards_hidden_label)) }, modifier = Modifier.fillMaxWidth())
        }
        Text(stringResource(R.string.flashcards_answer_mode), style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            listOf("flip", "type").forEach { mode ->
                FilterChip(selected = local.answerMode == mode, onClick = { local = local.copy(answerMode = mode) }, label = { Text(mode.replaceFirstChar { it.uppercase() }) })
            }
        }
        Text(stringResource(R.string.flashcards_strictness), style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            Flashcards.GRADING_STRICTNESS.forEach { level ->
                FilterChip(selected = local.gradingStrictness == level, onClick = { local = local.copy(gradingStrictness = level) }, label = { Text(level.replaceFirstChar { it.uppercase() }) })
            }
        }
        Text(stringResource(R.string.flashcards_scheduler), style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            listOf("ladder", "sm2", "fsrs").forEach { scheduler ->
                FilterChip(selected = local.scheduler == scheduler, onClick = { local = local.copy(scheduler = scheduler) }, label = { Text(scheduler.uppercase()) })
            }
        }
        Button(onClick = { vm.updateDraft(local); vm.saveDraft() }, modifier = Modifier.fillMaxWidth()) {
            Text(
                if (draft.id.isBlank()) stringResource(R.string.flashcards_create_card)
                else stringResource(R.string.flashcards_save_card)
            )
        }
        OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.flashcards_cancel))
        }
    }
}

@Composable
private fun FlashcardSettingsScreen(ui: FlashcardsUi, updater: (Flashcards.Settings) -> Unit, onBack: () -> Unit) {
    var local by remember(ui.settings) { mutableStateOf(ui.settings) }
    var deckName by remember { mutableStateOf("") }
    var deckCourse by remember { mutableStateOf("") }
    var deckIntervals by remember { mutableStateOf("") }
    var deckRetention by remember { mutableStateOf("") }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(McqSpacing.s16),
        verticalArrangement = Arrangement.spacedBy(McqSpacing.s8)
    ) {
        TopRow(stringResource(R.string.flashcards_settings_title), onBack)
        OutlinedTextField(local.defaultDeck, { local = local.copy(defaultDeck = it) }, label = { Text(stringResource(R.string.flashcards_default_deck)) }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(local.reviewLimit.toString(), { local = local.copy(reviewLimit = it.toIntOrNull() ?: local.reviewLimit) }, label = { Text(stringResource(R.string.flashcards_review_limit)) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
        Text(stringResource(R.string.flashcards_order), style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            FilterChip(selected = local.order == "due", onClick = { local = local.copy(order = "due") }, label = { Text(stringResource(R.string.flashcards_due_first)) })
            FilterChip(selected = local.order == "all", onClick = { local = local.copy(order = "all") }, label = { Text(stringResource(R.string.flashcards_all_cards)) })
        }
        Text(stringResource(R.string.flashcards_default_mode), style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            listOf("flip", "type").forEach { mode ->
                FilterChip(selected = local.answerMode == mode, onClick = { local = local.copy(answerMode = mode) }, label = { Text(mode.replaceFirstChar { it.uppercase() }) })
            }
        }
        Text(stringResource(R.string.flashcards_strictness_label), style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            Flashcards.GRADING_STRICTNESS.forEach { level ->
                FilterChip(selected = local.gradingStrictness == level, onClick = { local = local.copy(gradingStrictness = level) }, label = { Text(level.replaceFirstChar { it.uppercase() }) })
            }
        }
        FilterChip(selected = local.sameDayReviews, onClick = { local = local.copy(sameDayReviews = !local.sameDayReviews) }, label = { Text(stringResource(R.string.flashcards_same_day)) })
        FilterChip(selected = local.adaptiveFrequency, onClick = { local = local.copy(adaptiveFrequency = !local.adaptiveFrequency) }, label = { Text(stringResource(R.string.flashcards_adaptive)) })
        OutlinedTextField(local.intervals.joinToString(", "), { text -> local = local.copy(intervals = text.split(",").mapNotNull { it.trim().toIntOrNull() }) }, label = { Text(stringResource(R.string.flashcards_ladder_intervals)) }, modifier = Modifier.fillMaxWidth())
        Text(stringResource(R.string.flashcards_global_scheduler), style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            FilterChip(selected = local.scheduler == "ladder", onClick = { local = local.copy(scheduler = "ladder") }, label = { Text(stringResource(R.string.flashcards_ladder)) })
            FilterChip(selected = local.scheduler == "fsrs", onClick = { local = local.copy(scheduler = "fsrs") }, label = { Text("FSRS") })
        }
        OutlinedTextField(local.fsrsRetention.toString(), { local = local.copy(fsrsRetention = it.toDoubleOrNull() ?: local.fsrsRetention) }, label = { Text(stringResource(R.string.flashcards_fsrs_retention)) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
        Text(stringResource(R.string.flashcards_decks_section), style = MaterialTheme.typography.titleMedium)
        local.decks.forEach { deck ->
            Text("${deck.name}${if (deck.course.isNotBlank()) " · ${deck.course}" else ""}", fontWeight = FontWeight.SemiBold)
            Text(
                listOf(
                    if (deck.scheduler.isNotBlank()) deck.scheduler.uppercase() else "global scheduler",
                    if (deck.intervals.isNotEmpty()) "intervals ${deck.intervals.joinToString(",")}" else "global intervals",
                    if (deck.fsrsRetention > 0) "retention ${deck.fsrsRetention}" else ""
                ).filter { it.isNotBlank() }.joinToString(" · "),
                style = MaterialTheme.typography.labelSmall
            )
        }
        OutlinedTextField(deckName, { deckName = it }, label = { Text(stringResource(R.string.flashcards_new_deck_name)) }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(deckCourse, { deckCourse = it }, label = { Text(stringResource(R.string.flashcards_deck_course)) }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(deckIntervals, { deckIntervals = it }, label = { Text(stringResource(R.string.flashcards_deck_intervals)) }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(deckRetention, { deckRetention = it }, label = { Text(stringResource(R.string.flashcards_deck_retention)) }, modifier = Modifier.fillMaxWidth())
        OutlinedButton(
            onClick = {
                if (deckName.isNotBlank()) {
                    local = local.copy(
                        decks = local.decks + Flashcards.Deck(
                            name = deckName, course = deckCourse,
                            intervals = deckIntervals.split(",").mapNotNull { it.trim().toIntOrNull() },
                            fsrsRetention = deckRetention.toDoubleOrNull() ?: 0.0
                        )
                    )
                    deckName = ""; deckCourse = ""; deckIntervals = ""; deckRetention = ""
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text(stringResource(R.string.flashcards_add_deck)) }
        Button(onClick = { updater(local) }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.flashcards_save_settings)) }
    }
}

@Composable
private fun TopRow(title: String, onBack: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8), modifier = Modifier.fillMaxWidth()) {
        TextButton(onClick = onBack) { Text(stringResource(R.string.flashcards_nav_back)) }
        Text(title, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
    }
}

/** The generator error and status sentences, built from the code the view model keeps. */
private fun generatorText(context: android.content.Context, code: String): String = when (code) {
    "no_provider" -> context.getString(R.string.flashcards_gen_no_provider)
    "no_text" -> context.getString(R.string.flashcards_gen_no_text)
    "no_preset" -> context.getString(R.string.flashcards_gen_no_preset)
    "no_key" -> context.getString(R.string.flashcards_gen_no_key)
    "no_model" -> context.getString(R.string.flashcards_gen_no_model)
    "no_base" -> context.getString(R.string.flashcards_gen_no_base)
    "opencode" -> context.getString(R.string.flashcards_gen_opencode)
    "rejected_key" -> context.getString(R.string.flashcards_gen_rejected_key)
    "rate_limited" -> context.getString(R.string.flashcards_gen_rate_limited)
    "not_found" -> context.getString(R.string.flashcards_gen_not_found)
    "server" -> context.getString(R.string.flashcards_gen_server)
    "unreachable" -> context.getString(R.string.flashcards_gen_unreachable)
    "bad_body" -> context.getString(R.string.flashcards_gen_bad_body)
    "empty_reply" -> context.getString(R.string.flashcards_gen_empty_reply)
    "empty" -> context.getString(R.string.flashcards_gen_empty)
    "unreadable" -> context.getString(R.string.flashcards_gen_unreadable)
    "already_have" -> context.getString(R.string.flashcards_gen_already_have)
    else -> context.getString(R.string.flashcards_gen_failed)
}

/**
 * `card-generator.js` / `cards-extract.js`: ask the provider for cards, look at
 * the preview, then add all of them or one at a time. Nothing is saved before
 * that, and every card is marked with the generator as its source.
 */
@Composable
private fun CardGenerateScreen(ui: FlashcardsUi, vm: FlashcardsViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    var mode by rememberSaveable { mutableStateOf(CardGenerator.MODE_GENERATE) }
    var text by rememberSaveable { mutableStateOf("") }
    var deck by rememberSaveable { mutableStateOf(ui.settings.defaultDeck.ifBlank { CardGenerator.DEFAULT_DECK }) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(McqSpacing.s16),
        verticalArrangement = Arrangement.spacedBy(McqSpacing.s12)
    ) {
        TopRow(stringResource(R.string.flashcards_generate_title), onBack)
        Text(
            stringResource(R.string.flashcards_generate_intro),
            style = MaterialTheme.typography.bodyMedium
        )
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            FilterChip(
                selected = mode == CardGenerator.MODE_GENERATE,
                onClick = { mode = CardGenerator.MODE_GENERATE },
                label = { Text(stringResource(R.string.flashcards_generate_mode_generate)) }
            )
            FilterChip(
                selected = mode == CardGenerator.MODE_EXTRACT,
                onClick = { mode = CardGenerator.MODE_EXTRACT },
                label = { Text(stringResource(R.string.flashcards_generate_mode_extract)) }
            )
        }
        Text(
            stringResource(R.string.flashcards_generate_source),
            style = MaterialTheme.typography.labelSmall
        )
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            label = {
                Text(
                    stringResource(
                        if (mode == CardGenerator.MODE_EXTRACT) R.string.flashcards_generate_paste_extract
                        else R.string.flashcards_generate_paste_generate
                    )
                )
            },
            minLines = 8,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = deck,
            onValueChange = { deck = it },
            label = { Text(stringResource(R.string.flashcards_generate_deck)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Button(
            onClick = { vm.generate(mode, text, deck, "") },
            enabled = !ui.generating,
            modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
        ) {
            Text(
                stringResource(
                    if (ui.generating) R.string.flashcards_generate_busy else R.string.flashcards_generate_run
                )
            )
        }
        if (ui.generateCode.isNotEmpty()) {
            val generatorColor = if (ui.generateCode == CardGenerator.CODE_OK || ui.generateCode == "added" || ui.generateCode == "added_one") {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.error
            }
            Text(generatorText(context, ui.generateCode), color = generatorColor)
        }
        if (ui.generateAdded > 0) {
            Text(
                pluralStringResource(R.plurals.flashcards_generate_added, ui.generateAdded, ui.generateAdded),
                color = MaterialTheme.colorScheme.primary
            )
        }
        if (ui.generated.isNotEmpty()) {
            Text(
                pluralStringResource(R.plurals.flashcards_generate_preview, ui.generated.size, ui.generated.size),
                style = MaterialTheme.typography.labelLarge
            )
            if (ui.generateDropped > 0) {
                Text(
                    pluralStringResource(R.plurals.flashcards_generate_dropped, ui.generateDropped, ui.generateDropped),
                    style = MaterialTheme.typography.labelSmall
                )
            }
            ui.generated.forEachIndexed { index, card ->
                Card(Modifier.fillMaxWidth()) {
                    Column(
                        Modifier.padding(McqSpacing.s12),
                        verticalArrangement = Arrangement.spacedBy(McqSpacing.s4)
                    ) {
                        Text(card.front, style = MaterialTheme.typography.titleSmall)
                        Text(card.back, style = MaterialTheme.typography.bodySmall)
                        Text(
                            card.deck + " · " + card.sourceNote,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.outline
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                            TextButton(onClick = { vm.addGeneratedAt(index) }) {
                                Text(stringResource(R.string.flashcards_generate_add_one))
                            }
                        }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                Button(onClick = vm::addGenerated) {
                    Text(stringResource(R.string.flashcards_generate_add_all))
                }
                OutlinedButton(onClick = vm::clearGenerated) {
                    Text(stringResource(R.string.flashcards_generate_clear))
                }
            }
        }
    }
}
