package com.mcq_tracker.domain

import java.time.LocalDateTime

/**
 * Port of the after-class attendance prompt in `src/today-view.js:371-391` and
 * `src/plugin.js:10902-10971`.
 *
 * Inputs are the plugin's calendar-event shape and its lecture/absence rows.
 * Android currently has no class calendar, lecture log or absence log, so the
 * app cannot produce a prompt yet; this module ports the selection rule and the
 * id scheme so a later calendar UI can feed it without changing the decision.
 */
object Attendance {
    const val MAX_ROWS = 5
    const val MAX_LECTURES = 300
    const val MAX_ABSENCES = 500
    const val CARD_HEADING = "Mark attendance"
    const val CARD_META = "These classes have ended today and have no lecture or absence entry."

    data class ClassEvent(
        val uid: String = "",
        val summary: String = "",
        val course: String = "",
        val dateKey: String,
        val end: LocalDateTime?,
        val termReadingWeek: Boolean = false,
        val isExam: Boolean = false
    )

    data class Lecture(
        val id: String,
        val course: String = "",
        val date: String = "",
        val title: String = "",
        val topics: String = "",
        val notePath: String = "",
        val createdAt: Long = 0L
    )

    data class Absence(
        val id: String,
        val subject: String = "",
        val date: String = "",
        val reason: String = "",
        val createdAt: Long = 0L
    )

    data class Row(
        val id: String,
        val event: ClassEvent,
        val date: String,
        val course: String,
        val title: String,
        val end: LocalDateTime?
    )

    /**
     * Today's ended classes with no lecture or absence row, capped at five.
     * The prompt is off unless `afterClassPrompt` is on and the calendar module
     * is enabled, exactly like the plugin guard.
     */
    fun prompt(
        now: LocalDateTime,
        events: List<ClassEvent>,
        lectures: List<Lecture>,
        absences: List<Absence>,
        calendarEnabled: Boolean,
        afterClassPrompt: Boolean
    ): List<Row> {
        if (!calendarEnabled || !afterClassPrompt) return emptyList()
        val today = now.toLocalDate().toString()
        val seen = HashSet<String>()
        lectures.forEach { seen.add(it.id) }
        absences.forEach { seen.add(it.id) }
        val rows = ArrayList<Row>()
        for (event in events) {
            if (event.dateKey != today || event.termReadingWeek || event.isExam) continue
            val end = event.end ?: continue
            if (!end.isBefore(now)) continue
            val id = rowId(event, today)
            if (id in seen || "$id-absence" in seen) continue
            rows.add(
                Row(
                    id = id,
                    event = event,
                    date = today,
                    course = courseFor(event),
                    title = event.summary.trim().ifEmpty { "Class" },
                    end = end
                )
            )
            if (rows.size >= MAX_ROWS) break
        }
        return rows
    }

    /** The plugin's `calendar-<hashString(uid|summary + "|" + date)>` id. */
    fun rowId(event: ClassEvent, date: String): String =
        "calendar-${hashString("${event.uid.ifEmpty { event.summary }}|$date")}"

    /** The plugin's lecture id for an attended row, and its matching absence id. */
    fun absenceId(rowId: String): String = "$rowId-absence"

    /**
     * `event.course`, then `cleanSubjectTitle(summary)`, then the raw summary.
     * The prompt uses the middle form for a title such as `Matematyka (WYK)`.
     */
    fun courseFor(event: ClassEvent): String {
        val explicit = event.course.trim()
        if (explicit.isNotEmpty()) return explicit
        val cleaned = cleanSubjectTitle(event.summary)
        return cleaned.ifEmpty { event.summary.trim() }
    }

    private val CLEAN_SUBJECT_PATTERNS = listOf(
        Regex("^(egzamin(\\s+poprawkowy)?|kolokwium|zaliczenie|exam|retake\\s+exam|klausur|prüfung|examen|partiel|test)\\s*[:\\-–—]\\s*", RegexOption.IGNORE_CASE),
        Regex("\\s*-\\s*(I|II|III|1|2|3)\\s*(termin|term|prüfungstermin)$", RegexOption.IGNORE_CASE),
        Regex("\\s*\\((wyk(ład)?|lec(ture)?|vorlesung|vl|cm)\\)", RegexOption.IGNORE_CASE),
        Regex("\\s*\\((lab(oratorium|oratory)?|praktikum|pr|tp)\\)", RegexOption.IGNORE_CASE),
        Regex("\\s*\\((ćw(iczenia)?|cw(iczenia)?|ex(ercises)?|tut(orial)?|übung|ue|üb|td)\\)", RegexOption.IGNORE_CASE),
        Regex("\\s*\\((lekt(orat)?|lang(uage)?|sprachkurs)\\)", RegexOption.IGNORE_CASE),
        Regex("\\s*\\((proj(ekt|ect)?|projet)\\)", RegexOption.IGNORE_CASE),
        Regex("\\s*\\((sem(inarium|inar)?|séminaire)\\)", RegexOption.IGNORE_CASE),
        Regex("\\s*\\[[WwLlCcPpSsEe]\\]"),
        Regex("\\s*-\\s*(wykład|ćwiczenia|laboratorium|projekt|seminarium|lektorat|egzamin|kolokwium|zaliczenie|lecture|laboratory|exercises|tutorial|seminar|project|exam|vorlesung|übung|praktikum|klausur|cours|travaux\\s+dirigés|travaux\\s+pratiques|examen)", RegexOption.IGNORE_CASE)
    )

    /** `calendar-model.js:571`: strip a class-kind suffix, or keep the raw title. */
    fun cleanSubjectTitle(value: String): String {
        val raw = value.trim()
        if (raw.isEmpty()) return ""
        var cleaned = raw
        for (pattern in CLEAN_SUBJECT_PATTERNS) cleaned = cleaned.replace(pattern, "")
        cleaned = cleaned.replace(Regex("\\s{2,}"), " ").trim()
        return cleaned.ifEmpty { raw }
    }

    /** `util.js:hashString`: 32-bit FNV-1a, base 36, unsigned. */
    fun hashString(text: String): String {
        var h = -2128831035 // 2166136261 as a signed Int
        for (ch in text) {
            h = h xor ch.code
            h *= 16777619
        }
        return java.lang.Integer.toUnsignedString(h, 36)
    }

    /** The attended and absent actions produce these rows, in the plugin's order. */
    fun apply(
        event: ClassEvent,
        date: String,
        attended: Boolean,
        existingLectures: List<Lecture>,
        existingAbsences: List<Absence>,
        createdAt: Long = 0L
    ): Pair<List<Lecture>, List<Absence>> {
        val id = rowId(event, date)
        val course = courseFor(event)
        val lectures = existingLectures.filterNot { it.id == id }
        val absences = existingAbsences.filterNot { it.id == absenceId(id) }
        return if (attended) {
            val lecture = Lecture(
                id = id,
                course = course,
                date = date,
                title = event.summary.trim().ifEmpty { "Class" },
                createdAt = createdAt
            )
            (lectures + lecture).takeLast(MAX_LECTURES) to absences
        } else {
            val absence = Absence(
                id = absenceId(id),
                subject = course,
                date = date,
                reason = "Calendar class",
                createdAt = createdAt
            )
            lectures to (absences + absence).takeLast(MAX_ABSENCES)
        }
    }
}
