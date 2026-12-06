package com.mcq_tracker.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.mcq_tracker.domain.ReferenceGraphFolders.Entry
import com.mcq_tracker.domain.ReferenceGraphHistory
import com.mcq_tracker.domain.ReferenceGraphImage
import org.json.JSONArray
import org.json.JSONObject

@Dao
interface ReferenceGraphDao {
    @Query("SELECT * FROM reference_graph_state WHERE id = 1 LIMIT 1")
    suspend fun load(): ReferenceGraphStateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(state: ReferenceGraphStateEntity)
}

data class ReferenceGraphSnapshot(
    val entries: List<Entry>,
    val image: ReferenceGraphImage.State,
    val history: ReferenceGraphHistory.History,
)

/**
 * The graph's folders, image calibration and bounded undo/redo history. The
 * plugin keeps one graph in its global settings; Android has no per-note graph,
 * so this is also one global row. The plugin's history is session-only, but the
 * app's graph survives a restart and keeps the same 50-step cap and redo clearing.
 */
class ReferenceGraphStore(private val dao: ReferenceGraphDao) {
    suspend fun load(): ReferenceGraphSnapshot? {
        val row = dao.load() ?: return null
        if (row.stateJson.isBlank()) return null
        return runCatching { decode(row.stateJson) }.getOrNull()
    }

    suspend fun save(snapshot: ReferenceGraphSnapshot) {
        dao.save(
            ReferenceGraphStateEntity(
                stateJson = encode(snapshot),
                updatedAt = System.currentTimeMillis(),
            )
        )
    }

    private fun encode(snapshot: ReferenceGraphSnapshot): String {
        val image = JSONObject()
            .put("path", snapshot.image.path)
            .put("opacity", snapshot.image.opacity)
            .put("pointA", encodePoint(snapshot.image.pointA))
            .put("pointB", encodePoint(snapshot.image.pointB))
        val history = JSONObject()
            .put("limit", snapshot.history.limit)
            .put("past", encodeSnapshots(snapshot.history.past))
            .put("future", encodeSnapshots(snapshot.history.future))
        return JSONObject()
            .put("entries", encodeEntries(snapshot.entries))
            .put("image", image)
            .put("history", history)
            .toString()
    }

    private fun decode(source: String): ReferenceGraphSnapshot {
        val root = JSONObject(source)
        val entries = decodeEntries(root.optJSONArray("entries") ?: JSONArray())
        val imageObject = root.optJSONObject("image") ?: JSONObject()
        val image = ReferenceGraphImage.State(
            path = imageObject.optString("path", ""),
            opacity = imageObject.optDouble("opacity", ReferenceGraphImage.DEFAULT_OPACITY),
            pointA = decodePoint(imageObject.optJSONObject("pointA")),
            pointB = decodePoint(imageObject.optJSONObject("pointB"), ReferenceGraphImage.State().pointB),
        )
        val historyObject = root.optJSONObject("history") ?: JSONObject()
        val history = ReferenceGraphHistory.History(
            past = decodeSnapshots(historyObject.optJSONArray("past")),
            future = decodeSnapshots(historyObject.optJSONArray("future")),
            limit = historyObject.optInt("limit", ReferenceGraphHistory.HISTORY_LIMIT),
        )
        return ReferenceGraphSnapshot(entries, ReferenceGraphImage.normalize(image), ReferenceGraphHistory.normalize(history))
    }

    private fun encodePoint(point: ReferenceGraphImage.Point): JSONObject = JSONObject()
        .put("imageX", point.imageX)
        .put("imageY", point.imageY)
        .put("graphX", point.graphX)
        .put("graphY", point.graphY)

    private fun decodePoint(
        source: JSONObject?,
        fallback: ReferenceGraphImage.Point = ReferenceGraphImage.State().pointA,
    ): ReferenceGraphImage.Point {
        if (source == null) return fallback
        return ReferenceGraphImage.Point(
            imageX = source.optDouble("imageX", fallback.imageX),
            imageY = source.optDouble("imageY", fallback.imageY),
            graphX = source.optDouble("graphX", fallback.graphX),
            graphY = source.optDouble("graphY", fallback.graphY),
        )
    }

    private fun encodeEntry(entry: Entry): JSONObject = JSONObject()
        .put("text", entry.text)
        .put("hidden", entry.hidden)
        .put("collapsed", entry.collapsed)
        .apply { if (entry.folder != null) put("folder", entry.folder) }

    private fun decodeEntry(source: JSONObject): Entry = Entry(
        text = source.optString("text", ""),
        hidden = source.optBoolean("hidden", false),
        folder = if (source.isNull("folder")) null else source.optString("folder", ""),
        collapsed = source.optBoolean("collapsed", false),
    )

    private fun encodeEntries(entries: List<Entry>): JSONArray =
        JSONArray().apply { entries.forEach { put(encodeEntry(it)) } }

    private fun decodeEntries(source: JSONArray): List<Entry> {
        val out = mutableListOf<Entry>()
        for (i in 0 until source.length()) source.optJSONObject(i)?.let { out += decodeEntry(it) }
        return out
    }

    private fun encodeSnapshots(snapshots: List<List<Entry>>): JSONArray =
        JSONArray().apply { snapshots.forEach { put(encodeEntries(it)) } }

    private fun decodeSnapshots(source: JSONArray?): List<List<Entry>> {
        if (source == null) return emptyList()
        val out = mutableListOf<List<Entry>>()
        for (i in 0 until source.length()) {
            source.optJSONArray(i)?.let { out += decodeEntries(it) }
        }
        return out
    }
}
