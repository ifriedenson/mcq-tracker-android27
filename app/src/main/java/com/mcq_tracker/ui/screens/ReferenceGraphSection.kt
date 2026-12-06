package com.mcq_tracker.ui.screens

import android.graphics.Bitmap
import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.mcq_tracker.domain.ReferenceGraph
import com.mcq_tracker.domain.ReferenceGraph.Built
import com.mcq_tracker.domain.ReferenceGraph.GraphView
import com.mcq_tracker.domain.ReferenceGraphTable
import com.mcq_tracker.domain.ReferenceGraphComplex
import com.mcq_tracker.ui.tokens.McqSpacing
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private val GRAPH_COLORS = listOf(
    Color(0xFF5B8DEF), Color(0xFFE5534B), Color(0xFF2EA043), Color(0xFFD29922),
    Color(0xFFA371F7), Color(0xFF39C5CF), Color(0xFFF778BA), Color(0xFFDB6D28),
)

private const val GRAPH_HEIGHT_DP = 320

private data class SliderBounds(
    val min: Double = -10.0,
    val max: Double = 10.0,
    val step: Double = 0.1,
)

@Composable
internal fun GraphSection() {
    var rows by remember { mutableStateOf(listOf("sin(x)", "x^2")) }
    var view by remember { mutableStateOf(ReferenceGraph.DEFAULT_VIEW) }
    var showMinorGrid by remember { mutableStateOf(true) }
    var showLabels by remember { mutableStateOf(true) }
    var piTicks by remember { mutableStateOf(false) }
    var degrees by remember { mutableStateOf(false) }
    var complexMode by remember { mutableStateOf(false) }
    var parameters by remember { mutableStateOf<Map<String, Double>>(emptyMap()) }
    var sliderBounds by remember { mutableStateOf<Map<String, SliderBounds>>(emptyMap()) }
    var columns by remember {
        mutableStateOf(ReferenceGraphTable.normalizeColumns(listOf(ReferenceGraphTable.Column("x"))))
    }
    var tableRows by remember { mutableStateOf(emptyList<ReferenceGraphTable.Row>()) }
    var regressionX by remember { mutableStateOf<String?>(null) }
    var regressionY by remember { mutableStateOf<String?>(null) }

    val tableState = remember(columns, tableRows) { ReferenceGraphTable.resolveTable(columns, tableRows) }
    val normalizedColumns = tableState.columns
    val pair = remember(columns, tableRows, regressionX, regressionY) {
        ReferenceGraphTable.regressionPair(columns, tableRows, regressionX, regressionY)
    }
    val chosenPair = remember(normalizedColumns, regressionX, regressionY) {
        ReferenceGraphTable.normalizeRegressionPair(
            ReferenceGraphTable.RegressionSelection(regressionX, regressionY),
            normalizedColumns,
        )
    }

    Text(
        "A local grapher for explicit, implicit, polar, parametric, inequality, point, slider, complex and " +
            "regression rows. The expression grammar, sampling limits and regression solver are the plugin's; " +
            "every sample stays on this device.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.outline,
    )

    rows.forEachIndexed { index, text ->
        Row(
            Modifier.fillMaxWidth().padding(bottom = McqSpacing.s8),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8),
        ) {
            Box(
                Modifier.size(10.dp).clip(CircleShape)
                    .background(GRAPH_COLORS[index % GRAPH_COLORS.size])
            )
            OutlinedTextField(
                value = text,
                onValueChange = { next -> rows = rows.toMutableList().also { it[index] = next } },
                label = { Text("Expression ${index + 1}") },
                placeholder = {
                    Text(
                        when (index) {
                            0 -> "e.g. sin(x), x^2 + y^2 = 9"
                            1 -> "e.g. r = 1 + cos(theta)"
                            else -> "e.g. y ~ m x + b"
                        }
                    )
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                modifier = Modifier.weight(1f),
            )
            TextButton(
                onClick = { rows = rows.filterIndexed { i, _ -> i != index } },
                enabled = rows.size > 1,
            ) { Text("Remove") }
        }
    }
    TextButton(onClick = { rows = rows + "" }) { Text("Add expression") }

    Row(
        Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8),
    ) {
        FilterChip(selected = !complexMode, onClick = { complexMode = false }, label = { Text("Graph") })
        FilterChip(selected = complexMode, onClick = { complexMode = true }, label = { Text("Complex plane") })
        FilterChip(selected = showMinorGrid, onClick = { showMinorGrid = !showMinorGrid }, label = { Text("Minor grid") })
        FilterChip(selected = showLabels, onClick = { showLabels = !showLabels }, label = { Text("Tick labels") })
        FilterChip(selected = piTicks, onClick = { piTicks = !piTicks }, label = { Text("π ticks") })
        FilterChip(selected = degrees, onClick = { degrees = !degrees }, label = { Text("Degrees") })
    }

    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val density = LocalDensity.current
        val widthPx = with(density) { maxWidth.toPx() }
        val logicalWidth = maxWidth.value
        val sampleCount = max(3, (logicalWidth * 1.5f).roundToInt())
        val built = remember(rows, view, sampleCount, pair.points, parameters, logicalWidth) {
            try {
                ReferenceGraph.buildGraph(
                    rows = rows,
                    view = view,
                    samples = sampleCount,
                    data = pair.points,
                    parameters = parameters,
                    resolutionX = max(8, (logicalWidth / 3f).roundToInt()),
                    resolutionY = (GRAPH_HEIGHT_DP / 3f).roundToInt(),
                    regionX = max(8, (logicalWidth / 7f).roundToInt()),
                    regionY = (GRAPH_HEIGHT_DP / 10f).roundToInt(),
                )
            } catch (e: Exception) {
                Built(emptyList(), view.xMin, view.xMax, view.yMin, view.yMax, pair.points, e.message ?: "")
            }
        }

        if (complexMode) {
            ComplexSection(expression = rows.firstOrNull { it.isNotBlank() } ?: "", view = view, widthDp = logicalWidth)
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                GraphCanvas(
                    built = built,
                    view = view,
                    showMinorGrid = showMinorGrid,
                    showLabels = showLabels,
                    piTicks = piTicks,
                    degrees = degrees,
                    onViewChange = { view = ReferenceGraph.clampView(it) },
                )
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8),
                ) {
                    Button(onClick = {
                        val center = ((view.xMin + view.xMax) / 2) to ((view.yMin + view.yMax) / 2)
                        view = ReferenceGraph.clampView(ReferenceGraph.zoomView(view, 0.8, center))
                    }) { Text("+") }
                    Button(onClick = {
                        val center = ((view.xMin + view.xMax) / 2) to ((view.yMin + view.yMax) / 2)
                        view = ReferenceGraph.clampView(ReferenceGraph.zoomView(view, 1.25, center))
                    }) { Text("−") }
                    Button(onClick = { view = ReferenceGraph.fitView(built) }) { Text("Fit") }
                    Button(onClick = { view = ReferenceGraph.DEFAULT_VIEW }) { Text("Reset") }
                }

                built.rows.filter { it.kind == "parameter" && it.name != null }.forEach { row ->
                    val name = row.name ?: return@forEach
                    val bounds = sliderBounds[name] ?: SliderBounds()
                    val value = row.value ?: return@forEach
                    val low = min(bounds.min, bounds.max)
                    val high = max(bounds.min, bounds.max)
                    val step = if (bounds.step > 0) bounds.step else 0.1
                    Column(Modifier.fillMaxWidth()) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("$name = ${ReferenceGraph.formatGraphFit(value)}", style = MaterialTheme.typography.labelMedium)
                            if (high > low) {
                                Slider(
                                    value = value.coerceIn(low, high).toFloat(),
                                    onValueChange = { next ->
                                        val snapped = low + ((next - low) / step).roundToInt() * step
                                        parameters = parameters + (name to snapped.coerceIn(low, high))
                                    },
                                    valueRange = low.toFloat()..high.toFloat(),
                                    steps = if (step > 0) {
                                        (((high - low) / step).roundToInt() - 1).coerceIn(0, 1000)
                                    } else 0,
                                    modifier = Modifier.weight(1f),
                                )
                            } else {
                                Text("Set min below max to use the slider.", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                            SliderBoundField("min", bounds.min) { next ->
                                sliderBounds = sliderBounds + (name to bounds.copy(min = next))
                            }
                            SliderBoundField("max", bounds.max) { next ->
                                sliderBounds = sliderBounds + (name to bounds.copy(max = next))
                            }
                            SliderBoundField("step", bounds.step) { next ->
                                sliderBounds = sliderBounds + (name to bounds.copy(step = next))
                            }
                        }
                    }
                }

                built.rows.filter { it.error.isNotEmpty() }.forEach { row ->
                    Text(
                        "${row.label}: ${row.error}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                built.rows.filter { it.kind == "regression" && it.parameters.isNotEmpty() }.forEach { row ->
                    val parts = row.parameters.map { "${it.name} = ${ReferenceGraph.formatGraphFit(it.value)}" }.toMutableList()
                    parts += if (row.r2 == null) "R² —" else "R² = ${ReferenceGraph.formatGraphFit(row.r2)}"
                    Text(parts.joinToString(" · "), style = MaterialTheme.typography.labelSmall)
                }
                val drawn = built.rows.count { row ->
                    (row.points.any { point -> point.y != null } || row.segments.isNotEmpty() ||
                        row.markers.isNotEmpty() || row.region != null || row.polygon.isNotEmpty())
                }
                Text(
                    if (drawn == 0) "No curve is visible in this window." else
                        "$drawn row${if (drawn == 1) "" else "s"} in view. " +
                            "Window x ${ReferenceGraph.formatTickValue(view.xMin)} to " +
                            "${ReferenceGraph.formatTickValue(view.xMax)}, y ${ReferenceGraph.formatTickValue(view.yMin)} to " +
                            "${ReferenceGraph.formatTickValue(view.yMax)}.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline,
                )
            }
        }
    }

    if (!complexMode) {
        Text(
            "Data table for regression rows",
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.padding(top = McqSpacing.s12),
        )
        Text(
            "A column with an expression is computed from the other columns by name. " +
                "The regression reads the chosen x and y columns; blank or non-numeric pairs are skipped.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.outline,
        )
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(vertical = McqSpacing.s8),
            horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8),
        ) {
            normalizedColumns.forEachIndexed { index, column ->
                Column(Modifier.width(190.dp)) {
                    OutlinedTextField(
                        value = column.name,
                        onValueChange = { next ->
                            val old = columns.getOrNull(index)?.name ?: column.name
                            val nextColumns = ReferenceGraphTable.normalizeColumns(
                                columns.mapIndexed { i, entry ->
                                    if (i == index) entry.copy(name = next) else entry
                                },
                            )
                            val newName = nextColumns.getOrNull(index)?.name ?: old
                            if (newName != old) {
                                tableRows = ReferenceGraphTable.normalizeRows(
                                    tableRows.map { row ->
                                        ReferenceGraphTable.Row(
                                            row.cells + (newName to (row.cells[old] ?: "")) - old
                                        )
                                    },
                                    nextColumns,
                                )
                                if (regressionX == old) regressionX = newName
                                if (regressionY == old) regressionY = newName
                            }
                            columns = nextColumns
                        },
                        label = { Text("Column ${index + 1}") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = column.expression,
                        onValueChange = { next ->
                            columns = columns.toMutableList().also { it[index] = it[index].copy(expression = next) }
                        },
                        label = { Text("Expression (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    TextButton(
                        onClick = {
                            if (columns.size <= ReferenceGraphTable.MIN_COLUMNS) return@TextButton
                            val next = ReferenceGraphTable.normalizeColumns(
                                columns.filterIndexed { i, _ -> i != index }
                            )
                            tableRows = ReferenceGraphTable.normalizeRows(tableRows, next)
                            columns = next
                            val chosen = ReferenceGraphTable.normalizeRegressionPair(
                                ReferenceGraphTable.RegressionSelection(regressionX, regressionY), next
                            )
                            regressionX = chosen.x
                            regressionY = chosen.y
                        },
                        enabled = columns.size > ReferenceGraphTable.MIN_COLUMNS,
                    ) { Text("Remove column") }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            TextButton(onClick = {
                if (columns.size >= ReferenceGraphTable.MAX_COLUMNS) return@TextButton
                val next = ReferenceGraphTable.normalizeColumns(
                    columns + ReferenceGraphTable.Column("column${columns.size + 1}")
                )
                tableRows = ReferenceGraphTable.normalizeRows(tableRows, next)
                columns = next
            }, enabled = columns.size < ReferenceGraphTable.MAX_COLUMNS) { Text("Add column") }
            TextButton(onClick = {
                if (tableRows.size >= ReferenceGraphTable.MAX_ROWS) return@TextButton
                tableRows = ReferenceGraphTable.normalizeRows(
                    tableRows + ReferenceGraphTable.Row(emptyMap()),
                    columns,
                )
            }, enabled = tableRows.size < ReferenceGraphTable.MAX_ROWS) { Text("Add data point") }
        }

        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("regression x", style = MaterialTheme.typography.labelSmall)
            normalizedColumns.forEach { column ->
                FilterChip(
                    selected = chosenPair.x == column.name,
                    onClick = { regressionX = column.name },
                    label = { Text(column.name) },
                )
            }
            Text("regression y", style = MaterialTheme.typography.labelSmall)
            normalizedColumns.forEach { column ->
                FilterChip(
                    selected = chosenPair.y == column.name,
                    onClick = { regressionY = column.name },
                    label = { Text(column.name) },
                )
            }
        }

        if (tableState.rows.isEmpty()) {
            Text("No data points yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
        }
        tableState.rows.forEachIndexed { index, row ->
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(bottom = McqSpacing.s4),
                horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                normalizedColumns.forEach { column ->
                    if (column.expression.isNotEmpty()) {
                        Text(
                            ReferenceGraphTable.computedDisplay(tableState.byName[column.name]?.values?.getOrNull(index)),
                            modifier = Modifier.width(92.dp),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    } else {
                        OutlinedTextField(
                            value = row.cells[column.name] ?: "",
                            onValueChange = { next ->
                                tableRows = tableRows.toMutableList().also { list ->
                                    list[index] = ReferenceGraphTable.Row(
                                        list[index].cells + (column.name to next)
                                    )
                                }
                            },
                            placeholder = { Text(column.name) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.width(100.dp),
                        )
                    }
                }
                TextButton(onClick = {
                    tableRows = tableRows.filterIndexed { i, _ -> i != index }
                }) { Text("Remove point") }
            }
        }
        if (tableState.errors.isNotEmpty()) {
            Text(
                tableState.errors.joinToString(" ") { it.message },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        if (!pair.ok) {
            Text(pair.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        } else if (pair.skipped > 0) {
            Text(
                "${pair.skipped} row${if (pair.skipped == 1) "" else "s"} skipped because x or y is blank or not a number.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline,
            )
        }
    }

    Text(
        "Supported rows: explicit y = f(x), implicit equations, inequalities, polar r(theta), parametric " +
            "pairs with optional t ranges and fill, points and point lists with open/closed labels, slider " +
            "parameters, function definitions, restrictions, complex domain coloring, and y ~ model " +
            "regressions over the data table. Images, folders, history and PNG/CSV/print export remain for batch 4c.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.outline,
        modifier = Modifier.padding(top = McqSpacing.s8),
    )
}

@Composable
private fun SliderBoundField(label: String, value: Double, onChange: (Double) -> Unit) {
    var text by remember(value) { mutableStateOf(ReferenceGraph.formatGraphFit(value)) }
    OutlinedTextField(
        value = text,
        onValueChange = { next ->
            text = next
            next.trim().toDoubleOrNull()?.takeIf { it.isFinite() }?.let(onChange)
        },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier.width(88.dp),
    )
}

@Composable
private fun ComplexSection(expression: String, view: GraphView, widthDp: Float) {
    val height = GRAPH_HEIGHT_DP.coerceAtMost(400)
    val maxWidthByPixels = (ReferenceGraphComplex.MAX_PIXELS / height).coerceAtMost(640)
    val width = widthDp.roundToInt().coerceIn(16, maxWidthByPixels)
    val rendered = remember(expression, view, width, height) {
        runCatching {
            ReferenceGraphComplex.renderDomain(
                expression = expression,
                xMin = view.xMin,
                xMax = view.xMax,
                yMin = view.yMin,
                yMax = view.yMax,
                width = width,
                height = height,
            )
        }
    }
    rendered.exceptionOrNull()?.let { error ->
        Text(error.message ?: "That complex expression is not valid.", color = MaterialTheme.colorScheme.error)
        return
    }
    val image = rendered.getOrNull() ?: return
    val bitmap = remember(image) {
        val colors = IntArray(image.width * image.height)
        var offset = 0
        for (i in colors.indices) {
            val r = image.pixels[offset].toInt() and 0xFF
            val g = image.pixels[offset + 1].toInt() and 0xFF
            val b = image.pixels[offset + 2].toInt() and 0xFF
            val a = image.pixels[offset + 3].toInt() and 0xFF
            colors[i] = (a shl 24) or (r shl 16) or (g shl 8) or b
            offset += 4
        }
        Bitmap.createBitmap(image.width, image.height, Bitmap.Config.ARGB_8888).apply {
            setPixels(colors, 0, image.width, 0, 0, image.width, image.height)
        }
    }
    Canvas(Modifier.fillMaxWidth().height(GRAPH_HEIGHT_DP.dp)) {
        val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        drawContext.canvas.nativeCanvas.drawBitmap(
            bitmap,
            null,
            android.graphics.Rect(0, 0, size.width.toInt(), size.height.toInt()),
            paint,
        )
    }
    Text(
        "Domain coloring of ${image.expression}: ${image.width} × ${image.height} samples, " +
            "${image.finite} finite pixels. Hue is argument and lightness is magnitude.",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.outline,
    )
}

@Composable
private fun GraphCanvas(
    built: Built,
    view: GraphView,
    showMinorGrid: Boolean,
    showLabels: Boolean,
    piTicks: Boolean,
    degrees: Boolean,
    onViewChange: (GraphView) -> Unit,
) {
    val currentView by rememberUpdatedState(view)
    val currentOnViewChange by rememberUpdatedState(onViewChange)
    val surfaceColor = MaterialTheme.colorScheme.surface
    Canvas(
        Modifier.fillMaxWidth().height(GRAPH_HEIGHT_DP.dp)
            .pointerInput(Unit) {
                detectTransformGestures { centroid, pan, zoom, _ ->
                    val old = currentView
                    val width = size.width.toFloat().coerceAtLeast(1f)
                    val height = size.height.toFloat().coerceAtLeast(1f)
                    val focus = (
                        old.xMin + (centroid.x / width) * (old.xMax - old.xMin)
                        ) to (
                        old.yMax - (centroid.y / height) * (old.yMax - old.yMin)
                        )
                    var next = ReferenceGraph.panView(old, (-pan.x / width).toDouble(), (pan.y / height).toDouble())
                    if (zoom != 1f) next = ReferenceGraph.zoomView(next, (1.0 / zoom).toDouble(), focus)
                    currentOnViewChange(next)
                }
            }
    ) {
        drawRect(surfaceColor)
        val width = size.width
        val height = size.height
        val top = if (showLabels) 16.dp.toPx() else 0f
        val bottom = if (showLabels) height - 16.dp.toPx() else height
        fun px(x: Double): Float = ((x - view.xMin) / (view.xMax - view.xMin) * width).toFloat()
        fun py(y: Double): Float = (height - (y - view.yMin) / (view.yMax - view.yMin) * height).toFloat()

        val xAxis = ReferenceGraph.axisTicks(
            view.xMin, view.xMax, max(4, (width / 90f).roundToInt()), "x", piTicks, if (degrees) "degrees" else "radians"
        )
        val yAxis = ReferenceGraph.axisTicks(view.yMin, view.yMax, max(3, (height / 70f).roundToInt()), "y")

        if (showMinorGrid) {
            val minorColor = Color(0x177F7F7F)
            for (x in xAxis.minors) drawLine(minorColor, Offset(px(x), top), Offset(px(x), bottom), 1f)
            for (y in yAxis.minors) drawLine(minorColor, Offset(0f, py(y)), Offset(width, py(y)), 1f)
        }
        val majorColor = Color(0x2E7F7F7F)
        for (x in xAxis.ticks) drawLine(majorColor, Offset(px(x), top), Offset(px(x), bottom), 1f)
        for (y in yAxis.ticks) drawLine(majorColor, Offset(0f, py(y)), Offset(width, py(y)), 1f)

        val axisColor = Color(0x8C7F7F7F)
        if (view.yMin <= 0.0 && view.yMax >= 0.0) {
            drawLine(axisColor, Offset(0f, py(0.0)), Offset(width, py(0.0)), 1f)
        }
        if (view.xMin <= 0.0 && view.xMax >= 0.0) {
            drawLine(axisColor, Offset(px(0.0), top), Offset(px(0.0), bottom), 1f)
        }

        if (showLabels) {
            val axisY = px(0.0).coerceIn(0f, width)
            val axisX = py(0.0).coerceIn(top, bottom - 14.dp.toPx())
            val textColor = Color(0xD97F7F7F)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = textColor.toArgb()
                textSize = 11.dp.toPx()
            }
            for (x in xAxis.ticks) {
                if (abs(x) < xAxis.step / 1000) continue
                paint.textAlign = Paint.Align.CENTER
                drawContext.canvas.nativeCanvas.drawText(
                    ReferenceGraph.formatAxisTick(x, "x", if (degrees) "degrees" else "radians", piTicks),
                    px(x), axisX + 3.dp.toPx(), paint,
                )
            }
            for (y in yAxis.ticks) {
                if (abs(y) < yAxis.step / 1000) continue
                paint.textAlign = Paint.Align.RIGHT
                drawContext.canvas.nativeCanvas.drawText(
                    ReferenceGraph.formatAxisTick(y, "y"),
                    max(axisY - 4.dp.toPx(), 16.dp.toPx()), max(py(y) - 7.dp.toPx(), top), paint,
                )
            }
            paint.textAlign = Paint.Align.RIGHT
            drawContext.canvas.nativeCanvas.drawText("x", width - 4.dp.toPx(), height - 2.dp.toPx(), paint)
            paint.textAlign = Paint.Align.LEFT
            drawContext.canvas.nativeCanvas.drawText("y", 4.dp.toPx(), 12.dp.toPx(), paint)
        }

        built.rows.forEach { row ->
            val color = GRAPH_COLORS[row.index % GRAPH_COLORS.size]
            row.region?.let { region ->
                val fill = color.copy(alpha = 0.16f)
                for (j in 0 until region.rows) {
                    for (i in 0 until region.cols) {
                        if (region.cells.getOrNull(j * region.cols + i) != 1) continue
                        val x0 = px(region.x0 + region.dx * i)
                        val x1 = px(region.x0 + region.dx * (i + 1))
                        val y0 = py(region.y0 + region.dy * (j + 1))
                        val y1 = py(region.y0 + region.dy * j)
                        drawRect(fill, topLeft = Offset(x0, y0), size = Size(x1 - x0, y1 - y0))
                    }
                }
            }
            if (row.polygon.size >= 3) {
                val polygon = Path()
                row.polygon.forEachIndexed { index, point ->
                    val y = point.y ?: return@forEachIndexed
                    if (index == 0) polygon.moveTo(px(point.x), py(y)) else polygon.lineTo(px(point.x), py(y))
                }
                polygon.close()
                drawPath(polygon, color.copy(alpha = 0.16f))
                drawPath(polygon, color, style = Stroke(width = 1.5.dp.toPx()))
            }
        }

        built.rows.forEach { row ->
            val color = GRAPH_COLORS[row.index % GRAPH_COLORS.size]
            if (row.points.isNotEmpty()) {
                val path = Path()
                var drawing = false
                var lastX: Float? = null
                var lastY: Float? = null
                for (point in row.points) {
                    val y = point.y
                    if (y == null || !point.x.isFinite()) {
                        drawing = false
                        lastX = null
                        lastY = null
                        continue
                    }
                    val xPx = px(point.x)
                    val yPx = py(y)
                    if (!drawing || (lastX != null && abs(xPx - lastX!!) > width * 0.8f) ||
                        (lastY != null && abs(yPx - lastY!!) > height * 0.8f)
                    ) {
                        path.moveTo(xPx, yPx)
                        drawing = true
                    } else {
                        path.lineTo(xPx, yPx)
                    }
                    lastX = xPx
                    lastY = yPx
                }
                drawPath(path, color, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            if (row.segments.isNotEmpty()) {
                val effect = if (row.strict) PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx())) else null
                row.segments.forEach { segment ->
                    drawLine(
                        color = color,
                        start = Offset(px(segment.x1), py(segment.y1)),
                        end = Offset(px(segment.x2), py(segment.y2)),
                        strokeWidth = 2.dp.toPx(),
                        pathEffect = effect,
                    )
                }
            }
        }

        built.rows.forEach { row ->
            if (row.markers.isEmpty()) return@forEach
            val color = GRAPH_COLORS[row.index % GRAPH_COLORS.size]
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = color.toArgb()
                textSize = 11.dp.toPx()
            }
            for (marker in row.markers) {
                val x = px(marker.x)
                val y = py(marker.y)
                val radius = 4.5.dp.toPx()
                if (row.style == "open") {
                    drawCircle(surfaceColor, radius, Offset(x, y))
                    drawCircle(color, radius, Offset(x, y), style = Stroke(width = 1.5.dp.toPx()))
                } else {
                    drawCircle(color, radius, Offset(x, y))
                }
                if (marker.label.isEmpty() || !showLabels) continue
                val estimate = marker.label.length * 6.6f
                var labelX = x + 8.dp.toPx()
                var align = Paint.Align.LEFT
                if (labelX + estimate > width - 2) {
                    labelX = x - 8.dp.toPx()
                    align = Paint.Align.RIGHT
                }
                if (labelX < 4) {
                    labelX = 4f
                    align = Paint.Align.LEFT
                }
                var labelY = y - 8.dp.toPx()
                if (labelY < 14.dp.toPx()) labelY = y + 16.dp.toPx()
                paint.textAlign = align
                drawContext.canvas.nativeCanvas.drawText(marker.label, labelX, labelY, paint)
            }
        }
    }
}
