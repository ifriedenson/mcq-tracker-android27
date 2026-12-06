package com.mcq_tracker.domain

import java.util.Locale
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Port of `src/audio-trace.js`: the bounded note schedule built from a 3D
 * scene. The Android player in the UI turns these events into PCM with
 * AudioTrack; the schedule itself is testable and deterministic.
 */
object ReferenceGraph3DAudio {
    const val MAX_EVENTS = 48

    data class Options(
        val minHz: Double = 180.0,
        val maxHz: Double = 900.0,
        val noteSeconds: Double = 0.16,
        val gapSeconds: Double = 0.04,
        val volume: Double = 0.11,
        val wave: String = "sine",
        val maxEvents: Int = MAX_EVENTS,
    )

    data class Event(
        val whenSeconds: Double,
        val frequency: Double,
        val pan: Double,
        val gain: Double,
        val duration: Double,
        val point: ReferenceGraph3D.Point3,
    )

    data class Trace(
        val ok: Boolean,
        val events: List<Event>,
        val duration: Double,
        val options: Options,
        val summary: String,
        val message: String = "",
        val reason: String = "",
    )

    private fun clamp(value: Double, low: Double, high: Double): Double = min(high, kotlin.math.max(low, value))

    private fun finite(value: Double?, fallback: Double): Double =
        if (value != null && value.isFinite()) value else fallback

    fun normalizeOptions(options: Options?): Options {
        val source = options ?: Options()
        val minHz = clamp(finite(source.minHz, 180.0), 40.0, 2000.0)
        val maxHz = clamp(finite(source.maxHz, 900.0), minHz + 1, 4000.0)
        return Options(
            minHz = minHz,
            maxHz = maxHz,
            noteSeconds = clamp(finite(source.noteSeconds, 0.16), 0.04, 0.8),
            gapSeconds = clamp(finite(source.gapSeconds, 0.04), 0.0, 0.4),
            volume = clamp(finite(source.volume, 0.11), 0.01, 0.5),
            wave = if (source.wave in listOf("sine", "triangle", "square", "sawtooth")) source.wave else "sine",
            maxEvents = clamp(finite(source.maxEvents.toDouble(), 48.0).roundToInt().toDouble(), 4.0, MAX_EVENTS.toDouble()).toInt(),
        )
    }

    private fun round(value: Double, decimals: Int): Double {
        val scale = 10.0.pow(decimals.toDouble())
        return (value * scale).roundToInt() / scale
    }

    fun buildTrace(
        curves: List<List<ReferenceGraph3D.Point3>>,
        points: List<ReferenceGraph3D.Point3>,
        options: Options? = null,
    ): Trace {
        val opts = normalizeOptions(options)
        val candidates = mutableListOf<ReferenceGraph3D.Point3>()
        for (curve in curves) {
            for (point in curve) {
                if (listOf(point.x, point.y, point.z).all { it.isFinite() }) candidates += point
            }
        }
        for (point in points) {
            if (listOf(point.x, point.y, point.z).all { it.isFinite() }) candidates += point
        }
        if (candidates.isEmpty()) {
            return Trace(
                false,
                emptyList(),
                0.0,
                opts,
                "",
                "Add a 3D curve or point before playing an audio trace.",
                "empty",
            )
        }
        val stride = kotlin.math.max(1, ceil(candidates.size.toDouble() / opts.maxEvents).toInt())
        val chosen = candidates.filterIndexed { index, _ -> index % stride == 0 }.take(opts.maxEvents)
        val zs = chosen.map { it.z }
        val xs = chosen.map { it.x }
        val ys = chosen.map { it.y }
        val zMin = zs.min()
        val zMax = zs.max()
        val xMin = xs.min()
        val xMax = xs.max()
        val yMin = ys.min()
        val yMax = ys.max()
        fun span(min: Double, max: Double): Double = if (max > min) max - min else 1.0
        val step = opts.noteSeconds + opts.gapSeconds
        val events = chosen.mapIndexed { index, point ->
            val height = (point.z - zMin) / span(zMin, zMax)
            val across = ((point.x - xMin) / span(xMin, xMax)) * 2 - 1
            val depth = (point.y - yMin) / span(yMin, yMax)
            Event(
                whenSeconds = round(index * step, 4),
                frequency = round(opts.minHz + height * (opts.maxHz - opts.minHz), 3),
                pan = round(clamp(across, -1.0, 1.0), 3),
                gain = round(opts.volume * (0.75 + 0.25 * depth), 4),
                duration = opts.noteSeconds,
                point = point,
            )
        }
        val seconds = events.size * step
        return Trace(
            true,
            events,
            round(seconds, 4),
            opts,
            "Audio trace with ${events.size} note${if (events.size == 1) "" else "s"} over " +
                String.format(Locale.US, "%.1f", seconds) + " seconds.",
        )
    }

    /** Mono PCM in the schedule's order, for callers that do not need the pan cue. */
    fun renderPcm(trace: Trace, sampleRate: Int = 44100): ShortArray {
        if (!trace.ok || trace.events.isEmpty()) return ShortArray(0)
        val duration = trace.events.maxOf { it.whenSeconds + it.duration }
        val total = (duration * sampleRate).roundToInt().coerceAtLeast(1)
        val samples = DoubleArray(total)
        fillSamples(trace, samples, sampleRate)
        return ShortArray(total) { index ->
            (samples[index].coerceIn(-1.0, 1.0) * Short.MAX_VALUE).roundToInt().toShort()
        }
    }

    /** Interleaved stereo PCM: pan uses the equal-power rule of a Web Audio panner. */
    fun renderStereoPcm(trace: Trace, sampleRate: Int = 44100): ShortArray {
        if (!trace.ok || trace.events.isEmpty()) return ShortArray(0)
        val duration = trace.events.maxOf { it.whenSeconds + it.duration }
        val total = (duration * sampleRate).roundToInt().coerceAtLeast(1)
        val left = DoubleArray(total)
        val right = DoubleArray(total)
        for (event in trace.events) {
            val start = (event.whenSeconds * sampleRate).roundToInt()
            val length = (event.duration * sampleRate).roundToInt().coerceAtLeast(1)
            val angle = (event.pan + 1.0) * PI / 4.0
            val leftGain = kotlin.math.cos(angle)
            val rightGain = sin(angle)
            for (i in 0 until length) {
                val at = start + i
                if (at >= total) break
                val fade = min(1.0, i / (sampleRate * 0.02))
                val envelope = fade * (1.0 - i.toDouble() / length)
                val sample = sin(2 * PI * event.frequency * i / sampleRate) * event.gain * envelope
                left[at] += sample * leftGain
                right[at] += sample * rightGain
            }
        }
        return ShortArray(total * 2) { index ->
            val value = if (index % 2 == 0) left[index / 2] else right[index / 2]
            (value.coerceIn(-1.0, 1.0) * Short.MAX_VALUE).roundToInt().toShort()
        }
    }

    private fun fillSamples(trace: Trace, samples: DoubleArray, sampleRate: Int) {
        for (event in trace.events) {
            val start = (event.whenSeconds * sampleRate).roundToInt()
            val length = (event.duration * sampleRate).roundToInt().coerceAtLeast(1)
            for (i in 0 until length) {
                val at = start + i
                if (at >= samples.size) break
                val fade = min(1.0, i / (sampleRate * 0.02))
                val envelope = fade * (1.0 - i.toDouble() / length)
                samples[at] += sin(2 * PI * event.frequency * i / sampleRate) * event.gain * envelope
            }
        }
    }

    fun summary(trace: Trace): String = trace.summary

    fun frequencyRange(options: Options? = null): Pair<Double, Double> {
        val opts = normalizeOptions(options)
        return opts.minHz to opts.maxHz
    }
}
