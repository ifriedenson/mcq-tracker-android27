package com.mcq_tracker

import com.mcq_tracker.domain.ReferenceGraphComplex
import com.mcq_tracker.domain.ReferenceGraphComplex.Complex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI

class ReferenceGraphComplexTest {
    private fun eval(text: String): Complex =
        ReferenceGraphComplex.compile(text)(emptyMap())

    @Test
    fun `complex arithmetic keeps parser precedence and implicit multiplication`() {
        val square = eval("(1 + i)^2")
        assertEquals(0.0, square.re, 1e-12)
        assertEquals(2.0, square.im, 1e-12)
        val implicit = eval("2i + (1 + i)(1 - i)")
        assertEquals(2.0, implicit.re, 1e-12)
        assertEquals(2.0, implicit.im, 1e-12)
        assertEquals(512.0, eval("2^3^2").re, 1e-12)
        assertEquals(-4.0, eval("-2^2").re, 1e-12)
        val euler = eval("e^(i pi)")
        assertEquals(-1.0, euler.re, 1e-12)
        assertEquals(0.0, euler.im, 1e-12)
    }

    @Test
    fun `complex constants and functions match the plugin table`() {
        assertEquals(5.0, eval("abs(3 + 4i)").re, 1e-12)
        assertEquals(PI / 2, eval("arg(i)").re, 1e-12)
        assertEquals(0.0, eval("conj(2 + 3i)").im + 3.0, 1e-12)
        assertEquals(2.0, eval("re(2 + 3i)").re, 1e-12)
        assertEquals(3.0, eval("im(2 + 3i)").re, 1e-12)
        val root = eval("sqrt(-1)")
        assertEquals(0.0, root.re, 1e-12)
        assertEquals(1.0, root.im, 1e-12)
        assertEquals(0.0, eval("0^2").re, 0.0)
        assertTrue(eval("0^0").re.isNaN())
        assertEquals(0.0, eval("sin(0)").re, 0.0)
        assertEquals(1.0, eval("cos(0)").re, 0.0)
        assertEquals(0.0, eval("tan(0)").re, 0.0)
        assertEquals(0.0, eval("sinh(0)").re, 0.0)
        assertEquals(1.0, eval("cosh(0)").re, 0.0)
        assertEquals(0.0, eval("tanh(0)").re, 0.0)
    }

    @Test
    fun `complex parser errors keep the plugin wording`() {
        assertEquals(
            "Unsupported character \"@\".",
            assertThrows(Exception::class.java) { eval("1 @ 2") }.message,
        )
        assertEquals(
            "Unknown function \"nope\".",
            assertThrows(Exception::class.java) { eval("nope(1)") }.message,
        )
        assertEquals(
            "Unknown name \"q\".",
            assertThrows(Exception::class.java) { eval("q + 1") }.message,
        )
        assertEquals(
            "That expression has extra characters.",
            assertThrows(Exception::class.java) { eval("1 2)") }.message,
        )
        assertEquals(
            "Expected a closing parenthesis.",
            assertThrows(Exception::class.java) { eval("(1 + 2") }.message,
        )
    }

    @Test
    fun `color mapping uses hue for argument and magnitude for lightness`() {
        assertArrayEquals(intArrayOf(255, 0, 0, 255), ReferenceGraphComplex.hslToRgbExposed(0.0, 1.0, 0.5))
        assertArrayEquals(intArrayOf(0, 255, 0, 255), ReferenceGraphComplex.hslToRgbExposed(1.0 / 3, 1.0, 0.5))
        assertArrayEquals(intArrayOf(223, 57, 57, 255), ReferenceGraphComplex.colorForValue(Complex(1.0, 0.0)))
        assertArrayEquals(intArrayOf(140, 223, 57, 255), ReferenceGraphComplex.colorForValue(Complex(0.0, 1.0)))
        assertArrayEquals(intArrayOf(229, 214, 97, 255), ReferenceGraphComplex.colorForValue(Complex(3.0, 4.0)))
        assertArrayEquals(intArrayOf(57, 223, 223, 255), ReferenceGraphComplex.colorForValue(Complex(-1.0, 0.0)))
        assertArrayEquals(intArrayOf(0, 0, 0, 0), ReferenceGraphComplex.colorForValue(Complex(Double.NaN, 0.0)))
        assertArrayEquals(intArrayOf(0, 0, 0, 0), ReferenceGraphComplex.colorForValue(Complex(1.0, Double.POSITIVE_INFINITY)))
    }

    @Test
    fun `domain render clamps the pixel size and samples pixel centers`() {
        val image = ReferenceGraphComplex.renderDomain("z", -1.0, 1.0, -1.0, 1.0, 8, 8)
        assertEquals(16, image.width)
        assertEquals(16, image.height)
        assertEquals(256, image.finite)
        assertEquals(16 * 16 * 4, image.pixels.size)
        val centerPixel = ReferenceGraphComplex.colorForValue(Complex(-0.9375, 0.9375))
        assertEquals(centerPixel[0], image.pixels[0].toInt() and 0xff)
        assertEquals(centerPixel[1], image.pixels[1].toInt() and 0xff)
        assertEquals(centerPixel[2], image.pixels[2].toInt() and 0xff)
        assertEquals(255, image.pixels[3].toInt() and 0xff)
        assertEquals(
            "Complex domain coloring of z over x from -1.0 to 1.0, y from -1.0 to 1.0 " +
                "with 16 by 16 samples; hue is argument and lightness is magnitude.",
            image.summary,
        )
    }

    @Test
    fun `domain render defaults and finite counting match the plugin`() {
        val image = ReferenceGraphComplex.renderDomain("z^2", -1.0, 1.0, -1.0, 1.0)
        assertEquals(320, image.width)
        assertEquals(160, image.height)
        assertEquals(320 * 160, image.finite)
        assertEquals(320 * 160 * 4, image.pixels.size)
    }

    @Test
    fun `domain render refuses empty windows and oversized rasters`() {
        assertEquals(
            "Enter a complex expression in z.",
            assertThrows(Exception::class.java) {
                ReferenceGraphComplex.renderDomain("  ", -1.0, 1.0, -1.0, 1.0)
            }.message,
        )
        assertEquals(
            "The complex graph window must have finite, increasing bounds.",
            assertThrows(Exception::class.java) {
                ReferenceGraphComplex.renderDomain("z", 1.0, 1.0, -1.0, 1.0)
            }.message,
        )
        assertEquals(
            "The complex graph window must have finite, increasing bounds.",
            assertThrows(Exception::class.java) {
                ReferenceGraphComplex.renderDomain("z", -1.0, 1.0, 0.0, Double.NaN)
            }.message,
        )
        assertEquals(
            "That complex image is too large; the limit is 160000 pixels.",
            assertThrows(Exception::class.java) {
                ReferenceGraphComplex.renderDomain("z", -1.0, 1.0, -1.0, 1.0, 640, 400)
            }.message,
        )
    }

    @Test
    fun `domain render can leave transparent non-finite pixels`() {
        val image = ReferenceGraphComplex.renderDomain(
            "1/(z - 0.5625 - 0.0625 i)", -1.0, 1.0, -1.0, 1.0, 16, 16,
        )
        assertTrue(image.finite < 256)
        var transparent = 0
        for (i in 0 until 256) {
            if (image.pixels[i * 4 + 3].toInt() == 0) transparent++
        }
        assertTrue(transparent > 0)
    }

    private fun assertArrayEquals(expected: IntArray, actual: IntArray) {
        assertEquals(expected.toList(), actual.toList())
    }
}
