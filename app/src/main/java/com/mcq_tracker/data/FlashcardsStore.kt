package com.mcq_tracker.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.mcq_tracker.domain.Flashcards
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

@Dao
interface FlashcardDao {
    @Query("SELECT * FROM flashcards ORDER BY nextReview ASC, title ASC")
    fun observeAll(): Flow<List<FlashcardEntity>>

    @Query("SELECT * FROM flashcard_settings WHERE id = 1 LIMIT 1")
    fun observeSettings(): Flow<FlashcardSettingsEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(card: FlashcardEntity)

    @Query("DELETE FROM flashcards WHERE id = :id")
    suspend fun delete(id: String)

    /** One-shot read for the sync rows; the screens keep using the flow. */
    @Query("SELECT * FROM flashcards ORDER BY nextReview ASC, title ASC")
    suspend fun all(): List<FlashcardEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveSettings(row: FlashcardSettingsEntity)
}

class FlashcardsStore(private val dao: FlashcardDao) {
    fun observeCards(): Flow<List<Flashcards.Card>> =
        dao.observeAll().map { rows -> rows.mapNotNull { it.toDomain() } }

    fun observeSettings(): Flow<Flashcards.Settings> =
        dao.observeSettings().map { row -> decodeSettings(row?.stateJson.orEmpty()) }

    suspend fun saveCard(card: Flashcards.Card) {
        val normalized = Flashcards.normalizeCard(card) ?: return
        dao.upsert(normalized.toEntity())
    }

    suspend fun deleteCard(id: String) = dao.delete(id)

    /** The cards as they are now, for a sync run that needs them once. */
    suspend fun cards(): List<Flashcards.Card> = dao.all().mapNotNull { it.toDomain() }

    suspend fun saveSettings(settings: Flashcards.Settings) {
        dao.saveSettings(
            FlashcardSettingsEntity(
                stateJson = encodeSettings(Flashcards.normalizeSettings(settings)),
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    private fun encodeSettings(settings: Flashcards.Settings): String = JSONObject()
        .put("enabled", settings.enabled)
        .put("newCardFolder", settings.newCardFolder)
        .put("defaultDeck", settings.defaultDeck)
        .put("reviewLimit", settings.reviewLimit)
        .put("order", settings.order)
        .put("answerMode", settings.answerMode)
        .put("revealAnimation", settings.revealAnimation)
        .put("gradingStrictness", settings.gradingStrictness)
        .put("sameDayReviews", settings.sameDayReviews)
        .put("adaptiveFrequency", settings.adaptiveFrequency)
        .put("fileExplorerDue", settings.fileExplorerDue)
        .put("scheduler", settings.scheduler)
        .put("fsrsRetention", settings.fsrsRetention)
        .put("intervals", JSONArray(settings.intervals))
        .put("decks", JSONArray().apply {
            settings.decks.forEach { deck ->
                put(
                    JSONObject()
                        .put("name", deck.name)
                        .put("folder", deck.folder)
                        .put("course", deck.course)
                        .put("scheduler", deck.scheduler)
                        .put("intervals", JSONArray(deck.intervals))
                        .put("fsrsRetention", deck.fsrsRetention)
                        .put("answerMode", deck.answerMode)
                        .put("gradingStrictness", deck.gradingStrictness)
                )
            }
        })
        .toString()

    private fun decodeSettings(source: String): Flashcards.Settings {
        if (source.isBlank()) return Flashcards.Settings()
        return runCatching {
            val root = JSONObject(source)
            val decks = ArrayList<Flashcards.Deck>()
            root.optJSONArray("decks")?.let { array ->
                for (i in 0 until array.length()) {
                    val row = array.optJSONObject(i) ?: continue
                    val name = row.optString("name", "").trim()
                    if (name.isEmpty()) continue
                    decks += Flashcards.Deck(
                        name = name,
                        folder = row.optString("folder", ""),
                        course = row.optString("course", ""),
                        scheduler = row.optString("scheduler", ""),
                        intervals = row.optJSONArray("intervals").ints(),
                        fsrsRetention = row.optDouble("fsrsRetention", 0.0),
                        answerMode = row.optString("answerMode", ""),
                        gradingStrictness = row.optString("gradingStrictness", "")
                    )
                }
            }
            Flashcards.normalizeSettings(
                Flashcards.Settings(
                    enabled = root.optBoolean("enabled", true),
                    newCardFolder = root.optString("newCardFolder", "Cards"),
                    defaultDeck = root.optString("defaultDeck", "General"),
                    reviewLimit = root.optInt("reviewLimit", 20),
                    order = root.optString("order", "due"),
                    answerMode = root.optString("answerMode", "flip"),
                    revealAnimation = root.optString("revealAnimation", "instant"),
                    gradingStrictness = root.optString("gradingStrictness", "standard"),
                    sameDayReviews = root.optBoolean("sameDayReviews", false),
                    adaptiveFrequency = root.optBoolean("adaptiveFrequency", false),
                    fileExplorerDue = root.optBoolean("fileExplorerDue", false),
                    scheduler = root.optString("scheduler", "ladder"),
                    fsrsRetention = root.optDouble("fsrsRetention", 0.9),
                    intervals = root.optJSONArray("intervals").ints().ifEmpty { listOf(1, 3, 7, 21, 60) },
                    decks = decks
                )
            )
        }.getOrDefault(Flashcards.Settings())
    }
}

private fun JSONArray?.ints(): List<Int> {
    if (this == null) return emptyList()
    return (0 until length()).mapNotNull { optInt(it, 0).takeIf { value -> value > 0 } }
}
