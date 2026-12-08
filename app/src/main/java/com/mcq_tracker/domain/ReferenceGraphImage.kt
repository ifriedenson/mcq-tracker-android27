package com.mcq_tracker.domain

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Port of `src/graph-image.js`: two calibration points place one background
 * image on the graph by axis-aligned scaling. The Android state stores a
 * content URI where the plugin stores a vault path; the arithmetic is identical.
 */
object ReferenceGraphImage {
    const val MIN_OPACITY = 0.0
    const val MAX_OPACITY = 1.0
    const val DEFAULT_OPACITY = 0.45

    data class Point(
        val imageX: Double = 0.0,
        val imageY: Double = 0.0,
        val graphX: Double = 0.0,
        val graphY: Double = 0.0,
    )

    data class State(
        val path: String = "",
        val pointA: Point = Point(0.0, 0.0, -10.0, 10.0),
        val pointB: Point = Point(1.0, 1.0, 10.0, -10.0),
        val opacity: Double = DEFAULT_OPACITY,
    )

    data class Placement(
        val ok: Boolean,
        val x0: Double = 0.0,
        val y0: Double = 0.0,
        val x1: Double = 0.0,
        val y1: Double = 0.0,
        val scaleX: Double = 0.0,
        val scaleY: Double = 0.0,
        val message: String = "",
    )

    data class Rect(
        val ok: Boolean,
        val left: Double = 0.0,
        val top: Double = 0.0,
        val width: Double = 0.0,
        val height: Double = 0.0,
        val message: String = "",
    )

    fun normalizeOpacity(value: Double?): Double =
        (value?.takeIf { it.isFinite() } ?: DEFAULT_OPACITY).coerceIn(MIN_OPACITY, MAX_OPACITY)

    /** A canonical state; missing values become the default uncalibrated state. */
    fun normalize(value: State?): State {
        val source = value ?: State()
        return State(
            path = source.path.trim(),
            pointA = source.pointA,
            pointB = source.pointB,
            opacity = normalizeOpacity(source.opacity),
        )
    }

    private fun refusal(message: String): Placement = Placement(false, message = message)

    fun placement(state: State): Placement {
        val value = normalize(state)
        val points = listOf("1" to value.pointA, "2" to value.pointB)
        for ((label, point) in points) {
            val numbers = listOf(point.imageX, point.imageY, point.graphX, point.graphY)
            if (numbers.any { !it.isFinite() }) return refusal("Image point $label needs four numbers.")
            if (point.imageX !in 0.0..1.0 || point.imageY !in 0.0..1.0) {
                return refusal("Image point $label must sit between 0 and 1 across and down.")
            }
        }
        val acrossImage = value.pointB.imageX - value.pointA.imageX
        val acrossGraph = value.pointB.graphX - value.pointA.graphX
        val downImage = value.pointB.imageY - value.pointA.imageY
        val downGraph = value.pointB.graphY - value.pointA.graphY
        if (abs(acrossImage) < 1e-9) {
            return refusal("The two calibration points must differ in their image across positions.")
        }
        if (abs(downImage) < 1e-9) {
            return refusal("The two calibration points must differ in their image down positions.")
        }
        val scaleX = acrossGraph / acrossImage
        val scaleY = downGraph / downImage
        if (!scaleX.isFinite() || !scaleY.isFinite()) {
            return refusal("The calibration points do not define a usable image scale.")
        }
        val x0 = value.pointA.graphX - value.pointA.imageX * scaleX
        val y0 = value.pointA.graphY - value.pointA.imageY * scaleY
        return Placement(true, x0, y0, x0 + scaleX, y0 + scaleY, scaleX, scaleY)
    }

    /** The destination rectangle in canvas pixels for a graph window and canvas size. */
    fun rectPixels(state: State, view: ReferenceGraph.GraphView, width: Double, height: Double): Rect {
        val placed = placement(state)
        if (!placed.ok) return Rect(false, message = placed.message)
        val numbers = listOf(view.xMin, view.xMax, view.yMin, view.yMax, width, height)
        if (numbers.any { !it.isFinite() } || view.xMax <= view.xMin || view.yMax <= view.yMin ||
            width <= 0 || height <= 0
        ) {
            return Rect(false, message = "The graph window cannot place the background image.")
        }
        fun px(x: Double): Double = ((x - view.xMin) / (view.xMax - view.xMin)) * width
        fun py(y: Double): Double = height - ((y - view.yMin) / (view.yMax - view.yMin)) * height
        val left = min(px(placed.x0), px(placed.x1))
        val right = max(px(placed.x0), px(placed.x1))
        val top = min(py(placed.y0), py(placed.y1))
        val bottom = max(py(placed.y0), py(placed.y1))
        return Rect(true, left, top, right - left, bottom - top)
    }

    fun formatNumber(value: Double): String {
        if (!value.isFinite()) return "—"
        val rounded = BigDecimal(value).round(MathContext(6, RoundingMode.HALF_UP)).toDouble()
        return ReferenceGraph.jsNumberToString(rounded)
    }

    /** A short state sentence for live regions and the accessible summary. */
    fun summary(state: State): String {
        val value = normalize(state)
        if (value.path.isEmpty()) return ""
        val placed = placement(value)
        if (!placed.ok) return "Background image ${value.path} needs calibration: ${placed.message}"
        fun point(entry: Point): String = "(${formatNumber(entry.graphX)}, ${formatNumber(entry.graphY)})"
        return "Background image ${value.path} calibrated with image point 1 at graph " +
            "${point(value.pointA)} and image point 2 at graph ${point(value.pointB)}."
    }
}
