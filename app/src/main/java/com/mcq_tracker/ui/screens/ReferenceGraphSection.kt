package com.mcq_tracker.ui.screens

import androidx.compose.ui.res.stringResource
import com.mcq_tracker.R

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Paint
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.mcq_tracker.data.AppContainer
import com.mcq_tracker.data.ReferenceGraphSnapshot
import com.mcq_tracker.domain.ReferenceGraph
import com.mcq_tracker.domain.ReferenceGraph.Built
import com.mcq_tracker.domain.ReferenceGraph.GraphView
import com.mcq_tracker.domain.ReferenceGraphComplex
import com.mcq_tracker.domain.ReferenceGraphExport
import com.mcq_tracker.domain.ReferenceGraphFolders
import com.mcq_tracker.domain.ReferenceGraphFolders.Entry
import com.mcq_tracker.domain.ReferenceGraphHistory
import com.mcq_tracker.domain.ReferenceGraphImage
import com.mcq_tracker.domain.ReferenceGraphTable
import com.mcq_tracker.ui.tokens.McqSpacing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.Date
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
    val context = LocalContext.current
    val store = remember { AppContainer.graph(context) }
    val scope = rememberCoroutineScope()
    var entries by remember { mutableStateOf(listOf(Entry("sin(x)"), Entry("x^2"))) }
    var imageState by remember { mutableStateOf(ReferenceGraphImage.State()) }
    var history by remember { mutableStateOf(ReferenceGraphHistory.create()) }
    var loaded by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    var editBaseline by remember { mutableStateOf<List<Entry>?>(null) }
    var background by remember { mutableStateOf<ImageBitmap?>(null) }
    var backgroundError by remember { mutableStateOf("") }
    var playing by remember { mutableStateOf<String?>(null) }
    var exporting by remember { mutableStateOf<String?>(null) }
    var pending by remember { mutableStateOf<PendingGraphExport?>(null) }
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

    LaunchedEffect(Unit) {
        val saved = withContext(Dispatchers.IO) { store.load() }
        if (saved != null) {
            entries = saved.entries.ifEmpty { listOf(Entry("sin(x)"), Entry("x^2")) }
            imageState = saved.image
            history = saved.history
        }
        loaded = true
    }
    LaunchedEffect(entries, imageState, history, loaded) {
        if (!loaded) return@LaunchedEffect
        delay(200)
        withContext(Dispatchers.IO) { store.save(ReferenceGraphSnapshot(entries, imageState, history)) }
    }
    LaunchedEffect(imageState.path) {
        if (imageState.path.isBlank()) {
            background = null
            backgroundError = ""
            return@LaunchedEffect
        }
        val bitmap = withContext(Dispatchers.IO) {
            runCatching { decodeGraphImage(context, Uri.parse(imageState.path)) }.getOrNull()
        }
        background = bitmap?.asImageBitmap()
        backgroundError = if (bitmap == null) {
            context.getString(R.string.reference_graph_load_failed, imageState.path)
        } else {
            ""
        }
    }

    fun beginEdit() {
        if (editBaseline == null) editBaseline = entries
    }

    fun commitEdit() {
        val baseline = editBaseline
        editBaseline = null
        if (baseline != null && baseline != entries) {
            history = ReferenceGraphHistory.record(history, baseline)
        }
    }

    fun recordChange() {
        history = ReferenceGraphHistory.record(history, entries)
    }

    fun undo() {
        commitEdit()
        val result = ReferenceGraphHistory.undo(history, entries)
        history = result.history
        status = result.message
        if (result.ok) result.snapshot?.let { entries = it }
    }

    fun redo() {
        val result = ReferenceGraphHistory.redo(history, entries)
        history = result.history
        status = result.message
        if (result.ok) result.snapshot?.let { entries = it }
    }

    fun finishExport(uri: Uri?) {
        val job = pending
        pending = null
        if (uri == null || job == null) {
            status = context.getString(R.string.reference_graph_export_cancelled)
            return
        }
        val written = runCatching {
            context.contentResolver.openOutputStream(uri)?.use { out -> out.write(job.bytes) }
                ?: error("No output stream")
        }
        status = if (written.isSuccess) {
            context.getString(R.string.reference_graph_saved, job.name, job.bytes.size) +
                if (job.mime == "text/html") context.getString(R.string.reference_graph_saved_print) else ""
        } else {
            context.getString(R.string.reference_graph_write_failed)
        }
    }

    val pngLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { uri ->
        finishExport(uri)
    }
    val csvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        finishExport(uri)
    }
    val htmlLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/html")) { uri ->
        finishExport(uri)
    }
    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        imageState = ReferenceGraphImage.normalize(imageState.copy(path = uri.toString()))
        status = context.getString(R.string.reference_graph_image_inserted, uri.toString())
    }

    val tableState = remember(columns, tableRows) { ReferenceGraphTable.resolveTable(columns, tableRows) }
    val tableExport = remember(columns, tableRows) { ReferenceGraphTable.tableExport(columns, tableRows) }
    val surfaceColor = MaterialTheme.colorScheme.surface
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

    val visibility = ReferenceGraphFolders.rowVisibility(entries)
    entries.forEachIndexed { index, entry ->
        if (entry.isFolder) {
            val group = ReferenceGraphFolders.folderGroups(entries).firstOrNull { it.index == index }
            Row(
                Modifier.fillMaxWidth().padding(bottom = McqSpacing.s8),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(McqSpacing.s4),
            ) {
                TextButton(onClick = { entries = ReferenceGraphFolders.toggleFolder(entries, index) }) {
                    Text(if (entry.collapsed) "▸" else "▾")
                }
                OutlinedTextField(
                    value = entry.folder ?: "",
                    onValueChange = { next -> entries = ReferenceGraphFolders.renameFolder(entries, index, next) },
                    label = { Text(stringResource(R.string.reference_graph_folder_name)) },
                    placeholder = { Text(stringResource(R.string.reference_graph_folder_hint)) },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    "${group?.count ?: 0} expression${if ((group?.count ?: 0) == 1) "" else "s"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline,
                )
                TextButton(onClick = {
                    commitEdit()
                    recordChange()
                    entries = ReferenceGraphFolders.removeFolder(entries, index)
                    status = ReferenceGraphHistory.message("folder", entries)
                }) { Text(stringResource(R.string.reference_graph_remove)) }
            }
            return@forEachIndexed
        }
        if (!visibility[index]) return@forEachIndexed
        Row(
            Modifier.fillMaxWidth().padding(bottom = McqSpacing.s8),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8),
        ) {
            TextButton(onClick = {
                entries = entries.toMutableList().also { it[index] = it[index].copy(hidden = !it[index].hidden) }
            }) { Text(if (entry.hidden) "○" else "●", color = GRAPH_COLORS[index % GRAPH_COLORS.size]) }
            OutlinedTextField(
                value = entry.text,
                onValueChange = { next ->
                    beginEdit()
                    entries = entries.toMutableList().also { it[index] = it[index].copy(text = next) }
                },
                label = { Text(stringResource(R.string.reference_graph_expression, index + 1)) },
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
                modifier = Modifier.weight(1f).onFocusChanged { if (!it.isFocused) commitEdit() },
            )
            TextButton(onClick = {
                commitEdit()
                recordChange()
                val copy = ReferenceGraphHistory.duplicate(entries, index)
                if (copy.ok) entries = copy.entries
                status = copy.message.ifEmpty { ReferenceGraphHistory.message("duplicate", entries, index) }
            }) { Text(stringResource(R.string.reference_graph_copy)) }
            TextButton(
                onClick = {
                    commitEdit()
                    recordChange()
                    entries = entries.filterIndexed { i, _ -> i != index }.ifEmpty { listOf(Entry()) }
                    status = ReferenceGraphHistory.message("remove", entries, index)
                },
                enabled = entries.size > 1,
            ) { Text(stringResource(R.string.reference_graph_remove)) }
        }
    }
    Row(
        Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton(onClick = {
            commitEdit()
            recordChange()
            entries = entries + Entry()
            status = ReferenceGraphHistory.message("add", entries)
        }) { Text(stringResource(R.string.reference_graph_add_expression)) }
        TextButton(onClick = {
            commitEdit()
            recordChange()
            entries = ReferenceGraphFolders.addFolder(entries)
            status = ReferenceGraphHistory.message("folder", entries)
        }) { Text(stringResource(R.string.reference_graph_add_folder)) }
        TextButton(onClick = { undo() }, enabled = ReferenceGraphHistory.canUndo(history)) { Text(stringResource(R.string.reference_graph_undo)) }
        TextButton(onClick = { redo() }, enabled = ReferenceGraphHistory.canRedo(history)) { Text(stringResource(R.string.reference_graph_redo)) }
    }
    if (status.isNotEmpty()) {
        Text(status, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
    }
    if (ReferenceGraphFolders.folderSummary(entries).isNotEmpty()) {
        Text(
            ReferenceGraphFolders.folderSummary(entries),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline,
        )
    }

    Row(
        Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8),
    ) {
        FilterChip(selected = !complexMode, onClick = { complexMode = false }, label = { Text(stringResource(R.string.reference_graph_mode_graph)) })
        FilterChip(selected = complexMode, onClick = { complexMode = true }, label = { Text(stringResource(R.string.reference_graph_mode_complex)) })
        FilterChip(selected = showMinorGrid, onClick = { showMinorGrid = !showMinorGrid }, label = { Text(stringResource(R.string.reference_graph_minor_grid)) })
        FilterChip(selected = showLabels, onClick = { showLabels = !showLabels }, label = { Text(stringResource(R.string.reference_graph_tick_labels)) })
        FilterChip(selected = piTicks, onClick = { piTicks = !piTicks }, label = { Text(stringResource(R.string.reference_graph_pi_ticks)) })
        FilterChip(selected = degrees, onClick = { degrees = !degrees }, label = { Text(stringResource(R.string.reference_graph_degrees)) })
    }

    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val density = LocalDensity.current
        val widthPx = with(density) { maxWidth.toPx() }
        val logicalWidth = maxWidth.value
        val sampleCount = max(3, (logicalWidth * 1.5f).roundToInt())
        val drawableRows = ReferenceGraphFolders.drawableRows(entries)
        val built = remember(drawableRows, view, sampleCount, pair.points, parameters, logicalWidth) {
            try {
                ReferenceGraph.buildGraph(
                    rows = drawableRows,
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

        LaunchedEffect(playing, sliderBounds) {
            val name = playing ?: return@LaunchedEffect
            val bounds = sliderBounds[name] ?: SliderBounds()
            val low = min(bounds.min, bounds.max)
            val high = max(bounds.min, bounds.max)
            val step = if (bounds.step > 0) bounds.step else 0.1
            val seed = built.rows.firstOrNull { it.kind == "parameter" && it.name == name }?.value ?: low
            while (isActive) {
                delay(60)
                var next = (parameters[name] ?: seed) + step
                if (!next.isFinite() || next > high + 1e-9) next = low
                parameters = parameters + (name to kotlin.math.round(next * 1e6) / 1e6)
            }
        }

        if (complexMode) {
            ComplexSection(
                expression = ReferenceGraphFolders.visibleExpressions(entries).firstOrNull() ?: "",
                view = view,
                widthDp = logicalWidth,
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                GraphCanvas(
                    built = built,
                    view = view,
                    showMinorGrid = showMinorGrid,
                    showLabels = showLabels,
                    piTicks = piTicks,
                    degrees = degrees,
                    background = background,
                    imageState = imageState,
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
                    Button(onClick = { view = ReferenceGraph.fitView(built) }) { Text(stringResource(R.string.reference_graph_fit)) }
                    Button(onClick = { view = ReferenceGraph.DEFAULT_VIEW }) { Text(stringResource(R.string.reference_graph_reset)) }
                }

                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8),
                ) {
                    Button(onClick = {
                        if (!ReferenceGraphExport.hasDrawableContent(built)) {
                            status = context.getString(R.string.reference_graph_export_need_curve)
                            return@Button
                        }
                        val plan = ReferenceGraphExport.plan(
                            logicalWidth.toDouble(),
                            GRAPH_HEIGHT_DP.toDouble(),
                            density.density.toDouble(),
                        )
                        if (!plan.ok) {
                            status = plan.message
                            return@Button
                        }
                        val scene = GraphScene(
                            built, view, showMinorGrid, showLabels, piTicks, degrees,
                            background, imageState, surfaceColor, false,
                        )
                        exporting = context.getString(
                            R.string.reference_graph_rendering_png,
                            plan.width,
                            plan.height
                        )
                        scope.launch {
                            val bytes = withContext(Dispatchers.Default) {
                                runCatching { renderGraphPng(scene, plan) }.getOrNull()
                            }
                            exporting = null
                            if (bytes == null) {
                                status = context.getString(R.string.reference_graph_encode_failed)
                                return@launch
                            }
                            val name = ReferenceGraphExport.fileName("graph", Date(), "png")
                            pending = PendingGraphExport(name, bytes, "image/png")
                            pngLauncher.launch(name)
                        }
                    }) { Text(stringResource(R.string.reference_graph_export_png)) }
                    OutlinedButton(onClick = {
                        val csv = ReferenceGraphExport.tableCsv(tableExport.rows, tableExport.headers)
                        if (csv.isEmpty()) {
                            status = context.getString(R.string.reference_graph_csv_empty)
                            return@OutlinedButton
                        }
                        val name = ReferenceGraphExport.fileName("graph-data", Date(), "csv")
                        pending = PendingGraphExport(name, "$csv\n".toByteArray(Charsets.UTF_8), "text/csv")
                        csvLauncher.launch(name)
                    }) { Text(stringResource(R.string.reference_graph_export_csv)) }
                    OutlinedButton(onClick = {
                        if (!ReferenceGraphExport.hasDrawableContent(built)) {
                            status = context.getString(R.string.reference_graph_print_empty)
                            return@OutlinedButton
                        }
                        val plan = ReferenceGraphExport.plan(
                            logicalWidth.toDouble(),
                            GRAPH_HEIGHT_DP.toDouble(),
                            density.density.toDouble(),
                        )
                        if (!plan.ok) {
                            status = plan.message
                            return@OutlinedButton
                        }
                        val scene = GraphScene(
                            built, view, showMinorGrid, showLabels, piTicks, degrees,
                            background, imageState, surfaceColor, false,
                        )
                        exporting = context.getString(R.string.reference_graph_preparing_print)
                        scope.launch {
                            val bytes = withContext(Dispatchers.Default) {
                                runCatching { renderGraphPng(scene, plan) }.getOrNull()
                            }
                            if (bytes == null) {
                                exporting = null
                                status = context.getString(R.string.reference_graph_encode_failed)
                                return@launch
                            }
                            val dataUrl = "data:image/png;base64," +
                                Base64.encodeToString(bytes, Base64.NO_WRAP)
                            val printed = ReferenceGraphExport.printDocument(
                                title = context.getString(R.string.reference_graph_print_title),
                                imageDataUrl = dataUrl,
                                expressions = entries.map { if (it.isFolder) "" else it.text },
                                view = view,
                                table = tableExport,
                                regression = chosenPair,
                            )
                            exporting = null
                            if (!printed.ok) {
                                status = printed.message
                                return@launch
                            }
                            val name = ReferenceGraphExport.fileName("graph-print", Date(), "html")
                            pending = PendingGraphExport(
                                name,
                                printed.html.toByteArray(Charsets.UTF_8),
                                "text/html",
                            )
                            htmlLauncher.launch(name)
                        }
                    }) { Text(stringResource(R.string.reference_graph_print_sheet)) }
                }
                exporting?.let { Text(it, style = MaterialTheme.typography.labelSmall) }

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
                                Text(
                                    stringResource(R.string.reference_graph_slider_hint),
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                            TextButton(onClick = { playing = if (playing == name) null else name }) {
                                Text(
                                    if (playing == name) stringResource(R.string.reference_graph_pause)
                                    else stringResource(R.string.reference_graph_play)
                                )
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
                    parts += if (row.r2 == null) {
                        stringResource(R.string.reference_graph_r2_none)
                    } else {
                        stringResource(R.string.reference_graph_r2, ReferenceGraph.formatGraphFit(row.r2))
                    }
                    Text(parts.joinToString(" · "), style = MaterialTheme.typography.labelSmall)
                }
                val drawn = built.rows.count { row ->
                    (row.points.any { point -> point.y != null } || row.segments.isNotEmpty() ||
                        row.markers.isNotEmpty() || row.region != null || row.polygon.isNotEmpty())
                }
                Text(
                    if (drawn == 0) stringResource(R.string.reference_graph_no_curve)
                    else stringResource(
                        R.string.reference_graph_rows_in_view,
                        drawn,
                        ReferenceGraph.formatTickValue(view.xMin),
                        ReferenceGraph.formatTickValue(view.xMax),
                        ReferenceGraph.formatTickValue(view.yMin),
                        ReferenceGraph.formatTickValue(view.yMax)
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline,
                )
            }
        }
    }

    if (!complexMode) {
        Text(
            stringResource(R.string.reference_graph_background),
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.padding(top = McqSpacing.s12),
        )
        Text(
            stringResource(R.string.reference_graph_background_body),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.outline,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            Button(onClick = { imagePicker.launch(arrayOf("image/*")) }) { Text(stringResource(R.string.reference_graph_choose_image)) }
            OutlinedButton(onClick = {
                imageState = ReferenceGraphImage.State()
                status = context.getString(R.string.reference_graph_image_removed)
            }) { Text(stringResource(R.string.reference_graph_remove_image)) }
        }
        if (imageState.path.isNotBlank()) {
            Text(
                stringResource(R.string.reference_graph_image_line, imageState.path),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline,
            )
        }
        if (backgroundError.isNotEmpty()) {
            Text(backgroundError, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
        GraphImagePointRow(stringResource(R.string.reference_graph_image_point, 1), imageState.pointA) { point ->
            imageState = ReferenceGraphImage.normalize(imageState.copy(pointA = point))
            val placed = ReferenceGraphImage.placement(imageState)
            status = if (placed.ok) ReferenceGraphImage.summary(imageState) else placed.message
        }
        GraphImagePointRow(stringResource(R.string.reference_graph_image_point, 2), imageState.pointB) { point ->
            imageState = ReferenceGraphImage.normalize(imageState.copy(pointB = point))
            val placed = ReferenceGraphImage.placement(imageState)
            status = if (placed.ok) ReferenceGraphImage.summary(imageState) else placed.message
        }
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8),
        ) {
            Text(stringResource(R.string.reference_graph_opacity), style = MaterialTheme.typography.labelSmall)
            Slider(
                value = imageState.opacity.toFloat(),
                onValueChange = { next ->
                    imageState = ReferenceGraphImage.normalize(imageState.copy(opacity = next.toDouble()))
                },
                valueRange = 0f..1f,
                steps = 19,
                modifier = Modifier.weight(1f),
            )
            Text(
                ReferenceGraphImage.formatNumber(imageState.opacity),
                style = MaterialTheme.typography.labelSmall,
            )
        }
        if (status.isNotEmpty()) {
            Text(status, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
        }

        Text(
            stringResource(R.string.reference_graph_table_title),
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.padding(top = McqSpacing.s12),
        )
        Text(
            "A column with an expression is computed from the other columns by name. " +
                stringResource(R.string.reference_graph_table_body),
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
                        label = { Text(stringResource(R.string.reference_graph_column, index + 1)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = column.expression,
                        onValueChange = { next ->
                            columns = columns.toMutableList().also { it[index] = it[index].copy(expression = next) }
                        },
                        label = { Text(stringResource(R.string.reference_graph_expression_optional)) },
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
                    ) { Text(stringResource(R.string.reference_graph_remove_column)) }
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
            }, enabled = columns.size < ReferenceGraphTable.MAX_COLUMNS) { Text(stringResource(R.string.reference_graph_add_column)) }
            TextButton(onClick = {
                if (tableRows.size >= ReferenceGraphTable.MAX_ROWS) return@TextButton
                tableRows = ReferenceGraphTable.normalizeRows(
                    tableRows + ReferenceGraphTable.Row(emptyMap()),
                    columns,
                )
            }, enabled = tableRows.size < ReferenceGraphTable.MAX_ROWS) { Text(stringResource(R.string.reference_graph_add_point)) }
        }

        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.reference_graph_regression_x), style = MaterialTheme.typography.labelSmall)
            normalizedColumns.forEach { column ->
                FilterChip(
                    selected = chosenPair.x == column.name,
                    onClick = { regressionX = column.name },
                    label = { Text(column.name) },
                )
            }
            Text(stringResource(R.string.reference_graph_regression_y), style = MaterialTheme.typography.labelSmall)
            normalizedColumns.forEach { column ->
                FilterChip(
                    selected = chosenPair.y == column.name,
                    onClick = { regressionY = column.name },
                    label = { Text(column.name) },
                )
            }
        }

        if (tableState.rows.isEmpty()) {
            Text(
                stringResource(R.string.reference_graph_no_points),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline
            )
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
                }) { Text(stringResource(R.string.reference_graph_remove_point)) }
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
        stringResource(R.string.reference_graph_supported),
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
        Text(
            error.message ?: stringResource(R.string.reference_graph_complex_invalid),
            color = MaterialTheme.colorScheme.error
        )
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
        stringResource(
            R.string.reference_graph_domain_coloring,
            image.expression,
            image.width,
            image.height,
            image.finite
        ),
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
    background: ImageBitmap?,
    imageState: ReferenceGraphImage.State,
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
        drawGraphScene(
            GraphScene(
                built, view, showMinorGrid, showLabels, piTicks, degrees,
                background, imageState, surfaceColor, true,
            )
        )
    }
}

private data class GraphScene(
    val built: Built,
    val view: GraphView,
    val showMinorGrid: Boolean,
    val showLabels: Boolean,
    val piTicks: Boolean,
    val degrees: Boolean,
    val background: ImageBitmap?,
    val image: ReferenceGraphImage.State,
    val surfaceColor: Color,
    val fillBackground: Boolean,
)

private fun DrawScope.drawGraphScene(scene: GraphScene) {
    val built = scene.built
    val view = scene.view
    val showMinorGrid = scene.showMinorGrid
    val showLabels = scene.showLabels
    val piTicks = scene.piTicks
    val degrees = scene.degrees
    val surfaceColor = scene.surfaceColor
    if (scene.fillBackground) drawRect(surfaceColor)
    val background = scene.background
    if (background != null && scene.image.path.isNotBlank()) {
        val rect = ReferenceGraphImage.rectPixels(
            scene.image,
            view,
            size.width.toDouble(),
            size.height.toDouble(),
        )
        if (rect.ok && rect.width > 0 && rect.height > 0) {
            drawImage(
                background,
                dstOffset = IntOffset(rect.left.roundToInt(), rect.top.roundToInt()),
                dstSize = IntSize(rect.width.roundToInt(), rect.height.roundToInt()),
                alpha = scene.image.opacity.toFloat(),
            )
        }
    }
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

private data class PendingGraphExport(
    val name: String,
    val bytes: ByteArray,
    val mime: String,
)

@Composable
private fun GraphImagePointRow(
    label: String,
    point: ReferenceGraphImage.Point,
    onChange: (ReferenceGraphImage.Point) -> Unit,
) {
    Row(
        Modifier.horizontalScroll(rememberScrollState()).padding(vertical = McqSpacing.s4),
        horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall)
        SliderBoundField("across", point.imageX) { onChange(point.copy(imageX = it)) }
        SliderBoundField("down", point.imageY) { onChange(point.copy(imageY = it)) }
        SliderBoundField("graph x", point.graphX) { onChange(point.copy(graphX = it)) }
        SliderBoundField("graph y", point.graphY) { onChange(point.copy(graphY = it)) }
    }
}

private fun renderGraphPng(scene: GraphScene, plan: ReferenceGraphExport.Plan): ByteArray {
    val bitmap = Bitmap.createBitmap(plan.width, plan.height, Bitmap.Config.ARGB_8888)
    val canvas = androidx.compose.ui.graphics.Canvas(bitmap.asImageBitmap())
    CanvasDrawScope().draw(
        Density(plan.scale.toFloat(), 1f),
        LayoutDirection.Ltr,
        canvas,
        Size(plan.width.toFloat(), plan.height.toFloat()),
    ) {
        drawGraphScene(scene)
    }
    val out = ByteArrayOutputStream()
    check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) { "The image could not be encoded on this device." }
    bitmap.recycle()
    return out.toByteArray()
}

/** Decode a picked image at a bounded size so a huge photo cannot exhaust the graph screen. */
private fun decodeGraphImage(context: Context, uri: Uri): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (bounds.outWidth / sample > 4096 || bounds.outHeight / sample > 4096) sample *= 2
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    return context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
}
