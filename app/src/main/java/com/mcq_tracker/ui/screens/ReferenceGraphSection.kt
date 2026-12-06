package com.mcq_tracker.ui.screens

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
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
import com.mcq_tracker.ui.tokens.McqSpacing
import kotlin.math.max
import kotlin.math.roundToInt

private val GRAPH_COLORS = listOf(
    Color(0xFF5B8DEF), Color(0xFFE5534B), Color(0xFF2EA043), Color(0xFFD29922),
    Color(0xFFA371F7), Color(0xFF39C5CF), Color(0xFFF778BA), Color(0xFFDB6D28),
)

private const val GRAPH_HEIGHT_DP = 320

@Composable
internal fun GraphSection() {
    var rows by remember { mutableStateOf(listOf("sin(x)", "x^2")) }
    var view by remember { mutableStateOf(ReferenceGraph.DEFAULT_VIEW) }
    var showMinorGrid by remember { mutableStateOf(true) }
    var showLabels by remember { mutableStateOf(true) }
    var piTicks by remember { mutableStateOf(false) }
    var degrees by remember { mutableStateOf(false) }

    Text(
        "A local Cartesian grapher. Explicit rows, function definitions, parameters and restrictions use the " +
            "plugin's expression grammar. Drag to pan, pinch to zoom, or use the buttons; every sample stays on this device.",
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
                placeholder = { Text(if (index == 0) "e.g. sin(x)" else "e.g. x^2") },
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
        FilterChip(selected = showMinorGrid, onClick = { showMinorGrid = !showMinorGrid }, label = { Text("Minor grid") })
        FilterChip(selected = showLabels, onClick = { showLabels = !showLabels }, label = { Text("Tick labels") })
        FilterChip(selected = piTicks, onClick = { piTicks = !piTicks }, label = { Text("π ticks") })
        FilterChip(selected = degrees, onClick = { degrees = !degrees }, label = { Text("Degrees") })
    }

    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val density = LocalDensity.current
        val widthPx = with(density) { maxWidth.toPx() }
        val built = remember(rows, view, widthPx) {
            val samples = max(3, (widthPx * 1.5f).roundToInt())
            ReferenceGraph.buildGraph(rows, view, samples)
        }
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
            built.rows.filter { it.error.isNotEmpty() }.forEach { row ->
                Text(
                    "${row.label}: ${row.error}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            val drawn = built.rows.count { it.kind == "explicit" && it.points.any { point -> point.y != null } }
            Text(
                if (drawn == 0) "No explicit curve is visible in this window." else
                    "$drawn curve${if (drawn == 1) "" else "s"} in view. " +
                        "Window x ${ReferenceGraph.formatTickValue(view.xMin)} to " +
                        "${ReferenceGraph.formatTickValue(view.xMax)}, y ${ReferenceGraph.formatTickValue(view.yMin)} to " +
                        "${ReferenceGraph.formatTickValue(view.yMax)}.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline,
            )
        }
    }

    Text(
        "Supported: + − × ÷, powers, parentheses, implicit multiplication, comparisons, piecewise braces, " +
            "and the plugin's trig, hyperbolic, root, log, rounding and multi-argument functions. Implicit equations, " +
            "inequalities, polar, complex, parametric and regression rows are reported as deferred to graph batch 4b.",
        style = MaterialTheme.typography.bodySmall,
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
                if (kotlin.math.abs(x) < xAxis.step / 1000) continue
                paint.textAlign = Paint.Align.CENTER
                drawContext.canvas.nativeCanvas.drawText(
                    ReferenceGraph.formatAxisTick(x, "x", if (degrees) "degrees" else "radians", piTicks),
                    px(x), axisX + 3.dp.toPx(), paint,
                )
            }
            for (y in yAxis.ticks) {
                if (kotlin.math.abs(y) < yAxis.step / 1000) continue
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
            if (row.points.isEmpty()) return@forEach
            val color = GRAPH_COLORS[row.index % GRAPH_COLORS.size]
            val path = Path()
            var drawing = false
            var lastX: Float? = null
            var lastY: Float? = null
            for (point in row.points) {
                val y = point.y
                if (y == null) {
                    drawing = false
                    lastX = null
                    lastY = null
                    continue
                }
                val xPx = px(point.x)
                val yPx = py(y)
                if (!drawing || (lastX != null && kotlin.math.abs(xPx - lastX!!) > width * 0.8f) ||
                    (lastY != null && kotlin.math.abs(yPx - lastY!!) > height * 0.8f)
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
    }
}
