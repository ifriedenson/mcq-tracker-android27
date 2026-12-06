package com.mcq_tracker.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.mcq_tracker.domain.ReferenceGeometry
import com.mcq_tracker.domain.ReferenceGraph
import com.mcq_tracker.domain.ReferenceGraph3D
import com.mcq_tracker.domain.ReferenceVectorField
import org.json.JSONArray
import org.json.JSONObject

@Dao
interface ReferenceStudioDao {
    @Query("SELECT * FROM reference_studio_state WHERE id = :id LIMIT 1")
    suspend fun load(id: Int): ReferenceStudioStateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(state: ReferenceStudioStateEntity)
}

data class ReferenceThreeDCurve(
    val text: String,
    val tMin: Double,
    val tMax: Double,
    val color: String,
)

data class ReferenceThreeDSnapshot(
    val mode: String = "explicit",
    val surface: String = "z = x^2 + y^2",
    val bounds: ReferenceGraph3D.Bounds = ReferenceGraph3D.DEFAULT_BOUNDS,
    val camera: ReferenceGraph3D.Camera = ReferenceGraph3D.DEFAULT_CAMERA,
    val pointsText: String = "",
    val lod: String = "balanced",
    val curves: List<ReferenceThreeDCurve> = emptyList(),
    val curveText: String = "(cos(t), sin(t), t / 3)",
    val curveColor: String = "#ffd166",
    val curveTMin: String = "0",
    val curveTMax: String = "6.283",
)

data class ReferenceVectorSnapshot(
    val p: String = "-y",
    val q: String = "x",
    val settings: ReferenceVectorField.Settings = ReferenceVectorField.Settings(),
)

/**
 * Persists the three Reference batch-5 workspaces in separate rows. The plugin
 * keeps these in its global settings; Android has no vault or per-note copy.
 */
class ReferenceStudioStore(private val dao: ReferenceStudioDao) {
    suspend fun loadGeometry(): Pair<ReferenceGeometry.Model, ReferenceGeometry.View>? {
        val text = dao.load(GEOMETRY)?.stateJson ?: return null
        return runCatching { decodeGeometry(text) }.getOrNull()
    }

    suspend fun loadThreeD(): ReferenceThreeDSnapshot? {
        val text = dao.load(THREE_D)?.stateJson ?: return null
        return runCatching { decodeThreeD(text) }.getOrNull()
    }

    suspend fun loadVector(): ReferenceVectorSnapshot? {
        val text = dao.load(VECTOR)?.stateJson ?: return null
        return runCatching { decodeVector(text) }.getOrNull()
    }

    suspend fun saveGeometry(model: ReferenceGeometry.Model, view: ReferenceGeometry.View) =
        save(GEOMETRY, encodeGeometry(model, view))

    suspend fun saveThreeD(snapshot: ReferenceThreeDSnapshot) = save(THREE_D, encodeThreeD(snapshot))

    suspend fun saveVector(snapshot: ReferenceVectorSnapshot) = save(VECTOR, encodeVector(snapshot))

    private suspend fun save(id: Int, json: String) {
        dao.save(ReferenceStudioStateEntity(id, json, System.currentTimeMillis()))
    }

    private fun encodeGeometry(model: ReferenceGeometry.Model, view: ReferenceGeometry.View): String {
        val objects = JSONArray()
        for (objectValue in model.objects) objects.put(encodeGeometryObject(objectValue))
        return JSONObject()
            .put("objects", objects)
            .put("nextId", model.nextId)
            .put("view", JSONObject().put("xMin", view.xMin).put("xMax", view.xMax).put("yMin", view.yMin).put("yMax", view.yMax))
            .toString()
    }

    private fun decodeGeometry(source: String): Pair<ReferenceGeometry.Model, ReferenceGeometry.View> {
        val root = JSONObject(source)
        val array = root.optJSONArray("objects") ?: JSONArray()
        val objects = mutableListOf<ReferenceGeometry.Obj>()
        for (index in 0 until array.length()) array.optJSONObject(index)?.let { decodeGeometryObject(it) }?.let { objects += it }
        val viewObject = root.optJSONObject("view") ?: JSONObject()
        val candidate = ReferenceGeometry.View(
            viewObject.optDouble("xMin", -10.0),
            viewObject.optDouble("xMax", 10.0),
            viewObject.optDouble("yMin", -10.0),
            viewObject.optDouble("yMax", 10.0),
        )
        val graph = ReferenceGraph.clampView(ReferenceGraph.GraphView(candidate.xMin, candidate.xMax, candidate.yMin, candidate.yMax))
        return ReferenceGeometry.normalizeModel(objects, root.optInt("nextId", 1)) to
            ReferenceGeometry.View(graph.xMin, graph.xMax, graph.yMin, graph.yMax)
    }

    private fun encodeGeometryObject(objectValue: ReferenceGeometry.Obj): JSONObject {
        val json = JSONObject().put("id", objectValue.id).put("type", objectValue.type).put("label", objectValue.label)
        if (objectValue.type == "point") json.put("x", objectValue.x).put("y", objectValue.y)
        if (objectValue.points.isNotEmpty()) json.put("points", JSONArray(objectValue.points))
        if (objectValue.sources.isNotEmpty()) json.put("sources", JSONArray(objectValue.sources))
        objectValue.line?.let { json.put("line", it) }
        objectValue.source?.let { json.put("source", it) }
        objectValue.kind?.let { json.put("kind", it) }
        if (objectValue.params.isNotEmpty()) {
            val params = JSONObject()
            objectValue.params.forEach { (key, value) -> params.put(key, value) }
            json.put("params", params)
        }
        objectValue.through?.let { json.put("through", encodePoint(it)) }
        objectValue.direction?.let { json.put("direction", encodePoint(it)) }
        objectValue.center?.let { json.put("center", encodePoint(it)) }
        if (objectValue.radius.isFinite()) json.put("radius", objectValue.radius)
        return json
    }

    private fun decodeGeometryObject(json: JSONObject): ReferenceGeometry.Obj? {
        val type = json.optString("type", "")
        if (type.isEmpty()) return null
        val params = mutableMapOf<String, Double>()
        json.optJSONObject("params")?.let { objectValue ->
            for (key in objectValue.keys()) params[key] = objectValue.optDouble(key, 0.0)
        }
        return ReferenceGeometry.Obj(
            id = json.optString("id", ""),
            type = type,
            x = if (json.has("x")) json.optDouble("x", Double.NaN) else Double.NaN,
            y = if (json.has("y")) json.optDouble("y", Double.NaN) else Double.NaN,
            points = decodeStrings(json.optJSONArray("points")),
            sources = decodeStrings(json.optJSONArray("sources")),
            line = if (json.has("line")) json.optString("line") else null,
            source = if (json.has("source")) json.optString("source") else null,
            kind = if (json.has("kind")) json.optString("kind") else null,
            params = params,
            through = decodePoint(json.optJSONObject("through")),
            direction = decodePoint(json.optJSONObject("direction")),
            center = decodePoint(json.optJSONObject("center")),
            radius = json.optDouble("radius", Double.NaN),
            label = json.optString("label", ""),
        )
    }

    private fun encodeThreeD(snapshot: ReferenceThreeDSnapshot): String {
        val curves = JSONArray()
        for (curve in snapshot.curves) {
            curves.put(
                JSONObject()
                    .put("text", curve.text)
                    .put("tMin", curve.tMin)
                    .put("tMax", curve.tMax)
                    .put("color", curve.color)
            )
        }
        return JSONObject()
            .put("mode", snapshot.mode)
            .put("surface", snapshot.surface)
            .put("bounds", encodeBounds(snapshot.bounds))
            .put("camera", encodeCamera(snapshot.camera))
            .put("points", snapshot.pointsText)
            .put("lod", snapshot.lod)
            .put("curves", curves)
            .put("curveText", snapshot.curveText)
            .put("curveColor", snapshot.curveColor)
            .put("curveTMin", snapshot.curveTMin)
            .put("curveTMax", snapshot.curveTMax)
            .toString()
    }

    private fun decodeThreeD(source: String): ReferenceThreeDSnapshot {
        val root = JSONObject(source)
        val mode = if (root.optString("mode") == "implicit") "implicit" else "explicit"
        val boundsObject = root.optJSONObject("bounds") ?: JSONObject()
        val bounds = ReferenceGraph3D.normalizeBounds(
            ReferenceGraph3D.Bounds(
                boundsObject.optDouble("xMin", -5.0),
                boundsObject.optDouble("xMax", 5.0),
                boundsObject.optDouble("yMin", -5.0),
                boundsObject.optDouble("yMax", 5.0),
                boundsObject.optDouble("zMin", -5.0),
                boundsObject.optDouble("zMax", 5.0),
            )
        )
        val cameraObject = root.optJSONObject("camera") ?: JSONObject()
        val camera = ReferenceGraph3D.normalizeCamera(
            ReferenceGraph3D.Camera(
                cameraObject.optDouble("yaw", ReferenceGraph3D.DEFAULT_CAMERA.yaw),
                cameraObject.optDouble("pitch", ReferenceGraph3D.DEFAULT_CAMERA.pitch),
                cameraObject.optDouble("distance", ReferenceGraph3D.DEFAULT_CAMERA.distance),
            )
        )
        val curves = mutableListOf<ReferenceThreeDCurve>()
        val array = root.optJSONArray("curves") ?: JSONArray()
        for (index in 0 until array.length()) {
            val entry = array.optJSONObject(index) ?: continue
            val text = entry.optString("text", "").trim()
            val start = entry.optDouble("tMin", Double.NaN)
            val end = entry.optDouble("tMax", Double.NaN)
            if (text.isEmpty() || !start.isFinite() || !end.isFinite() || !(end > start)) continue
            curves += ReferenceThreeDCurve(text, start, end, ReferenceGraph3D.normalizeCurveColor(entry.optString("color"), "#ffd166"))
            if (curves.size >= ReferenceGraph3D.MAX_CURVES) break
        }
        val defaultSurface = if (mode == "implicit") "x^2 + y^2 + z^2 = 9" else "z = x^2 + y^2"
        return ReferenceThreeDSnapshot(
            mode = mode,
            surface = root.optString("surface", defaultSurface).ifEmpty { defaultSurface },
            bounds = bounds,
            camera = camera,
            pointsText = root.optString("points", ""),
            lod = ReferenceGraph3D.normalizeLod(root.optString("lod")),
            curves = curves,
            curveText = root.optString("curveText", "(cos(t), sin(t), t / 3)").ifEmpty { "(cos(t), sin(t), t / 3)" },
            curveColor = ReferenceGraph3D.normalizeCurveColor(root.optString("curveColor"), "#ffd166"),
            curveTMin = root.optString("curveTMin", "0").ifEmpty { "0" },
            curveTMax = root.optString("curveTMax", "6.283").ifEmpty { "6.283" },
        )
    }

    private fun encodeVector(snapshot: ReferenceVectorSnapshot): String {
        val settings = ReferenceVectorField.normalizeSettings(snapshot.settings)
        return JSONObject()
            .put("p", snapshot.p)
            .put("q", snapshot.q)
            .put("settings", JSONObject()
                .put("xMin", settings.xMin)
                .put("xMax", settings.xMax)
                .put("yMin", settings.yMin)
                .put("yMax", settings.yMax)
                .put("density", settings.density)
                .put("scale", settings.scale)
                .put("normalize", settings.normalize)
                .put("streamlines", settings.streamlines)
                .put("streamlineLength", settings.streamlineLength)
                .put("color", settings.color))
            .toString()
    }

    private fun decodeVector(source: String): ReferenceVectorSnapshot {
        val root = JSONObject(source)
        val settings = root.optJSONObject("settings") ?: JSONObject()
        val defaults = ReferenceVectorField.Settings()
        return ReferenceVectorSnapshot(
            p = root.optString("p", "-y"),
            q = root.optString("q", "x"),
            settings = ReferenceVectorField.normalizeSettings(
                ReferenceVectorField.Settings(
                    xMin = settings.optDouble("xMin", defaults.xMin),
                    xMax = settings.optDouble("xMax", defaults.xMax),
                    yMin = settings.optDouble("yMin", defaults.yMin),
                    yMax = settings.optDouble("yMax", defaults.yMax),
                    density = settings.optInt("density", defaults.density),
                    scale = settings.optDouble("scale", defaults.scale),
                    normalize = settings.optBoolean("normalize", defaults.normalize),
                    streamlines = settings.optBoolean("streamlines", defaults.streamlines),
                    streamlineLength = settings.optInt("streamlineLength", defaults.streamlineLength),
                    color = settings.optString("color", defaults.color),
                )
            ),
        )
    }

    private fun encodeBounds(bounds: ReferenceGraph3D.Bounds): JSONObject = JSONObject()
        .put("xMin", bounds.xMin).put("xMax", bounds.xMax)
        .put("yMin", bounds.yMin).put("yMax", bounds.yMax)
        .put("zMin", bounds.zMin).put("zMax", bounds.zMax)

    private fun encodeCamera(camera: ReferenceGraph3D.Camera): JSONObject = JSONObject()
        .put("yaw", camera.yaw).put("pitch", camera.pitch).put("distance", camera.distance)

    private fun encodePoint(point: ReferenceGeometry.Point): JSONObject = JSONObject().put("x", point.x).put("y", point.y)
    private fun decodePoint(source: JSONObject?): ReferenceGeometry.Point? =
        if (source == null) null else ReferenceGeometry.Point(source.optDouble("x", 0.0), source.optDouble("y", 0.0))

    private fun decodeStrings(source: JSONArray?): List<String> {
        if (source == null) return emptyList()
        return (0 until source.length()).mapNotNull { source.optString(it, "").takeIf { value -> value.isNotEmpty() } }
    }

    private companion object {
        const val GEOMETRY = 1
        const val THREE_D = 2
        const val VECTOR = 3
    }
}
