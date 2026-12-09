package com.mcq_tracker.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mcq_tracker.R
import com.mcq_tracker.domain.ReferenceCalculator
import com.mcq_tracker.domain.ReferenceUnits
import com.mcq_tracker.ui.tokens.McqSpacing

@Composable
internal fun UnitsSection() {
    var categoryId by rememberSaveable { mutableStateOf("length") }
    val category = ReferenceUnits.category(categoryId) ?: return
    var fromId by rememberSaveable(categoryId) { mutableStateOf(category.units.first().id) }
    var toId by rememberSaveable(categoryId) { mutableStateOf(category.units.getOrNull(1)?.id ?: category.units.first().id) }
    var amount by rememberSaveable { mutableStateOf("1") }

    Row(
        Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)
    ) {
        ReferenceUnits.CATEGORIES.forEach { item ->
            FilterChip(
                selected = categoryId == item.id,
                onClick = { categoryId = item.id },
                label = { Text(item.label) }
            )
        }
    }

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(McqSpacing.s16), verticalArrangement = Arrangement.spacedBy(McqSpacing.s12)) {
            TextField(
                value = amount,
                onValueChange = { amount = it },
                label = { Text(stringResource(R.string.reference_value_to_convert)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                UnitPicker(
                    label = stringResource(R.string.reference_from),
                    units = category.units,
                    selectedId = fromId,
                    onSelected = { fromId = it },
                    modifier = Modifier.weight(1f)
                )
                UnitPicker(
                    label = stringResource(R.string.reference_to),
                    units = category.units,
                    selectedId = toId,
                    onSelected = { toId = it },
                    modifier = Modifier.weight(1f)
                )
            }
            val input = ReferenceUnits.parseNumber(amount)
            val result = ReferenceUnits.convert(input, categoryId, fromId, toId)
            if (result == null || input == null) {
                Text(stringResource(R.string.reference_enter_number), style = MaterialTheme.typography.bodyMedium)
            } else {
                val from = category.units.first { it.id == fromId }
                val to = category.units.first { it.id == toId }
                Text(
                    stringResource(
                        R.string.reference_conversion,
                        ReferenceUnits.formatNumber(input),
                        ReferenceUnits.suffix(from),
                        ReferenceUnits.formatNumber(result),
                        ReferenceUnits.suffix(to)
                    ),
                    style = MaterialTheme.typography.titleMedium
                )
            }
            Text(
                stringResource(R.string.reference_units_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline
            )
        }
    }
}

@Composable
private fun UnitPicker(
    label: String,
    units: List<ReferenceUnits.Unit>,
    selectedId: String,
    onSelected: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    val selected = units.firstOrNull { it.id == selectedId } ?: units.first()
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelSmall)
        Box {
            TextButton(onClick = { expanded = true }) {
                Text(
                    selected.label,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                units.forEach { unit ->
                    DropdownMenuItem(
                        text = { Text(unit.label) },
                        onClick = {
                            expanded = false
                            onSelected(unit.id)
                        }
                    )
                }
            }
        }
    }
}

@Composable
internal fun CalculatorSection() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("mcq-reference", android.content.Context.MODE_PRIVATE) }
    var mode by rememberSaveable { mutableStateOf(prefs.getString("calculator.mode", "basic") ?: "basic") }
    var complex by rememberSaveable { mutableStateOf(prefs.getBoolean("calculator.complex", false)) }
    var expression by rememberSaveable { mutableStateOf("") }
    var result by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf("") }

    fun evaluateNow() {
        if (complex) {
            val evaluated = ReferenceCalculator.evaluateComplex(expression)
            result = evaluated.text
            error = evaluated.error
        } else {
            val evaluated = ReferenceCalculator.evaluate(expression)
            result = evaluated.text
            error = evaluated.error
        }
    }

    fun press(token: String) {
        if (token == "=") {
            evaluateNow()
            return
        }
        expression = ReferenceCalculator.appendToken(expression, token)
        result = ""
        error = ""
    }

    Text(
        stringResource(R.string.reference_calc_body),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.outline
    )

    Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
        listOf(
            "basic" to stringResource(R.string.reference_basic),
            "scientific" to stringResource(R.string.reference_scientific)
        ).forEach { (id, label) ->
            FilterChip(
                selected = mode == id,
                onClick = {
                    mode = id
                    prefs.edit().putString("calculator.mode", id).apply()
                },
                label = { Text(label) }
            )
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = complex, onCheckedChange = {
            complex = it
            prefs.edit().putBoolean("calculator.complex", it).apply()
            result = ""
            error = ""
        })
        Text(stringResource(R.string.reference_complex))
    }

    TextField(
        value = expression,
        onValueChange = {
            expression = it
            result = ""
            error = ""
        },
        label = { Text(stringResource(R.string.reference_expression)) },
        placeholder = { Text("0") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { evaluateNow() }),
        modifier = Modifier.fillMaxWidth()
    )

    if (result.isNotBlank()) {
        Text(
            stringResource(R.string.reference_calc_result, result),
            style = MaterialTheme.typography.titleLarge,
            fontFamily = FontFamily.Monospace
        )
    }
    if (error.isNotBlank()) {
        Text(error, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
    }

    val rows = ReferenceCalculator.BASIC_KEYS +
        if (mode == "scientific") ReferenceCalculator.SCIENTIFIC_KEYS else emptyList()
    rows.forEach { row ->
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)
        ) {
            row.forEach { token ->
                Button(
                    onClick = { press(token) },
                    modifier = Modifier.weight(1f).heightIn(min = McqSpacing.touchMin),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)
                ) {
                    Text(token)
                }
            }
        }
    }
    Text(
        stringResource(R.string.reference_calc_history),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.outline
    )
}
