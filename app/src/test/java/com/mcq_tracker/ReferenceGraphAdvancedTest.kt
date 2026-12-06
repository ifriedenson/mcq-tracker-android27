package com.mcq_tracker

import com.mcq_tracker.domain.ReferenceGraph
import com.mcq_tracker.domain.ReferenceGraph.GraphView
import com.mcq_tracker.domain.ReferenceGraphTable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI

class ReferenceGraphAdvancedTest {
    @Test
    fun `rows classify polar points parametric inequalities and implicit relations`() {
        assertEquals("polar", ReferenceGraph.parseRow("r = 1 + cos(theta)").kind)
        assertEquals("point", ReferenceGraph.parseRow("(1, 2)").kind)
        assertEquals("points", ReferenceGraph.parseRow("[(1, 2), (3, 4)]").kind)
        assertEquals("point", ReferenceGraph.parseRow("(1, 2) open").kind)
        assertEquals("open", ReferenceGraph.parseRow("(1, 2) open").style)
        assertEquals("A", ReferenceGraph.parseRow("(1, 2) \"A\"").label)
        assertEquals("parametric", ReferenceGraph.parseRow("(cos(t), sin(t))").kind)
        assertEquals("inequality", ReferenceGraph.parseRow("y < 2x + 1").kind)
        assertEquals("<", ReferenceGraph.parseRow("y < 2x + 1").op)
        assertTrue(ReferenceGraph.parseRow("y <= 2x + 1").strict == false)
        assertTrue(ReferenceGraph.parseRow("y < 2x + 1").strict)
        assertEquals("implicit", ReferenceGraph.parseRow("x^2 + y^2 = 9").kind)
        assertEquals("regression", ReferenceGraph.parseRow("y ~ m x + b").kind)
        assertEquals("m x + b", ReferenceGraph.parseRow("y ~ m x + b").rhs)
        assertEquals("explicit", ReferenceGraph.parseRow("y = x^2").kind)
    }

    @Test
    fun `polar sampling sweeps two pi and keeps the plugin's limits`() {
        val points = ReferenceGraph.samplePolar(
            { scope -> 1.0 },
            null,
            10,
        )
        assertEquals(240, points.size)
        assertEquals(1.0, points.first().x!!, 1e-12)
        assertEquals(0.0, points.first().y!!, 1e-12)
        assertEquals(1.0, points.last().x!!, 1e-9)
        val negative = ReferenceGraph.samplePolar({ _ -> -1.0 }, null, 240)
        assertEquals(-1.0, negative.first().x!!, 1e-12)
        val gapped = ReferenceGraph.samplePolar({ scope -> if (scope["theta"]!! > PI) Double.NaN else 1.0 }, null, 240)
        assertNotNull(gapped.first().y)
        assertTrue(gapped.any { it.y == null })
        val filtered = ReferenceGraph.samplePolar(
            { scope -> 1.0 },
            { scope -> scope["theta"]!! < PI },
            240,
        )
        assertTrue(filtered.any { it.y == null })
        assertTrue(filtered.first().y != null)
    }

    @Test
    fun `parametric ranges fills and errors match the plugin`() {
        val range = ReferenceGraph.parametricRange("0 < t < 2pi", emptyMap())
        assertEquals(0.0, range!!.first, 0.0)
        assertEquals(PI * 2, range.second, 1e-12)
        assertEquals(null, ReferenceGraph.parametricRange("t > 0", emptyMap()))
        assertEquals(
            "The end of a parametric range must be larger than its start.",
            assertThrows(ReferenceGraph.GraphException::class.java) {
                ReferenceGraph.parametricRange("2 < t < 1", emptyMap())
            }.message,
        )
        assertEquals(
            "A parametric bound must be a number, like {0 < t < 2pi}: Unknown name \"q\". Use pi, e and the listed functions.",
            assertThrows(ReferenceGraph.GraphException::class.java) {
                ReferenceGraph.parametricRange("0 < t < q", emptyMap())
            }.message,
        )
        val points = ReferenceGraph.sampleParametric(
            { scope -> kotlin.math.cos(scope["t"]!!) },
            { scope -> kotlin.math.sin(scope["t"]!!) },
            null,
            0.0 to PI * 2,
            600,
        )
        assertEquals(600, points.size)
        val fill = ReferenceGraph.parametricFillPolygon(points)
        assertNotNull(fill.first)
        assertEquals(null, fill.second)
        val gap = ReferenceGraph.sampleParametric({ scope -> if (scope["t"]!! > 1) Double.NaN else 1.0 }, { _ -> 2.0 }, null, 0.0 to PI, 240)
        assertEquals(
            "Fill needs a continuous curve; this one has gaps where a coordinate is not a number.",
            ReferenceGraph.parametricFillPolygon(gap).second,
        )
        assertEquals(
            "Fill needs a closed curve with at least three points.",
            ReferenceGraph.parametricFillPolygon(points.take(2)).second,
        )
    }

    @Test
    fun `implicit marching squares and inequality cells produce drawable geometry`() {
        val circle = ReferenceGraph.traceImplicit({ x, y -> x * x + y * y - 4 }, GraphView(-3.0, 3.0, -3.0, 3.0), 40, 40)
        assertTrue(circle.isNotEmpty())
        assertTrue(circle.size < 2000)
        val region = ReferenceGraph.sampleRegion({ x, y -> x * x + y * y < 4 }, GraphView(-3.0, 3.0, -3.0, 3.0), 30, 30)
        assertEquals(30, region.cols)
        assertEquals(30, region.rows)
        assertTrue(region.cells.any { it == 1 })
        assertTrue(region.cells.any { it == 0 })
    }

    @Test
    fun `point rows and restrictions produce markers`() {
        val built = ReferenceGraph.buildGraph(listOf("(1, 2) \"A\"", "(1, 2) {x < 0}"), ReferenceGraph.DEFAULT_VIEW, 101)
        assertEquals("point", built.rows[0].kind)
        assertEquals("A", built.rows[0].markers.first().label)
        assertEquals(1.0, built.rows[0].markers.first().x, 0.0)
        assertEquals("No point matches that restriction.", built.rows[1].error)
        val pointList = ReferenceGraph.buildGraph(listOf("[(1, 2), (3, 4)]"), ReferenceGraph.DEFAULT_VIEW, 101)
        assertEquals(2, pointList.rows[0].markers.size)
        assertEquals("(1, 2)", pointList.rows[0].markers[0].label)
    }

    @Test
    fun `slider values override parameter rows`() {
        val built = ReferenceGraph.buildGraph(
            listOf("a = 2", "a*x"),
            ReferenceGraph.DEFAULT_VIEW,
            101,
            parameters = mapOf("a" to 3.0),
        )
        assertEquals("parameter", built.rows[0].kind)
        assertEquals(3.0, built.rows[0].value!!, 0.0)
        assertEquals(3.0, built.rows[1].points.first { it.x == 1.0 }.y!!, 1e-12)
    }

    @Test
    fun `regression fits the plugin's Levenberg-Marquardt model`() {
        val data = listOf(
            ReferenceGraphTable.TablePoint(0.0, 1.0),
            ReferenceGraphTable.TablePoint(1.0, 3.0),
            ReferenceGraphTable.TablePoint(2.0, 5.0),
            ReferenceGraphTable.TablePoint(3.0, 7.0),
        )
        val built = ReferenceGraph.buildGraph(
            listOf("y ~ m x + b"),
            ReferenceGraph.DEFAULT_VIEW,
            101,
            data = data,
        )
        val row = built.rows[0]
        assertEquals("regression", row.kind)
        assertEquals(2, row.parameters.size)
        assertEquals(2.0, row.parameters.first { it.name == "m" }.value, 1e-5)
        assertEquals(1.0, row.parameters.first { it.name == "b" }.value, 1e-5)
        assertEquals(1.0, row.r2!!, 1e-6)
        assertEquals(0.0, row.residual!!, 1e-8)
        assertTrue(row.points.any { it.y != null })
        assertEquals(4, built.data.size)
    }

    @Test
    fun `regression fits a nonlinear model and normalizes the table column names`() {
        val data = (-2..2).map { x ->
            ReferenceGraphTable.TablePoint(x.toDouble(), (x * x).toDouble())
        }
        val built = ReferenceGraph.buildGraph(
            listOf("y_1 ~ a x_1^2 + b x_1 + c"),
            ReferenceGraph.DEFAULT_VIEW,
            101,
            data = data,
        )
        val row = built.rows[0]
        assertEquals("regression", row.kind)
        assertEquals(1.0, row.parameters.first { it.name == "a" }.value, 1e-4)
        assertEquals(0.0, row.parameters.first { it.name == "b" }.value, 1e-4)
        assertEquals(0.0, row.parameters.first { it.name == "c" }.value, 1e-4)
        assertEquals(1.0, row.r2!!, 1e-6)
    }

    @Test
    fun `regression refuses missing data and too many parameters`() {
        assertEquals(
            "Add data points (x, y) to fit this model.",
            ReferenceGraph.buildGraph(listOf("y ~ m x + b"), ReferenceGraph.DEFAULT_VIEW, 101).rows[0].error,
        )
        assertEquals(
            "Add a name to fit, like y ~ m x + b.",
            ReferenceGraph.buildGraph(
                listOf("y ~ 2x"),
                ReferenceGraph.DEFAULT_VIEW,
                101,
                data = listOf(ReferenceGraphTable.TablePoint(1.0, 2.0)),
            ).rows[0].error,
        )
        assertEquals(
            "A regression can fit at most 8 parameters.",
            ReferenceGraph.buildGraph(
                listOf("y ~ p1 + p2 + p3 + p4 + p5 + p6 + p7 + p8 + p9"),
                ReferenceGraph.DEFAULT_VIEW,
                101,
                data = List(9) { ReferenceGraphTable.TablePoint(it.toDouble(), it.toDouble()) },
            ).rows[0].error,
        )
    }

    @Test
    fun `fit formatting and point labels match the plugin's short forms`() {
        assertEquals("2", ReferenceGraph.formatGraphFit(2.0))
        assertEquals("0.33333", ReferenceGraph.formatGraphFit(1.0 / 3))
        assertEquals("0.00001", ReferenceGraph.formatGraphFit(1e-5))
        assertEquals("1e-7", ReferenceGraph.formatGraphFit(1e-7))
        assertEquals("-1e-7", ReferenceGraph.formatGraphFit(-1e-7))
        assertEquals("-0.00001", ReferenceGraph.formatGraphFit(-1e-5))
        assertEquals("1000000", ReferenceGraph.formatGraphFit(1e6))
        assertEquals("—", ReferenceGraph.formatGraphFit(Double.NaN))
        assertEquals("(1, 2)", ReferenceGraph.formatPointLabel(1.0, 2.0))
        assertEquals("(0, -2.5)", ReferenceGraph.formatPointLabel(-0.0, -2.5))
    }

    @Test
    fun `fit view includes segments markers polygons regions and table data`() {
        val built = ReferenceGraph.buildGraph(
            listOf("(8, 9)", "x^2 + y^2 = 4"),
            ReferenceGraph.DEFAULT_VIEW,
            101,
            data = listOf(ReferenceGraphTable.TablePoint(-7.0, -8.0)),
        )
        val fitted = ReferenceGraph.fitView(built)
        assertTrue(fitted.xMin < -7.0 && fitted.xMax > 8.0)
        assertTrue(fitted.yMin < -8.0 && fitted.yMax > 9.0)
    }

    @Test
    fun `built advanced rows carry their display data`() {
        val built = ReferenceGraph.buildGraph(
            listOf("r = 1", "(cos(t), sin(t)) fill", "x^2 + y^2 <= 9", "x^2 + y^2 = 9"),
            ReferenceGraph.DEFAULT_VIEW,
            101,
        )
        assertEquals("polar", built.rows[0].kind)
        assertEquals("parametric", built.rows[1].kind)
        assertTrue(built.rows[1].polygon.size >= 3)
        assertEquals("inequality", built.rows[2].kind)
        assertNotNull(built.rows[2].region)
        assertEquals("implicit", built.rows[3].kind)
        assertTrue(built.rows[3].segments.isNotEmpty())
        assertFalse(built.rows[0].error.isNotEmpty())
    }
}
