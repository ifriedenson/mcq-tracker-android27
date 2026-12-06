package com.mcq_tracker

import com.mcq_tracker.domain.ReferenceGraph
import com.mcq_tracker.domain.ReferenceGraph.GraphView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI

class ReferenceGraphTest {
    @Test
    fun `the parser keeps the plugin's precedence and implicit multiplication`() {
        assertEquals(14.0, ReferenceGraph.compileExpression("2 + 3 * 4")(0.0), 1e-12)
        assertEquals(512.0, ReferenceGraph.compileExpression("2^3^2")(0.0), 1e-12)
        assertEquals(-9.0, ReferenceGraph.compileExpression("-x^2")(3.0), 1e-12)
        assertEquals(7.0, ReferenceGraph.compileExpression("2x + 1")(3.0), 1e-12)
        assertEquals(36.0, ReferenceGraph.compileExpression("3x(x + 1)")(3.0), 1e-12)
        assertEquals(1.0, ReferenceGraph.compileExpression("sin(pi / 2)")(0.0), 1e-12)
        assertEquals(1.0, ReferenceGraph.compileExpression("ln(e)")(0.0), 1e-12)
        assertEquals(2.0, ReferenceGraph.compileExpression("log(100)")(0.0), 1e-12)
        assertEquals(2.0, ReferenceGraph.compileExpression("tau / pi")(0.0), 1e-12)
    }

    @Test
    fun `piecewise comparisons and restrictions use the same grammar`() {
        val piecewise = ReferenceGraph.compileExpression("{x < 0: -1, x = 0: 0, 1}")
        assertEquals(-1.0, piecewise(-2.0), 0.0)
        assertEquals(0.0, piecewise(0.0), 0.0)
        assertEquals(1.0, piecewise(2.0), 0.0)
        val positive = ReferenceGraph.compileExpression("{x > 0: x, x <= 0: 0}")
        assertEquals(3.0, positive(3.0), 0.0)
        assertEquals(0.0, positive(-1.0), 0.0)
    }

    @Test
    fun `summation and product notation keep the plugin's validation`() {
        assertEquals(10.0, ReferenceGraph.compileExpression("sum(n, n, 1, 4)")(0.0), 1e-12)
        assertEquals(120.0, ReferenceGraph.compileExpression("prod(k, k, 1, 5)")(0.0), 1e-12)
        assertEquals(14.0, ReferenceGraph.compileExpression("sum(n^2, n, 1, 2) + 9")(0.0), 1e-12)
        assertEquals(
            "Summation needs four arguments: sum(expression, variable, start, end).",
            assertThrows(ReferenceGraph.GraphException::class.java) {
                ReferenceGraph.compileExpression("sum(n, n, 1)")
            }.message,
        )
        assertEquals(
            "Use a loop variable such as n or k, not x.",
            assertThrows(ReferenceGraph.GraphException::class.java) {
                ReferenceGraph.compileExpression("sum(n, x, 1, 3)")
            }.message,
        )
        assertEquals(
            "The expression does not use the loop variable n.",
            assertThrows(ReferenceGraph.GraphException::class.java) {
                ReferenceGraph.compileExpression("sum(2, n, 1, 3)")
            }.message,
        )
        assertEquals(
            "The start bound must be at most the end bound.",
            assertThrows(ReferenceGraph.GraphException::class.java) {
                ReferenceGraph.compileExpression("sum(n, n, 3, 1)")
            }.message,
        )
        assertEquals(
            "That expression needs 10001 steps; the limit is 10000.",
            assertThrows(ReferenceGraph.GraphException::class.java) {
                ReferenceGraph.compileExpression("sum(n, n, 1, 10001)")
            }.message,
        )
    }

    @Test
    fun `multi argument functions and their limits match the plugin`() {
        assertEquals(2.0, ReferenceGraph.compileExpression("mod(-1, 3)")(0.0), 1e-12)
        assertEquals(-2.0, ReferenceGraph.compileExpression("nthroot(-8, 3)")(0.0), 1e-12)
        assertEquals(6.0, ReferenceGraph.compileExpression("gcd(12, 18)")(0.0), 1e-12)
        assertEquals(12.0, ReferenceGraph.compileExpression("lcm(4, 6)")(0.0), 1e-12)
        assertEquals(10.0, ReferenceGraph.compileExpression("nCr(5, 2)")(0.0), 1e-12)
        assertEquals(20.0, ReferenceGraph.compileExpression("nPr(5, 2)")(0.0), 1e-12)
        assertThrows(ReferenceGraph.GraphException::class.java) {
            ReferenceGraph.compileExpression("nthroot(8, 2.5)")
        }
        assertThrows(ReferenceGraph.GraphException::class.java) {
            ReferenceGraph.compileExpression("gcd(1.5, 2)")
        }
        assertThrows(ReferenceGraph.GraphException::class.java) {
            ReferenceGraph.compileExpression("nCr(2, 3)")
        }
    }

    @Test
    fun `the parser reports the plugin's errors instead of guessing`() {
        assertEquals("sin takes one value.", assertThrows(ReferenceGraph.GraphException::class.java) {
            ReferenceGraph.compileExpression("sin(1, 2)")
        }.message)
        assertEquals("Unknown name \"z\". Use x, pi, e and the listed functions.", assertThrows(
            ReferenceGraph.GraphException::class.java
        ) { ReferenceGraph.compileExpression("z + 1") }.message)
        assertEquals("Bad number \"1.2.3\".", assertThrows(ReferenceGraph.GraphException::class.java) {
            ReferenceGraph.compileExpression("1.2.3")
        }.message)
        assertEquals("Unsupported character \"@\".", assertThrows(ReferenceGraph.GraphException::class.java) {
            ReferenceGraph.compileExpression("x@1")
        }.message)
        assertEquals("The expression is incomplete.", assertThrows(ReferenceGraph.GraphException::class.java) {
            ReferenceGraph.compileExpression("2 +")
        }.message)
        assertEquals("Unexpected extra text after the expression.", assertThrows(
            ReferenceGraph.GraphException::class.java
        ) { ReferenceGraph.compileExpression("2 + 3)") }.message)
    }

    @Test
    fun `rows classify explicit definitions parameters and deferred kinds`() {
        assertEquals("explicit", ReferenceGraph.parseRow("y = sin(x)").kind)
        assertEquals("sin(x)", ReferenceGraph.parseRow("y = sin(x)").body)
        assertEquals("explicit", ReferenceGraph.parseRow("x^2").kind)
        assertEquals("definition", ReferenceGraph.parseRow("f(x) = x^2").kind)
        assertEquals(listOf("x"), ReferenceGraph.parseRow("f(x) = x^2").params)
        assertEquals("parameter", ReferenceGraph.parseRow("a = 2").kind)
        assertEquals(
            "Each point in a list needs a pair, like (1, 2).",
            assertThrows(ReferenceGraph.GraphException::class.java) {
                ReferenceGraph.parseRow("[1, 2]")
            }.message,
        )
        assertEquals("implicit", ReferenceGraph.parseRow("x^2 + y^2 = 9").kind)
        assertEquals("inequality", ReferenceGraph.parseRow("x < 2").kind)
        assertEquals("explicit", ReferenceGraph.parseRow("sqrt(x) {x >= 0}").kind)
        assertEquals("x >= 0", ReferenceGraph.parseRow("sqrt(x) {x >= 0}").condition)
        assertThrows(ReferenceGraph.GraphException::class.java) { ReferenceGraph.parseRow("a = b") }
    }

    @Test
    fun `sampling is bounded exactly like the plugin and keeps non-finite gaps`() {
        val view = GraphView(-2.0, 2.0, -2.0, 2.0)
        val points = ReferenceGraph.sampleExplicit({ it * it }, view, 401)
        assertEquals(401, points.size)
        assertEquals(-2.0, points.first().x, 1e-12)
        assertEquals(2.0, points.last().x, 1e-12)
        assertEquals(4.0, points.first().y!!, 1e-12)
        assertEquals(3, ReferenceGraph.sampleExplicit({ it }, view, 1).size)
        assertEquals(2000, ReferenceGraph.sampleExplicit({ it }, view, 5000).size)
        val root = ReferenceGraph.sampleExplicit({ kotlin.math.sqrt(it) }, view, 5)
        assertNull(root.first().y)
        assertNotNull(root.last().y)
    }

    @Test
    fun `building rows supports definitions parameters and restriction gaps`() {
        val view = GraphView(-4.0, 4.0, -1.0, 20.0)
        val built = ReferenceGraph.buildGraph(
            listOf("f(x) = x^2", "f(x)", "a = 2", "a*x", "sqrt(x) {x >= 0}"),
            view,
            41,
        )
        assertEquals("definition", built.rows[0].kind)
        assertEquals("parameter", built.rows[2].kind)
        assertEquals(4.0, built.rows[1].points.first { it.x == 2.0 }.y!!, 1e-12)
        assertEquals(4.0, built.rows[3].points.first { it.x == 2.0 }.y!!, 1e-12)
        assertTrue(built.rows[4].points.filter { it.x < 0 }.all { it.y == null })
        assertTrue(built.rows[4].points.filter { it.x > 0 }.all { it.y != null })
    }

    @Test
    fun `invalid rows stay visible with an honest error`() {
        val built = ReferenceGraph.buildGraph(
            listOf("x^2 + y^2 = 9", "sin(", "sqrt(-1)"),
            ReferenceGraph.DEFAULT_VIEW,
            41,
        )
        assertTrue(built.rows[0].segments.isNotEmpty())
        assertTrue(built.rows[1].error.isNotEmpty())
        assertEquals("That expression has no real values in this window.", built.rows[2].error)
        assertTrue(built.rows.all { row -> row.points.isEmpty() || row.points.all { it.y == null } })
    }

    @Test
    fun `viewport spans centers and pan offsets are clamped`() {
        assertEquals(ReferenceGraph.DEFAULT_VIEW, ReferenceGraph.clampView(GraphView(1.0, 1.0, 0.0, 1.0)))
        assertEquals(0.02, ReferenceGraph.clampView(GraphView(0.0, 0.001, 0.0, 0.001)).xMax -
            ReferenceGraph.clampView(GraphView(0.0, 0.001, 0.0, 0.001)).xMin, 1e-12)
        val wide = ReferenceGraph.clampView(GraphView(-1e9, 1e9, -1e9, 1e9))
        assertEquals(20000.0, wide.xMax - wide.xMin, 1e-9)
        val far = ReferenceGraph.clampView(GraphView(2e7, 2e7 + 10, 0.0, 10.0))
        assertEquals(1e7, (far.xMin + far.xMax) / 2, 1e-6)

        val zoomed = ReferenceGraph.zoomView(ReferenceGraph.DEFAULT_VIEW, 0.5, 0.0 to 0.0)
        assertEquals(-5.0, zoomed.xMin, 1e-12)
        assertEquals(5.0, zoomed.xMax, 1e-12)
        assertEquals(-5.0, zoomed.yMin, 1e-12)

        val panned = ReferenceGraph.panView(ReferenceGraph.DEFAULT_VIEW, 0.1, -0.2)
        assertEquals(-8.0, panned.xMin, 1e-12)
        assertEquals(12.0, panned.xMax, 1e-12)
        assertEquals(-14.0, panned.yMin, 1e-12)
        assertEquals(6.0, panned.yMax, 1e-12)
    }

    @Test
    fun `fit view covers the samples with the plugin's margin`() {
        val built = ReferenceGraph.buildGraph(listOf("sin(x)"), GraphView(-10.0, 10.0, -10.0, 10.0), 401)
        val fitted = ReferenceGraph.fitView(built)
        assertTrue(fitted.yMin < -1.0)
        assertTrue(fitted.yMax > 1.0)
        assertTrue(fitted.xMin <= -10.0)
        assertTrue(fitted.xMax >= 10.0)
        assertEquals(2.32, fitted.yMax - fitted.yMin, 0.05)
        assertEquals(ReferenceGraph.DEFAULT_VIEW, ReferenceGraph.fitView(
            ReferenceGraph.buildGraph(listOf("sqrt(-1)"), ReferenceGraph.DEFAULT_VIEW, 41)
        ))
    }

    @Test
    fun `tick steps and labels match the plugin`() {
        assertEquals(5.0, ReferenceGraph.tickStep(20.0, 5), 1e-12)
        assertEquals(2.0, ReferenceGraph.tickStep(10.0, 5), 1e-12)
        val ticks = ReferenceGraph.axisTicks(-10.0, 10.0, 4)
        assertEquals(5.0, ticks.step, 1e-12)
        assertEquals(listOf(-10.0, -5.0, 0.0, 5.0, 10.0), ticks.ticks)
        assertEquals(1.0, ticks.minorStep, 1e-12)

        assertEquals("10", ReferenceGraph.formatTickValue(10.0))
        assertEquals("0", ReferenceGraph.formatTickValue(-0.0))
        assertEquals("0.333333", ReferenceGraph.formatTickValue(1.0 / 3))
        assertEquals("1000000", ReferenceGraph.formatTickValue(1_000_000.0))
        assertEquals("1e-7", ReferenceGraph.formatTickValue(1e-7))
        assertEquals("π", ReferenceGraph.formatPiLabel(PI))
        assertEquals("π/2", ReferenceGraph.formatPiLabel(PI / 2))
        assertEquals("-π", ReferenceGraph.formatPiLabel(-PI))
        assertEquals("3π/2", ReferenceGraph.formatPiLabel(3 * PI / 2))
        assertEquals("180°", ReferenceGraph.formatAxisTick(PI, "x", "degrees"))
        assertEquals("π", ReferenceGraph.formatAxisTick(PI, "x", piTicks = true))
    }

    @Test
    fun `tokens keep comparisons braces and function calls`() {
        val tokens = ReferenceGraph.tokenize("{x <= 2: sin(x), 0}")
        assertTrue(tokens.any { it.type == "<=" })
        assertTrue(tokens.any { it.type == "{" })
        assertTrue(tokens.any { it.type == ":" })
        assertTrue(tokens.any { it.type == "ident" && it.text == "sin" })
        assertTrue(ReferenceGraph.tokenize("2x").any { it.type == "*" })
    }
}
