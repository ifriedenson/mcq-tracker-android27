package com.mcq_tracker.ui.screens

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.mcq_tracker.R

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.mcq_tracker.domain.StudyStats
import com.mcq_tracker.domain.StudyStats.Distribution
import com.mcq_tracker.domain.StudyStats.Report
import com.mcq_tracker.ui.StudyStatsViewModel
import com.mcq_tracker.ui.components.SectionCard
import com.mcq_tracker.ui.components.StatTile
import com.mcq_tracker.ui.tokens.McqSpacing
import kotlin.math.max
import kotlin.math.roundToInt

fun pct(value: Double?): String =
    value?.let { "${(it * 100).roundToInt()}%" } ?: "—"

/** A card interval in days, to one decimal at most, so a deck row stays short. */
private fun intervalText(days: Double): String {
    val rounded = (days * 10).roundToInt() / 10.0
    return if (rounded == rounded.toLong().toDouble()) "${rounded.toLong()}d" else "${rounded}d"
}

private fun median(value: Double?, key: String): String {
    if (value == null || !value.isFinite()) return "—"
    val text = ((value * 100).roundToInt() / 100.0).toString()
    return when (key) {
        "seconds" -> "${text}s"
        "intervals", "stability" -> "${text}d"
        else -> text
    }
}

/** `study-stats-view.js`, read-only over question and whole-note histories. */
@Composable
fun StudyStatsScreen(vm: StudyStatsViewModel, onBack: () -> Unit) {
    val ui by vm.state.collectAsState()
    val report = ui.report
    var selectedHeat by remember { mutableStateOf("") }
    var selectedDay by remember { mutableStateOf("") }

    Column(Modifier.fillMaxSize().padding(McqSpacing.s16)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.study_statistics_title), style = MaterialTheme.typography.displayLarge)
                Text(
                    stringResource(R.string.stats_intro),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline
                )
            }
            TextButton(onClick = onBack) { Text(stringResource(R.string.stats_back)) }
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = McqSpacing.s12),
            verticalArrangement = Arrangement.spacedBy(McqSpacing.s12)
        ) {
            Text(
                stringResource(R.string.stats_card_model),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline
            )
            SectionCard(stringResource(R.string.stats_glance)) {
                Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s24)) {
                    StatTile(stringResource(R.string.stats_tile_reviews), report.totals.reviews.toString())
                    StatTile(
                        stringResource(R.string.stats_tile_card_reviews),
                        report.totals.cardReviews.toString()
                    )
                    StatTile(
                        stringResource(R.string.stats_tile_study_days),
                        report.totals.studyDays.toString()
                    )
                    StatTile(
                        stringResource(R.string.stats_tile_memory_now),
                        if (report.metrics.memoryNow == null) "—" else pct(report.metrics.memoryNow)
                    )
                    StatTile(stringResource(R.string.stats_tile_leeches), report.leeches.size.toString())
                }
            }
            ButtonMix(report)
            Durability(report)
            Heatmap(report, selectedHeat) { selectedHeat = if (selectedHeat == it) "" else it }
            Retention(report)
            Memory(report)
            CardMaturity(report)
            Distributions(report)
            Weekday(report)
            Decks(report)
            Days(report, selectedDay) { selectedDay = if (selectedDay == it) "" else it }
            Leeches(report)
        }
    }
}

@Composable
private fun ButtonMix(report: Report) {
    SectionCard(stringResource(R.string.stats_button_mix)) {
        val mix = report.buttonMix
        if (mix.total == 0) {
            Text(
                stringResource(R.string.stats_no_rated),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline
            )
            Text(
                stringResource(R.string.stats_android_mix),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
        } else {
            val max = max(mix.buckets.maxOfOrNull { it.count } ?: 0, 1)
            mix.buckets.forEach { bucket ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                    Text(bucket.rating.replaceFirstChar { it.uppercase() }, modifier = Modifier.width(56.dp), style = MaterialTheme.typography.bodyMedium)
                    LinearProgressIndicator(
                        progress = { bucket.count.toFloat() / max },
                        modifier = Modifier.weight(1f).height(8.dp)
                    )
                    Text("${bucket.count} · ${pct(bucket.share)}", style = MaterialTheme.typography.labelSmall)
                }
            }
            Text(
                stringResource(R.string.stats_again_rate, pct(mix.againRate), mix.total),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
        }
        Text(stringResource(R.string.stats_again_by_maturity), style = MaterialTheme.typography.titleSmall)
        TableHeader(listOf("Maturity", "Rated", "Again", "Again rate"))
        StudyStats.MATURITY_ORDER.forEach { id ->
            val bucket = report.buttonMixByMaturity.byMaturity.getValue(id)
            TableRow(
                listOf(
                    StudyStats.MATURITY_LABELS.getValue(id),
                    bucket.total.toString(),
                    bucket.again.toString(),
                    pct(bucket.againRate)
                )
            )
        }
    }
}

@Composable
private fun Durability(report: Report) {
    SectionCard(stringResource(R.string.stats_durable)) {
        if (report.durability.total == 0) {
            Text(
                stringResource(R.string.stats_no_recall),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline
            )
            Text(
                stringResource(R.string.stats_recall_note),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
        } else {
            val summary = report.durability
            Text(
                "${summary.durable} durable · ${summary.learning} still learning · " +
                    "${pct(summary.retention)} of tracked items recalled on ${report.settings.durableDays}+ distinct days.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
            summary.rows.take(20).forEach { row ->
                Text(row.title.ifEmpty { row.path }, style = MaterialTheme.typography.titleSmall)
                Text(
                    "${row.count}/${row.requiredDays} day${if (row.count == 1) "" else "s"}" +
                        (if (row.durableOn.isNotEmpty()) " · durable ${row.durableOn}" else "") + " · ${row.path}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline
                )
            }
        }
    }
}

@Composable
private fun Heatmap(report: Report, selected: String, onSelect: (String) -> Unit) {
    SectionCard(stringResource(R.string.stats_heatmap)) {
        val map = report.heatmap
        Text(
            "${map.activeDays} active day${if (map.activeDays == 1) "" else "s"} in the last ${map.weeks.size} week${if (map.weeks.size == 1) "" else "s"}. Built from stored review history; the plugin's permanent counters can exceed this when history is trimmed.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline
        )
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            map.weeks.forEach { week ->
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    week.days.forEach { day ->
                        // The square stays 14 dp. Compose widens a clickable's touch area to
                        // the 48 dp minimum by itself, so only the spoken label is added here.
                        val dayLabel = stringResource(R.string.a11y_day_reviews, day.date, day.reviews)
                        Box(
                            Modifier
                                .size(14.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(heatColor(day.level).copy(alpha = if (day.future) 0.3f else 1f))
                                .semantics {
                                    contentDescription = dayLabel
                                    role = Role.Button
                                }
                                .clickable { onSelect(day.date) }
                        )
                    }
                }
            }
        }
        if (selected.isNotEmpty()) {
            val detail = report.days.firstOrNull { it.date == selected }
            if (detail == null) {
                Text(stringResource(R.string.stats_day_none, selected), style = MaterialTheme.typography.labelSmall)
            } else {
                Text(selected, style = MaterialTheme.typography.titleSmall)
                Text(
                    "${detail.attempts} review${if (detail.attempts == 1) "" else "s"} · ${pct(detail.accuracy)} · " +
                        "${detail.minutes} min · ${detail.cards} cards · ${detail.questions} questions · ${detail.notes} notes",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline
                )
            }
        }
    }
}

@Composable
private fun heatColor(level: Int): Color = when (level) {
    0 -> MaterialTheme.colorScheme.surfaceVariant
    1 -> MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
    2 -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
    3 -> MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
    else -> MaterialTheme.colorScheme.primary
}

@Composable
private fun Retention(report: Report) {
    SectionCard(stringResource(R.string.stats_true_retention)) {
        TableHeader(listOf("Maturity", "Reviews", "Retention"))
        StudyStats.MATURITY_ORDER.forEach { id ->
            val row = report.retention.byMaturity.getValue(id)
            TableRow(listOf(row.label, row.attempts.toString(), pct(row.retention)))
        }
        TableRow(listOf("All reviews", report.retention.all.attempts.toString(), pct(report.retention.all.retention)))
        Text(
            stringResource(R.string.stats_maturity_note),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline
        )
    }
}

@Composable
private fun Memory(report: Report) {
    SectionCard(stringResource(R.string.stats_memory_now)) {
        if (report.metrics.memoryNow == null) {
            Text(
                stringResource(R.string.stats_fsrs_note),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline
            )
        } else {
            Text(pct(report.metrics.memoryNow), style = MaterialTheme.typography.headlineSmall)
            Text(
                pluralStringResource(
                    R.plurals.stats_memory_cards,
                    report.metrics.memoryCards,
                    report.metrics.memoryCards
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
            LinearProgressIndicator(
                progress = { report.metrics.memoryNow.toFloat() },
                modifier = Modifier.fillMaxWidth().height(8.dp)
            )
        }
    }
}

@Composable
private fun CardMaturity(report: Report) {
    SectionCard(stringResource(R.string.stats_card_maturity)) {
        if (report.totals.cards == 0) {
            Text(
                stringResource(R.string.stats_no_cards),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline
            )
            return@SectionCard
        }
        TableHeader(
            listOf(
                stringResource(R.string.stats_maturity_column),
                stringResource(R.string.stats_cards_column)
            )
        )
        StudyStats.MATURITY_ORDER.forEach { id ->
            val count = report.cardMaturity[id] ?: 0
            TableRow(listOf(StudyStats.MATURITY_LABELS.getValue(id), count.toString()))
        }
        Text(
            stringResource(R.string.stats_card_maturity_note),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline
        )
    }
}

@Composable
private fun Distributions(report: Report) {
    SectionCard(stringResource(R.string.stats_distributions)) {
        val entries = listOf(
            Triple(R.string.stats_dist_answer_time, "Answer time", report.timing.seconds),
            Triple(R.string.stats_dist_interval, "Interval", report.metrics.intervals),
            Triple(R.string.stats_dist_ease, "Ease", report.metrics.ease),
            Triple(R.string.stats_dist_stability, "FSRS stability", report.metrics.stability),
            Triple(R.string.stats_dist_difficulty, "FSRS difficulty", report.metrics.difficulty)
        )
        entries.forEach { (titleRes, unitKey, dist) ->
            DistributionBlock(
                stringResource(titleRes),
                dist,
                if (unitKey == "Answer time") "seconds" else unitKey
            )
        }
        val timing = report.timing
        if (timing.targeted > 0) {
            Text(
                "${timing.slow.count} of ${timing.targeted} timed answer${if (timing.targeted == 1) "" else "s"} " +
                    "went over ${timing.slow.threshold}× target (${pct(timing.slow.share)}). Average ${timing.averageSeconds}s; " +
                    "${timing.fast} were at or under 75% of target.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
            timing.slow.rows.take(5).forEach { row ->
                Text(
                    "${row.title.ifEmpty { row.path }} · ${row.seconds}s against ${row.target}s target (${row.ratio}×) · ${row.date}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline
                )
            }
        } else {
            Text(
                stringResource(R.string.stats_slow_note),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
        }
    }
}

@Composable
private fun DistributionBlock(label: String, dist: Distribution, key: String) {
    Text(label, style = MaterialTheme.typography.titleSmall)
    if (dist.total == 0) {
        Text(stringResource(R.string.stats_no_data), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
        return
    }
    if (dist.median != null) {
        Text(stringResource(R.string.stats_median, median(dist.median, key)), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
    }
    val max = max(dist.buckets.maxOfOrNull { it.count } ?: 0, 1)
    dist.buckets.forEach { bucket ->
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            Text(bucket.label, modifier = Modifier.width(64.dp), style = MaterialTheme.typography.labelSmall)
            LinearProgressIndicator(
                progress = { bucket.count.toFloat() / max },
                modifier = Modifier.weight(1f).height(6.dp)
            )
            Text(bucket.count.toString(), style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun Weekday(report: Report) {
    SectionCard(stringResource(R.string.stats_weekday)) {
        val max = max(report.weekday.maxOfOrNull { it.attempts } ?: 0, 1)
        report.weekday.forEach { day ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                Text(day.label, modifier = Modifier.width(40.dp), style = MaterialTheme.typography.bodyMedium)
                LinearProgressIndicator(
                    progress = { day.attempts.toFloat() / max },
                    modifier = Modifier.weight(1f).height(8.dp)
                )
                Text(
                    "${day.attempts} · ${pct(day.accuracy)}",
                    modifier = Modifier.width(72.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline
                )
            }
        }
    }
}

@Composable
private fun Decks(report: Report) {
    SectionCard(stringResource(R.string.stats_per_deck)) {
        if (report.decks.isEmpty()) {
            Text(
                stringResource(R.string.stats_no_decks),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline
            )
            return@SectionCard
        }
        report.decks.forEach { deck ->
            Column(Modifier.fillMaxWidth()) {
                Text(deck.deck, style = MaterialTheme.typography.titleSmall)
                val cardsText = pluralStringResource(R.plurals.stats_deck_cards, deck.cards, deck.cards)
                Text(
                    stringResource(
                        R.string.stats_deck_line,
                        cardsText,
                        deck.reviews,
                        deck.due,
                        deck.averageInterval?.let { intervalText(it) } ?: "—"
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline
                )
            }
        }
    }
}

@Composable
private fun Days(report: Report, selected: String, onSelect: (String) -> Unit) {
    SectionCard(stringResource(R.string.stats_day_detail)) {
        if (report.days.isEmpty()) {
            Text(stringResource(R.string.stats_no_history), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.outline)
            return@SectionCard
        }
        report.days.take(30).forEach { day ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(day.date, style = MaterialTheme.typography.titleSmall)
                    Text(
                        "${day.attempts} review${if (day.attempts == 1) "" else "s"} · ${pct(day.accuracy)} · " +
                            "${day.minutes} min · ${day.cards} cards · ${day.questions} questions · ${day.notes} notes",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
                TextButton(onClick = { onSelect(day.date) }) {
                    Text(if (day.date == selected) "Shown" else "Show")
                }
            }
            if (day.date == selected) {
                day.items.forEach { item ->
                    Text(
                        "${item.kind} · ${item.title} · ${if (item.correct) "correct" else "missed"} · ${item.maturity}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
            }
        }
    }
}

@Composable
private fun Leeches(report: Report) {
    SectionCard(stringResource(R.string.stats_leeches)) {
        if (report.leeches.isEmpty()) {
            Text(
                "No item has reached the leech threshold.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline
            )
            Text(
                "Android can reconstruct a current whole-note lapse streak from note history; question and card leeches are not stored.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
            return@SectionCard
        }
        report.leeches.forEach { row ->
            Text(row.title, style = MaterialTheme.typography.titleSmall)
            Text(
                "${row.kind} · ${row.lapses} lapse${if (row.lapses == 1) "" else "s"} · ${row.path}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
        }
    }
}

@Composable
private fun TableHeader(labels: List<String>) {
    Row(Modifier.fillMaxWidth()) {
        labels.forEach { label ->
            Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
        }
    }
}

@Composable
private fun TableRow(values: List<String>) {
    Row(Modifier.fillMaxWidth()) {
        values.forEach { value ->
            Text(value, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
        }
    }
}
