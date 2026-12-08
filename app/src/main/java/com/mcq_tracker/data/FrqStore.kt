package com.mcq_tracker.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import com.mcq_tracker.domain.Frq
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

/** One local FRQ prompt with the plugin's summary fields (`src/frq.js:638`). */
@Entity(tableName = "frq_prompts")
data class FrqPromptEntity(
    @PrimaryKey val id: String,
    val courseId: String = "",
    val course: String = "",
    val title: String,
    val kind: String = "",
    val question: String = "",
    val stimulus: String = "",
    val rubricJson: String = "[]",
    val sampleAnswer: String = "",
    val rubricSource: String = "user",
    val attempts: Int = 0,
    val lastPercent: Double? = null,
    val missedJson: String = "[]",
    val lastRating: String = "",
    val gradedBy: String = "",
    val gradedOn: String = "",
    val intervalDays: Int = 0,
    val nextReview: String = "",
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L
)

/** One saved attempt, the row the plugin writes into `ap_frq_attempt` notes. */
@Entity(tableName = "frq_attempts", indices = [Index("promptId")])
data class FrqAttemptEntity(
    @PrimaryKey val id: String,
    val promptId: String,
    val takenOn: String,
    val earned: Double,
    val maxPoints: Double,
    val percent: Double,
    val rating: String,
    val gradedBy: String = "self",
    val missedJson: String = "[]",
    val scoresJson: String = "[]",
    val answer: String = "",
    val createdAt: Long = 0L
)

@Dao
interface FrqDao {
    @Query("SELECT * FROM frq_prompts ORDER BY updatedAt DESC")
    fun observePrompts(): Flow<List<FrqPromptEntity>>

    @Query("SELECT * FROM frq_attempts ORDER BY takenOn DESC, createdAt DESC")
    fun observeAttempts(): Flow<List<FrqAttemptEntity>>

    @Query("SELECT * FROM frq_prompts WHERE id = :id LIMIT 1")
    suspend fun prompt(id: String): FrqPromptEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPrompt(row: FrqPromptEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAttempt(row: FrqAttemptEntity)

    @Query("DELETE FROM frq_prompts WHERE id = :id")
    suspend fun deletePrompt(id: String)

    @Query("DELETE FROM frq_attempts WHERE promptId = :promptId")
    suspend fun deleteAttempts(promptId: String)
}

/**
 * Local FRQ prompts and attempts. The scoring and schedule stay in [Frq]; this
 * store only persists them, with the rubric and missed labels as JSON.
 */
class FrqStore(private val dao: FrqDao) {
    fun observePrompts(): Flow<List<Frq.Prompt>> =
        dao.observePrompts().map { rows -> rows.map { it.toPrompt() } }

    fun observeAttempts(): Flow<List<FrqAttemptEntity>> = dao.observeAttempts()

    suspend fun savePrompt(prompt: Frq.Prompt) = dao.upsertPrompt(prompt.toEntity())

    suspend fun prompt(id: String): Frq.Prompt? = dao.prompt(id)?.toPrompt()

    suspend fun saveAttempt(attempt: FrqAttemptEntity) = dao.upsertAttempt(attempt)

    suspend fun deletePrompt(id: String) {
        dao.deleteAttempts(id)
        dao.deletePrompt(id)
    }

    fun attemptsFor(rows: List<FrqAttemptEntity>, promptId: String): List<FrqAttemptEntity> =
        rows.filter { it.promptId == promptId }

    private fun FrqPromptEntity.toPrompt(): Frq.Prompt = Frq.Prompt(
        id = id,
        courseId = courseId,
        course = course,
        title = title,
        kind = kind,
        question = question,
        stimulus = stimulus,
        rubric = Frq.Rubric(decodeRubric(rubricJson)),
        sampleAnswer = sampleAnswer,
        rubricSource = rubricSource,
        attempts = attempts,
        lastPercent = lastPercent,
        missed = decodeStrings(missedJson),
        lastRating = lastRating,
        gradedBy = gradedBy,
        gradedOn = gradedOn,
        intervalDays = intervalDays,
        nextReview = nextReview,
        createdAt = createdAt,
        updatedAt = updatedAt
    )

    private fun Frq.Prompt.toEntity(): FrqPromptEntity = FrqPromptEntity(
        id = id,
        courseId = courseId,
        course = course,
        title = title,
        kind = kind,
        question = question,
        stimulus = stimulus,
        rubricJson = encodeRubric(rubric.criteria),
        sampleAnswer = sampleAnswer,
        rubricSource = rubricSource,
        attempts = attempts,
        lastPercent = lastPercent,
        missedJson = encodeStrings(missed),
        lastRating = lastRating,
        gradedBy = gradedBy,
        gradedOn = gradedOn,
        intervalDays = intervalDays,
        nextReview = nextReview,
        createdAt = createdAt,
        updatedAt = updatedAt
    )

    companion object {
        fun encodeRubric(criteria: List<Frq.Criterion>): String {
            val array = JSONArray()
            criteria.forEach { criterion ->
                array.put(
                    JSONObject()
                        .put("id", criterion.id)
                        .put("label", criterion.label)
                        .put("points", criterion.points)
                        .put("description", criterion.description)
                        .put("category", criterion.category)
                )
            }
            return array.toString()
        }

        fun decodeRubric(source: String): List<Frq.Criterion> {
            val array = runCatching { JSONArray(source.ifBlank { "[]" }) }.getOrDefault(JSONArray())
            return (0 until array.length()).mapNotNull { index ->
                val row = array.optJSONObject(index) ?: return@mapNotNull null
                val label = row.optString("label").trim()
                if (label.isEmpty()) return@mapNotNull null
                Frq.Criterion(
                    id = row.optString("id").ifBlank { label },
                    label = label,
                    points = row.optDouble("points", 0.0).takeIf { it.isFinite() } ?: 0.0,
                    description = row.optString("description"),
                    category = row.optString("category").ifBlank { "other" }
                )
            }
        }

        fun encodeStrings(values: List<String>): String {
            val array = JSONArray()
            values.forEach { array.put(it) }
            return array.toString()
        }

        fun decodeStrings(source: String): List<String> {
            val array = runCatching { JSONArray(source.ifBlank { "[]" }) }.getOrDefault(JSONArray())
            return (0 until array.length()).mapNotNull { array.optString(it).takeIf { value -> value.isNotBlank() } }
        }

        fun encodeScores(scores: List<Frq.CriterionScore>): String {
            val array = JSONArray()
            scores.forEach { score ->
                array.put(
                    JSONObject()
                        .put("id", score.id)
                        .put("label", score.label)
                        .put("max", score.max)
                        .put("awarded", score.awarded)
                        .put("missed", score.missed)
                )
            }
            return array.toString()
        }
    }
}
