package com.mcq_tracker.domain

import java.math.BigDecimal
import java.math.MathContext
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Port of `src/vector-field.js`: bounded P/Q sampling, normalized quiver arrows
 * and RK4 streamlines. Painting stays in the Compose canvas.
 */
object ReferenceVectorField {
    const val MAX_GRID = 25
    const val MAX_STREAMLINE_SEEDS = 16
    const val MAX_STREAMLINE_STEPS = 160
    val COLORS = listOf("#5b8def", "#e5534b", "#2ea043", "#d29922", "#a371f7", "#39c5cf")

    data class Settings(
        val xMin: Double = -6.0,
        val xMax: Double = 6.0,
        val yMin: Double = -6.0,
        val yMax: Double = 6.0,
        val density: Int = 13,
        val scale: Double = 0.8,
        val normalize: Boolean = true,
        val streamlines: Boolean = true,
        val streamlineLength: Int = 70,
        val color: String = "#5b8def",
    )

    data class Field(val text: String, val pText: String, val qText: String, val fn: (Double, Double) -> Point)
    data class Point(val x: Double, val y: Double)
    data class Vector(val x: Double, val y: Double, val vx: Double, val vy: Double, val magnitude: Double)
    data class Sample(val vectors: List<Vector>, val maxMagnitude: Double, val minMagnitude: Double, val settings: Settings)
    data class Arrow(val x: Double, val y: Double, val endX: Double, val endY: Double, val magnitude: Double)
    data class Streamlines(val lines: List<List<Point>>, val seeds: Int, val settings: Settings, val sample: Sample)

    private fun clamp(value: Double, low: Double, high: Double): Double = min(high, max(low, value))

    private fun finite(value: Double?, fallback: Double): Double = if (value != null && value.isFinite()) value else fallback

    fun normalizeColor(value: String?): String =
        if (value != null && Regex("^#[0-9a-f]{6}$", RegexOption.IGNORE_CASE).matches(value)) value.lowercase() else "#5b8def"

    fun normalizeSettings(settings: Settings?): Settings {
        val source = settings ?: Settings()
        val xMin = finite(source.xMin, -6.0)
        val xMax = finite(source.xMax, 6.0)
        val yMin = finite(source.yMin, -6.0)
        val yMax = finite(source.yMax, 6.0)
        val spanOk = xMax > xMin && yMax > yMin
        return Settings(
            xMin = if (spanOk) xMin else -6.0,
            xMax = if (spanOk) xMax else 6.0,
            yMin = if (spanOk) yMin else -6.0,
            yMax = if (spanOk) yMax else 6.0,
            density = clamp(finite(source.density.toDouble(), 13.0).roundToInt().toDouble(), 3.0, MAX_GRID.toDouble()).toInt(),
            scale = clamp(finite(source.scale, 0.8), 0.1, 3.0),
            normalize = source.normalize,
            streamlines = source.streamlines,
            streamlineLength = clamp(finite(source.streamlineLength.toDouble(), 70.0).roundToInt().toDouble(), 12.0, MAX_STREAMLINE_STEPS.toDouble()).toInt(),
            color = normalizeColor(source.color),
        )
    }

    /** Compile `P(x,y), Q(x,y)` into one bounded vector evaluator. */
    fun compileField(pText: String?, qText: String?): Field {
        val pSource = pText.orEmpty().trim()
        val qSource = qText.orEmpty().trim()
        if (pSource.isEmpty() || qSource.isEmpty()) {
            throw ReferenceGraph.GraphException("A vector field needs both P(x, y) and Q(x, y).")
        }
        val p = ReferenceGraph.compileScoped(pSource, listOf("x", "y"))
        val q = ReferenceGraph.compileScoped(qSource, listOf("x", "y"))
        return Field("P = $pSource, Q = $qSource", pSource, qSource) { x, y ->
            val env = mapOf("x" to x, "y" to y)
            val px = p(env)
            val py = q(env)
            Point(if (px.isFinite()) px else Double.NaN, if (py.isFinite()) py else Double.NaN)
        }
    }

    fun sampleField(field: Field, settings: Settings?): Sample {
        val opts = normalizeSettings(settings)
        val vectors = mutableListOf<Vector>()
        var maxValue = 0.0
        var minValue = Double.POSITIVE_INFINITY
        for (row in 0 until opts.density) {
            val y = opts.yMin + ((row + 0.5) / opts.density) * (opts.yMax - opts.yMin)
            for (column in 0 until opts.density) {
                val x = opts.xMin + ((column + 0.5) / opts.density) * (opts.xMax - opts.xMin)
                val vector = field.fn(x, y)
                if (!vector.x.isFinite() || !vector.y.isFinite()) continue
                val magnitude = hypot(vector.x, vector.y)
                if (!magnitude.isFinite()) continue
                minValue = min(minValue, magnitude)
                maxValue = max(maxValue, magnitude)
                vectors += Vector(x, y, vector.x, vector.y, magnitude)
            }
        }
        return Sample(vectors, if (maxValue == 0.0) 1.0 else maxValue, if (minValue.isFinite()) minValue else 0.0, opts)
    }

    fun arrowLength(vector: Vector, maxMagnitude: Double, settings: Settings?): Double {
        val opts = normalizeSettings(settings)
        val cell = min((opts.xMax - opts.xMin) / opts.density, (opts.yMax - opts.yMin) / opts.density)
        val magnitude = if (opts.normalize) 1.0 else vector.magnitude / (if (maxMagnitude == 0.0) 1.0 else maxMagnitude)
        return max(cell * 0.08, cell * opts.scale * min(magnitude, 1.5))
    }

    fun quiverArrows(sample: Sample, settings: Settings? = null): List<Arrow> {
        val opts = normalizeSettings(sample.settings)
        val arrows = mutableListOf<Arrow>()
        for (vector in sample.vectors) {
            val length = arrowLength(vector, sample.maxMagnitude, opts)
            val magnitude = if (vector.magnitude == 0.0) 1.0 else vector.magnitude
            val dx = (vector.vx / magnitude) * length
            val dy = (vector.vy / magnitude) * length
            arrows += Arrow(vector.x, vector.y, vector.x + dx, vector.y + dy, vector.magnitude)
        }
        return arrows
    }

    private fun inside(x: Double, y: Double, settings: Settings): Boolean =
        x >= settings.xMin && x <= settings.xMax && y >= settings.yMin && y <= settings.yMax

    private fun rk4(field: Field, x: Double, y: Double, step: Double): Point? {
        val k1 = field.fn(x, y)
        val k2 = field.fn(x + k1.x * step * 0.5, y + k1.y * step * 0.5)
        val k3 = field.fn(x + k2.x * step * 0.5, y + k2.y * step * 0.5)
        val k4 = field.fn(x + k3.x * step, y + k3.y * step)
        val dx = (k1.x + 2 * k2.x + 2 * k3.x + k4.x) / 6
        val dy = (k1.y + 2 * k2.y + 2 * k3.y + k4.y) / 6
        if (!dx.isFinite() || !dy.isFinite()) return null
        return Point(x + dx * step, y + dy * step)
    }

    fun buildStreamlines(field: Field, settings: Settings?): Streamlines {
        val opts = normalizeSettings(settings)
        val sample = sampleField(field, opts)
        val stride = max(1, ceil(sample.vectors.size.toDouble() / MAX_STREAMLINE_SEEDS).toInt())
        val seeds = sample.vectors.filterIndexed { index, _ -> index % stride == 0 }.take(MAX_STREAMLINE_SEEDS)
        val step = min((opts.xMax - opts.xMin) / opts.density, (opts.yMax - opts.yMin) / opts.density) * 0.45
        val lines = mutableListOf<List<Point>>()
        for (seed in seeds) {
            val forward = mutableListOf(Point(seed.x, seed.y))
            var current = Point(seed.x, seed.y)
            for (index in 0 until opts.streamlineLength) {
                val next = rk4(field, current.x, current.y, step) ?: break
                if (!inside(next.x, next.y, opts)) break
                forward += next
                current = next
            }
            val backward = mutableListOf<Point>()
            current = Point(seed.x, seed.y)
            for (index in 0 until opts.streamlineLength) {
                val next = rk4(field, current.x, current.y, -step) ?: break
                if (!inside(next.x, next.y, opts)) break
                backward.add(0, next)
                current = next
            }
            val points = backward + forward
            if (points.size > 1) lines += points
        }
        return Streamlines(lines, seeds.size, opts, sample)
    }

    private fun precision3(value: Double): String {
        if (!value.isFinite()) return "NaN"
        if (value == 0.0) return "0.00"
        val rounded = BigDecimal(value).round(MathContext(3)).toDouble()
        return ReferenceGraph.jsNumberToString(rounded)
    }

    fun fieldSummary(sample: Sample, settings: Settings? = null): String {
        val opts = normalizeSettings(sample.settings)
        if (sample.vectors.isEmpty()) return "The vector field has no finite samples in this window."
        return "Vector field with ${sample.vectors.size} sampled vectors from (${ReferenceGraph.jsNumberToString(opts.xMin)}, ${ReferenceGraph.jsNumberToString(opts.yMin)}) " +
            "to (${ReferenceGraph.jsNumberToString(opts.xMax)}, ${ReferenceGraph.jsNumberToString(opts.yMax)}); magnitude runs from " +
            "${precision3(sample.minMagnitude)} to ${precision3(sample.maxMagnitude)}."
    }

    fun summary(sample: Sample): String = fieldSummary(sample, sample.settings)

    /** Summary values for the UI, or null when the window has no finite sample. */
    fun summaryParts(sample: Sample, settings: Settings? = null): List<String>? {
        val opts = normalizeSettings(settings ?: sample.settings)
        if (sample.vectors.isEmpty()) return null
        return listOf(
            sample.vectors.size.toString(),
            ReferenceGraph.jsNumberToString(opts.xMin),
            ReferenceGraph.jsNumberToString(opts.yMin),
            ReferenceGraph.jsNumberToString(opts.xMax),
            ReferenceGraph.jsNumberToString(opts.yMax),
            precision3(sample.minMagnitude),
            precision3(sample.maxMagnitude),
        )
    }

    fun colorForIndex(index: Int): String = COLORS[abs(index) % COLORS.size]
}
