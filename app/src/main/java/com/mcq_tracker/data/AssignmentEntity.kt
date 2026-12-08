package com.mcq_tracker.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.mcq_tracker.domain.Assignments

/** One local assignment. The plugin stores this as note frontmatter; Android has no vault. */
@Entity(tableName = "assignments")
data class AssignmentEntity(
    @PrimaryKey val id: String,
    val title: String,
    val course: String,
    val type: String,
    val category: String,
    val due: String = "",
    val examTime: String = "",
    val topicsJson: String = "",
    val estimate: Int = 0,
    val weight: Double = 1.0,
    val status: String = "todo",
    val points: Double? = null,
    val earned: Double? = null,
    val percentInput: Double? = null,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L
)

/** The one assignments settings row: defaults, category weights and course overrides. */
@Entity(tableName = "assignment_settings")
data class AssignmentSettingsEntity(
    @PrimaryKey val id: Int = 1,
    val stateJson: String,
    val updatedAt: Long = 0L
)

fun AssignmentEntity.toDomain(): Assignments.Assignment? = Assignments.normalizeAssignment(
    Assignments.Assignment(
        id = id,
        title = title,
        course = course,
        type = type,
        category = category,
        due = due,
        examTime = examTime,
        topics = decodeTopics(topicsJson),
        estimate = estimate,
        weight = weight,
        status = status,
        points = points,
        earned = earned,
        percentInput = percentInput,
        createdAt = createdAt,
        updatedAt = updatedAt
    )
)

fun Assignments.Assignment.toEntity(): AssignmentEntity = AssignmentEntity(
    id = id,
    title = title,
    course = course,
    type = type,
    category = category,
    due = due,
    examTime = examTime,
    topicsJson = encodeTopics(topics),
    estimate = estimate,
    weight = weight,
    status = status,
    points = points,
    earned = earned,
    percentInput = percentInput,
    createdAt = createdAt,
    updatedAt = updatedAt
)

private fun decodeTopics(source: String): List<String> {
    if (source.isBlank()) return emptyList()
    return runCatching {
        val array = org.json.JSONArray(source)
        (0 until array.length()).mapNotNull { array.optString(it, "").takeIf(String::isNotBlank) }
    }.getOrDefault(emptyList())
}

private fun encodeTopics(topics: List<String>): String = org.json.JSONArray(topics).toString()
