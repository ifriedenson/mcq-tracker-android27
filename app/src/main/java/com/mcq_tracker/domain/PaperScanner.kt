package com.mcq_tracker.domain

import java.io.ByteArrayOutputStream

/**
 * Pure port of the plugin's photo-to-PDF scanner (`src/paper-scanner.js`).
 *
 * The plugin normalizes JPEGs locally, orders and crops them, then writes a
 * dependency-free PDF. It deliberately performs **no OCR**: the resulting PDF
 * goes through a document importer or a separate OCR tool. Android has no
 * camera/capture screen in this batch, so this object exposes the exact JPEG
 * validation, crop/rotation geometry and PDF bytes for a future capture UI.
 */
object PaperScanner {
    const val DEFAULT_SCAN_FOLDER = "Paper scans"
    const val DEFAULT_MAX_SIZE = 2400

    data class Crop(val x: Double = 0.0, val y: Double = 0.0, val w: Double = 1.0, val h: Double = 1.0)

    data class Geometry(
        val sourceX: Int,
        val sourceY: Int,
        val sourceWidth: Int,
        val sourceHeight: Int,
        val width: Int,
        val height: Int,
        val scale: Double,
        val rotation: Int
    )

    data class JpegPage(val bytes: ByteArray, val width: Int, val height: Int)

    private fun clamp(value: Double?, min: Double, max: Double): Double =
        minOf(max, maxOf(min, value?.takeIf { it.isFinite() } ?: 0.0))

    /** Width and height from the first JPEG start-of-frame marker. */
    fun jpegSize(bytes: ByteArray): Pair<Int, Int> {
        if (bytes.size < 4 || bytes[0] != 0xFF.toByte() || bytes[1] != 0xD8.toByte()) {
            throw IllegalArgumentException("That file is not a JPEG image.")
        }
        var index = 2
        while (index + 3 < bytes.size) {
            while (index < bytes.size && bytes[index] == 0xFF.toByte()) index += 1
            if (index >= bytes.size) break
            val marker = bytes[index].toInt() and 0xFF
            index += 1
            if (marker == 0xD9 || marker == 0xDA) break
            if (marker == 0x01 || marker in 0xD0..0xD7) continue
            if (index + 1 >= bytes.size) break
            val length = ((bytes[index].toInt() and 0xFF) shl 8) or (bytes[index + 1].toInt() and 0xFF)
            if (length < 2) break
            val sof = marker in 0xC0..0xC3 || marker in 0xC5..0xC7 ||
                marker in 0xC9..0xCB || marker in 0xCD..0xCF
            if (sof && index + 6 < bytes.size) {
                val height = ((bytes[index + 3].toInt() and 0xFF) shl 8) or (bytes[index + 4].toInt() and 0xFF)
                val width = ((bytes[index + 5].toInt() and 0xFF) shl 8) or (bytes[index + 6].toInt() and 0xFF)
                return width to height
            }
            index += length
        }
        throw IllegalArgumentException("I couldn't read the JPEG dimensions.")
    }

    /** Keep a crop rectangle inside the image and give it a usable minimum size. */
    fun normalizeCrop(rect: Crop?): Crop {
        val source = rect ?: Crop()
        val x = clamp(source.x, 0.0, 0.99)
        val y = clamp(source.y, 0.0, 0.99)
        val w = clamp(source.w, 0.01, 1.0 - x)
        val h = clamp(source.h, 0.01, 1.0 - y)
        return Crop(x, y, w, h)
    }

    fun normalizeRotation(value: Int): Int {
        val number = Math.round(value.toDouble()).toInt()
        return ((number % 360) + 360) % 360
    }

    /**
     * Crop rectangle, rotation, output size and scale for one photo. Crop
     * fractions refer to the unrotated source, so rotating does not move it.
     */
    fun scanGeometry(
        width: Int,
        height: Int,
        crop: Crop?,
        rotation: Int,
        maxSize: Int = DEFAULT_MAX_SIZE
    ): Geometry {
        val sourceWidth = maxOf(1, width)
        val sourceHeight = maxOf(1, height)
        val c = normalizeCrop(crop)
        val r = normalizeRotation(rotation)
        val cropWidth = maxOf(1, Math.round(c.w * sourceWidth).toInt())
        val cropHeight = maxOf(1, Math.round(c.h * sourceHeight).toInt())
        val x = minOf(sourceWidth - cropWidth, maxOf(0, Math.round(c.x * sourceWidth).toInt()))
        val y = minOf(sourceHeight - cropHeight, maxOf(0, Math.round(c.y * sourceHeight).toInt()))
        val rotated = r == 90 || r == 270
        val rawWidth = if (rotated) cropHeight else cropWidth
        val rawHeight = if (rotated) cropWidth else cropHeight
        val limit = maxOf(1, maxSize)
        val scale = minOf(1.0, limit.toDouble() / maxOf(rawWidth, rawHeight))
        return Geometry(
            sourceX = x,
            sourceY = y,
            sourceWidth = cropWidth,
            sourceHeight = cropHeight,
            width = maxOf(1, Math.round(rawWidth * scale).toInt()),
            height = maxOf(1, Math.round(rawHeight * scale).toInt()),
            scale = scale,
            rotation = r
        )
    }

    /**
     * Minimal PDF 1.4 writer for JPEG pages. Each image becomes one page at its
     * pixel dimensions. No external PDF library or copied code is used.
     */
    fun buildPdfFromJpegs(images: List<JpegPage>): ByteArray {
        val list = images.filter { it.bytes.isNotEmpty() }
        if (list.isEmpty()) throw IllegalArgumentException("Add at least one photo first.")
        list.forEach {
            if (it.width <= 0 || it.height <= 0) {
                throw IllegalArgumentException("An image is missing its width or height.")
            }
        }
        val out = ByteArrayOutputStream()
        val offsets = mutableMapOf<Int, Int>()
        fun add(bytes: ByteArray) {
            out.write(bytes)
        }
        fun add(text: String) = add(text.toByteArray(Charsets.ISO_8859_1))
        fun objectPart(number: Int, body: String, stream: ByteArray? = null) {
            offsets[number] = out.size()
            add("$number 0 obj\n$body\n")
            if (stream != null) {
                add("stream\n")
                add(stream)
                add("\nendstream\n")
            }
            add("endobj\n")
        }
        val pageNumbers = list.indices.map { 3 + it * 3 }
        val kids = pageNumbers.joinToString(" ") { "$it 0 R" }
        val maxObject = 2 + list.size * 3
        add("%PDF-1.4\n%\u00E2\u00E3\u00CF\u00D3\n")
        objectPart(1, "<< /Type /Catalog /Pages 2 0 R >>")
        objectPart(2, "<< /Type /Pages /Kids [$kids] /Count ${list.size} >>")
        list.forEachIndexed { index, image ->
            val page = pageNumbers[index]
            val imageObject = page + 1
            val contentObject = page + 2
            val width = maxOf(1, image.width)
            val height = maxOf(1, image.height)
            objectPart(
                page,
                "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 $width $height] " +
                    "/Resources << /XObject << /Im0 $imageObject 0 R >> >> /Contents $contentObject 0 R >>"
            )
            objectPart(
                imageObject,
                "<< /Type /XObject /Subtype /Image /Width $width /Height $height " +
                    "/ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /DCTDecode /Length ${image.bytes.size} >>",
                image.bytes
            )
            val content = "q\n$width 0 0 $height 0 0 cm\n/Im0 Do\nQ".toByteArray(Charsets.ISO_8859_1)
            objectPart(contentObject, "<< /Length ${content.size} >>", content)
        }
        val xref = out.size()
        add("xref\n0 ${maxObject + 1}\n0000000000 65535 f \n")
        for (number in 1..maxObject) {
            add(String.format("%010d 00000 n \n", offsets[number] ?: 0))
        }
        add("trailer\n<< /Size ${maxObject + 1} /Root 1 0 R >>\nstartxref\n$xref\n%%EOF\n")
        return out.toByteArray()
    }
}
