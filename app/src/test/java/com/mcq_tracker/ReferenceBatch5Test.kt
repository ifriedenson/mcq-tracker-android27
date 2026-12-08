package com.mcq_tracker

import com.mcq_tracker.domain.ReferenceGeometry
import com.mcq_tracker.domain.ReferenceGraph
import com.mcq_tracker.domain.ReferenceGraph3D
import com.mcq_tracker.domain.ReferenceGraph3DAudio
import com.mcq_tracker.domain.ReferenceGraph3DExport
import com.mcq_tracker.domain.ReferenceVectorField
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI

class ReferenceBatch5Test {
    private fun segmentModel(): Pair<ReferenceGeometry.Model, Triple<ReferenceGeometry.Obj, ReferenceGeometry.Obj, ReferenceGeometry.Obj>> {
        var model = ReferenceGeometry.createModel()
        val a = ReferenceGeometry.addPoint(model, 0.0, 0.0, "A")
        model = a.model
        val b = ReferenceGeometry.addPoint(model, 3.0, 4.0, "B")
        model = b.model
        val segment = ReferenceGeometry.addSegment(model, a.obj.id, b.obj.id, "AB")
        return segment.model to Triple(a.obj, b.obj, segment.obj)
    }

    @Test
    fun `geometry points segments and measurements match the plugin`() {
        val (model, points) = segmentModel()
        val (a, b, segment) = points
        assertEquals(listOf("x 0", "y 0"), ReferenceGeometry.measure(model, a))
        val measures = ReferenceGeometry.measure(model, segment)
        assertTrue(measures.contains("length 5"))
        assertTrue(measures.contains("slope 1.3333333"))
        assertTrue(measures.contains("midpoint (1.5, 2)"))
        assertTrue(ReferenceGeometry.describe(model, segment).startsWith("segment AB:"))
        assertNull(ReferenceGeometry.slope(ReferenceGeometry.Point(0.0, 0.0), ReferenceGeometry.Point(0.0, 2.0)))
        assertEquals("undefined", ReferenceGeometry.formatNumber(null))
        assertTrue(b.id.startsWith("p"))
    }

    @Test
    fun `geometry circles polygons and circumcircles report the plugin values`() {
        val (base, points) = segmentModel()
        val (a, b, _) = points
        val circle = ReferenceGeometry.addCircle(base, a.id, b.id, "C")
        val circleMeasures = ReferenceGeometry.measure(circle.model, circle.obj)
        assertTrue(circleMeasures.contains("radius 5"))
        assertTrue(circleMeasures.contains("circumference 31.415927"))
        assertTrue(circleMeasures.contains("area 78.539816"))
        val c = ReferenceGeometry.addPoint(circle.model, 3.0, 0.0, "C")
        val polygon = ReferenceGeometry.addPolygon(c.model, listOf(a.id, b.id, c.obj.id), "T")
        val polygonMeasures = ReferenceGeometry.measure(polygon.model, polygon.obj)
        assertTrue(polygonMeasures.contains("vertices 3"))
        assertTrue(polygonMeasures.contains("perimeter 12"))
        assertTrue(polygonMeasures.contains("area 6"))

        val origin = ReferenceGeometry.addPoint(ReferenceGeometry.createModel(), 0.0, 0.0).let { it.model to it.obj }
        val p4 = ReferenceGeometry.addPoint(origin.first, 4.0, 0.0)
        val p3 = ReferenceGeometry.addPoint(p4.model, 0.0, 3.0)
        val circum = ReferenceGeometry.addCircumcircle(p3.model, origin.second.id, p4.obj.id, p3.obj.id)
        val resolved = ReferenceGeometry.resolveObject(circum.model, circum.obj)!!
        assertEquals(2.0, resolved.center!!.x, 1e-12)
        assertEquals(1.5, resolved.center.y, 1e-12)
        assertEquals(2.5, resolved.radius, 1e-12)
    }

    @Test
    fun `geometry degenerate primitives are refused and dependents are removed`() {
        val (model, points) = segmentModel()
        val (a, _, segment) = points
        val b = model.objects.first { it.label == "B" }
        assertEquals(
            "A segment needs two different points.",
            assertThrows(ReferenceGeometry.GeometryException::class.java) {
                ReferenceGeometry.addSegment(model, a.id, a.id)
            }.message,
        )
        assertEquals(
            "A polygon needs at least three points.",
            assertThrows(ReferenceGeometry.GeometryException::class.java) {
                ReferenceGeometry.addPolygon(model, listOf(a.id, b.id))
            }.message,
        )
        assertEquals(
            "Point x must be a finite number.",
            assertThrows(ReferenceGeometry.GeometryException::class.java) {
                ReferenceGeometry.addPoint(model, Double.NaN, 0.0)
            }.message,
        )
        assertEquals(
            "A circle needs a radius point away from its centre.",
            assertThrows(ReferenceGeometry.GeometryException::class.java) {
                ReferenceGeometry.addCircle(model, a.id, a.id)
            }.message,
        )
        val removed = ReferenceGeometry.remove(model, a.id)
        assertTrue(removed.ok)
        assertEquals(2, removed.removed)
        assertNull(ReferenceGeometry.objectById(removed.model, segment.id))
        assertNotNull(ReferenceGeometry.objectById(removed.model, b.id))
        assertFalse(ReferenceGeometry.remove(model, "missing").ok)
    }

    @Test
    fun `geometry dependent constructions resolve and refuse degeneracy`() {
        var model = ReferenceGeometry.createModel()
        val a = ReferenceGeometry.addPoint(model, 0.0, 0.0, "A").also { model = it.model }
        val b = ReferenceGeometry.addPoint(model, 4.0, 0.0, "B").also { model = it.model }
        val c = ReferenceGeometry.addPoint(model, 0.0, 3.0, "C").also { model = it.model }
        val midpoint = ReferenceGeometry.addMidpoint(model, a.obj.id, b.obj.id).also { model = it.model }
        assertEquals(ReferenceGeometry.Point(2.0, 0.0), ReferenceGeometry.pointOf(model, midpoint.obj.id))
        val ab = ReferenceGeometry.addLine(model, a.obj.id, b.obj.id).also { model = it.model }
        val ac = ReferenceGeometry.addLine(model, a.obj.id, c.obj.id).also { model = it.model }
        val crossing = ReferenceGeometry.addIntersection(model, ab.obj.id, ac.obj.id).also { model = it.model }
        assertEquals(0.0, ReferenceGeometry.pointOf(model, crossing.obj.id).x, 1e-12)
        assertEquals(0.0, ReferenceGeometry.pointOf(model, crossing.obj.id).y, 1e-12)
        val parallel = ReferenceGeometry.addParallel(model, c.obj.id, ab.obj.id).also { model = it.model }
        assertEquals(3.0, ReferenceGeometry.resolveObject(model, parallel.obj)!!.b!!.y, 0.0)
        val perpendicular = ReferenceGeometry.addPerpendicular(model, c.obj.id, ab.obj.id).also { model = it.model }
        assertEquals(0.0, ReferenceGeometry.resolveObject(model, perpendicular.obj)!!.b!!.x, 0.0)
        val bisector = ReferenceGeometry.addPerpendicularBisector(model, a.obj.id, b.obj.id).also { model = it.model }
        assertEquals(ReferenceGeometry.Point(2.0, 0.0), ReferenceGeometry.resolveObject(model, bisector.obj)!!.a)
        val angle = ReferenceGeometry.addAngleBisector(model, a.obj.id, b.obj.id, c.obj.id).also { model = it.model }
        val anglePoint = ReferenceGeometry.resolveObject(model, angle.obj)!!.b!!
        assertTrue(anglePoint.x > 0 && anglePoint.y > 0)

        val d = ReferenceGeometry.addPoint(model, 8.0, 0.0, "D")
        assertEquals(
            "Those three points are collinear; there is no circle through them.",
            assertThrows(ReferenceGeometry.GeometryException::class.java) {
                ReferenceGeometry.addCircumcircle(d.model, a.obj.id, b.obj.id, d.obj.id)
            }.message,
        )
        assertEquals(
            "The angle is straight; its bisector is not unique.",
            assertThrows(ReferenceGeometry.GeometryException::class.java) {
                val left = ReferenceGeometry.addPoint(model, -3.0, 0.0, "L")
                ReferenceGeometry.addAngleBisector(left.model, a.obj.id, b.obj.id, left.obj.id)
            }.message,
        )
    }

    @Test
    fun `geometry transformations use the plugin values and reject zero dilation`() {
        var model = ReferenceGeometry.createModel()
        val point = ReferenceGeometry.addPoint(model, 2.0, 3.0, "P").also { model = it.model }
        val translated = ReferenceGeometry.addTransform(model, point.obj.id, "translate", mapOf("dx" to 1.0, "dy" to -1.0)).also { model = it.model }
        assertEquals(ReferenceGeometry.Point(3.0, 2.0), ReferenceGeometry.pointOf(model, translated.obj.id))
        val rotated = ReferenceGeometry.addTransform(model, point.obj.id, "rotate", mapOf("degrees" to 90.0)).also { model = it.model }
        val rotatedPoint = ReferenceGeometry.pointOf(model, rotated.obj.id)
        assertEquals(-3.0, rotatedPoint.x, 1e-9)
        assertEquals(2.0, rotatedPoint.y, 1e-9)
        val reflectedX = ReferenceGeometry.addTransform(model, point.obj.id, "reflectX", emptyMap()).also { model = it.model }
        assertEquals(ReferenceGeometry.Point(2.0, -3.0), ReferenceGeometry.pointOf(model, reflectedX.obj.id))
        val reflectedY = ReferenceGeometry.addTransform(model, point.obj.id, "reflectY", emptyMap()).also { model = it.model }
        assertEquals(ReferenceGeometry.Point(-2.0, 3.0), ReferenceGeometry.pointOf(model, reflectedY.obj.id))
        val dilated = ReferenceGeometry.addTransform(model, point.obj.id, "dilate", mapOf("factor" to 2.0)).also { model = it.model }
        assertEquals(ReferenceGeometry.Point(4.0, 6.0), ReferenceGeometry.pointOf(model, dilated.obj.id))
        val other = ReferenceGeometry.addPoint(model, 4.0, 3.0).also { model = it.model }
        val segment = ReferenceGeometry.addSegment(model, point.obj.id, other.obj.id).also { model = it.model }
        val moved = ReferenceGeometry.addTransform(model, segment.obj.id, "translate", mapOf("dx" to 1.0, "dy" to 1.0)).also { model = it.model }
        assertEquals(ReferenceGeometry.Point(3.0, 4.0), ReferenceGeometry.resolveObject(moved.model, moved.obj)!!.a)
        assertEquals(
            "Translation x must be a finite number.",
            assertThrows(ReferenceGeometry.GeometryException::class.java) {
                ReferenceGeometry.addTransform(model, point.obj.id, "translate", mapOf("dx" to Double.NaN, "dy" to 0.0))
            }.message,
        )
        assertEquals(
            "A dilation cannot use a factor of 0.",
            assertThrows(ReferenceGeometry.GeometryException::class.java) {
                ReferenceGeometry.addTransform(model, point.obj.id, "dilate", mapOf("factor" to 0.0))
            }.message,
        )
        val removed = ReferenceGeometry.remove(model, point.obj.id)
        assertNull(ReferenceGeometry.objectById(removed.model, translated.obj.id))
    }

    @Test
    fun `geometry normalization caps at two hundred objects and keeps valid rows`() {
        var model = ReferenceGeometry.createModel()
        repeat(ReferenceGeometry.MAX_OBJECTS) { index ->
            val result = ReferenceGeometry.addPoint(model, index.toDouble(), 0.0)
            model = result.model
        }
        assertEquals(ReferenceGeometry.MAX_OBJECTS, model.objects.size)
        assertEquals(
            "A geometry drawing can have at most ${ReferenceGeometry.MAX_OBJECTS} objects.",
            assertThrows(ReferenceGeometry.GeometryException::class.java) {
                ReferenceGeometry.addPoint(model, 201.0, 0.0)
            }.message,
        )
        val restored = ReferenceGeometry.normalizeModel(
            listOf(
                ReferenceGeometry.Obj("p1", "point", x = 1.0, y = 2.0),
                ReferenceGeometry.Obj("bad", "triangle"),
            ),
            9,
        )
        assertEquals(1, restored.objects.size)
        assertEquals(9, restored.nextId)
        val summary = ReferenceGeometry.summary(ReferenceGeometry.normalizeModel(listOf(
            ReferenceGeometry.Obj("p1", "point", x = 1.0, y = 2.0),
            ReferenceGeometry.Obj("g2", "segment", points = listOf("p1", "p2")),
        )))
        assertEquals("Geometry drawing with 2 objects: 1 point, 1 segment.", summary)
    }

    @Test
    fun `3d explicit surfaces render deterministically inside the pixel cap`() {
        val surface = ReferenceGraph3D.compileSurface("z = x^2 + y^2", "explicit")
        assertEquals("explicit", surface.mode)
        val image = ReferenceGraph3D.renderSurface(surface, 48, 32, stepsInput = 40)
        assertEquals(48, image.width)
        assertEquals(32, image.height)
        assertEquals(48 * 32 * 4, image.rgba.size)
        assertTrue(image.hits > 0)
        assertTrue(image.summary.startsWith("3D explicit surface z = x^2 + y^2 with"))
        val again = ReferenceGraph3D.renderSurface(surface, 48, 32, stepsInput = 40)
        assertTrue(image.rgba.contentEquals(again.rgba))
        assertEquals(
            "That 3D image is too large; the limit is ${ReferenceGraph3D.MAX_PIXELS} pixels.",
            assertThrows(ReferenceGraph.GraphException::class.java) {
                ReferenceGraph3D.renderSurface(surface, 640, 400)
            }.message,
        )
        assertEquals(
            "Enter a 3D expression.",
            assertThrows(ReferenceGraph.GraphException::class.java) {
                ReferenceGraph3D.compileSurface("", "explicit")
            }.message,
        )
        assertEquals(80000, ReferenceGraph3D.MAX_PIXELS)
    }

    @Test
    fun `3d bounds camera projection and point parsing are finite and bounded`() {
        assertEquals(ReferenceGraph3D.DEFAULT_BOUNDS, ReferenceGraph3D.normalizeBounds(ReferenceGraph3D.Bounds(1.0, 1.0, 0.0, 1.0, 0.0, 1.0)))
        val camera = ReferenceGraph3D.normalizeCamera(ReferenceGraph3D.Camera(0.0, 0.0, 10.0))
        assertEquals(10.0, camera.distance, 0.0)
        assertEquals(1.45, ReferenceGraph3D.normalizeCamera(ReferenceGraph3D.Camera(0.0, 4.0, 1.0)).pitch, 0.0)
        assertEquals(2.0, ReferenceGraph3D.normalizeCamera(ReferenceGraph3D.Camera(0.0, 0.0, 1.0)).distance, 0.0)
        val center = ReferenceGraph3D.projectPoint(ReferenceGraph3D.Point3(0.0, 0.0, 0.0), camera, 200, 100)!!
        assertEquals(100.0, center.x, 1e-9)
        assertEquals(50.0, center.y, 1e-9)
        assertNull(ReferenceGraph3D.projectPoint(ReferenceGraph3D.Point3(10.0, 0.0, 0.0), ReferenceGraph3D.Camera(0.0, 0.0, 2.0), 200, 100))
        assertEquals(
            listOf(ReferenceGraph3D.Point3(1.0, 2.0, 3.0), ReferenceGraph3D.Point3(-1.0, 0.0, 2.0)),
            ReferenceGraph3D.parsePoints("1, 2, 3; -1 0 2"),
        )
        assertEquals(
            "Point \"1, 2\" needs three finite coordinates.",
            assertThrows(ReferenceGraph.GraphException::class.java) { ReferenceGraph3D.parsePoints("1, 2") }.message,
        )
    }

    @Test
    fun `3d implicit surfaces render and an empty box stays transparent`() {
        val surface = ReferenceGraph3D.compileSurface("x^2 + y^2 + z^2 = 9", "implicit")
        assertEquals("implicit", surface.mode)
        assertEquals(0.0, surface.fn(ReferenceGraph3D.Point3(3.0, 0.0, 0.0)), 1e-12)
        assertEquals(-9.0, surface.fn(ReferenceGraph3D.Point3(0.0, 0.0, 0.0)), 1e-12)
        val image = ReferenceGraph3D.renderSurface(surface, 48, 32, stepsInput = 40)
        assertTrue(image.hits > 0)
        val empty = ReferenceGraph3D.renderSurface(
            surface,
            48,
            32,
            ReferenceGraph3D.Bounds(-0.5, 0.5, -0.5, 0.5, -0.5, 0.5),
            stepsInput = 40,
        )
        assertEquals(0, empty.hits)
        assertTrue(empty.rgba.all { it.toInt() == 0 })
        assertEquals(
            "An implicit 3D surface needs one equals sign, like x^2 + y^2 + z^2 = 9.",
            assertThrows(ReferenceGraph.GraphException::class.java) {
                ReferenceGraph3D.compileSurface("x^2 + y^2 + z^2", "implicit")
            }.message,
        )
        assertEquals(
            "An implicit 3D surface needs one equals sign, like x^2 + y^2 + z^2 = 9.",
            assertThrows(ReferenceGraph.GraphException::class.java) {
                ReferenceGraph3D.compileSurface("x^2 = y^2 = z^2", "implicit")
            }.message,
        )
    }

    @Test
    fun `3d curves sample with the plugin limits and LOD levels`() {
        val curve = ReferenceGraph3D.compileCurve("(cos(t), sin(t), t / 3)")
        val sample = ReferenceGraph3D.sampleCurve(curve, 0.0, PI * 2, 8)
        assertEquals(9, sample.points.size)
        assertEquals(1.0, sample.points.first()!!.x, 1e-12)
        assertEquals(0.0, sample.points.first()!!.z, 1e-12)
        assertEquals(400, ReferenceGraph3D.MAX_CURVE_SAMPLES)
        assertEquals(8, ReferenceGraph3D.MAX_CURVES)
        assertEquals(listOf("draft", "balanced", "high"), ReferenceGraph3D.LOD_LEVELS.map { it.name })
        assertEquals(36, ReferenceGraph3D.lodSettings("draft").steps)
        assertEquals(64, ReferenceGraph3D.lodSettings("junk").steps)
        assertEquals(120, ReferenceGraph3D.lodSettings("HIGH").steps)
        assertEquals(300, ReferenceGraph3D.lodSettings("high").samples)
        assertEquals(400, ReferenceGraph3D.sampleCurve(curve, 0.0, 1.0, 9999).samples)
        assertEquals(
            "A 3D curve needs a finite start below its end.",
            assertThrows(ReferenceGraph.GraphException::class.java) {
                ReferenceGraph3D.sampleCurve(curve, 2.0, 1.0, 8)
            }.message,
        )
        assertEquals("#ffd166", ReferenceGraph3D.normalizeCurveColor("nope"))
        assertEquals("#abcdef", ReferenceGraph3D.normalizeCurveColor("#ABCDEF"))
        assertEquals("1 3D curve at draft detail.", ReferenceGraph3D.curveSummary(listOf(curve), "draft"))
    }

    @Test
    fun `3d audio trace is bounded to forty eight notes`() {
        val points = (0 until 48).map { ReferenceGraph3D.Point3(it.toDouble(), 0.0, it.toDouble()) }
        val trace = ReferenceGraph3DAudio.buildTrace(emptyList(), points)
        assertTrue(trace.ok)
        assertEquals(ReferenceGraph3DAudio.MAX_EVENTS, trace.events.size)
        assertEquals(180.0, trace.events.first().frequency, 1e-9)
        assertEquals(900.0, trace.events.last().frequency, 1e-9)
        assertEquals(0.0, trace.events.first().whenSeconds, 0.0)
        assertTrue(trace.summary.startsWith("Audio trace with 48 notes over"))
        assertTrue(ReferenceGraph3DAudio.renderPcm(trace).isNotEmpty())
        assertEquals(ReferenceGraph3DAudio.renderPcm(trace).size * 2, ReferenceGraph3DAudio.renderStereoPcm(trace).size)
        val empty = ReferenceGraph3DAudio.buildTrace(emptyList(), emptyList())
        assertFalse(empty.ok)
        assertEquals("empty", empty.reason)
        assertEquals("Add a 3D curve or point before playing an audio trace.", empty.message)
        assertEquals(48, ReferenceGraph3DAudio.normalizeOptions(ReferenceGraph3DAudio.Options(maxEvents = 999)).maxEvents)
        assertEquals(4, ReferenceGraph3DAudio.normalizeOptions(ReferenceGraph3DAudio.Options(maxEvents = 1)).maxEvents)
    }

    @Test
    fun `3d print document refuses a missing image and escapes expressions`() {
        val bad = ReferenceGraph3DExport.printDocument("", listOf("z = x"))
        assertFalse(bad.ok)
        assertEquals("canvas", bad.reason)
        assertEquals("The 3D canvas did not produce an image to print.", bad.message)
        val empty = ReferenceGraph3DExport.printDocument("data:image/png;base64,AA==", emptyList())
        assertFalse(empty.ok)
        assertEquals("empty", empty.reason)
        val doc = ReferenceGraph3DExport.printDocument("data:image/png;base64,AA==", listOf("z = x < y"), "one surface", "Title")
        assertTrue(doc.ok)
        assertTrue(doc.html.contains("<code>z = x &lt; y</code>"))
        assertTrue(doc.html.contains("<p>one surface</p>"))
        assertEquals("3D view with 1 curve and 2 points.", ReferenceGraph3DExport.printSummary(1, 2))
    }

    @Test
    fun `vector field settings clamp to the plugin limits and sample the grid centre`() {
        val settings = ReferenceVectorField.normalizeSettings(
            ReferenceVectorField.Settings(
                xMin = 10.0, xMax = -10.0, yMin = 1.0, yMax = 2.0,
                density = 99, scale = 9.0, streamlineLength = 2, color = "bad",
            )
        )
        assertEquals(-6.0, settings.xMin, 0.0)
        assertEquals(6.0, settings.xMax, 0.0)
        assertEquals(25, settings.density)
        assertEquals(3.0, settings.scale, 0.0)
        assertEquals(12, settings.streamlineLength)
        assertEquals("#5b8def", settings.color)
        val field = ReferenceVectorField.compileField("-y", "x")
        val sample = ReferenceVectorField.sampleField(field, ReferenceVectorField.Settings(density = 5))
        assertEquals(25, sample.vectors.size)
        assertEquals(-4.8, sample.vectors.first().x, 1e-12)
        val summary = ReferenceVectorField.fieldSummary(sample)
        assertTrue(summary.startsWith("Vector field with 25 sampled vectors from (-6, -6) to (6, 6)"))
        assertTrue(summary.contains("magnitude runs from"))
        assertEquals(
            "A vector field needs both P(x, y) and Q(x, y).",
            assertThrows(ReferenceGraph.GraphException::class.java) {
                ReferenceVectorField.compileField("", "x")
            }.message,
        )
    }

    @Test
    fun `vector arrows normalize or scale by magnitude and streamlines stay bounded`() {
        val field = ReferenceVectorField.compileField("1", "0")
        val normalized = ReferenceVectorField.sampleField(field, ReferenceVectorField.Settings(density = 5, normalize = true, scale = 0.8))
        val arrows = ReferenceVectorField.quiverArrows(normalized)
        assertEquals(25, arrows.size)
        val length = kotlin.math.hypot(arrows.first().endX - arrows.first().x, arrows.first().endY - arrows.first().y)
        assertTrue(length > 0.5)
        assertEquals(0.0, arrows.first().endY - arrows.first().y, 1e-12)
        val scaled = ReferenceVectorField.quiverArrows(
            ReferenceVectorField.sampleField(field, ReferenceVectorField.Settings(density = 5, normalize = false, scale = 0.8))
        )
        val scaledLength = kotlin.math.hypot(scaled.first().endX - scaled.first().x, scaled.first().endY - scaled.first().y)
        assertTrue(scaledLength > 0)
        val stream = ReferenceVectorField.buildStreamlines(field, ReferenceVectorField.Settings(density = 5, streamlineLength = 80))
        assertTrue(stream.lines.isNotEmpty())
        assertTrue(stream.seeds <= ReferenceVectorField.MAX_STREAMLINE_SEEDS)
        assertTrue(stream.lines.all { it.size <= 161 })
        assertTrue(stream.lines.first().first().x <= stream.lines.first().last().x)
        assertEquals(25, ReferenceVectorField.MAX_GRID)
        assertEquals(16, ReferenceVectorField.MAX_STREAMLINE_SEEDS)
        assertEquals(160, ReferenceVectorField.MAX_STREAMLINE_STEPS)
    }
}
