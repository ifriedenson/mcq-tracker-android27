package com.mcq_tracker.ui.screens

import androidx.compose.ui.res.stringResource
import com.mcq_tracker.R

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.mcq_tracker.domain.ReferenceMatrix
import com.mcq_tracker.ui.tokens.McqSpacing

private val OPERATIONS = listOf(
    "add", "subtract", "multiply", "scaleA", "scaleB", "transposeA", "transposeB",
    "detA", "detB", "inverseA", "inverseB", "rrefA", "rrefB", "solve"
)

@Composable
private fun operationLabel(id: String): String = when (id) {
    "scaleA" -> stringResource(R.string.reference_matrix_scale_a)
    "scaleB" -> stringResource(R.string.reference_matrix_scale_b)
    "transposeA" -> stringResource(R.string.reference_matrix_transpose_a)
    "transposeB" -> stringResource(R.string.reference_matrix_transpose_b)
    "detA" -> stringResource(R.string.reference_matrix_det_a)
    "detB" -> stringResource(R.string.reference_matrix_det_b)
    "inverseA" -> stringResource(R.string.reference_matrix_inverse_a)
    "inverseB" -> stringResource(R.string.reference_matrix_inverse_b)
    "rrefA" -> "RREF A"
    "rrefB" -> "RREF B"
    "solve" -> stringResource(R.string.reference_matrix_solve)
    "add" -> "A + B"
    "subtract" -> "A − B"
    else -> "A × B"
}

@Composable
internal fun MatrixSection() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("mcq-reference", Context.MODE_PRIVATE) }
    val defaultA = listOf(listOf("1", "2"), listOf("3", "4"))
    val defaultB = listOf(listOf("5", "6"), listOf("7", "8"))
    var a by remember { mutableStateOf(loadMatrix(prefs, "a") ?: defaultA) }
    var b by remember { mutableStateOf(loadMatrix(prefs, "b") ?: defaultB) }
    var scalar by remember { mutableStateOf(prefs.getString("scalar", "2") ?: "2") }
    var result by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }

    fun persist(nextA: List<List<String>> = a, nextB: List<List<String>> = b, nextScalar: String = scalar) {
        prefs.edit()
            .putString("a", encodeMatrix(nextA))
            .putString("b", encodeMatrix(nextB))
            .putString("scalar", nextScalar)
            .apply()
    }

    fun errorText(message: String): String {
        val res = when (ReferenceMatrix.codeFor(message)) {
            "rows" -> R.string.reference_matrix_err_rows
            "row_max" -> R.string.reference_matrix_err_row_max
            "column_max" -> R.string.reference_matrix_err_column_max
            "finite" -> R.string.reference_matrix_err_finite
            "width" -> R.string.reference_matrix_err_width
            else -> 0
        }
        return if (res == 0) message else context.getString(res)
    }

    fun run(operation: String) {
        try {
            val left = ReferenceMatrix.gridFromStrings(a, context.getString(R.string.reference_matrix_a))
            val right = ReferenceMatrix.gridFromStrings(b, context.getString(R.string.reference_matrix_b))
            val factor = if (scalar.isBlank()) 0.0 else (scalar.toDoubleOrNull() ?: Double.NaN)
            result = when (operation) {
                "add" -> ReferenceMatrix.formatMatrix(ReferenceMatrix.add(left, right))
                "subtract" -> ReferenceMatrix.formatMatrix(ReferenceMatrix.subtract(left, right))
                "multiply" -> ReferenceMatrix.formatMatrix(ReferenceMatrix.multiply(left, right))
                "scaleA" -> ReferenceMatrix.formatMatrix(ReferenceMatrix.scalarMultiply(left, factor))
                "scaleB" -> ReferenceMatrix.formatMatrix(ReferenceMatrix.scalarMultiply(right, factor))
                "transposeA" -> ReferenceMatrix.formatMatrix(ReferenceMatrix.transpose(left))
                "transposeB" -> ReferenceMatrix.formatMatrix(ReferenceMatrix.transpose(right))
                "detA" -> ReferenceMatrix.formatNumber(ReferenceMatrix.determinant(left))
                "detB" -> ReferenceMatrix.formatNumber(ReferenceMatrix.determinant(right))
                "inverseA" -> ReferenceMatrix.formatMatrix(ReferenceMatrix.inverse(left))
                "inverseB" -> ReferenceMatrix.formatMatrix(ReferenceMatrix.inverse(right))
                "rrefA" -> ReferenceMatrix.rref(left).let {
                    "${ReferenceMatrix.formatMatrix(it.matrix)}\n" +
                        context.getString(R.string.reference_matrix_rank, it.rank)
                }
                "rrefB" -> ReferenceMatrix.rref(right).let {
                    "${ReferenceMatrix.formatMatrix(it.matrix)}\n" +
                        context.getString(R.string.reference_matrix_rank, it.rank)
                }
                "solve" -> ReferenceMatrix.formatMatrix(
                    ReferenceMatrix.solve(left, right.map { listOf(it.first()) }).map { listOf(it) }
                )
                else -> error("Choose a matrix operation.")
            }
            error = ""
        } catch (e: Exception) {
            error = e.message ?: context.getString(R.string.reference_matrix_failed)
            result = ""
        }
    }

    Text(
        stringResource(R.string.reference_matrix_body),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.outline
    )

    MatrixGrid(stringResource(R.string.reference_matrix_a), a) {
        a = it
        persist(nextA = it)
    }
    MatrixGrid(stringResource(R.string.reference_matrix_b), b) {
        b = it
        persist(nextB = it)
    }

    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        Text(stringResource(R.string.reference_matrix_scalar), style = MaterialTheme.typography.labelMedium)
        TextField(
            value = scalar,
            onValueChange = {
                scalar = it
                persist(nextScalar = it)
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.padding(start = McqSpacing.s8).width(120.dp)
        )
    }

    Row(
        Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)
    ) {
        OPERATIONS.forEach { id ->
            FilterChip(selected = false, onClick = { run(id) }, label = { Text(operationLabel(id)) })
        }
    }

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(McqSpacing.s16), verticalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            Text(stringResource(R.string.reference_matrix_result), style = MaterialTheme.typography.titleMedium)
            Text(
                when {
                    error.isNotBlank() -> errorText(error)
                    result.isNotBlank() -> result
                    else -> stringResource(R.string.reference_matrix_choose)
                },
                style = MaterialTheme.typography.bodyMedium,
                fontFamily = FontFamily.Monospace,
                color = if (error.isBlank()) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error
            )
        }
    }
    Text(
        stringResource(R.string.reference_matrix_note),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.outline
    )
}

@Composable
private fun MatrixGrid(label: String, cells: List<List<String>>, onChange: (List<List<String>>) -> Unit) {
    val rows = cells.size
    val columns = cells.firstOrNull()?.size ?: 0
    Column(
        Modifier.horizontalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(McqSpacing.s8)
    ) {
        Text("$label  ($rows × $columns)", style = MaterialTheme.typography.titleMedium)
        cells.forEachIndexed { r, row ->
            Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                row.forEachIndexed { c, value ->
                    TextField(
                        value = value,
                        onValueChange = { next ->
                            onChange(
                                cells.mapIndexed { rr, oldRow ->
                                    if (rr != r) oldRow else oldRow.mapIndexed { cc, old ->
                                        if (cc == c) next else old
                                    }
                                }
                            )
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.width(72.dp)
                    )
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s4)) {
            Button(onClick = {
                if (rows < ReferenceMatrix.UI_MAX_SIZE) onChange(cells + listOf(List(columns) { "" }))
            }, enabled = rows < ReferenceMatrix.UI_MAX_SIZE) { Text(stringResource(R.string.reference_matrix_add_row)) }
            Button(onClick = {
                if (rows > 1) onChange(cells.dropLast(1))
            }, enabled = rows > 1) { Text(stringResource(R.string.reference_matrix_remove_row)) }
            Button(onClick = {
                if (columns < ReferenceMatrix.UI_MAX_SIZE) onChange(cells.map { it + "" })
            }, enabled = columns < ReferenceMatrix.UI_MAX_SIZE) { Text(stringResource(R.string.reference_matrix_add_column)) }
            Button(onClick = {
                if (columns > 1) onChange(cells.map { it.dropLast(1) })
            }, enabled = columns > 1) { Text(stringResource(R.string.reference_matrix_remove_column)) }
        }
    }
}

private fun encodeMatrix(rows: List<List<String>>): String =
    rows.joinToString(";") { it.joinToString(",") }

private fun loadMatrix(prefs: SharedPreferences, key: String): List<List<String>>? {
    val raw = prefs.getString(key, null) ?: return null
    val rows = raw.split(";").map { row -> if (row.isEmpty()) listOf("") else row.split(",") }
    if (rows.isEmpty() || rows.any { it.isEmpty() }) return null
    return rows
}
