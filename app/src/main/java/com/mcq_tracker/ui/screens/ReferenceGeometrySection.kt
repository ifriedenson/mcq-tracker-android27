package com.mcq_tracker.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.mcq_tracker.data.AppContainer
import com.mcq_tracker.domain.ReferenceGeometry
import com.mcq_tracker.domain.ReferenceGeometry.GeometryException
import com.mcq_tracker.ui.components.SectionCard
import com.mcq_tracker.ui.tokens.McqSpacing
import androidx.compose.ui.res.stringResource
import com.mcq_tracker.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max

internal const val GEOMETRY_CANVAS_HEIGHT = 320

@Composable
internal fun GeometrySection() {
    val context = LocalContext.current
    val store = remember { AppContainer.studio(context) }

    fun typeText(type: String): String {
        val res = when (type) {
            "point" -> R.string.reference_geom_type_point
            "segment" -> R.string.reference_geom_type_segment
            "line" -> R.string.reference_geom_type_line
            "ray" -> R.string.reference_geom_type_ray
            "circle" -> R.string.reference_geom_type_circle
            "midpoint" -> R.string.reference_geom_type_midpoint
            "intersection" -> R.string.reference_geom_type_intersection
            "parallel" -> R.string.reference_geom_type_parallel
            "perpendicular" -> R.string.reference_geom_type_perpendicular
            "perpendicularBisector" -> R.string.reference_geom_type_perp_bisector
            "angleBisector" -> R.string.reference_geom_type_angle_bisector
            "circumcircle" -> R.string.reference_geom_type_circumcircle
            "polygon" -> R.string.reference_geom_type_polygon
            else -> 0
        }
        return if (res == 0) type else context.getString(res)
    }

    fun summaryText(current: ReferenceGeometry.Model): String {
        if (current.objects.isEmpty()) return context.getString(R.string.reference_geometry_summary_empty)
        val parts = ReferenceGeometry.summaryCounts(current).map { (type, count) ->
            context.getString(R.string.reference_geometry_type_count, count, typeText(type))
        }
        return context.getString(
            R.string.reference_geometry_summary,
            current.objects.size,
            parts.joinToString(", ")
        )
    }

    fun objectLine(current: ReferenceGeometry.Model, value: ReferenceGeometry.Obj): String {
        val measures = ReferenceGeometry.measureTexts(current, value)
            ?: return context.getString(R.string.reference_geometry_nothing)
        val name = typeText(ReferenceGeometry.objectName(value))
        return if (measures.isEmpty()) {
            context.getString(R.string.reference_geometry_object_plain, name)
        } else {
            context.getString(R.string.reference_geometry_object_line, name, measures.joinToString(", "))
        }
    }

    fun errorText(error: Throwable): String {
        val message = error.message ?: return context.getString(R.string.reference_geometry_err_other)
        val res = when (ReferenceGeometry.codeFor(message)) {
            "finite" -> R.string.reference_geometry_err_finite
            "max_objects" -> R.string.reference_geometry_err_max_objects
            "duplicate_id" -> R.string.reference_geometry_err_duplicate_id
            "existing_point" -> R.string.reference_geometry_err_existing_point
            "two_points" -> R.string.reference_geometry_err_two_points
            "direction" -> R.string.reference_geometry_err_direction
            "circle_radius" -> R.string.reference_geometry_err_circle_radius
            "polygon" -> R.string.reference_geometry_err_polygon
            "intersect" -> R.string.reference_geometry_err_intersect
            "transform" -> R.string.reference_geometry_err_transform
            "collinear" -> R.string.reference_geometry_err_collinear
            "source" -> R.string.reference_geometry_err_source
            "recursive" -> R.string.reference_geometry_err_recursive
            "not_point" -> R.string.reference_geometry_err_not_point
            else -> R.string.reference_geometry_err_other
        }
        return context.getString(res)
    }
    var model by remember { mutableStateOf(ReferenceGeometry.createModel()) }
    var view by remember { mutableStateOf(ReferenceGeometry.View()) }
    var loaded by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    var pointX by remember { mutableStateOf("0") }
    var pointY by remember { mutableStateOf("0") }
    var pointLabel by remember { mutableStateOf("") }
    var type by remember { mutableStateOf("segment") }
    var first by remember { mutableStateOf("") }
    var second by remember { mutableStateOf("") }
    var third by remember { mutableStateOf("") }
    var sourceA by remember { mutableStateOf("") }
    var sourceB by remember { mutableStateOf("") }
    var polygonIds by remember { mutableStateOf("") }
    var transformSource by remember { mutableStateOf("") }
    var transformKind by remember { mutableStateOf("translate") }
    var transformDx by remember { mutableStateOf("0") }
    var transformDy by remember { mutableStateOf("0") }
    var transformDegrees by remember { mutableStateOf("0") }
    var transformFactor by remember { mutableStateOf("2") }

    LaunchedEffect(Unit) {
        val saved = withContext(Dispatchers.IO) { store.loadGeometry() }
        if (saved != null) {
            model = saved.first
            view = saved.second
        }
        loaded = true
        status = summaryText(model)
    }
    LaunchedEffect(model, view, loaded) {
        if (!loaded) return@LaunchedEffect
        delay(200)
        withContext(Dispatchers.IO) { store.saveGeometry(model, view) }
    }

    val points = model.objects.filter { it.type == "point" }
    val sources = model.objects.filter { it.type != "point" }
    LaunchedEffect(points.map { it.id }, sources.map { it.id }) {
        if (first.isBlank()) first = points.firstOrNull()?.id.orEmpty()
        if (second.isBlank()) second = points.getOrNull(1)?.id.orEmpty()
        if (third.isBlank()) third = points.getOrNull(2)?.id ?: second
        if (sourceA.isBlank()) sourceA = sources.firstOrNull()?.id.orEmpty()
        if (sourceB.isBlank()) sourceB = sources.getOrNull(1)?.id.orEmpty()
        if (transformSource.isBlank()) transformSource = model.objects.firstOrNull()?.id.orEmpty()
    }

    fun fail(error: Throwable) {
        status = errorText(error)
    }

    fun addPoint() {
        runCatching {
            val result = ReferenceGeometry.addPoint(model, pointX.toDoubleOrNull() ?: Double.NaN, pointY.toDoubleOrNull() ?: Double.NaN, pointLabel)
            model = result.model
            status = context.getString(R.string.reference_geometry_point_added, result.obj.id)
            first = first.ifBlank { result.obj.id }
            second = second.ifBlank { result.obj.id }
            third = third.ifBlank { second }
            pointLabel = ""
        }.onFailure { fail(it) }
    }

    fun addObject() {
        runCatching {
            val result = when (type) {
                "polygon" -> ReferenceGeometry.addPolygon(model, polygonIds.split(Regex("[,\\s]+")).filter { it.isNotBlank() })
                "midpoint" -> ReferenceGeometry.addMidpoint(model, first, second)
                "intersection" -> ReferenceGeometry.addIntersection(model, sourceA, sourceB)
                "parallel" -> ReferenceGeometry.addParallel(model, first, sourceA)
                "perpendicular" -> ReferenceGeometry.addPerpendicular(model, first, sourceA)
                "perpendicularBisector" -> ReferenceGeometry.addPerpendicularBisector(model, first, second)
                "angleBisector" -> ReferenceGeometry.addAngleBisector(model, first, second, third)
                "circumcircle" -> ReferenceGeometry.addCircumcircle(model, first, second, third)
                "circle" -> ReferenceGeometry.addCircle(model, first, second)
                "line" -> ReferenceGeometry.addLine(model, first, second)
                "ray" -> ReferenceGeometry.addRay(model, first, second)
                else -> ReferenceGeometry.addSegment(model, first, second)
            }
            model = result.model
            status = context.getString(R.string.reference_geometry_object_added, result.obj.type)
            transformSource = transformSource.ifBlank { result.obj.id }
        }.onFailure { fail(it) }
    }

    fun addTransform() {
        runCatching {
            val params = when (transformKind) {
                "translate" -> mapOf("dx" to (transformDx.toDoubleOrNull() ?: Double.NaN), "dy" to (transformDy.toDoubleOrNull() ?: Double.NaN))
                "rotate" -> mapOf("degrees" to (transformDegrees.toDoubleOrNull() ?: Double.NaN))
                "dilate" -> mapOf("factor" to (transformFactor.toDoubleOrNull() ?: Double.NaN))
                else -> emptyMap()
            }
            val result = ReferenceGeometry.addTransform(model, transformSource, transformKind, params)
            model = result.model
            status = context.getString(R.string.reference_geometry_transform_added, result.obj.kind)
        }.onFailure { fail(it) }
    }

    fun remove(id: String) {
        val result = ReferenceGeometry.remove(model, id)
        if (result.ok) {
            model = result.model
            status = context.resources.getQuantityString(
                R.plurals.reference_geometry_removed,
                result.removed,
                result.removed
            )
        } else {
            status = context.getString(R.string.reference_geometry_missing)
        }
    }

    SectionCard(stringResource(R.string.reference_section_geometry)) {
        Text(
            stringResource(R.string.reference_geometry_body),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.outline,
        )
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            NumberEntry("x", pointX, { pointX = it }, Modifier.width(88.dp))
            NumberEntry("y", pointY, { pointY = it }, Modifier.width(88.dp))
            TextField(
                pointLabel,
                { pointLabel = it },
                label = { Text(stringResource(R.string.reference_geometry_label)) },
                singleLine = true,
                modifier = Modifier.width(110.dp)
            )
            Button(onClick = { addPoint() }, modifier = Modifier.padding(top = McqSpacing.s8)) {
                Text(stringResource(R.string.reference_geometry_add_point))
            }
        }
        Text(stringResource(R.string.reference_geometry_object_type), style = MaterialTheme.typography.labelMedium)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            GEOMETRY_TYPES.forEach { (value, label) ->
                FilterChip(
                    selected = type == value,
                    onClick = { type = value },
                    label = { Text(stringResource(label)) }
                )
            }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            TextField(
                first,
                { first = it },
                label = { Text(stringResource(R.string.reference_geometry_first_id)) },
                singleLine = true,
                modifier = Modifier.width(145.dp)
            )
            TextField(
                second,
                { second = it },
                label = { Text(stringResource(R.string.reference_geometry_second_id)) },
                singleLine = true,
                modifier = Modifier.width(145.dp)
            )
            TextField(
                third,
                { third = it },
                label = { Text(stringResource(R.string.reference_geometry_third_id)) },
                singleLine = true,
                modifier = Modifier.width(145.dp)
            )
        }
        if (type in setOf("intersection", "parallel", "perpendicular")) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                TextField(
                    sourceA,
                    { sourceA = it },
                    label = { Text(stringResource(R.string.reference_geometry_source_a)) },
                    singleLine = true,
                    modifier = Modifier.width(145.dp)
                )
                if (type == "intersection") {
                    TextField(
                        sourceB,
                        { sourceB = it },
                        label = { Text(stringResource(R.string.reference_geometry_source_b)) },
                        singleLine = true,
                        modifier = Modifier.width(145.dp)
                    )
                }
            }
        }
        if (type == "polygon") {
            TextField(
                polygonIds,
                { polygonIds = it },
                label = { Text(stringResource(R.string.reference_geometry_polygon_ids)) },
                placeholder = { Text(stringResource(R.string.reference_geometry_polygon_hint)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
        Button(onClick = { addObject() }) {
            Text(stringResource(R.string.reference_geometry_add_object))
        }

        Text(
            stringResource(R.string.reference_geometry_transform_title),
            style = MaterialTheme.typography.labelMedium
        )
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            TextField(
                transformSource,
                { transformSource = it },
                label = { Text(stringResource(R.string.reference_geometry_source_id)) },
                singleLine = true,
                modifier = Modifier.width(145.dp)
            )
            TRANSFORM_TYPES.forEach { (value, label) ->
                FilterChip(
                    selected = transformKind == value,
                    onClick = { transformKind = value },
                    label = { Text(stringResource(label)) }
                )
            }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            if (transformKind == "translate") {
                NumberEntry("dx", transformDx, { transformDx = it }, Modifier.width(88.dp))
                NumberEntry("dy", transformDy, { transformDy = it }, Modifier.width(88.dp))
            }
            if (transformKind == "rotate") {
                NumberEntry(
                    stringResource(R.string.reference_geometry_degrees),
                    transformDegrees,
                    { transformDegrees = it },
                    Modifier.width(110.dp)
                )
            }
            if (transformKind == "dilate") {
                NumberEntry(
                    stringResource(R.string.reference_geometry_factor),
                    transformFactor,
                    { transformFactor = it },
                    Modifier.width(88.dp)
                )
            }
            Button(onClick = { addTransform() }, modifier = Modifier.padding(top = McqSpacing.s8)) {
                Text(stringResource(R.string.reference_geometry_add_transform))
            }
        }

        if (status.isNotEmpty()) {
            Text(status, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        }
        GeometryCanvas(model, view)
        Text(stringResource(R.string.reference_geometry_objects), style = MaterialTheme.typography.labelMedium)
        if (model.objects.isEmpty()) {
            Text(
                stringResource(R.string.reference_geometry_start_with_point),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline
            )
        }
        model.objects.forEach { objectValue ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text(
                    objectLine(model, objectValue),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { remove(objectValue.id) }) {
                    Text(
                        stringResource(
                            R.string.reference_geometry_remove,
                            objectValue.type,
                            objectValue.label.ifEmpty { objectValue.id }
                        )
                    )
                }
            }
        }
        Text(
            summaryText(model),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline,
        )
    }
}

@Composable
private fun NumberEntry(label: String, value: String, onChange: (String) -> Unit, modifier: Modifier) {
    TextField(
        value,
        onChange,
        label = { Text(label) },
        singleLine = true,
        modifier = modifier,
    )
}

@Composable
private fun GeometryCanvas(model: ReferenceGeometry.Model, view: ReferenceGeometry.View) {
    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.22f)
    val axisColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)
    val labelColor = MaterialTheme.colorScheme.onSurface
    BoxWithConstraints(Modifier.fillMaxWidth().height(GEOMETRY_CANVAS_HEIGHT.dp)) {
        Canvas(Modifier.fillMaxWidth().height(GEOMETRY_CANVAS_HEIGHT.dp)) {
            val width = size.width
            val height = size.height
            val px = { x: Double -> ((x - view.xMin) / (view.xMax - view.xMin) * width).toFloat() }
            val py = { y: Double -> (height - ((y - view.yMin) / (view.yMax - view.yMin) * height)).toFloat() }
            val xStart = ceil(view.xMin).toInt()
            val xEnd = kotlin.math.floor(view.xMax).toInt()
            val yStart = ceil(view.yMin).toInt()
            val yEnd = kotlin.math.floor(view.yMax).toInt()
            for (x in xStart..xEnd) drawLine(gridColor, Offset(px(x.toDouble()), 0f), Offset(px(x.toDouble()), height), 1f)
            for (y in yStart..yEnd) drawLine(gridColor, Offset(0f, py(y.toDouble())), Offset(width, py(y.toDouble())), 1f)
            if (view.yMin <= 0 && view.yMax >= 0) drawLine(axisColor, Offset(0f, py(0.0)), Offset(width, py(0.0)), 1.5f)
            if (view.xMin <= 0 && view.xMax >= 0) drawLine(axisColor, Offset(px(0.0), 0f), Offset(px(0.0), height), 1.5f)

            model.objects.forEachIndexed { index, objectValue ->
                val resolved = ReferenceGeometry.resolveObject(model, objectValue) ?: return@forEachIndexed
                val color = Color(android.graphics.Color.parseColor(ReferenceGeometry.COLORS[index % ReferenceGeometry.COLORS.size]))
                fun dot(point: ReferenceGeometry.Point, label: String?) {
                    drawCircle(color, 4.dp.toPx(), Offset(px(point.x), py(point.y)))
                    if (!label.isNullOrEmpty()) {
                        drawContext.canvas.nativeCanvas.drawText(
                            label,
                            px(point.x) + 6.dp.toPx(),
                            py(point.y) - 6.dp.toPx(),
                            android.graphics.Paint().apply {
                                this.color = android.graphics.Color.argb(255, 220, 225, 235)
                                textSize = 12.dp.toPx()
                            },
                        )
                    }
                }
                when (resolved.type) {
                    "point" -> dot(resolved.point!!, objectValue.label.ifEmpty { objectValue.id })
                    "segment" -> {
                        drawLine(color, Offset(px(resolved.a!!.x), py(resolved.a.y)), Offset(px(resolved.b!!.x), py(resolved.b.y)), 2.dp.toPx())
                        dot(resolved.a, null)
                        dot(resolved.b, null)
                    }
                    "line", "ray" -> {
                        val dx = resolved.b!!.x - resolved.a!!.x
                        val dy = resolved.b.y - resolved.a.y
                        val length = max(1e-9, kotlin.math.hypot(dx, dy))
                        val start = if (resolved.type == "ray") resolved.a else ReferenceGeometry.Point(resolved.a.x - dx / length * 1000, resolved.a.y - dy / length * 1000)
                        val end = ReferenceGeometry.Point(resolved.a.x + dx / length * 1000, resolved.a.y + dy / length * 1000)
                        drawLine(color, Offset(px(start.x), py(start.y)), Offset(px(end.x), py(end.y)), 2.dp.toPx())
                        dot(resolved.a, null)
                        dot(resolved.b, null)
                    }
                    "circle" -> {
                        val rx = abs(px(resolved.center!!.x + resolved.radius) - px(resolved.center.x))
                        val ry = abs(py(resolved.center.y) - py(resolved.center.y + resolved.radius))
                        drawOval(color, Offset(px(resolved.center.x) - rx, py(resolved.center.y) - ry), androidx.compose.ui.geometry.Size(rx * 2, ry * 2), style = Stroke(2.dp.toPx()))
                        dot(resolved.center, objectValue.label.ifEmpty { objectValue.id })
                    }
                    "polygon" -> {
                        val path = Path()
                        resolved.points.forEachIndexed { pointIndex, point ->
                            if (pointIndex == 0) path.moveTo(px(point.x), py(point.y)) else path.lineTo(px(point.x), py(point.y))
                        }
                        path.close()
                        drawPath(path, color.copy(alpha = 0.2f))
                        drawPath(path, color, style = Stroke(2.dp.toPx()))
                        resolved.points.forEach { dot(it, null) }
                    }
                }
            }
        }
    }
}

private val GEOMETRY_TYPES = listOf(
    "segment" to R.string.reference_geom_type_segment,
    "line" to R.string.reference_geom_type_line,
    "ray" to R.string.reference_geom_type_ray,
    "circle" to R.string.reference_geom_type_circle,
    "midpoint" to R.string.reference_geom_type_midpoint,
    "intersection" to R.string.reference_geom_type_intersection,
    "parallel" to R.string.reference_geom_type_parallel,
    "perpendicular" to R.string.reference_geom_type_perpendicular,
    "perpendicularBisector" to R.string.reference_geom_type_perp_bisector,
    "angleBisector" to R.string.reference_geom_type_angle_bisector,
    "circumcircle" to R.string.reference_geom_type_circumcircle,
    "polygon" to R.string.reference_geom_type_polygon,
)

private val TRANSFORM_TYPES = listOf(
    "translate" to R.string.reference_geom_transform_translate,
    "rotate" to R.string.reference_geom_transform_rotate,
    "reflectX" to R.string.reference_geom_transform_reflect_x,
    "reflectY" to R.string.reference_geom_transform_reflect_y,
    "dilate" to R.string.reference_geom_transform_dilate,
)
