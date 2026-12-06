package com.mcq_tracker.domain

import com.mcq_tracker.data.QuestionEntity

/**
 * Port of `src/quick-practice.js` and the Today hero (`src/today-view.js:132-141`):
 * Today starts from the due pool when anything is due, otherwise from the whole
 * studyable pool in Smart mix. Length choices are 2/5/10 minutes or 5/10/20
 * questions.
 *
 * The session itself is packed into the app's preferences so a restart can pick
 * it back up, as `packQuickSession` does in the plugin.
 */
object QuickPractice {
    val TIME_OPTIONS = listOf(2, 5, 10)
    val COUNT_OPTIONS = listOf(5, 10, 20)

    data class Pool(val questions: List<QuestionEntity>, val mode: SessionMode, val label: String)

    fun pool(questions: List<QuestionEntity>, today: String): Pool {
        val studyable = questions.filter { QuestionQueue.isStudyable(it, today) }
        val due = studyable.filter { QuestionQueue.isDue(it, today) }
        return if (due.isNotEmpty()) {
            Pool(
                due.sortedWith(compareBy<QuestionEntity> { it.nextReview ?: "" }.thenBy { it.id }),
                SessionMode.DUE,
                "questions due today"
            )
        } else {
            Pool(studyable.sortedBy { it.id }, SessionMode.SMART, "available questions")
        }
    }

    /** What has to survive a restart: the queue, the position and the clock. */
    data class SavedSession(
        val ids: List<String>,
        val index: Int,
        val mode: SessionMode,
        val label: String,
        val minutes: Int?, // null = counted session
        val limit: Int,
        val startedAt: Long,
        val remainingSec: Int?,
        val paused: Boolean,
        val dailyDate: String = ""
    )

    data class Restored(val session: SavedSession, val expired: Boolean)

    private const val VERSION = "v2"
    private val ACCEPTED = setOf("v1", "v2")
    private const val ID_SEPARATOR = "\u001f"

    fun pack(session: SavedSession): String {
        val label = session.label.replace(Regex("[\\n\\r]"), " ")
        return listOf(
            VERSION,
            session.index.toString(),
            session.mode.name,
            label,
            (session.minutes ?: -1).toString(),
            session.limit.toString(),
            session.startedAt.toString(),
            (session.remainingSec ?: -1).toString(),
            if (session.paused) "1" else "0",
            session.dailyDate,
            session.ids.joinToString(ID_SEPARATOR)
        ).joinToString("\n")
    }

    fun unpack(raw: String?, nowMillis: Long = System.currentTimeMillis()): Restored? {
        if (raw.isNullOrBlank()) return null
        val lines = raw.split("\n")
        if (lines.size < 10 || lines[0] !in ACCEPTED) return null
        val hasDaily = lines[0] == "v2"
        val index = lines[1].toIntOrNull() ?: return null
        val mode = runCatching { SessionMode.parseOr(lines[2]) }.getOrNull() ?: SessionMode.SMART
        val label = lines[3]
        val minutes = lines[4].toIntOrNull()?.takeIf { it >= 0 }
        val limit = lines[5].toIntOrNull() ?: 0
        val startedAt = lines[6].toLongOrNull() ?: return null
        val remaining = lines[7].toIntOrNull()?.takeIf { it >= 0 }
        val paused = lines[8] == "1"
        if (hasDaily && lines.size < 11) return null
        val dailyDate = if (hasDaily) lines[9].trim() else ""
        val ids = lines.drop(if (hasDaily) 10 else 9).joinToString("\n").split(ID_SEPARATOR).filter { it.isNotBlank() }
        if (startedAt <= 0L || ids.isEmpty() || index !in ids.indices) return null
        val session = SavedSession(ids, index, mode, label, minutes, limit, startedAt, remaining, paused, dailyDate)
        return Restored(session, expired = session.minutes != null && (session.remainingSec ?: 0) <= 0)
    }

    /**
     * How long is left on a timed session, counting from the last saved value.
     * `null` for a counted session.
     */
    fun remainingSeconds(session: SavedSession, nowMillis: Long): Int? {
        val total = session.minutes?.times(60) ?: return null
        val base = session.remainingSec ?: total
        if (session.paused) return base.coerceAtLeast(0)
        val spent = ((nowMillis - session.startedAt) / 1000L).toInt().coerceAtLeast(0)
        return (base - spent).coerceAtLeast(0)
    }
}
