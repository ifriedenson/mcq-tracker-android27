package com.mcq_tracker.ui.screens

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import com.mcq_tracker.domain.ReferenceApResources
import com.mcq_tracker.domain.ReferenceApScore
import com.mcq_tracker.ui.components.SectionCard
import com.mcq_tracker.ui.tokens.McqSpacing
import kotlin.math.round

private fun defaultCutoffText() = mapOf(
    5 to "75",
    4 to "62",
    3 to "50",
    2 to "38",
)

@Composable
internal fun ApScoreSection() {
    val context = LocalContext.current
    var courseId by rememberSaveable { mutableStateOf(ReferenceApScore.PROFILES.first().id) }
    var scores by remember { mutableStateOf<Map<String, Map<String, String?>>>(emptyMap()) }
    var cutoffText by remember { mutableStateOf(defaultCutoffText()) }
    var target by rememberSaveable { mutableStateOf(5) }
    var status by remember { mutableStateOf("") }
    val profile = ReferenceApScore.profileById(courseId)
    val cutoffs = ReferenceApScore.normalizeCutoffText(cutoffText)
    val result = ReferenceApScore.calculate(profile, scores, cutoffs)

    fun setScore(sectionId: String, partId: String, value: String) {
        val sectionScores = scores[sectionId].orEmpty() + (partId to value)
        scores = scores + (sectionId to sectionScores)
    }

    SectionCard("AP score") {
        Text(
            "An unofficial practice estimate, not a College Board score. Section weights and point values come from the official 2027 exam pages; " +
                "cut scores are editable practice defaults because curves vary by year and form.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.outline,
        )
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box {
                var open by remember { mutableStateOf(false) }
                TextButton(onClick = { open = true }) { Text(profile.name) }
                DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                    ReferenceApScore.PROFILES.forEach { item ->
                        DropdownMenuItem(
                            text = { Text(item.name) },
                            onClick = {
                                courseId = item.id
                                scores = emptyMap()
                                open = false
                            },
                        )
                    }
                }
            }
            TextButton(onClick = {
                runCatching {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(profile.source)))
                    status = "Opened the official exam page in your browser."
                }.onFailure {
                    status = it.message ?: "No browser could open that link."
                }
            }) { Text("Official exam page") }
        }
        Text(
            "2027 exam · ${profile.sections.size} section${if (profile.sections.size == 1) "" else "s"}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline,
        )
        profile.sections.forEach { section ->
            Card(Modifier.fillMaxWidth()) {
                Column(
                    Modifier.padding(McqSpacing.s12),
                    verticalArrangement = Arrangement.spacedBy(McqSpacing.s8),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(section.label, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        Text(
                            "${round(section.weight * 100).toInt()}% of exam",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    val parts = ReferenceApScore.partsOf(section)
                    parts.forEach { part ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8),
                        ) {
                            Text(
                                if (section.parts.isEmpty()) "Correct (out of ${ReferenceApScore.format(section.max)})" else part.label,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f),
                            )
                            TextField(
                                value = scores[section.id]?.get(part.id) ?: "",
                                onValueChange = { setScore(section.id, part.id, it) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier.width(100.dp),
                            )
                            Text(
                                "/ ${ReferenceApScore.format(part.max)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.outline,
                            )
                        }
                    }
                }
            }
        }

        SectionCard("Practice cut scores") {
            Text(
                "Percent of the weighted exam needed for each score. Replace these with a released scoring worksheet if you have one.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline,
            )
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8),
            ) {
                listOf(5, 4, 3, 2).forEach { score ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(score.toString(), style = MaterialTheme.typography.labelMedium)
                        TextField(
                            value = cutoffText[score] ?: "",
                            onValueChange = { cutoffText = cutoffText + (score to it) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.width(92.dp),
                        )
                    }
                }
            }
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("What do I need for a", style = MaterialTheme.typography.labelMedium)
                listOf(5, 4, 3, 2).forEach { score ->
                    FilterChip(
                        selected = target == score,
                        onClick = { target = score },
                        label = { Text(score.toString()) },
                    )
                }
                TextButton(onClick = { cutoffText = defaultCutoffText() }) { Text("Reset cut scores") }
            }
        }

        val card = result
        Card(Modifier.fillMaxWidth()) {
            Column(
                Modifier.padding(McqSpacing.s16),
                verticalArrangement = Arrangement.spacedBy(McqSpacing.s8),
            ) {
                if (!card.complete) {
                    Text("Incomplete estimate", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Enter every section to get a score. You can still see the section breakdown below.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline,
                    )
                } else {
                    Text(
                        "Estimated AP score: ${card.estimated}",
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Text(
                        "${ReferenceApScore.format(card.composite)}% weighted",
                        style = MaterialTheme.typography.headlineSmall,
                    )
                    val band = card.range?.let { if (it.first == it.second) it.first.toString() else "${it.first}–${it.second}" }
                    Text(
                        "Likely band at ±4 composite points: $band. This is a study estimate, not an official score.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline,
                    )
                }
                card.sections.forEach { section ->
                    Row(Modifier.fillMaxWidth()) {
                        Text(section.label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        Text(
                            if (section.complete) {
                                "${ReferenceApScore.format(section.earned)} / ${ReferenceApScore.format(section.max)} · " +
                                    "${round(section.percent ?: 0.0).toInt()}%"
                            } else {
                                "Not entered · max ${ReferenceApScore.format(section.max)}"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.outline,
                        )
                    }
                }
            }
        }

        ReferenceApScore.requiredForTarget(profile, scores, target, cutoffs)?.let { plan ->
            Card(Modifier.fillMaxWidth()) {
                Column(
                    Modifier.padding(McqSpacing.s16),
                    verticalArrangement = Arrangement.spacedBy(McqSpacing.s8),
                ) {
                    Text(
                        "To reach a ${plan.target} (cutoff ${ReferenceApScore.format(plan.cutoff)}%)",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    plan.requirements.forEach { item ->
                        val text = when {
                            item.possible == null -> "${item.label}: ${item.reason}"
                            item.alreadyEnough == true -> "${item.label}: already enough at the scores entered."
                            item.possible == false -> "${item.label}: not possible with the other scores entered."
                            else -> "${item.label}: ${ReferenceApScore.format(item.neededPercent)}% · " +
                                "${ReferenceApScore.format(item.neededPoints)} / ${ReferenceApScore.format(item.max)} points."
                        }
                        Text(text, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }

        Text(
            "Saved practice exams are not available: the plugin saves each result as a Markdown note in the Obsidian vault, and this app has no vault. " +
                "The calculator itself stores nothing.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline,
        )
        if (status.isNotEmpty()) {
            Text(status, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
internal fun ApResourcesSection() {
    val context = LocalContext.current
    var courseId by rememberSaveable { mutableStateOf(ReferenceApResources.COURSES.first().id) }
    var status by remember { mutableStateOf("") }
    val pack = ReferenceApResources.resourcesForCourse(courseId)

    SectionCard("AP resources") {
        Text(
            "Official study links for the eight supported AP courses. This is a link index, not a copy of AP material: " +
                "prompts, rubrics, videos and question banks stay on College Board's sites.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.outline,
        )
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box {
                var open by remember { mutableStateOf(false) }
                TextButton(onClick = { open = true }) { Text(pack.course.name) }
                DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                    ReferenceApResources.COURSES.forEach { course ->
                        DropdownMenuItem(
                            text = { Text(course.name) },
                            onClick = {
                                courseId = course.id
                                open = false
                            },
                        )
                    }
                }
            }
            TextButton(onClick = {
                status = openExternal(context, pack.resources.first().url)
            }) { Text("Open course page") }
        }
        Text(
            "Checked ${pack.checkedOn}. Links can move; report a stale link rather than copying the page into your vault.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline,
        )
        pack.resources.forEach { resource ->
            Card(Modifier.fillMaxWidth()) {
                Column(
                    Modifier.padding(McqSpacing.s12),
                    verticalArrangement = Arrangement.spacedBy(McqSpacing.s4),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(resource.title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        Text(
                            ReferenceApResources.resourceTypeLabel(resource.type),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Text(
                        resource.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline,
                    )
                    Button(onClick = { status = openExternal(context, resource.url) }) {
                        Text(ReferenceApResources.actionLabel(resource.type))
                    }
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(McqSpacing.s4)) {
            ReferenceApResources.POLICY.forEach { line ->
                Text(line, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
            }
        }
        Text(
            "Save as note and saved-resource tracking are not available: both write Markdown notes to the Obsidian vault, which this app does not have. " +
                "Opening a link leaves the app in your browser; AP Classroom and AP Videos require your own College Board sign-in and are never fetched or stored here.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline,
        )
        if (status.isNotEmpty()) {
            Text(status, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        }
    }
}

private fun openExternal(context: android.content.Context, url: String): String = try {
    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    "Opened in your browser."
} catch (_: ActivityNotFoundException) {
    "No browser could open that link."
} catch (_: SecurityException) {
    "No app is allowed to open that link."
}
