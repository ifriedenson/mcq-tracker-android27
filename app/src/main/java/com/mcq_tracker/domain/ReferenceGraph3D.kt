package com.mcq_tracker.domain

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Port of `src/graph-3d.js`: the bounded software ray marcher, camera,
 * projection and curve sampling for the Reference 3D tab. There is no WebGL or
 * mesh library; every cap is the plugin's own.
 */
object ReferenceGraph3D {
    const val MAX_PIXELS = 80000
    const val MAX_CURVES = 8
    const val MAX_CURVE_SAMPLES = 400
    val DEFAULT_BOUNDS = Bounds(-5.0, 5.0, -5.0, 5.0, -5.0, 5.0)
    val DEFAULT_CAMERA = Camera(-0.7, 0.42, 14.0)

    data class Bounds(
        val xMin: Double,
        val xMax: Double,
        val yMin: Double,
        val yMax: Double,
        val zMin: Double,
        val zMax: Double,
    )

    data class Camera(val yaw: Double, val pitch: Double, val distance: Double)
    data class Point3(val x: Double, val y: Double, val z: Double)
    data class Projected(val x: Double, val y: Double, val depth: Double)
    data class Basis(val eye: Point3, val forward: Point3, val right: Point3, val up: Point3)
    data class Surface(val mode: String, val text: String, val fn: (Point3) -> Double)
    data class Image(
        val width: Int,
        val height: Int,
        val rgba: ByteArray,
        val hits: Int,
        val mode: String,
        val expression: String,
        val summary: String,
    )

    data class Curve(val text: String, val fn: (Double) -> Point3)
    data class CurveSample(val text: String, val tMin: Double, val tMax: Double, val samples: Int, val points: List<Point3?>)
    data class Lod(val name: String, val label: String, val steps: Int, val samples: Int)

    val LOD_LEVELS = listOf(
        Lod("draft", "Draft", 36, 60),
        Lod("balanced", "Balanced", 64, 160),
        Lod("high", "High", 120, 300),
    )

    private fun clamp(value: Double, low: Double, high: Double): Double = min(high, max(low, value))

    private fun normalizeVector(vector: Point3): Point3 {
        val length = hypot(hypot(vector.x, vector.y), vector.z).takeIf { it != 0.0 } ?: 1.0
        return Point3(vector.x / length, vector.y / length, vector.z / length)
    }

    private fun dot(a: Point3, b: Point3): Double = a.x * b.x + a.y * b.y + a.z * b.z

    fun normalizeBounds(bounds: Bounds?): Bounds {
        val value = bounds ?: return DEFAULT_BOUNDS
        if (listOf(value.xMin, value.xMax, value.yMin, value.yMax, value.zMin, value.zMax).any { !it.isFinite() } ||
            !(value.xMax > value.xMin) || !(value.yMax > value.yMin) || !(value.zMax > value.zMin)
        ) return DEFAULT_BOUNDS
        return value
    }

    fun normalizeCamera(camera: Camera?): Camera {
        val source = camera ?: return DEFAULT_CAMERA
        return Camera(
            yaw = if (source.yaw.isFinite()) source.yaw else DEFAULT_CAMERA.yaw,
            pitch = if (source.pitch.isFinite()) clamp(source.pitch, -1.45, 1.45) else DEFAULT_CAMERA.pitch,
            distance = if (source.distance.isFinite()) clamp(source.distance, 2.0, 100.0) else DEFAULT_CAMERA.distance,
        )
    }

    /** Compile `z = f(x,y)` or an implicit `F(x,y,z) = 0` into one residual. */
    fun compileSurface(text: String, mode: String): Surface {
        val source = text.trim()
        if (source.isEmpty()) throw ReferenceGraph.GraphException("Enter a 3D expression.")
        if (mode == "implicit") {
            val parts = source.split("=")
            if (parts.size != 2) {
                throw ReferenceGraph.GraphException("An implicit 3D surface needs one equals sign, like x^2 + y^2 + z^2 = 9.")
            }
            val left = ReferenceGraph.compileScoped(parts[0].trim(), listOf("x", "y", "z"))
            val right = ReferenceGraph.compileScoped(parts[1].trim(), listOf("x", "y", "z"))
            val env = HashMap<String, Double>(3)
            return Surface("implicit", source) { point ->
                env["x"] = point.x
                env["y"] = point.y
                env["z"] = point.z
                left(env) - right(env)
            }
        }
        val explicit = source.replace(Regex("^\\s*z\\s*=\\s*", RegexOption.IGNORE_CASE), "")
        val surface = ReferenceGraph.compileScoped(explicit, listOf("x", "y"))
        val env = HashMap<String, Double>(2)
        return Surface("explicit", source) { point ->
            env["x"] = point.x
            env["y"] = point.y
            point.z - surface(env)
        }
    }

    fun cameraPosition(camera: Camera): Point3 {
        val c = normalizeCamera(camera)
        val horizontal = cos(c.pitch) * c.distance
        return Point3(horizontal * cos(c.yaw), horizontal * sin(c.yaw), sin(c.pitch) * c.distance)
    }

    fun cameraBasis(camera: Camera): Basis {
        val c = normalizeCamera(camera)
        val eye = cameraPosition(c)
        val forward = normalizeVector(Point3(-eye.x, -eye.y, -eye.z))
        val right = normalizeVector(Point3(-forward.y, forward.x, 0.0))
        val up = normalizeVector(
            Point3(
                right.y * forward.z - right.z * forward.y,
                right.z * forward.x - right.x * forward.z,
                right.x * forward.y - right.y * forward.x,
            )
        )
        return Basis(eye, forward, right, up)
    }

    fun rayBox(origin: Point3, direction: Point3, bounds: Bounds): Pair<Double, Double>? {
        var near = 0.001
        var far = 1000.0
        data class Axis(val min: Double, val max: Double, val value: Double, val delta: Double)
        for (axis in listOf(
            Axis(bounds.xMin, bounds.xMax, origin.x, direction.x),
            Axis(bounds.yMin, bounds.yMax, origin.y, direction.y),
            Axis(bounds.zMin, bounds.zMax, origin.z, direction.z),
        )) {
            if (abs(axis.delta) < 1e-12) {
                if (axis.value < axis.min || axis.value > axis.max) return null
                continue
            }
            var t1 = (axis.min - axis.value) / axis.delta
            var t2 = (axis.max - axis.value) / axis.delta
            if (t1 > t2) {
                val swap = t1
                t1 = t2
                t2 = swap
            }
            near = max(near, t1)
            far = min(far, t2)
            if (near > far) return null
        }
        return near to far
    }

    fun pointAt(origin: Point3, direction: Point3, t: Double): Point3 =
        Point3(origin.x + direction.x * t, origin.y + direction.y * t, origin.z + direction.z * t)

    private fun normalAt(fn: (Point3) -> Double, point: Point3): Point3 {
        val eps = 0.002
        val dx = fn(Point3(point.x + eps, point.y, point.z)) - fn(Point3(point.x - eps, point.y, point.z))
        val dy = fn(Point3(point.x, point.y + eps, point.z)) - fn(Point3(point.x, point.y - eps, point.z))
        val dz = fn(Point3(point.x, point.y, point.z + eps)) - fn(Point3(point.x, point.y, point.z - eps))
        return normalizeVector(Point3(dx, dy, dz))
    }

    private fun shade(fn: (Point3) -> Double, point: Point3, bounds: Bounds): IntArray {
        val normal = normalAt(fn, point)
        val light = normalizeVector(Point3(0.45, -0.7, 0.65))
        val brightness = clamp(0.34 + 0.66 * abs(dot(normal, light)), 0.2, 1.0)
        val span = (bounds.zMax - bounds.zMin).takeIf { it != 0.0 } ?: 1.0
        val height = clamp((point.z - bounds.zMin) / span, 0.0, 1.0)
        return intArrayOf(
            ((70 + 80 * height) * brightness).roundToInt(),
            ((120 + 70 * height) * brightness).roundToInt(),
            ((190 + 50 * height) * brightness).roundToInt(),
            255,
        )
    }

    fun renderSurface(
        surface: Surface,
        widthInput: Int = 240,
        heightInput: Int = 150,
        boundsInput: Bounds? = null,
        cameraInput: Camera? = null,
        stepsInput: Int = 72,
    ): Image {
        val width = (if (widthInput == 0) 240 else widthInput).coerceIn(32, 640)
        val height = (if (heightInput == 0) 150 else heightInput).coerceIn(24, 420)
        if (width * height > MAX_PIXELS) {
            throw ReferenceGraph.GraphException("That 3D image is too large; the limit is $MAX_PIXELS pixels.")
        }
        val bounds = normalizeBounds(boundsInput)
        val camera = normalizeCamera(cameraInput)
        val basis = cameraBasis(camera)
        val aspect = width.toDouble() / height
        val fov = 0.9
        val steps = (if (stepsInput == 0) 72 else stepsInput).coerceIn(24, 160)
        val pixels = ByteArray(width * height * 4)
        var hits = 0
        for (row in 0 until height) {
            val ndcY = 1 - ((row + 0.5) / height) * 2
            for (column in 0 until width) {
                val ndcX = ((column + 0.5) / width) * 2 - 1
                val direction = normalizeVector(
                    Point3(
                        basis.forward.x + basis.right.x * ndcX * aspect * fov + basis.up.x * ndcY * fov,
                        basis.forward.y + basis.right.y * ndcX * aspect * fov + basis.up.y * ndcY * fov,
                        basis.forward.z + basis.right.z * ndcX * aspect * fov + basis.up.z * ndcY * fov,
                    )
                )
                val box = rayBox(basis.eye, direction, bounds) ?: continue
                var previousT = box.first
                var previous = surface.fn(pointAt(basis.eye, direction, previousT))
                var hit: Point3? = null
                for (step in 1..steps) {
                    val t = box.first + ((box.second - box.first) * step) / steps
                    val value = surface.fn(pointAt(basis.eye, direction, t))
                    if (previous.isFinite() && value.isFinite() && (previous == 0.0 || previous * value < 0)) {
                        var low = previousT
                        var high = t
                        var lowValue = previous
                        for (refine in 0 until 8) {
                            val middle = (low + high) / 2
                            val middleValue = surface.fn(pointAt(basis.eye, direction, middle))
                            if (lowValue * middleValue <= 0) high = middle
                            else {
                                low = middle
                                lowValue = middleValue
                            }
                        }
                        hit = pointAt(basis.eye, direction, (low + high) / 2)
                        break
                    }
                    previousT = t
                    previous = value
                }
                if (hit == null) continue
                val color = shade(surface.fn, hit, bounds)
                val offset = (row * width + column) * 4
                pixels[offset] = color[0].toByte()
                pixels[offset + 1] = color[1].toByte()
                pixels[offset + 2] = color[2].toByte()
                pixels[offset + 3] = color[3].toByte()
                hits++
            }
        }
        return Image(
            width = width,
            height = height,
            rgba = pixels,
            hits = hits,
            mode = surface.mode,
            expression = surface.text,
            summary = "3D ${surface.mode} surface ${surface.text} with $hits visible samples at $width by $height.",
        )
    }

    fun projectPoint(point: Point3, camera: Camera, width: Int, height: Int): Projected? {
        val basis = cameraBasis(camera)
        val dx = point.x - basis.eye.x
        val dy = point.y - basis.eye.y
        val dz = point.z - basis.eye.z
        val depth = dx * basis.forward.x + dy * basis.forward.y + dz * basis.forward.z
        if (!(depth > 0)) return null
        val aspect = width.toDouble() / height
        val ndcX = (dx * basis.right.x + dy * basis.right.y + dz * basis.right.z) / (depth * aspect * 0.9)
        val ndcY = (dx * basis.up.x + dy * basis.up.y + dz * basis.up.z) / (depth * 0.9)
        return Projected(((ndcX + 1) / 2) * width, ((1 - ndcY) / 2) * height, depth)
    }

    fun parsePoints(text: String): List<Point3> {
        val source = text.trim()
        if (source.isEmpty()) return emptyList()
        return source.split(Regex("[;\\n]+")).map { it.trim() }.filter { it.isNotEmpty() }.map { entry ->
            val parts = entry.split(Regex("[,\\s]+")).filter { it.isNotEmpty() }.map { it.toDoubleOrNull() }
            if (parts.size != 3 || parts.any { it == null || !it.isFinite() }) {
                throw ReferenceGraph.GraphException("Point \"$entry\" needs three finite coordinates.")
            }
            Point3(parts[0]!!, parts[1]!!, parts[2]!!)
        }
    }

    fun normalizeLod(value: String?): String =
        if (value != null && LOD_LEVELS.any { it.name == value.lowercase() }) value.lowercase() else "balanced"

    fun lodSettings(value: String?): Lod = LOD_LEVELS.first { it.name == normalizeLod(value) }

    fun normalizeCurveColor(value: String?, fallback: String? = null): String =
        if (value != null && Regex("^#[0-9a-f]{6}$", RegexOption.IGNORE_CASE).matches(value)) value.lowercase()
        else fallback ?: "#ffd166"

    private fun splitTopLevel(text: String): List<String> {
        val parts = mutableListOf<String>()
        var depth = 0
        var start = 0
        for (index in text.indices) {
            when (text[index]) {
                '(', '[' -> depth++
                ')', ']' -> depth--
                ',' -> if (depth == 0) {
                    parts += text.substring(start, index)
                    start = index + 1
                }
            }
        }
        parts += text.substring(start)
        return parts.map { it.trim() }
    }

    /** Compile `(x(t), y(t), z(t))`, accepting optional x/y/z labels. */
    fun compileCurve(text: String): Curve {
        val source = text.trim()
        if (source.isEmpty()) throw ReferenceGraph.GraphException("Enter a 3D curve, like (cos(t), sin(t), t / 3).")
        var body = source
        if (body.startsWith("(") && body.endsWith(")")) body = body.substring(1, body.length - 1)
        val parts = splitTopLevel(body)
        if (parts.size != 3) {
            throw ReferenceGraph.GraphException("A 3D curve needs three comma-separated expressions in t, like (cos(t), sin(t), t / 3).")
        }
        val labels = listOf("x", "y", "z")
        val compiled = parts.mapIndexed { index, part ->
            val cleaned = part.replace(Regex("^${labels[index]}\\s*=\\s*", RegexOption.IGNORE_CASE), "").trim()
            if (cleaned.isEmpty()) throw ReferenceGraph.GraphException("The ${labels[index]} component of the 3D curve is empty.")
            ReferenceGraph.compileScoped(cleaned, listOf("t", "theta"))
        }
        return Curve(source) { t ->
            val env = mapOf("t" to t, "theta" to t)
            Point3(compiled[0](env), compiled[1](env), compiled[2](env))
        }
    }

    fun sampleCurve(curve: Curve, tMinInput: Double, tMaxInput: Double, samplesInput: Int = 160): CurveSample {
        val samples = (if (samplesInput == 0) 160 else samplesInput).coerceIn(8, MAX_CURVE_SAMPLES)
        if (!tMinInput.isFinite() || !tMaxInput.isFinite() || !(tMaxInput > tMinInput)) {
            throw ReferenceGraph.GraphException("A 3D curve needs a finite start below its end.")
        }
        val points = mutableListOf<Point3?>()
        for (index in 0..samples) {
            val t = tMinInput + ((tMaxInput - tMinInput) * index) / samples
            val point = runCatching { curve.fn(t) }.getOrNull()
            points += if (point != null && listOf(point.x, point.y, point.z).all { it.isFinite() }) point else null
        }
        return CurveSample(curve.text, tMinInput, tMaxInput, samples, points)
    }

    fun curveSummary(curves: List<Curve>, lod: String? = null): String {
        val count = curves.size
        val detail = lodSettings(lod)
        return "$count 3D curve${if (count == 1) "" else "s"} at ${detail.label.lowercase()} detail."
    }

    /** Rounded stereo/PCM schedule helper used by the audio trace. */
    fun span(min: Double, max: Double): Double = if (max > min) max - min else 1.0

    fun canvasWidth(logicalWidth: Int): Int = logicalWidth.coerceIn(32, 640)

    fun canvasHeight(logicalHeight: Int): Int = logicalHeight.coerceIn(24, 420)

    fun hasValidPixelBudget(width: Int, height: Int): Boolean = width * height <= MAX_PIXELS

    fun curveCountForStore(count: Int): Int = count.coerceAtMost(MAX_CURVES)

    fun samplesForDetail(lod: String?): Int = lodSettings(lod).samples

    fun round(value: Double, decimals: Int): Double {
        val scale = 10.0.pow(decimals.toDouble())
        return (value * scale).roundToInt() / scale
    }
}
