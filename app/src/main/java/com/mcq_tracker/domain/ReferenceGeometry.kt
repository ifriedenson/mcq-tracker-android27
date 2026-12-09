package com.mcq_tracker.domain

import java.math.BigDecimal
import java.math.MathContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

/**
 * Port of `src/geometry.js`: the local Euclidean drawing model behind the
 * Reference Geometry tab. Objects are plain records with stable ids, and
 * dependent constructions resolve from their sources on every read.
 */
object ReferenceGeometry {
    const val MAX_OBJECTS = 200
    val COLORS = listOf("#5b8def", "#e5534b", "#2ea043", "#d29922", "#a371f7", "#39c5cf")

    data class Point(val x: Double, val y: Double)
    data class View(val xMin: Double = -10.0, val xMax: Double = 10.0, val yMin: Double = -10.0, val yMax: Double = 10.0)
    data class Model(val objects: List<Obj> = emptyList(), val nextId: Int = 1)
    data class AddResult(val model: Model, val obj: Obj)

    data class Obj(
        val id: String,
        val type: String,
        val x: Double = Double.NaN,
        val y: Double = Double.NaN,
        val points: List<String> = emptyList(),
        val sources: List<String> = emptyList(),
        val line: String? = null,
        val source: String? = null,
        val kind: String? = null,
        val params: Map<String, Double> = emptyMap(),
        val through: Point? = null,
        val direction: Point? = null,
        val center: Point? = null,
        val radius: Double = Double.NaN,
        val label: String = "",
    )

    data class Resolved(
        val type: String,
        val id: String,
        val label: String,
        val point: Point? = null,
        val a: Point? = null,
        val b: Point? = null,
        val center: Point? = null,
        val through: Point? = null,
        val radius: Double = Double.NaN,
        val points: List<Point> = emptyList(),
    )

    class GeometryException(message: String) : Exception(message)

    /** Maps one of the plugin's error sentences to a stable code for the UI. */
    fun codeFor(message: String): String = when {
        message.endsWith("must be a finite number.") -> "finite"
        message.startsWith("A geometry drawing can have at most") -> "max_objects"
        message.startsWith("The geometry object id") -> "duplicate_id"
        message.endsWith("must be an existing point.") -> "existing_point"
        message.contains("needs two different points") -> "two_points"
        message.contains("different direction point") -> "direction"
        message.contains("radius point away from its centre") -> "circle_radius"
        message.startsWith("A polygon") -> "polygon"
        message.contains("do not intersect") -> "intersect"
        message.contains("Choose an existing object") -> "transform"
        message.contains("Choose a translation") -> "transform"
        message.startsWith("Unknown transformation") -> "transform"
        message.contains("cannot be transformed") -> "transform"
        message.contains("dilation") -> "transform"
        message.contains("collinear") -> "collinear"
        message.contains("must be a line, ray or segment") -> "source"
        message.contains("cannot depend on itself") -> "recursive"
        message.contains("is not a point") -> "not_point"
        else -> "other"
    }

    /** Type counts for the drawing summary, sorted by type. */
    fun summaryCounts(model: Model): List<Pair<String, Int>> =
        model.objects.groupingBy { it.type }.eachCount().toSortedMap().map { it.key to it.value }

    /** Measurements for one object, or null when the object no longer resolves. */
    fun measureTexts(model: Model, objectValue: Obj): List<String>? =
        if (resolveObject(model, objectValue) == null) null else measure(model, objectValue)

    fun objectName(objectValue: Obj): String =
        if (objectValue.label.isNotEmpty()) "${objectValue.type} ${objectValue.label}" else objectValue.type

    private fun finite(value: Double, label: String): Double {
        if (!value.isFinite()) throw GeometryException("$label must be a finite number.")
        return value
    }

    fun createModel(): Model = Model()

    fun objectById(model: Model, id: String?): Obj? = model.objects.firstOrNull { it.id == id }

    fun addObject(model: Model, objectIn: Obj): AddResult {
        if (model.objects.size >= MAX_OBJECTS) {
            throw GeometryException("A geometry drawing can have at most $MAX_OBJECTS objects.")
        }
        var copy = objectIn
        var next = model.nextId
        if (copy.id.isEmpty()) {
            val prefix = if (copy.type == "point") "p" else "g"
            var candidate: String
            do {
                candidate = "$prefix${next++}"
            } while (objectById(model, candidate) != null)
            copy = copy.copy(id = candidate)
        }
        if (objectById(model, copy.id) != null) {
            throw GeometryException("The geometry object id ${copy.id} is already used.")
        }
        return AddResult(model.copy(objects = model.objects + copy, nextId = next), copy)
    }

    fun addPoint(model: Model, x: Double, y: Double, label: String = ""): AddResult =
        addObject(model, Obj(id = "", type = "point", x = finite(x, "Point x"), y = finite(y, "Point y"), label = label.trim()))

    private fun requirePoint(model: Model, id: String, label: String): Obj {
        val objectValue = objectById(model, id)
        if (objectValue == null || objectValue.type != "point") {
            throw GeometryException("$label must be an existing point.")
        }
        return objectValue
    }

    fun addSegment(model: Model, a: String, b: String, label: String = ""): AddResult {
        requirePoint(model, a, "The first endpoint")
        requirePoint(model, b, "The second endpoint")
        if (a == b) throw GeometryException("A segment needs two different points.")
        return addObject(model, Obj("", "segment", points = listOf(a, b), label = label.trim()))
    }

    fun addLine(model: Model, a: String, b: String, label: String = ""): AddResult {
        requirePoint(model, a, "The first line point")
        requirePoint(model, b, "The second line point")
        if (a == b) throw GeometryException("A line needs two different points.")
        return addObject(model, Obj("", "line", points = listOf(a, b), label = label.trim()))
    }

    fun addRay(model: Model, origin: String, through: String, label: String = ""): AddResult {
        requirePoint(model, origin, "The ray origin")
        requirePoint(model, through, "The ray direction point")
        if (origin == through) throw GeometryException("A ray needs a different direction point.")
        return addObject(model, Obj("", "ray", points = listOf(origin, through), label = label.trim()))
    }

    fun addCircle(model: Model, center: String, through: String, label: String = ""): AddResult {
        requirePoint(model, center, "The circle centre")
        requirePoint(model, through, "The circle radius point")
        val c = pointOf(model, center)
        val p = pointOf(model, through)
        if (c.x == p.x && c.y == p.y) {
            throw GeometryException("A circle needs a radius point away from its centre.")
        }
        return addObject(model, Obj("", "circle", points = listOf(center, through), label = label.trim()))
    }

    fun addPolygon(model: Model, pointIds: List<String>, label: String = ""): AddResult {
        val ids = pointIds.map { it.trim() }
        if (ids.size < 3) throw GeometryException("A polygon needs at least three points.")
        if (ids.toSet().size != ids.size) throw GeometryException("A polygon cannot repeat a point.")
        for (id in ids) requirePoint(model, id, "Every polygon vertex")
        return addObject(model, Obj("", "polygon", points = ids, label = label.trim()))
    }

    fun addMidpoint(model: Model, a: String, b: String, label: String = ""): AddResult {
        requirePoint(model, a, "The first midpoint point")
        requirePoint(model, b, "The second midpoint point")
        if (a == b) throw GeometryException("A midpoint needs two different points.")
        return addObject(model, Obj("", "midpoint", points = listOf(a, b), label = label.trim()))
    }

    fun addIntersection(model: Model, first: String, second: String, label: String = ""): AddResult {
        if (intersectionPoints(model, first, second).isEmpty()) {
            throw GeometryException("These objects do not intersect.")
        }
        return addObject(model, Obj("", "intersection", sources = listOf(first, second), label = label.trim()))
    }

    private fun directionOf(model: Model, lineId: String): Point {
        val line = lineOf(model, lineId)
        val dx = line.second.x - line.first.x
        val dy = line.second.y - line.first.y
        val length = hypot(dx, dy)
        if (!(length > 0)) throw GeometryException("A constructed line needs two different points.")
        return Point(dx / length, dy / length)
    }

    fun addParallel(model: Model, pointId: String, lineId: String, label: String = ""): AddResult {
        requirePoint(model, pointId, "The parallel point")
        val direction = directionOf(model, lineId)
        return addObject(model, Obj("", "parallel", points = listOf(pointId), line = lineId, direction = direction, label = label.trim()))
    }

    fun addPerpendicular(model: Model, pointId: String, lineId: String, label: String = ""): AddResult {
        requirePoint(model, pointId, "The perpendicular point")
        val direction = directionOf(model, lineId)
        return addObject(
            model,
            Obj("", "perpendicular", points = listOf(pointId), line = lineId, direction = Point(-direction.y, direction.x), label = label.trim()),
        )
    }

    fun addPerpendicularBisector(model: Model, a: String, b: String, label: String = ""): AddResult {
        requirePoint(model, a, "The first bisector point")
        requirePoint(model, b, "The second bisector point")
        val first = pointOf(model, a)
        val second = pointOf(model, b)
        val center = midpoint(first, second)
        val dx = second.x - first.x
        val dy = second.y - first.y
        val length = hypot(dx, dy)
        if (!(length > 0)) throw GeometryException("A perpendicular bisector needs two different points.")
        return addObject(
            model,
            Obj("", "perpendicularBisector", points = listOf(a, b), through = center, direction = Point(-dy / length, dx / length), label = label.trim()),
        )
    }

    fun addAngleBisector(model: Model, vertex: String, a: String, b: String, label: String = ""): AddResult {
        requirePoint(model, vertex, "The angle vertex")
        requirePoint(model, a, "The first angle point")
        requirePoint(model, b, "The second angle point")
        val v = pointOf(model, vertex)
        val first = pointOf(model, a)
        val second = pointOf(model, b)
        val firstLength = distance(v, first)
        val secondLength = distance(v, second)
        if (!(firstLength > 0) || !(secondLength > 0)) {
            throw GeometryException("An angle bisector needs two points away from the vertex.")
        }
        val dx = (first.x - v.x) / firstLength + (second.x - v.x) / secondLength
        val dy = (first.y - v.y) / firstLength + (second.y - v.y) / secondLength
        val length = hypot(dx, dy)
        if (!(length > 1e-10)) throw GeometryException("The angle is straight; its bisector is not unique.")
        return addObject(
            model,
            Obj("", "angleBisector", points = listOf(vertex, a, b), through = v, direction = Point(dx / length, dy / length), label = label.trim()),
        )
    }

    fun transformPoint(point: Point, kind: String, params: Map<String, Double>): Point = when (kind) {
        "translate" -> Point(point.x + (params["dx"] ?: 0.0), point.y + (params["dy"] ?: 0.0))
        "rotate" -> {
            val angle = (params["degrees"] ?: 0.0) * PI / 180.0
            Point(point.x * cos(angle) - point.y * sin(angle), point.x * sin(angle) + point.y * cos(angle))
        }
        "reflectX" -> Point(point.x, -point.y)
        "reflectY" -> Point(-point.x, point.y)
        "dilate" -> {
            val factor = params["factor"] ?: Double.NaN
            if (!factor.isFinite() || factor == 0.0) throw GeometryException("A dilation needs a non-zero finite factor.")
            Point(point.x * factor, point.y * factor)
        }
        else -> throw GeometryException("Unknown transformation $kind.")
    }

    fun addTransform(model: Model, source: String, kind: String, params: Map<String, Double>, label: String = ""): AddResult {
        if (objectById(model, source) == null) throw GeometryException("Choose an existing object to transform.")
        if (kind !in listOf("translate", "rotate", "reflectX", "reflectY", "dilate")) {
            throw GeometryException("Choose a translation, rotation, reflection or dilation.")
        }
        val checked = mutableMapOf<String, Double>()
        if (kind == "translate") {
            checked["dx"] = finite(params["dx"] ?: Double.NaN, "Translation x")
            checked["dy"] = finite(params["dy"] ?: Double.NaN, "Translation y")
        }
        if (kind == "rotate") checked["degrees"] = finite(params["degrees"] ?: Double.NaN, "Rotation angle")
        if (kind == "dilate") {
            checked["factor"] = finite(params["factor"] ?: Double.NaN, "Dilation factor")
            if (checked["factor"] == 0.0) throw GeometryException("A dilation cannot use a factor of 0.")
        }
        if (resolveObject(model, objectById(model, source)) == null) {
            throw GeometryException("That source object cannot be transformed.")
        }
        return addObject(model, Obj("", "transform", source = source, kind = kind, params = checked, label = label.trim()))
    }

    fun addCircumcircle(model: Model, a: String, b: String, c: String, label: String = ""): AddResult {
        requirePoint(model, a, "The first circle point")
        requirePoint(model, b, "The second circle point")
        requirePoint(model, c, "The third circle point")
        val first = pointOf(model, a)
        val second = pointOf(model, b)
        val third = pointOf(model, c)
        val determinant = 2 * (first.x * (second.y - third.y) + second.x * (third.y - first.y) + third.x * (first.y - second.y))
        if (abs(determinant) < 1e-10) {
            throw GeometryException("Those three points are collinear; there is no circle through them.")
        }
        val firstSq = first.x * first.x + first.y * first.y
        val secondSq = second.x * second.x + second.y * second.y
        val thirdSq = third.x * third.x + third.y * third.y
        val center = Point(
            (firstSq * (second.y - third.y) + secondSq * (third.y - first.y) + thirdSq * (first.y - second.y)) / determinant,
            (firstSq * (third.x - second.x) + secondSq * (first.x - third.x) + thirdSq * (second.x - first.x)) / determinant,
        )
        return addObject(
            model,
            Obj("", "circumcircle", points = listOf(a, b, c), center = center, radius = distance(center, first), label = label.trim()),
        )
    }

    private fun lineOf(model: Model, id: String): Pair<Point, Point> {
        val objectValue = objectById(model, id)
        if (objectValue == null || objectValue.type !in listOf("segment", "line", "ray")) {
            throw GeometryException("${id.ifEmpty { "The object" }} must be a line, ray or segment.")
        }
        return pointOf(model, objectValue.points[0]) to pointOf(model, objectValue.points[1])
    }

    private fun intersectLines(first: Pair<Point, Point>, second: Pair<Point, Point>): List<Point> {
        val denominator = (first.first.x - first.second.x) * (second.first.y - second.second.y) -
            (first.first.y - first.second.y) * (second.first.x - second.second.x)
        if (abs(denominator) < 1e-10) return emptyList()
        val a = first.first.x * first.second.y - first.first.y * first.second.x
        val b = second.first.x * second.second.y - second.first.y * second.second.x
        val x = (a * (second.first.x - second.second.x) - (first.first.x - first.second.x) * b) / denominator
        val y = (a * (second.first.y - second.second.y) - (first.first.y - first.second.y) * b) / denominator
        return listOf(Point(x, y))
    }

    private fun intersectLineCircle(line: Pair<Point, Point>, circle: Resolved): List<Point> {
        val dx = line.second.x - line.first.x
        val dy = line.second.y - line.first.y
        val fx = line.first.x - circle.center!!.x
        val fy = line.first.y - circle.center.y
        val a = dx * dx + dy * dy
        if (!(a > 0)) return emptyList()
        val b = 2 * (fx * dx + fy * dy)
        val c = fx * fx + fy * fy - circle.radius * circle.radius
        val discriminant = b * b - 4 * a * c
        if (discriminant < -1e-10) return emptyList()
        val root = kotlin.math.sqrt(max(0.0, discriminant))
        val values = if (abs(root) < 1e-10) listOf(-b / (2 * a)) else listOf((-b - root) / (2 * a), (-b + root) / (2 * a))
        return values.map { t -> Point(line.first.x + t * dx, line.first.y + t * dy) }
    }

    private fun intersectCircles(first: Resolved, second: Resolved): List<Point> {
        val dx = second.center!!.x - first.center!!.x
        val dy = second.center.y - first.center.y
        val distance = hypot(dx, dy)
        if (distance < 1e-10 || distance > first.radius + second.radius + 1e-10 ||
            distance < abs(first.radius - second.radius) - 1e-10
        ) return emptyList()
        val along = (first.radius * first.radius - second.radius * second.radius + distance * distance) / (2 * distance)
        val height = kotlin.math.sqrt(max(0.0, first.radius * first.radius - along * along))
        val base = Point(first.center.x + (along * dx) / distance, first.center.y + (along * dy) / distance)
        if (height < 1e-10) return listOf(base)
        return listOf(
            Point(base.x - (height * dy) / distance, base.y + (height * dx) / distance),
            Point(base.x + (height * dy) / distance, base.y - (height * dx) / distance),
        )
    }

    fun intersectionPoints(model: Model, firstId: String, secondId: String): List<Point> {
        val first = resolveObject(model, objectById(model, firstId)) ?: return emptyList()
        val second = resolveObject(model, objectById(model, secondId)) ?: return emptyList()
        val lineTypes = listOf("line", "ray", "segment")
        if (first.type in lineTypes && second.type in lineTypes) {
            return intersectLines(first.a!! to first.b!!, second.a!! to second.b!!)
        }
        if (first.type in lineTypes && second.type == "circle") {
            return intersectLineCircle(first.a!! to first.b!!, second)
        }
        if (first.type == "circle" && second.type in lineTypes) {
            return intersectLineCircle(second.a!! to second.b!!, first)
        }
        if (first.type == "circle" && second.type == "circle") return intersectCircles(first, second)
        return emptyList()
    }

    /** Resolve any point-like object, including dependent constructions. */
    fun pointOf(model: Model, id: String, seen: MutableSet<String> = mutableSetOf()): Point {
        val objectValue = objectById(model, id) ?: throw GeometryException("The point $id does not exist.")
        if (!seen.add(id)) throw GeometryException("A geometry construction cannot depend on itself.")
        if (objectValue.type == "point") return Point(objectValue.x, objectValue.y)
        if (objectValue.type == "midpoint") {
            val a = pointOf(model, objectValue.points[0], seen)
            val b = pointOf(model, objectValue.points[1], seen)
            return midpoint(a, b)
        }
        if (objectValue.type == "intersection") {
            val hits = intersectionPoints(model, objectValue.sources[0], objectValue.sources[1])
            if (hits.isEmpty()) throw GeometryException("These objects do not intersect.")
            return hits[0]
        }
        if (objectValue.type == "transform") {
            val resolved = resolveObject(model, objectValue)
            if (resolved != null && resolved.type == "point") return resolved.point!!
        }
        throw GeometryException("${objectValue.type} is not a point.")
    }

    fun resolveObject(model: Model, objectValue: Obj?): Resolved? {
        if (objectValue == null) return null
        if (objectValue.type == "point") {
            return Resolved("point", objectValue.id, objectValue.label, point = Point(objectValue.x, objectValue.y))
        }
        if (objectValue.type in listOf("segment", "line", "ray")) {
            return runCatching {
                Resolved(
                    objectValue.type,
                    objectValue.id,
                    objectValue.label,
                    a = pointOf(model, objectValue.points[0]),
                    b = pointOf(model, objectValue.points[1]),
                )
            }.getOrNull()
        }
        if (objectValue.type == "circle") {
            return runCatching {
                val center = pointOf(model, objectValue.points[0])
                val through = pointOf(model, objectValue.points[1])
                Resolved(
                    "circle",
                    objectValue.id,
                    objectValue.label,
                    center = center,
                    through = through,
                    radius = hypot(through.x - center.x, through.y - center.y),
                )
            }.getOrNull()
        }
        if (objectValue.type == "midpoint" || objectValue.type == "intersection") {
            return runCatching {
                Resolved("point", objectValue.id, objectValue.label, point = pointOf(model, objectValue.id))
            }.getOrNull()
        }
        if (objectValue.type == "circumcircle") {
            return Resolved(
                "circle",
                objectValue.id,
                objectValue.label,
                center = objectValue.center,
                radius = objectValue.radius,
            )
        }
        if (objectValue.type == "parallel" || objectValue.type == "perpendicular") {
            return runCatching {
                val through = pointOf(model, objectValue.points[0])
                val direction = objectValue.direction!!
                Resolved(
                    "line",
                    objectValue.id,
                    objectValue.label,
                    a = through,
                    b = Point(through.x + direction.x, through.y + direction.y),
                )
            }.getOrNull()
        }
        if (objectValue.type == "perpendicularBisector" || objectValue.type == "angleBisector") {
            val through = objectValue.through ?: return null
            val direction = objectValue.direction ?: return null
            return Resolved(
                "line",
                objectValue.id,
                objectValue.label,
                a = through,
                b = Point(through.x + direction.x, through.y + direction.y),
            )
        }
        if (objectValue.type == "transform") {
            val source = resolveObject(model, objectById(model, objectValue.source)) ?: return null
            val kind = objectValue.kind ?: return null
            return runCatching {
                when (source.type) {
                    "point" -> Resolved("point", objectValue.id, objectValue.label, point = transformPoint(source.point!!, kind, objectValue.params))
                    "segment", "line", "ray" -> Resolved(
                        source.type,
                        objectValue.id,
                        objectValue.label,
                        a = transformPoint(source.a!!, kind, objectValue.params),
                        b = transformPoint(source.b!!, kind, objectValue.params),
                    )
                    "circle" -> {
                        val center = transformPoint(source.center!!, kind, objectValue.params)
                        val through = transformPoint(source.through!!, kind, objectValue.params)
                        Resolved(
                            "circle",
                            objectValue.id,
                            objectValue.label,
                            center = center,
                            through = through,
                            radius = hypot(through.x - center.x, through.y - center.y),
                        )
                    }
                    "polygon" -> Resolved(
                        "polygon",
                        objectValue.id,
                        objectValue.label,
                        points = source.points.map { transformPoint(it, kind, objectValue.params) },
                    )
                    else -> null
                }
            }.getOrNull()
        }
        if (objectValue.type == "polygon") {
            return runCatching {
                Resolved(
                    "polygon",
                    objectValue.id,
                    objectValue.label,
                    points = objectValue.points.map { pointOf(model, it) },
                )
            }.getOrNull()
        }
        return Resolved(objectValue.type, objectValue.id, objectValue.label)
    }

    fun distance(a: Point, b: Point): Double = hypot(b.x - a.x, b.y - a.y)
    fun midpoint(a: Point, b: Point): Point = Point((a.x + b.x) / 2, (a.y + b.y) / 2)
    fun slope(a: Point, b: Point): Double? = if (a.x == b.x) null else (b.y - a.y) / (b.x - a.x)

    fun polygonArea(points: List<Point>): Double {
        var sum = 0.0
        for (index in points.indices) {
            val a = points[index]
            val b = points[(index + 1) % points.size]
            sum += a.x * b.y - b.x * a.y
        }
        return abs(sum) / 2
    }

    fun polygonPerimeter(points: List<Point>): Double {
        var total = 0.0
        for (index in points.indices) total += distance(points[index], points[(index + 1) % points.size])
        return total
    }

    fun angleAt(a: Point, vertex: Point, c: Point): Double {
        val first = atan2(a.y - vertex.y, a.x - vertex.x)
        val second = atan2(c.y - vertex.y, c.x - vertex.x)
        var degrees = (second - first) * 180 / PI
        while (degrees < 0) degrees += 360
        while (degrees > 180) degrees = 360 - degrees
        return degrees
    }

    fun formatNumber(value: Double?): String {
        if (value == null || !value.isFinite()) return "undefined"
        if (value == 0.0) return "0"
        val rounded = BigDecimal(value).round(MathContext(8)).toDouble()
        return ReferenceGraph.jsNumberToString(rounded)
    }

    fun measure(model: Model, objectValue: Obj): List<String> {
        val resolved = resolveObject(model, objectValue) ?: return emptyList()
        return when (resolved.type) {
            "point" -> listOf("x ${formatNumber(resolved.point!!.x)}", "y ${formatNumber(resolved.point!!.y)}")
            "segment" -> listOf(
                "length ${formatNumber(distance(resolved.a!!, resolved.b!!))}",
                "slope ${formatNumber(slope(resolved.a, resolved.b))}",
                "midpoint (${formatNumber(midpoint(resolved.a, resolved.b).x)}, ${formatNumber(midpoint(resolved.a, resolved.b).y)})",
            )
            "line", "ray" -> listOf("slope ${formatNumber(slope(resolved.a!!, resolved.b!!))}")
            "circle" -> listOf(
                "radius ${formatNumber(resolved.radius)}",
                "circumference ${formatNumber(2 * PI * resolved.radius)}",
                "area ${formatNumber(PI * resolved.radius * resolved.radius)}",
            )
            "polygon" -> listOf(
                "vertices ${resolved.points.size}",
                "perimeter ${formatNumber(polygonPerimeter(resolved.points))}",
                "area ${formatNumber(polygonArea(resolved.points))}",
            )
            else -> emptyList()
        }
    }

    fun describe(model: Model, objectValue: Obj): String {
        val resolved = resolveObject(model, objectValue) ?: return "Nothing to draw."
        val name = if (objectValue.label.isNotEmpty()) "${objectValue.type} ${objectValue.label}" else objectValue.type
        val measures = measure(model, objectValue)
        return "$name${if (measures.isNotEmpty()) ": ${measures.joinToString(", ")}" else ""}."
    }

    /** Pure removal, with the dependent objects and the reduced model returned together. */
    data class RemoveResult(val ok: Boolean, val removed: Int, val model: Model)

    fun remove(model: Model, id: String): RemoveResult {
        if (objectById(model, id) == null) return RemoveResult(false, 0, model)
        val removed = mutableSetOf(id)
        var changed = true
        while (changed) {
            changed = false
            for (objectValue in model.objects) {
                if (objectValue.id in removed) continue
                val refs = objectValue.points.toMutableList()
                objectValue.line?.let { refs += it }
                objectValue.source?.let { refs += it }
                refs += objectValue.sources
                if (refs.any { it in removed }) {
                    removed += objectValue.id
                    changed = true
                }
            }
        }
        return RemoveResult(true, removed.size, model.copy(objects = model.objects.filter { it.id !in removed }))
    }

    fun summary(model: Model): String {
        if (model.objects.isEmpty()) return "The geometry drawing is empty."
        val counts = model.objects.groupingBy { it.type }.eachCount()
        val parts = counts.keys.sorted().map { type ->
            val count = counts.getValue(type)
            "$count $type${if (count == 1) "" else "s"}"
        }
        return "Geometry drawing with ${model.objects.size} object${if (model.objects.size == 1) "" else "s"}: ${parts.joinToString(", ")}."
    }

    fun normalizeModel(source: List<Obj>?, sourceNextId: Int = 1): Model {
        var model = createModel()
        for (raw in source.orEmpty().take(MAX_OBJECTS)) {
            if (raw.type !in setOf(
                    "point", "segment", "line", "ray", "circle", "polygon", "midpoint", "intersection",
                    "parallel", "perpendicular", "perpendicularBisector", "angleBisector", "circumcircle", "transform",
                )
            ) continue
            if (raw.type == "point" && (!raw.x.isFinite() || !raw.y.isFinite())) continue
            try {
                model = addObject(model, raw).model
            } catch (_: Exception) {
                // Skip a damaged stored object; the rest of the drawing still loads.
            }
        }
        return model.copy(nextId = max(model.objects.size + 1, if (sourceNextId > 0) sourceNextId else 1))
    }
}
