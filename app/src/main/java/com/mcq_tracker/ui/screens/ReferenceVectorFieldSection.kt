package com.mcq_tracker.ui.screens

import androidx.compose.ui.res.stringResource
import com.mcq_tracker.R

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.mcq_tracker.data.AppContainer
import com.mcq_tracker.data.ReferenceVectorSnapshot
import com.mcq_tracker.domain.ReferenceVectorField
import com.mcq_tracker.ui.components.SectionCard
import com.mcq_tracker.ui.tokens.McqSpacing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

internal const val VECTOR_CANVAS_HEIGHT = 320

@Composable
internal fun VectorFieldSection() {
    val context = LocalContext.current
    val store = remember { AppContainer.studio(context) }

    fun summaryText(sample: ReferenceVectorField.Sample): String {
        val parts = ReferenceVectorField.summaryParts(sample)
            ?: return context.getString(R.string.reference_vector_summary_empty)
        return context.getString(
            R.string.reference_vector_summary,
            parts[0].toIntOrNull() ?: 0,
            parts[1],
            parts[2],
            parts[3],
            parts[4],
            parts[5],
            parts[6]
        )
    }
    var p by remember { mutableStateOf("-y") }
    var q by remember { mutableStateOf("x") }
    var settings by remember { mutableStateOf(ReferenceVectorField.Settings()) }
    var pInput by remember { mutableStateOf("-y") }
    var qInput by remember { mutableStateOf("x") }
    var colorInput by remember { mutableStateOf(settings.color) }
    var loaded by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        val saved = withContext(Dispatchers.IO) { store.loadVector() }
        if (saved != null) {
            p = saved.p
            q = saved.q
            settings = saved.settings
            pInput = saved.p
            qInput = saved.q
            colorInput = saved.settings.color
        }
        loaded = true
    }
    LaunchedEffect(p, q, settings, loaded) {
        if (!loaded) return@LaunchedEffect
        delay(200)
        withContext(Dispatchers.IO) { store.saveVector(ReferenceVectorSnapshot(p, q, settings)) }
    }

    val built = remember(p, q, settings) {
        runCatching {
            val field = ReferenceVectorField.compileField(p, q)
            val sample = ReferenceVectorField.sampleField(field, settings)
            VectorBuilt(
                field,
                sample,
                ReferenceVectorField.quiverArrows(sample, settings),
                ReferenceVectorField.buildStreamlines(field, settings),
                ReferenceVectorField.fieldSummary(sample, settings),
            )
        }
    }

    fun applyField() {
        runCatching {
            val field = ReferenceVectorField.compileField(pInput, qInput)
            ReferenceVectorField.sampleField(field, settings)
            p = pInput.trim()
            q = qInput.trim()
            status = context.getString(R.string.reference_vector_drawn)
        }.onFailure { status = it.message ?: context.getString(R.string.reference_vector_failed) }
    }

    fun updateBounds(key: String, value: Double) {
        if (!value.isFinite()) {
            status = context.getString(R.string.reference_vector_bounds)
            return
        }
        val next = when (key) {
            "xMin" -> settings.copy(xMin = value)
            "xMax" -> settings.copy(xMax = value)
            "yMin" -> settings.copy(yMin = value)
            else -> settings.copy(yMax = value)
        }
        if (!(next.xMax > next.xMin && next.yMax > next.yMin)) {
            status = context.getString(R.string.reference_vector_bounds)
            return
        }
        settings = ReferenceVectorField.normalizeSettings(next)
        status = ""
    }

    fun updateOption(key: String, value: Double) {
        settings = when (key) {
            "density" -> ReferenceVectorField.normalizeSettings(settings.copy(density = kotlin.math.round(value).toInt()))
            "scale" -> ReferenceVectorField.normalizeSettings(settings.copy(scale = value))
            else -> ReferenceVectorField.normalizeSettings(settings.copy(streamlineLength = kotlin.math.round(value).toInt()))
        }
        status = ""
    }

    SectionCard(stringResource(R.string.reference_section_fields)) {
        Text(
            stringResource(R.string.reference_vector_body),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.outline,
        )
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            TextField(pInput, { pInput = it }, label = { Text("P(x, y)") }, singleLine = true, modifier = Modifier.width(150.dp))
            TextField(qInput, { qInput = it }, label = { Text("Q(x, y)") }, singleLine = true, modifier = Modifier.width(150.dp))
            TextField(
                colorInput,
                { colorInput = it },
                label = { Text(stringResource(R.string.reference_vector_colour)) },
                singleLine = true,
                modifier = Modifier.width(150.dp)
            )
            Button(onClick = {
                if (Regex("^#[0-9a-f]{6}$", RegexOption.IGNORE_CASE).matches(colorInput)) {
                    settings = ReferenceVectorField.normalizeSettings(settings.copy(color = colorInput))
                    applyField()
                } else {
                    status = context.getString(R.string.reference_vector_colour_hint)
                }
            }, modifier = Modifier.padding(top = McqSpacing.s8)) { Text(stringResource(R.string.reference_vector_draw)) }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            SettingsNumber(stringResource(R.string.reference_vector_min_x), settings.xMin) { updateBounds("xMin", it) }
            SettingsNumber(stringResource(R.string.reference_vector_max_x), settings.xMax) { updateBounds("xMax", it) }
            SettingsNumber(stringResource(R.string.reference_vector_min_y), settings.yMin) { updateBounds("yMin", it) }
            SettingsNumber(stringResource(R.string.reference_vector_max_y), settings.yMax) { updateBounds("yMax", it) }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            SettingsNumber(
                stringResource(R.string.reference_vector_density),
                settings.density.toDouble()
            ) { updateOption("density", it) }
            SettingsNumber(
                stringResource(R.string.reference_vector_arrow_scale),
                settings.scale
            ) { updateOption("scale", it) }
            SettingsNumber(
                stringResource(R.string.reference_vector_steps),
                settings.streamlineLength.toDouble()
            ) { updateOption("streamlineLength", it) }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            FilterChip(
                selected = settings.normalize,
                onClick = { settings = settings.copy(normalize = !settings.normalize) },
                label = { Text(stringResource(R.string.reference_vector_normalize)) },
            )
            FilterChip(
                selected = settings.streamlines,
                onClick = { settings = settings.copy(streamlines = !settings.streamlines) },
                label = { Text(stringResource(R.string.reference_vector_show_streamlines)) },
            )
            ReferenceVectorField.COLORS.forEach { hex ->
                FilterChip(
                    selected = settings.color == hex,
                    onClick = {
                        settings = settings.copy(color = hex)
                        colorInput = hex
                    },
                    label = { Text(hex) },
                )
            }
        }
        Text(
            stringResource(R.string.reference_vector_note),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline,
        )
        if (status.isNotEmpty()) {
            Text(status, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        }
        built.onSuccess { drawn ->
            VectorCanvas(drawn.sample, drawn.arrows, drawn.streamlines, settings)
            Text(
                summaryText(drawn.sample),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline,
            )
        }.onFailure {
            Text(
                it.message ?: stringResource(R.string.reference_vector_failed),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}

private data class VectorBuilt(
    val field: ReferenceVectorField.Field,
    val sample: ReferenceVectorField.Sample,
    val arrows: List<ReferenceVectorField.Arrow>,
    val streamlines: ReferenceVectorField.Streamlines,
    val summary: String,
)

@Composable
private fun SettingsNumber(label: String, initial: Double, onValue: (Double) -> Unit) {
    var text by remember(initial) { mutableStateOf(ReferenceGraph3DFormat.number(initial)) }
    TextField(
        text,
        {
            text = it
            it.toDoubleOrNull()?.let(onValue)
        },
        label = { Text(label) },
        singleLine = true,
        modifier = Modifier.width(145.dp),
    )
}

@Composable
private fun VectorCanvas(
    sample: ReferenceVectorField.Sample,
    arrows: List<ReferenceVectorField.Arrow>,
    streamlines: ReferenceVectorField.Streamlines,
    settings: ReferenceVectorField.Settings,
) {
    val opts = ReferenceVectorField.normalizeSettings(settings)
    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.22f)
    val axisColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)
    val fieldColor = runCatching { Color(android.graphics.Color.parseColor(opts.color)) }.getOrDefault(Color(0xFF5B8DEF))
    Canvas(Modifier.fillMaxWidth().height(VECTOR_CANVAS_HEIGHT.dp)) {
        val width = size.width
        val height = size.height
        val px = { x: Double -> ((x - opts.xMin) / (opts.xMax - opts.xMin) * width).toFloat() }
        val py = { y: Double -> (height - ((y - opts.yMin) / (opts.yMax - opts.yMin) * height)).toFloat() }
        for (index in 0..opts.density) {
            val x = opts.xMin + (index.toDouble() / opts.density) * (opts.xMax - opts.xMin)
            val y = opts.yMin + (index.toDouble() / opts.density) * (opts.yMax - opts.yMin)
            drawLine(gridColor, Offset(px(x), 0f), Offset(px(x), height), 1f)
            drawLine(gridColor, Offset(0f, py(y)), Offset(width, py(y)), 1f)
        }
        if (opts.yMin <= 0 && opts.yMax >= 0) drawLine(axisColor, Offset(0f, py(0.0)), Offset(width, py(0.0)), 1.5f)
        if (opts.xMin <= 0 && opts.xMax >= 0) drawLine(axisColor, Offset(px(0.0), 0f), Offset(px(0.0), height), 1.5f)

        if (opts.streamlines) {
            val dash = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx()))
            for (line in streamlines.lines) {
                val path = Path()
                line.forEachIndexed { index, point ->
                    if (index == 0) path.moveTo(px(point.x), py(point.y)) else path.lineTo(px(point.x), py(point.y))
                }
                drawPath(path, fieldColor, style = Stroke(1.3.dp.toPx(), pathEffect = dash))
            }
        }
        val head = max(3f, min(7f, width / 90f))
        for (arrow in arrows) {
            val x1 = px(arrow.x)
            val y1 = py(arrow.y)
            val x2 = px(arrow.endX)
            val y2 = py(arrow.endY)
            val angle = kotlin.math.atan2((y2 - y1).toDouble(), (x2 - x1).toDouble())
            drawLine(fieldColor, Offset(x1, y1), Offset(x2, y2), 1.4.dp.toPx())
            val path = Path()
            path.moveTo(x2, y2)
            path.lineTo(x2 - head * cos(angle - 0.45).toFloat(), y2 - head * sin(angle - 0.45).toFloat())
            path.lineTo(x2 - head * cos(angle + 0.45).toFloat(), y2 - head * sin(angle + 0.45).toFloat())
            path.close()
            drawPath(path, fieldColor)
        }
    }
}

private object ReferenceGraph3DFormat {
    fun number(value: Double): String {
        if (!value.isFinite()) return "0"
        return com.mcq_tracker.domain.ReferenceGraph.jsNumberToString(value)
    }
}
