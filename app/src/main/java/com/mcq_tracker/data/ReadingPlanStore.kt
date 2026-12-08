package com.mcq_tracker.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import com.mcq_tracker.domain.ReadingPlan
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** One local reading plan, stored as the plugin's `reading-plan` block text. */
@Entity(tableName = "reading_plans")
data class ReadingPlanEntity(
    @PrimaryKey val id: String,
    val source: String,
    val read: Int = 0,
    val updatedAt: Long = 0L
)

@Dao
interface ReadingPlanDao {
    @Query("SELECT * FROM reading_plans ORDER BY id ASC")
    fun observeAll(): Flow<List<ReadingPlanEntity>>

    @Query("SELECT * FROM reading_plans WHERE id = :id LIMIT 1")
    suspend fun load(id: String): ReadingPlanEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(row: ReadingPlanEntity)

    @Query("DELETE FROM reading_plans WHERE id = :id")
    suspend fun delete(id: String)
}

data class ReadingPlanSave(val ok: Boolean, val message: String, val id: String = "")

/**
 * Local reading progress and plans. The parser and scheduler stay in
 * [ReadingPlan]; this store only persists the block source and pages read.
 */
class ReadingPlanStore(private val dao: ReadingPlanDao) {
    fun observe(): Flow<List<ReadingPlan.Row>> =
        dao.observeAll().map { rows -> rows.mapNotNull { toRow(it, LocalDate.now().toString()) } }

    fun rows(entities: List<ReadingPlanEntity>, today: String): List<ReadingPlan.Row> =
        entities.mapNotNull { toRow(it, today) }
            .sortedWith(compareBy<ReadingPlan.Row> { it.dueDate.ifEmpty { "9999-99-99" } }.thenBy { it.title.lowercase() })

    suspend fun save(source: String): ReadingPlanSave {
        val parsed = ReadingPlan.parse(source)
        if (!parsed.valid) return ReadingPlanSave(false, parsed.issues.joinToString(" "))
        val existing = dao.load(parsed.id)
        dao.upsert(
            ReadingPlanEntity(
                id = parsed.id,
                source = source.trim(),
                read = if (existing == null) parsed.read else minOf(existing.read, parsed.pages),
                updatedAt = System.currentTimeMillis()
            )
        )
        return ReadingPlanSave(true, "Reading plan saved.", parsed.id)
    }

    suspend fun updateRead(id: String, pages: Int): ReadingPlanSave {
        val existing = dao.load(id) ?: return ReadingPlanSave(false, "That reading plan no longer exists.")
        val parsed = ReadingPlan.parse(existing.source)
        if (!parsed.valid) return ReadingPlanSave(false, parsed.issues.joinToString(" "))
        val read = pages.coerceIn(0, parsed.pages)
        dao.upsert(existing.copy(read = read, updatedAt = System.currentTimeMillis()))
        return ReadingPlanSave(true, "Progress saved.", id)
    }

    suspend fun delete(id: String) = dao.delete(id)

    private fun toRow(entity: ReadingPlanEntity, today: String): ReadingPlan.Row? {
        val parsed = ReadingPlan.parse(entity.source)
        if (!parsed.valid) return null
        return ReadingPlan.plan(parsed, today, entity.read.coerceIn(0, parsed.pages)).row
    }
}
