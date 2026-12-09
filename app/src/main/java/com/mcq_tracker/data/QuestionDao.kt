package com.mcq_tracker.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface QuestionDao {
    @Query("SELECT * FROM questions ORDER BY course, skill, id")
    fun observeAll(): Flow<List<QuestionEntity>>

    @Query("SELECT * FROM questions ORDER BY id")
    suspend fun all(): List<QuestionEntity>

    @Query("SELECT * FROM questions WHERE id = :id LIMIT 1")
    suspend fun byId(id: String): QuestionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(q: QuestionEntity)

    @Query("DELETE FROM questions WHERE id = :id")
    suspend fun deleteById(id: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(qs: List<QuestionEntity>)

    @Query("UPDATE questions SET flagged = :flagged, updatedAt = :now WHERE id = :id")
    suspend fun setFlagged(id: String, flagged: Boolean, now: Long)

    @Insert
    suspend fun insertAttempt(attempt: AttemptEntity)

    @Query("SELECT * FROM attempts ORDER BY createdAt")
    fun observeAttempts(): Flow<List<AttemptEntity>>

    @Query("SELECT * FROM attempts ORDER BY createdAt")
    suspend fun attempts(): List<AttemptEntity>

    @Query("SELECT * FROM attempts WHERE questionId = :qid ORDER BY createdAt DESC LIMIT :limit")
    suspend fun attemptsFor(qid: String, limit: Int = 50): List<AttemptEntity>

    /** The plugin's `hasAttemptId`: one graded answer may have one row. */
    @Query("SELECT COUNT(*) FROM attempts WHERE questionId = :qid AND createdAt = :createdAt")
    suspend fun attemptCount(qid: String, createdAt: Long): Int

    @Query("SELECT COUNT(*) FROM questions")
    suspend fun count(): Int

    @Query("SELECT * FROM filter_presets ORDER BY createdAt")
    fun observePresets(): Flow<List<FilterPresetEntity>>

    @Query("SELECT * FROM filter_presets ORDER BY createdAt")
    suspend fun presets(): List<FilterPresetEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPreset(preset: FilterPresetEntity)

    @Query("DELETE FROM filter_presets WHERE id = :id")
    suspend fun deletePreset(id: String)

    @Query("SELECT * FROM test_blueprints ORDER BY createdAt")
    fun observeBlueprints(): Flow<List<TestBlueprintEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBlueprint(blueprint: TestBlueprintEntity)

    @Query("DELETE FROM test_blueprints WHERE name NOT IN (SELECT name FROM test_blueprints ORDER BY createdAt DESC LIMIT 20)")
    suspend fun trimBlueprints()

    @Query("SELECT * FROM note_reviews ORDER BY path")
    fun observeNoteReviews(): Flow<List<NoteReviewEntity>>

    @Query("SELECT * FROM note_reviews WHERE path = :path LIMIT 1")
    suspend fun noteReviewByPath(path: String): NoteReviewEntity?

    @Query("SELECT * FROM welcome_state WHERE id = 1 LIMIT 1")
    fun observeWelcomeState(): Flow<WelcomeStateEntity?>

    @Query("SELECT * FROM pomodoro_state WHERE id = 1 LIMIT 1")
    suspend fun pomodoroState(): PomodoroStateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPomodoroState(state: PomodoroStateEntity)

    @Query("SELECT * FROM whats_new_state WHERE id = 1 LIMIT 1")
    suspend fun whatsNewState(): WhatsNewStateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWhatsNewState(state: WhatsNewStateEntity)

    @Query("SELECT * FROM daily_quiz_state WHERE id = 1 LIMIT 1")
    fun observeDailyQuizState(): Flow<DailyQuizStateEntity?>

    @Query("SELECT * FROM daily_quiz_state WHERE id = 1 LIMIT 1")
    suspend fun dailyQuizState(): DailyQuizStateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDailyQuizState(state: DailyQuizStateEntity)

    @Query("SELECT * FROM study_sessions ORDER BY rowid")
    fun observeStudySessions(): Flow<List<StudySessionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertStudySession(session: StudySessionEntity)

    @Query("DELETE FROM study_sessions WHERE rowid NOT IN (SELECT rowid FROM study_sessions ORDER BY rowid DESC LIMIT 5000)")
    suspend fun trimStudySessions()

    @Query("SELECT * FROM focus_session WHERE id = 1 LIMIT 1")
    fun observeFocusSession(): Flow<FocusSessionEntity?>

    @Query("SELECT * FROM focus_session WHERE id = 1 LIMIT 1")
    suspend fun focusSession(): FocusSessionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFocusSession(session: FocusSessionEntity)

    @Query("DELETE FROM focus_session")
    suspend fun clearFocusSession()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWelcomeState(state: WelcomeStateEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertNoteReview(note: NoteReviewEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertNoteReviews(notes: List<NoteReviewEntity>)
}
