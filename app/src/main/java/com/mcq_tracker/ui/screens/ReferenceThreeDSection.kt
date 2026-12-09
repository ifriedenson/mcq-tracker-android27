package com.mcq_tracker.ui.screens

import androidx.compose.ui.res.stringResource
import com.mcq_tracker.R

import android.graphics.Bitmap
import android.graphics.Paint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.mcq_tracker.data.AppContainer
import com.mcq_tracker.data.ReferenceThreeDCurve
import com.mcq_tracker.data.ReferenceThreeDSnapshot
import com.mcq_tracker.domain.ReferenceGraph
import com.mcq_tracker.domain.ReferenceGraph3D
import com.mcq_tracker.domain.ReferenceGraph3DAudio
import com.mcq_tracker.domain.ReferenceGraph3DExport
import com.mcq_tracker.domain.ReferenceGraphExport
import com.mcq_tracker.ui.components.SectionCard
import com.mcq_tracker.ui.tokens.McqSpacing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.max

internal const val THREE_D_RENDER_WIDTH = 320
internal const val THREE_D_RENDER_HEIGHT = 200

private data class ThreeDBuilt(
    val bitmap: Bitmap,
    val png: ByteArray,
    val summary: String,
    val curves: Int,
    val points: Int,
    val detail: String,
)

@Composable
internal fun ThreeDSection() {
    val context = LocalContext.current
    val store = remember { AppContainer.studio(context) }
    val scope = rememberCoroutineScope()
    var mode by remember { mutableStateOf("explicit") }
    var surface by remember { mutableStateOf("z = x^2 + y^2") }
    var surfaceInput by remember { mutableStateOf("z = x^2 + y^2") }
    var bounds by remember { mutableStateOf(ReferenceGraph3D.DEFAULT_BOUNDS) }
    var camera by remember { mutableStateOf(ReferenceGraph3D.DEFAULT_CAMERA) }
    var pointsText by remember { mutableStateOf("") }
    var pointsInput by remember { mutableStateOf("") }
    var lod by remember { mutableStateOf("balanced") }
    var curves by remember { mutableStateOf(emptyList<ReferenceThreeDCurve>()) }
    var curveText by remember { mutableStateOf("(cos(t), sin(t), t / 3)") }
    var curveColor by remember { mutableStateOf("#ffd166") }
    var curveTMin by remember { mutableStateOf("0") }
    var curveTMax by remember { mutableStateOf("6.283") }
    var built by remember { mutableStateOf<ThreeDBuilt?>(null) }
    var rendering by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    var renderVersion by remember { mutableIntStateOf(0) }
    var loaded by remember { mutableStateOf(false) }
    var pendingExport by remember { mutableStateOf<Triple<String, String, ByteArray>?>(null) }
    var audio by remember { mutableStateOf<AudioTrack?>(null) }

    LaunchedEffect(Unit) {
        val saved = withContext(Dispatchers.IO) { store.loadThreeD() }
        if (saved != null) {
            mode = saved.mode
            surface = saved.surface
            surfaceInput = saved.surface
            bounds = saved.bounds
            camera = saved.camera
            pointsText = saved.pointsText
            pointsInput = saved.pointsText
            lod = saved.lod
            curves = saved.curves
            curveText = saved.curveText
            curveColor = saved.curveColor
            curveTMin = saved.curveTMin
            curveTMax = saved.curveTMax
        }
        loaded = true
        renderVersion++
    }
    LaunchedEffect(mode, surface, bounds, camera, pointsText, lod, curves, curveText, curveColor, curveTMin, curveTMax, loaded) {
        if (!loaded) return@LaunchedEffect
        delay(200)
        withContext(Dispatchers.IO) {
            store.saveThreeD(
                ReferenceThreeDSnapshot(
                    mode, surface, bounds, camera, pointsText, lod, curves,
                    curveText, curveColor, curveTMin, curveTMax,
                )
            )
        }
    }
    LaunchedEffect(renderVersion) {
        if (!loaded) return@LaunchedEffect
        rendering = true
        status = context.getString(R.string.reference_3d_rendering)
        val result = withContext(Dispatchers.Default) {
            runCatching { buildThreeD(mode, surface, bounds, camera, pointsText, curves, lod) }
        }
        result.onSuccess {
            built = it
            status = it.summary
            rendering = false
        }.onFailure {
            built = null
            status = it.message ?: context.getString(R.string.reference_3d_draw_failed)
            rendering = false
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            audio?.stop()
            audio?.release()
            audio = null
        }
    }
    fun finishExport(uri: android.net.Uri?) {
        val job = pendingExport
        pendingExport = null
        if (uri == null || job == null) {
            status = context.getString(R.string.reference_3d_export_cancelled)
            return
        }
        val written = runCatching {
            context.contentResolver.openOutputStream(uri)?.use { it.write(job.third) } ?: error("No output stream")
        }
        status = if (written.isSuccess) {
            context.getString(R.string.reference_3d_saved, job.first, job.third.size) +
                if (job.second == "text/html") context.getString(R.string.reference_3d_open_print) else ""
        } else {
            context.getString(R.string.reference_3d_write_failed)
        }
    }
    val pngLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { finishExport(it) }
    val htmlLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/html")) { finishExport(it) }

    fun render() {
        renderVersion++
    }

    fun switchMode(next: String) {
        if (mode == next) return
        val candidate = if (next == "implicit") "x^2 + y^2 + z^2 = 9" else "z = x^2 + y^2"
        val chosen = runCatching { ReferenceGraph3D.compileSurface(surface, next); surface }.getOrDefault(candidate)
        mode = next
        surface = chosen
        surfaceInput = chosen
        status = ""
        render()
    }

    fun applySurface() {
        runCatching { ReferenceGraph3D.compileSurface(surfaceInput, mode) }
            .onSuccess {
                surface = surfaceInput.trim()
                status = ""
                render()
            }
            .onFailure { status = it.message ?: context.getString(R.string.reference_3d_draw_failed) }
    }

    fun updateBound(key: String, value: Double) {
        if (!value.isFinite()) {
            status = context.getString(R.string.reference_3d_box_error)
            return
        }
        val next = when (key) {
            "xMin" -> bounds.copy(xMin = value)
            "xMax" -> bounds.copy(xMax = value)
            "yMin" -> bounds.copy(yMin = value)
            "yMax" -> bounds.copy(yMax = value)
            "zMin" -> bounds.copy(zMin = value)
            else -> bounds.copy(zMax = value)
        }
        if (!(next.xMax > next.xMin) || !(next.yMax > next.yMin) || !(next.zMax > next.zMin)) {
            status = context.getString(R.string.reference_3d_box_error)
            return
        }
        bounds = ReferenceGraph3D.normalizeBounds(next)
        status = ""
        render()
    }

    fun updateCamera(key: String, value: Double) {
        if (!value.isFinite()) {
            status = context.getString(R.string.reference_3d_camera_error)
            return
        }
        camera = ReferenceGraph3D.normalizeCamera(
            when (key) {
                "yaw" -> camera.copy(yaw = value)
                "pitch" -> camera.copy(pitch = value)
                else -> camera.copy(distance = value)
            }
        )
        status = ""
        render()
    }

    fun orbit(deltaYaw: Double, deltaPitch: Double, factor: Double) {
        camera = ReferenceGraph3D.normalizeCamera(
            camera.copy(yaw = camera.yaw + deltaYaw, pitch = camera.pitch + deltaPitch, distance = camera.distance * factor)
        )
        status = ""
        render()
    }

    fun applyPoints() {
        runCatching { ReferenceGraph3D.parsePoints(pointsInput) }
            .onSuccess {
                pointsText = pointsInput
                status = ""
                render()
            }
            .onFailure { status = it.message ?: context.getString(R.string.reference_3d_points_error) }
    }

    fun addCurve() {
        val start = curveTMin.toDoubleOrNull() ?: Double.NaN
        val end = curveTMax.toDoubleOrNull() ?: Double.NaN
        runCatching {
            if (!start.isFinite() || !end.isFinite() || !(end > start)) {
                throw ReferenceGraph.GraphException("A 3D curve needs a finite start below its end.")
            }
            val curve = ReferenceGraph3D.compileCurve(curveText)
            ReferenceGraph3D.sampleCurve(curve, start, end, 8)
            if (curves.size >= ReferenceGraph3D.MAX_CURVES) {
                throw ReferenceGraph.GraphException("A 3D scene can have at most ${ReferenceGraph3D.MAX_CURVES} curves.")
            }
            curves = curves + ReferenceThreeDCurve(curveText.trim(), start, end, ReferenceGraph3D.normalizeCurveColor(curveColor, "#ffd166"))
            status = ""
            render()
        }.onFailure { status = it.message ?: context.getString(R.string.reference_3d_curve_error) }
    }

    fun savePng() {
        val image = built ?: run {
            status = context.getString(R.string.reference_3d_save_first)
            return
        }
        val name = ReferenceGraphExport.fileName("3d", java.util.Date(), "png")
        pendingExport = Triple(name, "image/png", image.png)
        pngLauncher.launch(name)
    }

    fun printView() {
        val image = built ?: run {
            status = context.getString(R.string.reference_3d_print_first)
            return
        }
        val dataUrl = "data:image/png;base64," + Base64.encodeToString(image.png, Base64.NO_WRAP)
        val doc = ReferenceGraph3DExport.printDocument(
            dataUrl,
            listOf(surface) + curves.map { it.text },
            image.summary,
            "MCQ Tracker 3D view",
        )
        if (!doc.ok) {
            status = doc.message
            return
        }
        val bytes = doc.html.toByteArray(Charsets.UTF_8)
        val name = ReferenceGraphExport.fileName("3d-print", java.util.Date(), "html")
        pendingExport = Triple(name, "text/html", bytes)
        htmlLauncher.launch(name)
    }

    fun playAudio() {
        runCatching {
            val sampled = curves.mapNotNull { entry ->
                runCatching {
                    ReferenceGraph3D.sampleCurve(ReferenceGraph3D.compileCurve(entry.text), entry.tMin, entry.tMax, 72).points.filterNotNull()
                }.getOrNull()
            }
            val points = runCatching { ReferenceGraph3D.parsePoints(pointsText) }.getOrDefault(emptyList())
            val trace = ReferenceGraph3DAudio.buildTrace(sampled, points)
            if (!trace.ok) throw ReferenceGraph.GraphException(trace.message)
            val pcm = ReferenceGraph3DAudio.renderStereoPcm(trace)
            audio?.stop()
            audio?.release()
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(44100)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                        .build()
                )
                .setBufferSizeInBytes(pcm.size * 2)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
            track.write(pcm, 0, pcm.size)
            track.play()
            audio = track
            status = trace.summary
        }.onFailure { status = it.message ?: context.getString(R.string.reference_3d_audio_error) }
    }

    fun stopAudio() {
        audio?.stop()
        audio?.release()
        audio = null
        status = context.getString(R.string.reference_3d_audio_stopped)
    }

    SectionCard("3D graph") {
        Text(
            "A local software-rendered 3D surface. Choose an explicit surface z = f(x, y) or an implicit surface F(x, y, z) = 0, " +
                "set the box and camera, and optionally add points as x, y, z. Both modes use the same bounded ray-marcher; " +
                "there is no WebGL, mesh library, network request or eval.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.outline,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            FilterChip(selected = mode == "explicit", onClick = { switchMode("explicit") }, label = { Text(stringResource(R.string.reference_3d_explicit)) })
            FilterChip(selected = mode == "implicit", onClick = { switchMode("implicit") }, label = { Text(stringResource(R.string.reference_3d_implicit)) })
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            TextField(
                surfaceInput,
                { surfaceInput = it },
                label = { Text(if (mode == "implicit") "F(x, y, z) = 0" else "z = f(x, y)") },
                singleLine = true,
                modifier = Modifier.width(290.dp),
            )
            Button(onClick = { applySurface() }, modifier = Modifier.padding(top = McqSpacing.s8)) { Text(stringResource(R.string.reference_3d_render_surface)) }
        }
        Text(stringResource(R.string.reference_3d_detail), style = MaterialTheme.typography.labelMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            ReferenceGraph3D.LOD_LEVELS.forEach { entry ->
                FilterChip(selected = lod == entry.name, onClick = { lod = entry.name; render() }, label = { Text(entry.label) })
            }
        }

        Text(stringResource(R.string.reference_3d_bbox), style = MaterialTheme.typography.labelMedium)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            ThreeDNumber("min x", bounds.xMin) { updateBound("xMin", it) }
            ThreeDNumber("max x", bounds.xMax) { updateBound("xMax", it) }
            ThreeDNumber("min y", bounds.yMin) { updateBound("yMin", it) }
            ThreeDNumber("max y", bounds.yMax) { updateBound("yMax", it) }
            ThreeDNumber("min z", bounds.zMin) { updateBound("zMin", it) }
            ThreeDNumber("max z", bounds.zMax) { updateBound("zMax", it) }
        }

        Text(stringResource(R.string.reference_3d_points), style = MaterialTheme.typography.labelMedium)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            TextField(pointsInput, { pointsInput = it }, label = { Text("x, y, z; x, y, z") }, singleLine = true, modifier = Modifier.width(290.dp))
            Button(onClick = { applyPoints() }, modifier = Modifier.padding(top = McqSpacing.s8)) { Text(stringResource(R.string.reference_3d_apply_points)) }
        }
        Text(
            stringResource(R.string.reference_3d_points_note),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline
        )

        Text(stringResource(R.string.reference_3d_camera), style = MaterialTheme.typography.labelMedium)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            ThreeDNumber("yaw", camera.yaw) { updateCamera("yaw", it) }
            ThreeDNumber("pitch", camera.pitch) { updateCamera("pitch", it) }
            ThreeDNumber("distance", camera.distance) { updateCamera("distance", it) }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            TextButton(onClick = { orbit(-0.25, 0.0, 1.0) }) { Text(stringResource(R.string.reference_3d_orbit_left)) }
            TextButton(onClick = { orbit(0.25, 0.0, 1.0) }) { Text(stringResource(R.string.reference_3d_orbit_right)) }
            TextButton(onClick = { orbit(0.0, 0.15, 1.0) }) { Text(stringResource(R.string.reference_3d_tilt_up)) }
            TextButton(onClick = { orbit(0.0, -0.15, 1.0) }) { Text(stringResource(R.string.reference_3d_tilt_down)) }
            TextButton(onClick = { orbit(0.0, 0.0, 0.85) }) { Text(stringResource(R.string.reference_3d_zoom_in)) }
            TextButton(onClick = { orbit(0.0, 0.0, 1.18) }) { Text(stringResource(R.string.reference_3d_zoom_out)) }
            TextButton(onClick = {
                bounds = ReferenceGraph3D.DEFAULT_BOUNDS
                camera = ReferenceGraph3D.DEFAULT_CAMERA
                render()
            }) { Text(stringResource(R.string.reference_3d_reset_view)) }
        }

        Text(stringResource(R.string.reference_3d_curves), style = MaterialTheme.typography.labelMedium)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            TextField(curveText, { curveText = it }, label = { Text("(x(t), y(t), z(t))") }, singleLine = true, modifier = Modifier.width(290.dp))
            ThreeDText(stringResource(R.string.reference_3d_t_from), curveTMin) { curveTMin = it }
            ThreeDText(stringResource(R.string.reference_3d_t_to), curveTMax) { curveTMax = it }
            TextField(curveColor, { curveColor = it }, label = { Text(stringResource(R.string.reference_3d_colour)) }, singleLine = true, modifier = Modifier.width(110.dp))
            Button(onClick = { addCurve() }, modifier = Modifier.padding(top = McqSpacing.s8)) { Text(stringResource(R.string.reference_3d_add_curve)) }
        }
        curves.forEachIndexed { index, entry ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text(
                    stringResource(
                        R.string.reference_3d_curve_line,
                        entry.text,
                        entry.tMin,
                        entry.tMax,
                        entry.color
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = {
                    curves = curves.filterIndexed { at, _ -> at != index }
                    render()
                }) { Text(stringResource(R.string.reference_3d_remove_curve, index + 1)) }
            }
        }

        if (status.isNotEmpty()) {
            Text(status, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        }
        if (rendering) {
            Text(
                stringResource(R.string.reference_3d_budget, ReferenceGraph3D.MAX_PIXELS),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
        }
        built?.let { image ->
            Image(
                image.bitmap.asImageBitmap(),
                contentDescription = "3D surface rendering. Change the expression, box or camera to redraw it.",
                modifier = Modifier.fillMaxWidth(),
                contentScale = ContentScale.Fit,
            )
            val safeCurves = curves.mapNotNull { entry -> runCatching { ReferenceGraph3D.compileCurve(entry.text) }.getOrNull() }
            Text(
                "${image.summary} ${ReferenceGraph3D.curveSummary(safeCurves, lod)} ${image.points} points. ${image.detail} detail.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline,
            )
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            TextButton(onClick = { savePng() }) { Text(stringResource(R.string.reference_3d_save_png)) }
            TextButton(onClick = { printView() }) { Text(stringResource(R.string.reference_3d_print_view)) }
            TextButton(onClick = { playAudio() }) { Text(stringResource(R.string.reference_3d_play_audio)) }
            TextButton(onClick = { stopAudio() }) { Text(stringResource(R.string.reference_3d_stop_audio)) }
        }
    }
}

@Composable
private fun ThreeDNumber(label: String, initial: Double, onValue: (Double) -> Unit) {
    var text by remember(initial) { mutableStateOf(com.mcq_tracker.domain.ReferenceGraph.jsNumberToString(initial)) }
    var focused by remember { mutableStateOf(false) }
    fun commit() {
        text.toDoubleOrNull()?.let(onValue)
    }
    TextField(
        text,
        { text = it },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { commit() }),
        modifier = Modifier.width(105.dp).onFocusChanged { state ->
            if (focused && !state.isFocused) commit()
            focused = state.isFocused
        },
    )
}

@Composable
private fun ThreeDText(label: String, initial: String, onValue: (String) -> Unit) {
    var text by remember(initial) { mutableStateOf(initial) }
    TextField(
        text,
        {
            text = it
            onValue(it)
        },
        label = { Text(label) },
        singleLine = true,
        modifier = Modifier.width(85.dp),
    )
}

private fun buildThreeD(
    mode: String,
    surface: String,
    bounds: ReferenceGraph3D.Bounds,
    camera: ReferenceGraph3D.Camera,
    pointsText: String,
    curves: List<ReferenceThreeDCurve>,
    lod: String,
): ThreeDBuilt {
    val detail = ReferenceGraph3D.lodSettings(lod)
    val surfaceValue = ReferenceGraph3D.compileSurface(surface, mode)
    val image = ReferenceGraph3D.renderSurface(
        surfaceValue,
        THREE_D_RENDER_WIDTH,
        THREE_D_RENDER_HEIGHT,
        bounds,
        camera,
        detail.steps,
    )
    val pixels = IntArray(image.width * image.height) { index ->
        val at = index * 4
        val r = image.rgba[at].toInt() and 0xff
        val g = image.rgba[at + 1].toInt() and 0xff
        val b = image.rgba[at + 2].toInt() and 0xff
        val a = image.rgba[at + 3].toInt() and 0xff
        (a shl 24) or (r shl 16) or (g shl 8) or b
    }
    val bitmap = Bitmap.createBitmap(image.width, image.height, Bitmap.Config.ARGB_8888)
    bitmap.setPixels(pixels, 0, image.width, 0, 0, image.width, image.height)
    val canvas = android.graphics.Canvas(bitmap)
    var drawnCurves = 0
    for (entry in curves) {
        val curve = runCatching { ReferenceGraph3D.compileCurve(entry.text) }.getOrNull() ?: continue
        val sampled = ReferenceGraph3D.sampleCurve(curve, entry.tMin, entry.tMax, detail.samples)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor(entry.color)
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }
        val path = android.graphics.Path()
        var open = false
        for (point in sampled.points) {
            val projected = point?.let { ReferenceGraph3D.projectPoint(it, camera, image.width, image.height) }
            if (projected == null) {
                open = false
                continue
            }
            if (!open) {
                path.moveTo(projected.x.toFloat(), projected.y.toFloat())
                open = true
            } else {
                path.lineTo(projected.x.toFloat(), projected.y.toFloat())
            }
        }
        canvas.drawPath(path, paint)
        drawnCurves++
    }
    val points = runCatching { ReferenceGraph3D.parsePoints(pointsText) }.getOrDefault(emptyList())
    var drawnPoints = 0
    val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.parseColor("#ffd166")
        style = Paint.Style.FILL
    }
    val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.parseColor("#1f2937")
        style = Paint.Style.STROKE
        strokeWidth = 1.5f
    }
    val label = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.parseColor("#f8fafc")
        textSize = 12f
    }
    for ((index, point) in points.withIndex()) {
        val projected = ReferenceGraph3D.projectPoint(point, camera, image.width, image.height) ?: continue
        canvas.drawCircle(projected.x.toFloat(), projected.y.toFloat(), 4f, fill)
        canvas.drawCircle(projected.x.toFloat(), projected.y.toFloat(), 4f, outline)
        canvas.drawText("P${index + 1}", projected.x.toFloat() + 6, projected.y.toFloat() - 6, label)
        drawnPoints++
    }
    val out = ByteArrayOutputStream()
    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
    return ThreeDBuilt(
        bitmap,
        out.toByteArray(),
        image.summary,
        drawnCurves,
        drawnPoints,
        detail.label,
    )
}
