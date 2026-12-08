package com.mcq_tracker.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.mcq_tracker.domain.Flashcards
import org.json.JSONArray
import org.json.JSONObject

/** One local flashcard. The plugin's equivalent is a Markdown note with frontmatter. */
@Entity(tableName = "flashcards")
data class FlashcardEntity(
    @PrimaryKey val id: String,
    val title: String,
    val deck: String,
    val course: String,
    val kind: String,
    val cardType: String,
    val front: String,
    val back: String,
    val studyStatus: String = "active",
    val attempts: Int = 0,
    val correctCount: Int = 0,
    val streak: Int = 0,
    val nextReview: String = "",
    val nextReviewAt: String = "",
    val intervalDays: Int = 0,
    val sm2: String = "",
    val fsrs: String = "",
    val dataJson: String = "{}",
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L
)

/** One settings row: card defaults, decks, scheduler and review options. */
@Entity(tableName = "flashcard_settings")
data class FlashcardSettingsEntity(
    @PrimaryKey val id: Int = 1,
    val stateJson: String,
    val updatedAt: Long = 0L
)

fun FlashcardEntity.toDomain(): Flashcards.Card? {
    val extra = runCatching { JSONObject(dataJson.ifBlank { "{}" }) }.getOrDefault(JSONObject())
    return Flashcards.normalizeCard(
        Flashcards.Card(
            id = id,
            title = title,
            deck = deck,
            course = course,
            kind = kind,
            cardType = cardType,
            front = front,
            back = back,
            rawFront = extra.optString("rawFront", ""),
            rawBack = extra.optString("rawBack", ""),
            example = extra.optString("example", ""),
            partOfSpeech = extra.optString("partOfSpeech", ""),
            language = extra.optString("language", ""),
            notes = extra.optString("notes", ""),
            image = extra.optString("image", ""),
            maskX = extra.optDouble("maskX", 0.0),
            maskY = extra.optDouble("maskY", 0.0),
            maskW = extra.optDouble("maskW", 100.0),
            maskH = extra.optDouble("maskH", 100.0),
            maskLabel = extra.optString("maskLabel", ""),
            acceptedVariants = extra.optJSONArray("acceptedVariants").strings(),
            answerMode = extra.optString("answerMode", ""),
            gradingStrictness = extra.optString("gradingStrictness", ""),
            scheduler = extra.optString("scheduler", ""),
            tags = extra.optJSONArray("tags").strings(),
            sourceNote = extra.optString("sourceNote", ""),
            sourcePath = extra.optString("sourcePath", ""),
            sourceQuestionId = extra.optString("sourceQuestionId", ""),
            studyStatus = studyStatus,
            attempts = attempts,
            correctCount = correctCount,
            streak = streak,
            nextReview = nextReview,
            nextReviewAt = nextReviewAt,
            intervalDays = intervalDays,
            sm2 = sm2,
            fsrs = fsrs,
            historyJson = extra.optString("historyJson", "[]"),
            lastRating = extra.optString("lastRating", ""),
            createdAt = createdAt,
            updatedAt = updatedAt
        )
    )
}

fun Flashcards.Card.toEntity(): FlashcardEntity = FlashcardEntity(
    id = id,
    title = title,
    deck = deck,
    course = course,
    kind = kind,
    cardType = cardType,
    front = front,
    back = back,
    studyStatus = studyStatus,
    attempts = attempts,
    correctCount = correctCount,
    streak = streak,
    nextReview = nextReview,
    nextReviewAt = nextReviewAt,
    intervalDays = intervalDays,
    sm2 = sm2,
    fsrs = fsrs,
    dataJson = JSONObject()
        .put("rawFront", rawFront)
        .put("rawBack", rawBack)
        .put("example", example)
        .put("partOfSpeech", partOfSpeech)
        .put("language", language)
        .put("notes", notes)
        .put("image", image)
        .put("maskX", maskX)
        .put("maskY", maskY)
        .put("maskW", maskW)
        .put("maskH", maskH)
        .put("maskLabel", maskLabel)
        .put("acceptedVariants", JSONArray(acceptedVariants))
        .put("answerMode", answerMode)
        .put("gradingStrictness", gradingStrictness)
        .put("scheduler", scheduler)
        .put("tags", JSONArray(tags))
        .put("sourceNote", sourceNote)
        .put("sourcePath", sourcePath)
        .put("sourceQuestionId", sourceQuestionId)
        .put("historyJson", historyJson)
        .put("lastRating", lastRating)
        .toString(),
    createdAt = createdAt,
    updatedAt = updatedAt
)

private fun JSONArray?.strings(): List<String> {
    if (this == null) return emptyList()
    return (0 until length()).mapNotNull { optString(it, "").takeIf(String::isNotBlank) }
}
