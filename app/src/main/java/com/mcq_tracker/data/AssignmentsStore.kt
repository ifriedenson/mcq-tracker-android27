package com.mcq_tracker.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.mcq_tracker.domain.Assignments
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

@Dao
interface AssignmentDao {
    @Query("SELECT * FROM assignments ORDER BY due ASC, title ASC")
    fun observeAll(): Flow<List<AssignmentEntity>>

    @Query("SELECT * FROM assignment_settings WHERE id = 1 LIMIT 1")
    fun observeSettings(): Flow<AssignmentSettingsEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(assignment: AssignmentEntity)

    @Query("DELETE FROM assignments WHERE id = :id")
    suspend fun delete(id: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveSettings(row: AssignmentSettingsEntity)
}

class AssignmentsStore(private val dao: AssignmentDao) {
    fun observeAssignments(): Flow<List<Assignments.Assignment>> =
        dao.observeAll().map { rows -> rows.mapNotNull { it.toDomain() } }

    fun observeSettings(): Flow<Assignments.Settings> =
        dao.observeSettings().map { row -> decodeSettings(row?.stateJson.orEmpty()) }

    suspend fun saveAssignment(assignment: Assignments.Assignment) {
        val normalized = Assignments.normalizeAssignment(assignment) ?: return
        dao.upsert(normalized.toEntity())
    }

    suspend fun deleteAssignment(id: String) = dao.delete(id)

    suspend fun saveSettings(settings: Assignments.Settings) {
        dao.saveSettings(
            AssignmentSettingsEntity(
                stateJson = encodeSettings(Assignments.normalizeSettings(settings)),
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    private fun encodeSettings(settings: Assignments.Settings): String = JSONObject()
        .put("enabled", settings.enabled)
        .put("folder", settings.folder)
        .put("targetGrade", settings.targetGrade)
        .put("finalWeight", settings.finalWeight)
        .put("categories", JSONArray().apply {
            settings.categories.forEach { category ->
                put(
                    JSONObject()
                        .put("id", category.id)
                        .put("label", category.label)
                        .put("weight", category.weight)
                )
            }
        })
        .put("courses", JSONArray().apply {
            settings.courses.forEach { course ->
                put(
                    JSONObject()
                        .put("name", course.name)
                        .put("courseId", course.courseId)
                        .put("aliases", JSONArray(course.aliases))
                        .put("credits", course.credits)
                        .put("target", course.target ?: JSONObject.NULL)
                        .put("finalWeight", course.finalWeight ?: JSONObject.NULL)
                )
            }
        })
        .toString()

    private fun decodeSettings(source: String): Assignments.Settings {
        if (source.isBlank()) return Assignments.Settings()
        return runCatching {
            val root = JSONObject(source)
            val categories = ArrayList<Assignments.Category>()
            root.optJSONArray("categories")?.let { array ->
                for (index in 0 until array.length()) {
                    val row = array.optJSONObject(index) ?: continue
                    val id = row.optString("id", "")
                    val label = row.optString("label", "")
                    if (id.isBlank() || label.isBlank()) continue
                    categories += Assignments.Category(
                        id = id,
                        label = label,
                        weight = row.optDouble("weight", 0.0)
                    )
                }
            }
            val courses = ArrayList<Assignments.CourseConfig>()
            root.optJSONArray("courses")?.let { array ->
                for (index in 0 until array.length()) {
                    val row = array.optJSONObject(index) ?: continue
                    val name = row.optString("name", "").trim()
                    if (name.isEmpty()) continue
                    val aliases = ArrayList<String>()
                    row.optJSONArray("aliases")?.let { values ->
                        for (aliasIndex in 0 until values.length()) {
                            val alias = values.optString(aliasIndex, "").trim()
                            if (alias.isNotEmpty()) aliases += alias
                        }
                    }
                    courses += Assignments.CourseConfig(
                        name = name,
                        courseId = row.optString("courseId", ""),
                        aliases = aliases,
                        credits = row.optDouble("credits", 3.0),
                        target = if (row.has("target") && !row.isNull("target")) row.optDouble("target") else null,
                        finalWeight = if (row.has("finalWeight") && !row.isNull("finalWeight")) {
                            row.optDouble("finalWeight")
                        } else null
                    )
                }
            }
            Assignments.normalizeSettings(
                Assignments.Settings(
                    enabled = root.optBoolean("enabled", true),
                    folder = root.optString("folder", "Assignments"),
                    targetGrade = root.optDouble("targetGrade", 90.0),
                    finalWeight = root.optDouble("finalWeight", 20.0),
                    categories = if (categories.isEmpty()) Assignments.DEFAULT_CATEGORIES else categories,
                    courses = courses
                )
            )
        }.getOrDefault(Assignments.Settings())
    }
}
