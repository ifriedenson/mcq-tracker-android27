package com.mcq_tracker.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface QuestionDao {
    @Query("SELECT * FROM questions WHERE studyStatus = 'active' ORDER BY id")
    fun observeActive(): Flow<List<QuestionEntity>>

    @Query("SELECT * FROM questions WHERE studyStatus = 'active' AND (nextReview IS NULL OR nextReview <= :today) ORDER BY nextReview NULLS FIRST, id LIMIT :limit")
    suspend fun dueQuestions(today: String, limit: Int = 50): List<QuestionEntity>

    @Query("SELECT * FROM questions WHERE id = :id LIMIT 1")
    suspend fun byId(id: String): QuestionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(q: QuestionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(qs: List<QuestionEntity>)

    @Query("UPDATE questions SET flagged = :flagged, updatedAt = :now WHERE id = :id")
    suspend fun setFlagged(id: String, flagged: Boolean, now: Long)

    @Query("SELECT * FROM attempts WHERE questionId = :qid ORDER BY createdAt DESC LIMIT :limit")
    suspend fun attemptsFor(qid: String, limit: Int = 50): List<AttemptEntity>
}
