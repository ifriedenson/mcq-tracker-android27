package com.mcq_tracker.domain

import java.util.Locale

/**
 * Image-occlusion geometry, ported from `src/cards.js:355` `normalizeMask`,
 * `:367` `parseMaskRows` and the occlusion renderer in `cards-view.js:148`.
 *
 * The plugin keeps **one mask per card**, in percent of the image, so a mask
 * survives the image being displayed at another size. Android draws that mask
 * over a locally picked image instead of only describing it; the storage model
 * is unchanged, so an archived card from the plugin still opens here.
 */
object ImageOcclusion {
    const val DEFAULT_PROMPT = "What is hidden in the highlighted area?"
    const val MIN_SIZE = 1.0
    const val NO_IMAGE = "This image occlusion card has no image path."
    const val DIAGRAM = "Diagram: %s"
    const val PLACEHOLDER = "20, 30, 15, 10, Nucleus"
    const val HINT = "Each line is x, y, width, height, label. Coordinates are percentages of the image, so they resize with it."

    data class Mask(
        val x: Double = 0.0,
        val y: Double = 0.0,
        val w: Double = 100.0,
        val h: Double = 100.0,
        val label: String = ""
    ) {
        fun describe(): String = "Mask ${number(x)}%, ${number(y)}%, ${number(w)}% × ${number(h)}%"

        /** The four mask percentages, for the translated description. */
        fun describeData(): List<String> = listOf(number(x), number(y), number(w), number(h))
    }

    /** A mask in pixels on a drawn image. */
    data class Box(val left: Float, val top: Float, val width: Float, val height: Float)

    fun maskOf(card: Flashcards.Card): Mask = normalize(
        Mask(card.maskX, card.maskY, card.maskW, card.maskH, card.maskLabel)
    )

    /** `normalizeMask`: x and y stop at 99, width and height sit in [1, 100 - origin]. */
    fun normalize(mask: Mask): Mask {
        val x = finite(mask.x).coerceIn(0.0, 99.0)
        val y = finite(mask.y).coerceIn(0.0, 99.0)
        val w = finite(mask.w).coerceIn(MIN_SIZE, 100.0).coerceAtMost(100.0 - x)
        val h = finite(mask.h).coerceIn(MIN_SIZE, 100.0).coerceAtMost(100.0 - y)
        return Mask(x, y, maxOf(MIN_SIZE, w), maxOf(MIN_SIZE, h), mask.label.trim().take(200))
    }

    /** A box dragged between two corners, in percent of the image. Handles an inverted drag. */
    fun fromDrag(x0: Double, y0: Double, x1: Double, y1: Double, label: String = ""): Mask {
        val left = minOf(finite(x0), finite(x1))
        val top = minOf(finite(y0), finite(y1))
        val right = maxOf(finite(x0), finite(x1))
        val bottom = maxOf(finite(y0), finite(y1))
        return normalize(Mask(left, top, maxOf(MIN_SIZE, right - left), maxOf(MIN_SIZE, bottom - top), label))
    }

    /** Moves the whole mask, keeping its size where the edge allows it. */
    fun move(mask: Mask, dx: Double, dy: Double): Mask {
        val base = normalize(mask)
        val x = (base.x + finite(dx)).coerceIn(0.0, 100.0 - base.w)
        val y = (base.y + finite(dy)).coerceIn(0.0, 100.0 - base.h)
        return normalize(base.copy(x = x, y = y))
    }

    /** Resizes from the bottom-right corner. */
    fun resize(mask: Mask, dw: Double, dh: Double): Mask {
        val base = normalize(mask)
        return normalize(base.copy(w = base.w + finite(dw), h = base.h + finite(dh)))
    }

    fun boxIn(mask: Mask, widthPx: Float, heightPx: Float): Box {
        val base = normalize(mask)
        val w = widthPx.coerceAtLeast(0f)
        val h = heightPx.coerceAtLeast(0f)
        return Box(
            left = (base.x / 100.0 * w).toFloat(),
            top = (base.y / 100.0 * h).toFloat(),
            width = (base.w / 100.0 * w).toFloat(),
            height = (base.h / 100.0 * h).toFloat()
        )
    }

    fun percent(px: Float, total: Float): Double =
        if (total <= 0f) 0.0 else (px / total * 100.0).coerceIn(0.0, 100.0)

    /** True when the card points at an image this device can actually open. */
    fun isLocalImage(path: String): Boolean {
        val value = path.trim()
        return value.startsWith("content://") || value.startsWith("file://")
    }

    fun isRemoteImage(path: String): Boolean {
        val value = path.trim().lowercase(Locale.US)
        return value.startsWith("http://") || value.startsWith("https://")
    }

    /** The plugin's fallback copy; it never refuses to show a card with a broken path. */
    fun diagramHint(path: String): String = if (path.isBlank()) NO_IMAGE else DIAGRAM.format(Locale.US, path.trim())

    /** The label drawn inside the mask once the card is revealed. */
    fun revealLabel(card: Flashcards.Card): String {
        val mask = maskOf(card)
        return mask.label.ifBlank { card.displayBack }
    }

    /**
     * Parses the plugin's multi-mask editor text (one `x, y, width, height, label`
     * per line). Each line becomes its own card, exactly like
     * `createImageOcclusionCards`, so the parser returns every mask it understood.
     */
    fun parseMaskLines(text: String): List<Mask> = text.lineSequence().mapNotNull { line ->
        val parts = line.split(',').map { it.trim() }
        if (parts.size < 5) return@mapNotNull null
        val numbers = parts.take(4).map { it.toDoubleOrNull() ?: return@mapNotNull null }
        val label = parts.drop(4).joinToString(",").trim()
        if (label.isEmpty()) null else normalize(Mask(numbers[0], numbers[1], numbers[2], numbers[3], label))
    }.toList()

    fun number(value: Double): String =
        if (value == value.toLong().toDouble()) value.toLong().toString() else String.format(Locale.US, "%.1f", value)

    private fun finite(value: Double): Double = if (value.isFinite()) value else 0.0
}
