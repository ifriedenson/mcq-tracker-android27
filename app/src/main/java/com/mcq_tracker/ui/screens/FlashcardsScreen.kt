package com.mcq_tracker.ui.screens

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
@Composable
fun FlashcardsScreen(vm: FlashcardsViewModel, onBack: () -> Unit) {
    val ui by vm.state.collectAsState()
    var settingsOpen by rememberSaveable { mutableStateOf(false) }
    var transferOpen by rememberSaveable { mutableStateOf(false) }
    if (transferOpen) {
        CardTransferScreen(ui, vm, onBack = { transferOpen = false })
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
        else -> FlashcardBrowse(ui, vm, onBack, onSettings = { settingsOpen = true }, onTransfer = { transferOpen = true })
    }
}

@Composable
private fun FlashcardBrowse(ui: FlashcardsUi, vm: FlashcardsViewModel, onBack: () -> Unit, onSettings: () -> Unit, onTransfer: () -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(McqSpacing.s16),
        verticalArrangement = Arrangement.spacedBy(McqSpacing.s12)
    ) {
        TopRow("Flashcards", onBack)
        Text(
            "Build decks, clear what is due, and keep every flashcard tied to its source note.",
            style = MaterialTheme.typography.bodyMedium
        )
        ui.message.takeIf { it.isNotBlank() }?.let {
            Text(it, color = MaterialTheme.colorScheme.primary)
            TextButton(onClick = vm::clearMessage) { Text("Dismiss") }
        }
        if (ui.cards.isEmpty()) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(McqSpacing.s16), verticalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                    Text("No flashcards yet", style = MaterialTheme.typography.titleLarge)
                    Text("Create a flashcard or a vocabulary note, or import a deck you already have. Each flashcard is a Markdown note with its own deck, course tag and review history.")
                    Button(onClick = vm::startNew, modifier = Modifier.fillMaxWidth()) { Text("Create the first flashcard") }
                    Text(
                        "Android stores this card locally; the Markdown note itself stays a vault boundary.",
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
                        due > 0 -> "Review queue"
                        ui.visibleCards.isNotEmpty() -> "Flashcard library"
                        else -> "Filtered view"
                    },
                    style = MaterialTheme.typography.labelLarge
                )
                Text(
                    when {
                        due > 0 -> "$due flashcard${if (due == 1) "" else "s"} ready to review"
                        ui.visibleCards.isNotEmpty() -> "${ui.visibleCards.size} flashcard${if (ui.visibleCards.size == 1) "" else "s"} in this view"
                        else -> "No flashcards match this view"
                    },
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    when {
                        due > 0 -> "Clear the due queue first, then work through any new flashcards."
                        ui.visibleCards.isNotEmpty() -> "Everything in this view is scheduled ahead. Start a review to browse the deck."
                        else -> "Clear a deck or course filter, or add a flashcard to this deck."
                    },
                    style = MaterialTheme.typography.bodySmall
                )
                Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                    Button(onClick = { vm.startReview(if (due > 0) "due" else "all") }, enabled = ui.visibleCards.isNotEmpty()) {
                        Text(if (due > 0) "Start review ($due)" else "Review all flashcards")
                    }
                    OutlinedButton(onClick = { vm.startReview("all", cram = true) }, enabled = ui.visibleCards.isNotEmpty()) {
                        Text("Cram session")
                    }
                }
                OutlinedButton(onClick = { vm.startReview("all", mother = true) }, enabled = ui.visibleCards.isNotEmpty()) {
                    Text("Cram · Know / Do not know")
                }
                Text("Cram session ratings: Again 3m · Hard 5m · Good 10m · Easy 1d.", style = MaterialTheme.typography.labelSmall)
                Text("Cram loops every flashcard until you know it, with only Know and Do not know. It never changes due dates.", style = MaterialTheme.typography.labelSmall)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8), modifier = Modifier.fillMaxWidth()) {
            Button(onClick = vm::startNew) { Text("New flashcard") }
            OutlinedButton(onClick = onTransfer) { Text("Import / export") }
            OutlinedButton(onClick = onSettings) { Text("Settings") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s16)) {
            StatTile("${ui.stats.total}", "flashcards")
            StatTile("${ui.stats.due}", "due")
            StatTile("${ui.stats.fresh}", "new")
        }
        OutlinedTextField(
            value = ui.query,
            onValueChange = vm::setQuery,
            label = { Text("Search cards") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Text("Deck", style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8), modifier = Modifier.fillMaxWidth()) {
            FilterChip(selected = ui.deckFilter.isBlank(), onClick = { vm.selectDeck("") }, label = { Text("All decks") })
            ui.decks.take(8).forEach { deck ->
                FilterChip(selected = ui.deckFilter == deck.name, onClick = { vm.selectDeck(deck.name) }, label = { Text("${deck.name} ${deck.total}") })
            }
        }
        if (ui.courses.isNotEmpty()) {
            Text("Course", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8), modifier = Modifier.fillMaxWidth()) {
                FilterChip(selected = ui.courseFilter.isBlank(), onClick = { vm.selectCourse("") }, label = { Text("All courses") })
                ui.courses.take(8).forEach { course ->
                    FilterChip(selected = ui.courseFilter == course, onClick = { vm.selectCourse(course) }, label = { Text(course) })
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            FilterChip(selected = ui.triageOnly, onClick = vm::toggleTriage, label = { Text("Needs review ${ui.triage.size}") })
            if (ui.triage.isEmpty()) Text("No duplicates, long fronts, echoed answers or single-cloze cards.", style = MaterialTheme.typography.bodySmall)
        }
        if (ui.triageOnly) {
            Text("Needs review", style = MaterialTheme.typography.titleMedium)
            ui.triage.forEach { row ->
                val card = ui.visibleCards.firstOrNull { it.id == row.id }
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(McqSpacing.s12), verticalArrangement = Arrangement.spacedBy(McqSpacing.s4)) {
                        Text(row.title, fontWeight = FontWeight.SemiBold)
                        Text(row.reasons.joinToString(" · ") { it.label }, style = MaterialTheme.typography.bodySmall)
                        TextButton(onClick = { card?.let(vm::edit) }) { Text("Fix") }
                        TextButton(onClick = { vm.delete(row.id) }) { Text("Delete") }
                    }
                }
            }
        } else if (ui.visibleCards.isEmpty()) {
            Text("No flashcards match this deck and course. Pick another deck or clear the course filter.")
        } else {
            Text("In this view", style = MaterialTheme.typography.titleMedium)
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
                            Text("Source: ${card.sourcePath}", style = MaterialTheme.typography.labelSmall)
                        }
                        Text(
                            when {
                                card.attempts == 0 -> "New"
                                Flashcards.isDue(card, ui.today, ui.now) -> "Due"
                                else -> "Due ${card.nextReview}"
                            },
                            style = MaterialTheme.typography.labelMedium
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                            TextButton(onClick = { vm.edit(card) }) { Text("Edit") }
                            TextButton(onClick = { vm.delete(card.id) }) { Text("Delete") }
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
                    ?: error("The selected file could not be opened.")
                "Archive saved."
            }.getOrElse { "Could not save the archive: ${it.message.orEmpty()}" }
        }
    }
    val openArchive = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            text = runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    ?: error("The selected file could not be read.")
            }.getOrElse {
                notice = "Could not read the archive: ${it.message.orEmpty()}"
                ""
            }
            if (text.isNotBlank()) {
                mode = "import"
                format = "archive"
                notice = "Archive loaded. Review the card count, then Import cards."
            }
        }
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(McqSpacing.s16),
        verticalArrangement = Arrangement.spacedBy(McqSpacing.s12)
    ) {
        TopRow("Import / export cards", onBack)
        Text(
            "Plain text and JSON stay on the device. Archive JSON uses the plugin card-note format, including image paths, occlusion masks and review history.",
            style = MaterialTheme.typography.bodyMedium
        )
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            FilterChip(selected = mode == "import", onClick = { mode = "import"; format = "spaced"; notice = "" }, label = { Text("Import") })
            FilterChip(selected = mode == "export", onClick = { mode = "export"; format = "quizlet"; notice = "" }, label = { Text("Export") })
        }
        Text("Format", style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8), modifier = Modifier.fillMaxWidth()) {
            formats.forEach { option ->
                FilterChip(selected = format == option, onClick = { format = option; notice = "" }, label = { Text(formatLabel(option)) })
            }
        }
        when (format) {
            "spaced" -> Text("Spaced Repetition blocks: a question, an optional `?` or `??` line, then the answer. `#flashcards/deck` names the deck; `::` and `:::` make inline cards.", style = MaterialTheme.typography.bodySmall)
            "anki" -> Text("Anki text export. `#separator`, `#html`, `#notetype column`, `#deck column` and `#tags column` headers are read; a plain tab-separated file also works.", style = MaterialTheme.typography.bodySmall)
            "quizlet" -> Text("Quizlet copied export: tab, comma or spaced dash between term and definition, one card per line or blank-line block.", style = MaterialTheme.typography.bodySmall)
            "csv", "mdtable" -> Text("A header row with front and back (aliases such as term/definition, question/answer are accepted). Deck, course, tags and type columns are optional.", style = MaterialTheme.typography.bodySmall)
            "plain" -> Text("Plain Markdown card: front, a standalone `---` line, then back. `~~blank~~` in a single card makes a cloze card.", style = MaterialTheme.typography.bodySmall)
            "sfc" -> Text("A fenced `sfc-cards` block with Type: basic, reversed, cloze, essay, worked, sprint or source sections. Sections are separated by `---`.", style = MaterialTheme.typography.bodySmall)
            "archive" -> Text("Portable JSON archive with schema 1, card paths and full card-note text. Existing cards are skipped unless overwrite is on.", style = MaterialTheme.typography.bodySmall)
            "mochi" -> Text("Mochi import text: an EDN map with decks and card content. The app writes the file text; the Mochi app itself is external.", style = MaterialTheme.typography.bodySmall)
        }
        if (format == "archive") {
            if (mode == "import") {
                OutlinedButton(onClick = { openArchive.launch(arrayOf("application/json", "text/plain")) }, modifier = Modifier.fillMaxWidth()) {
                    Text("Open archive file")
                }
            } else {
                OutlinedButton(onClick = { saveArchive.launch(CardFormats.archiveFileName(ui.today)) }, enabled = exported.isNotBlank(), modifier = Modifier.fillMaxWidth()) {
                    Text("Save archive file")
                }
            }
        }
        if (mode == "import") {
            OutlinedTextField(
                value = deck,
                onValueChange = { deck = it },
                label = { Text("Fallback deck") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            if (format == "archive") {
                FilterChip(selected = overwrite, onClick = { overwrite = !overwrite }, label = { Text("Overwrite cards with the same id or path") })
            }
        }
        OutlinedTextField(
            value = if (mode == "export") exported else text,
            onValueChange = { if (mode == "import") text = it },
            label = { Text(if (mode == "export") "Exported ${formatLabel(format)}" else "Paste ${formatLabel(format)} text") },
            minLines = 10,
            readOnly = mode == "export",
            modifier = Modifier.fillMaxWidth()
        )
        if (notice.isNotBlank()) Text(notice, color = MaterialTheme.colorScheme.primary)
        if (mode == "import") {
            Text("${text.length} characters pasted · ${ui.cards.size} cards already stored", style = MaterialTheme.typography.labelSmall)
            Button(
                onClick = {
                    if (text.isBlank()) {
                        notice = "Paste or open an export first."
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
                                    append("Nothing to restore: ${plan.skip.size} already present")
                                    if (plan.invalid.isNotEmpty()) append(", ${plan.invalid.size} unreadable")
                                    append(".")
                                    if (archive.issues.isNotEmpty()) append(" " + archive.issues.first())
                                }
                            } else {
                                val success = "Archive: ${plan.create.size} added, ${plan.update.size} overwritten, ${plan.skip.size} skipped" +
                                    if (plan.invalid.isEmpty()) "." else ", ${plan.invalid.size} unreadable."
                                vm.importCards(cards, overwrite = true, success = success)
                                onBack()
                            }
                        }
                    } else {
                        val parsed = CardFormats.parse(format, text, "Imported $format", deck, ui.today)
                        if (parsed.cards.isEmpty()) {
                            notice = parsed.errors.firstOrNull() ?: "No cards were found in that text."
                        } else {
                            val suffix = when {
                                parsed.skipped > 0 -> " ${parsed.skipped} row${if (parsed.skipped == 1) "" else "s"} skipped."
                                parsed.errors.isNotEmpty() -> " ${parsed.errors.first()}"
                                else -> "."
                            }
                            vm.importCards(
                                parsed.cards,
                                overwrite = false,
                                success = "Imported ${parsed.cards.size} card${if (parsed.cards.size == 1) "" else "s"} from ${formatLabel(format)}$suffix"
                            )
                            onBack()
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Import cards") }
        } else {
            Text("${ui.cards.size} cards · ${exported.length} characters", style = MaterialTheme.typography.labelSmall)
            Button(
                onClick = {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("MCQ cards", exported))
                    notice = "Copied ${formatLabel(format)} to the clipboard."
                },
                enabled = exported.isNotBlank(),
                modifier = Modifier.fillMaxWidth()
            ) { Text("Copy export") }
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
    else -> format
}

@Composable
private fun FlashcardReview(ui: FlashcardsUi, vm: FlashcardsViewModel, onBack: () -> Unit) {
    val card = ui.current
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(McqSpacing.s16),
        verticalArrangement = Arrangement.spacedBy(McqSpacing.s12)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8), modifier = Modifier.fillMaxWidth()) {
            TextButton(onClick = onBack) { Text("Decks") }
            Text(if (ui.mother) "Known ${ui.motherTotal - ui.queue.size} / ${ui.motherTotal}" else "${ui.index + 1} / ${ui.queue.size}")
        }
        if (ui.mother) Text("Cram · Know / Do not know") else if (ui.cram) Text("Cram · 3m / 5m / 10m / 1d")
        if (card == null) {
            Text("Loading card…")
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
                    label = { Text("Your answer") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(onClick = { vm.checkTyped(ui.typedAnswer) }, modifier = Modifier.fillMaxWidth()) { Text("Check answer") }
                Text("Exact wording is not required at standard strictness; small typos and accepted variants count.")
                TextButton(onClick = vm::showAnswer) { Text("Show answer and self-grade") }
            } else {
                Button(onClick = vm::showAnswer, modifier = Modifier.fillMaxWidth()) { Text("Show answer") }
                Text(if (ui.mother) "Cram: flip the card, then choose Know or Do not know." else "Flip the card to reveal the answer.")
            }
        } else {
            ui.verdict?.let { verdict ->
                val label = when (verdict.verdict) {
                    "correct" -> "Correct"
                    "partial" -> "Partly correct"
                    else -> "Not yet"
                }
                Text(label, style = MaterialTheme.typography.titleMedium)
                Text(verdict.reason, style = MaterialTheme.typography.bodySmall)
                if (ui.typedAnswer.isNotBlank()) Text("You wrote: ${ui.typedAnswer}")
            }
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(McqSpacing.s16), verticalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                    Text(if (card.isVocab) "Definition" else "Answer", style = MaterialTheme.typography.labelLarge)
                    CardMarkdownText(card.displayBack, style = MaterialTheme.typography.titleLarge)
                    if (card.example.isNotBlank()) {
                        Text("Example", style = MaterialTheme.typography.labelLarge)
                        CardMarkdownText(card.example, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            if (ui.mother) {
                Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                    Button(onClick = { vm.rateMother(false) }) { Text("Do not know · 1") }
                    Button(onClick = { vm.rateMother(true) }) { Text("Know · 2") }
                }
                Text("Practice only: this does not change due dates or review history.")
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
                Text("Rate how well you recalled it. 1 = again, 4 = easy.")
            }
            Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                TextButton(onClick = { vm.setStatus(card.id, "suspended") }) { Text("Suspend") }
                TextButton(onClick = { vm.setStatus(card.id, "excluded") }) { Text("Exclude") }
                TextButton(onClick = { vm.setStatus(card.id, "active") }) { Text("Keep active") }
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
        TopRow(if (ui.mother) "Cram complete" else if (ui.cram) "Cram session complete" else "Review complete", onBack)
        Text(
            if (ui.mother) {
                "${ui.motherTotal} card${if (ui.motherTotal == 1) "" else "s"} cleared in ${session.reviewed} answer${if (session.reviewed == 1) "" else "s"}" +
                    if (session.motherUnknown > 0) " · ${session.motherUnknown} marked Do not know along the way." else "."
            } else {
                "${session.reviewed} card${if (session.reviewed == 1) "" else "s"} reviewed · ${session.correct} recalled."
            }
        )
        Text(
            if (ui.mother) "Known ${session.correct} · Do not know ${session.motherUnknown}"
            else "Again ${session.again} · Hard ${session.hard} · Good ${session.good} · Easy ${session.easy}"
        )
        Button(onClick = { vm.startReview("all", cram = ui.cram, mother = ui.mother) }, modifier = Modifier.fillMaxWidth()) {
            Text(if (ui.cram || ui.mother) "Cram again" else "Review again")
        }
        OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) { Text("Back to decks") }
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
        TopRow(if (draft.id.isBlank()) "New card" else "Edit card", onBack)
        if (ui.message.isNotBlank()) Text(ui.message, color = MaterialTheme.colorScheme.error)
        OutlinedTextField(local.title, { local = local.copy(title = it) }, label = { Text("Title (optional)") }, modifier = Modifier.fillMaxWidth())
        Text("Type", style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            FilterChip(selected = local.kind == "card", onClick = { local = local.copy(kind = "card") }, label = { Text("Flashcard") })
            FilterChip(selected = local.kind == "vocab", onClick = { local = local.copy(kind = "vocab") }, label = { Text("Vocabulary") })
        }
        if (local.kind == "card") {
            Text("Card style", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                Flashcards.CARD_TYPES.forEach { type ->
                    FilterChip(selected = local.cardType == type, onClick = { local = local.copy(cardType = type) }, label = { Text(Flashcards.CARD_TYPE_LABELS.getValue(type)) })
                }
            }
        }
        OutlinedTextField(
            local.front, { local = local.copy(front = it) },
            label = { Text(if (local.kind == "vocab") "Term" else "Front") },
            minLines = 3, modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            local.back, { local = local.copy(back = it) },
            label = { Text(if (local.kind == "vocab") "Definition" else "Back") },
            minLines = 3, modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(local.deck, { local = local.copy(deck = it) }, label = { Text("Deck") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(local.course, { local = local.copy(course = it) }, label = { Text("Course (optional)") }, modifier = Modifier.fillMaxWidth())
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
            Text("Diagram", style = MaterialTheme.typography.labelLarge)
            OutlinedButton(onClick = { pickImage.launch(arrayOf("image/*")) }, modifier = Modifier.fillMaxWidth()) {
                Text("Pick a local image")
            }
            OutlinedTextField(local.image, { local = local.copy(image = it) }, label = { Text("Image path or URL") }, modifier = Modifier.fillMaxWidth())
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
            Text(ImageOcclusion.HINT, style = MaterialTheme.typography.labelSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                MaskField("x %", local.maskX) { local = local.copy(maskX = it) }
                MaskField("y %", local.maskY) { local = local.copy(maskY = it) }
                MaskField("width %", local.maskW) { local = local.copy(maskW = it) }
                MaskField("height %", local.maskH) { local = local.copy(maskH = it) }
            }
            OutlinedTextField(local.maskLabel, { local = local.copy(maskLabel = it) }, label = { Text("Hidden label") }, modifier = Modifier.fillMaxWidth())
        }
        Text("Answer mode", style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            listOf("flip", "type").forEach { mode ->
                FilterChip(selected = local.answerMode == mode, onClick = { local = local.copy(answerMode = mode) }, label = { Text(mode.replaceFirstChar { it.uppercase() }) })
            }
        }
        Text("Typed-answer strictness", style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            Flashcards.GRADING_STRICTNESS.forEach { level ->
                FilterChip(selected = local.gradingStrictness == level, onClick = { local = local.copy(gradingStrictness = level) }, label = { Text(level.replaceFirstChar { it.uppercase() }) })
            }
        }
        Text("Scheduler", style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            listOf("ladder", "sm2", "fsrs").forEach { scheduler ->
                FilterChip(selected = local.scheduler == scheduler, onClick = { local = local.copy(scheduler = scheduler) }, label = { Text(scheduler.uppercase()) })
            }
        }
        Button(onClick = { vm.updateDraft(local); vm.saveDraft() }, modifier = Modifier.fillMaxWidth()) {
            Text(if (draft.id.isBlank()) "Create card" else "Save card")
        }
        OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) { Text("Cancel") }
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
        TopRow("Flashcard settings", onBack)
        OutlinedTextField(local.defaultDeck, { local = local.copy(defaultDeck = it) }, label = { Text("Default deck") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(local.reviewLimit.toString(), { local = local.copy(reviewLimit = it.toIntOrNull() ?: local.reviewLimit) }, label = { Text("Review limit (1–100)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
        Text("Order", style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            FilterChip(selected = local.order == "due", onClick = { local = local.copy(order = "due") }, label = { Text("Due first") })
            FilterChip(selected = local.order == "all", onClick = { local = local.copy(order = "all") }, label = { Text("All cards") })
        }
        Text("Default answer mode", style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            listOf("flip", "type").forEach { mode ->
                FilterChip(selected = local.answerMode == mode, onClick = { local = local.copy(answerMode = mode) }, label = { Text(mode.replaceFirstChar { it.uppercase() }) })
            }
        }
        Text("Strictness", style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            Flashcards.GRADING_STRICTNESS.forEach { level ->
                FilterChip(selected = local.gradingStrictness == level, onClick = { local = local.copy(gradingStrictness = level) }, label = { Text(level.replaceFirstChar { it.uppercase() }) })
            }
        }
        FilterChip(selected = local.sameDayReviews, onClick = { local = local.copy(sameDayReviews = !local.sameDayReviews) }, label = { Text("Same-day reviews for Again/Hard") })
        FilterChip(selected = local.adaptiveFrequency, onClick = { local = local.copy(adaptiveFrequency = !local.adaptiveFrequency) }, label = { Text("Adaptive ladder frequency") })
        OutlinedTextField(local.intervals.joinToString(", "), { text -> local = local.copy(intervals = text.split(",").mapNotNull { it.trim().toIntOrNull() }) }, label = { Text("Ladder intervals (days)") }, modifier = Modifier.fillMaxWidth())
        Text("Global scheduler", style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            FilterChip(selected = local.scheduler == "ladder", onClick = { local = local.copy(scheduler = "ladder") }, label = { Text("Ladder") })
            FilterChip(selected = local.scheduler == "fsrs", onClick = { local = local.copy(scheduler = "fsrs") }, label = { Text("FSRS") })
        }
        OutlinedTextField(local.fsrsRetention.toString(), { local = local.copy(fsrsRetention = it.toDoubleOrNull() ?: local.fsrsRetention) }, label = { Text("FSRS retention (0.85–0.95)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
        Text("Decks", style = MaterialTheme.typography.titleMedium)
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
        OutlinedTextField(deckName, { deckName = it }, label = { Text("New deck name") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(deckCourse, { deckCourse = it }, label = { Text("Deck course") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(deckIntervals, { deckIntervals = it }, label = { Text("Deck intervals") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(deckRetention, { deckRetention = it }, label = { Text("Deck retention") }, modifier = Modifier.fillMaxWidth())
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
        ) { Text("Add deck") }
        Button(onClick = { updater(local) }, modifier = Modifier.fillMaxWidth()) { Text("Save settings") }
    }
}

@Composable
private fun TopRow(title: String, onBack: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8), modifier = Modifier.fillMaxWidth()) {
        TextButton(onClick = onBack) { Text("Back") }
        Text(title, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
    }
}
