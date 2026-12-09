package com.mcq_tracker.ui.screens

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.mcq_tracker.R
import com.mcq_tracker.domain.ReferenceSmiles
import com.mcq_tracker.ui.tokens.McqSpacing

@Composable
internal fun StructuresSection() {
    var input by rememberSaveable { mutableStateOf("c1ccccc1") }
    Text(
        stringResource(R.string.reference_structures_body),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.outline
    )
    TextField(
        value = input,
        onValueChange = { input = it },
        label = { Text(stringResource(R.string.reference_smiles)) },
        placeholder = { Text(stringResource(R.string.reference_smiles_hint)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
    Row(
        Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)
    ) {
        listOf("c1ccccc1", "CCO", "CC(=O)O", "C1CCCCC1", "[NH4+].[Cl-]").forEach { example ->
            FilterChip(
                selected = input == example,
                onClick = { input = example },
                label = { Text(example) }
            )
        }
    }

    if (input.isBlank()) {
        Text(
            stringResource(R.string.reference_structures_empty),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.outline
        )
    } else {
        val render = ReferenceSmiles.render(input)
        if (!render.ok) {
            Text(
                smilesErrorMessage(render),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error
            )
        } else {
            Card(Modifier.fillMaxWidth()) {
                StructureCanvas(render)
                Text(
                    stringResource(
                        R.string.reference_structure_stats,
                        render.atomCount,
                        render.bondCount,
                        render.smiles
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline,
                    modifier = Modifier.padding(McqSpacing.s8)
                )
            }
        }
    }

    Text(
        stringResource(R.string.reference_structures_supported),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.outline
    )
    Text(
        stringResource(R.string.reference_structures_boundary),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.outline
    )
}

/** Shows the translated sentence for the parser code; the exact English text stays for logs. */
@Composable
private fun smilesErrorMessage(render: ReferenceSmiles.Render): String = when (render.errorCode) {
    "empty" -> stringResource(R.string.reference_smiles_err_empty)
    "whitespace" -> stringResource(R.string.reference_smiles_err_whitespace)
    "bracket_open" -> stringResource(R.string.reference_smiles_err_bracket_open)
    "bracket_unsupported" -> stringResource(R.string.reference_smiles_err_bracket_unsupported)
    "char" -> stringResource(R.string.reference_smiles_err_char)
    "layout" -> stringResource(R.string.reference_smiles_err_layout)
    "syntax" -> stringResource(R.string.reference_smiles_err_syntax)
    else -> render.error
}

@Composable
private fun StructureCanvas(render: ReferenceSmiles.Render) {
    val lineColor = MaterialTheme.colorScheme.onSurface
    val labelBackground = MaterialTheme.colorScheme.surface
    val aspect = (render.width / render.height).toFloat().coerceIn(0.35f, 4f)
    val structureDescription = stringResource(R.string.reference_structure_desc, render.smiles)
    Canvas(
        Modifier.fillMaxWidth()
            .aspectRatio(aspect)
            .padding(McqSpacing.s8)
            .semantics { contentDescription = structureDescription }
    ) {
        val sx = size.width / render.width.toFloat()
        val sy = size.height / render.height.toFloat()
        val stroke = 1.7f * minOf(sx, sy)
        render.lines.forEach { line ->
            drawLine(
                color = lineColor,
                start = Offset(line.x1.toFloat() * sx, line.y1.toFloat() * sy),
                end = Offset(line.x2.toFloat() * sx, line.y2.toFloat() * sy),
                strokeWidth = stroke,
                cap = StrokeCap.Round
            )
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = lineColor.copy(alpha = 1f).toArgb()
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        render.labels.forEach { label ->
            val w = label.width.toFloat() * sx
            val h = (label.height * sy).toFloat()
            drawRoundRect(
                color = labelBackground,
                topLeft = Offset(label.x.toFloat() * sx - w / 2, label.y.toFloat() * sy - h / 2),
                size = Size(w, h),
                cornerRadius = CornerRadius(4f * minOf(sx, sy))
            )
            paint.textSize = 14f * minOf(sx, sy)
            drawContext.canvas.nativeCanvas.drawText(
                label.text,
                label.x.toFloat() * sx,
                label.y.toFloat() * sy + paint.textSize * 0.35f,
                paint
            )
        }
    }
}
