package com.mcq_tracker.data

import android.content.Context
import com.mcq_tracker.domain.Exam
import com.mcq_tracker.domain.ExamSetup
import com.mcq_tracker.domain.SessionMode

/** Defaults and the in-progress timed test, kept out of the database. */
class ExamStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("mcq-exam", Context.MODE_PRIVATE)

    fun setup(): ExamSetup {
        val saved = Exam.decodeSections(prefs.getString(KEY_SECTIONS, null))
        val mode = runCatching {
            SessionMode.parseOr(prefs.getString(KEY_MODE, SessionMode.SMART.name).orEmpty())
        }.getOrDefault(SessionMode.SMART)
        return ExamSetup(
            sections = saved.ifEmpty { ExamSetup().sections },
            from = prefs.getInt(KEY_FROM, 1).coerceAtLeast(1),
            to = prefs.getInt(KEY_TO, 0).coerceAtLeast(0),
            mode = mode,
            passScore = prefs.getInt(KEY_PASS, 0).coerceIn(0, 100),
            cbt = prefs.getBoolean(KEY_CBT, false)
        )
    }

    fun saveSetup(setup: ExamSetup) {
        prefs.edit()
            .putString(KEY_SECTIONS, Exam.encodeSections(setup.sections))
            .putInt(KEY_FROM, setup.from.coerceAtLeast(1))
            .putInt(KEY_TO, setup.to.coerceAtLeast(0))
            .putString(KEY_MODE, setup.mode.name)
            .putInt(KEY_PASS, setup.passScore.coerceIn(0, 100))
            .putBoolean(KEY_CBT, setup.cbt)
            .apply()
    }

    fun loadPacked(): String? = prefs.getString(KEY_PACKED, null)

    fun savePacked(raw: String) {
        prefs.edit().putString(KEY_PACKED, raw).commit()
    }

    fun clearPacked() {
        prefs.edit().remove(KEY_PACKED).commit()
    }

    private companion object {
        const val KEY_SECTIONS = "sections"
        const val KEY_FROM = "from"
        const val KEY_TO = "to"
        const val KEY_MODE = "mode"
        const val KEY_PASS = "passScore"
        const val KEY_CBT = "cbt"
        const val KEY_PACKED = "packed"
    }
}
