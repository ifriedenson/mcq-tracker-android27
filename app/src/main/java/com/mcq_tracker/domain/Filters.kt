package com.mcq_tracker.domain

import com.mcq_tracker.data.QuestionEntity

/**
 * Port of `src/filters.js`: a filter holds values per field; within one field
 * the values are OR, every non-empty field must match (AND). Several sets are
 * OR'd together, and no active set means everything matches.
 *
 * `folder` is not a property: it comes from the note's path and includes every
 * parent folder, so picking `A` also finds notes in `A/B`.
 */
object Filters {
    val FIELDS = listOf(
        FilterField("folder", "Question folder"),
        FilterField("course", "Course"),
        FilterField("test", "Test"),
        FilterField("section", "Section"),
        FilterField("domain", "Domain"),
        FilterField("skill", "Skill"),
        FilterField("unit", "Unit"),
        FilterField("difficulty", "Difficulty"),
        FilterField("last_error_type", "Error type")
    )

    private const val VALUE_SEPARATOR = "\u001f"
    private const val SET_SEPARATOR = "\n\n"

    fun folderChain(path: String): List<String> {
        val parts = path.split("/").dropLast(1)
        if (parts.isEmpty()) return listOf("/")
        return parts.indices.map { index -> parts.take(index + 1).joinToString("/") }
    }

    fun folderLabel(path: String, root: String): String {
        if (path == "/") return "(vault root)"
        val cleanRoot = root.trim().trim('/')
        return if (cleanRoot.isNotEmpty() && path.startsWith("$cleanRoot/")) {
            path.removePrefix("$cleanRoot/")
        } else {
            path
        }
    }

    fun values(question: QuestionEntity, field: String): List<String> = when (field) {
        "folder" -> folderChain(question.path)
        "last_error_type" -> listOfNotNull(question.lastErrorType.takeIf { it.isNotBlank() })
        else -> listOfNotNull(property(question, field).takeIf { it.isNotBlank() })
    }

    private fun property(question: QuestionEntity, field: String): String = when (field) {
        "course" -> question.course
        "test" -> question.test
        "section" -> question.section
        "domain" -> question.domain
        "skill" -> question.skill
        "unit" -> question.unit
        "difficulty" -> question.difficulty
        else -> ""
    }

    fun hasFilters(set: FilterSet): Boolean = FIELDS.any { set.of(it.key).isNotEmpty() }

    fun activeSets(sets: List<FilterSet>): List<FilterSet> = sets.filter(::hasFilters)

    fun matches(question: QuestionEntity, set: FilterSet, skip: String? = null): Boolean =
        FIELDS.all { field ->
            if (field.key == skip) return@all true
            val want = set.of(field.key)
            want.isEmpty() || values(question, field.key).any { it in want }
        }

    fun matchesAny(question: QuestionEntity, sets: List<FilterSet>): Boolean {
        val active = activeSets(sets)
        return active.isEmpty() || active.any { matches(question, it) }
    }

    data class OptionCount(val value: String, val count: Int)

    /** Values for one field with how many notes hold them, other choices applied. */
    fun optionCounts(questions: List<QuestionEntity>, set: FilterSet, field: String): List<OptionCount> {
        val counts = LinkedHashMap<String, Int>()
        for (question in questions) {
            if (!matches(question, set, skip = field)) continue
            for (value in values(question, field)) counts[value] = (counts[value] ?: 0) + 1
        }
        return counts.map { OptionCount(it.key, it.value) }
            .sortedWith(Comparator { a, b -> ResultsExport.naturalCompare(a.value, b.value) })
    }

    data class PoolSummary(val match: Int, val due: Int, val newCount: Int, val inMode: Int)

    /** The plugin's pool line: `N match · N due · N new · N in this mode`. */
    fun summary(
        questions: List<QuestionEntity>,
        sets: List<FilterSet>,
        mode: SessionMode,
        today: String
    ): PoolSummary {
        val pool = questions.filter { matchesAny(it, sets) }
        return PoolSummary(
            match = pool.size,
            due = pool.count { QuestionQueue.isDue(it, today) },
            newCount = pool.count { it.attempts == 0 },
            inMode = pool.count { inMode(it, mode, today) }
        )
    }

    /** The plugin's `MODE_PRED`: due, unseen, missed, flagged narrow the pool. */
    fun inMode(question: QuestionEntity, mode: SessionMode, today: String): Boolean = when (mode) {
        SessionMode.DUE -> QuestionQueue.isDue(question, today)
        SessionMode.NEW -> question.attempts == 0
        SessionMode.FLAGGED -> question.flagged
        else -> true
    }

    /** A stable comparison for "has unsaved changes", ignoring value and set order. */
    fun signature(sets: List<FilterSet>, mode: SessionMode): String {
        val normalized = activeSets(sets).map { set ->
            FIELDS.mapNotNull { field ->
                val chosen = set.of(field.key).sorted()
                if (chosen.isEmpty()) null else "${field.key}=${chosen.joinToString(VALUE_SEPARATOR)}"
            }.sorted().joinToString("&")
        }.sorted().joinToString("|")
        return normalized + "||" + mode.name
    }

    fun encodeSets(sets: List<FilterSet>): String = sets.joinToString(SET_SEPARATOR) { set ->
        set.values.entries
            .filter { it.value.isNotEmpty() }
            .joinToString("\n") { "${it.key}\t${it.value.joinToString(VALUE_SEPARATOR)}" }
    }

    fun decodeSets(raw: String?): List<FilterSet> {
        if (raw.isNullOrEmpty()) return listOf(FilterSet())
        val decoded = raw.split(SET_SEPARATOR).map { block ->
            val values = LinkedHashMap<String, List<String>>()
            block.lines().forEach { line ->
                val tab = line.indexOf('\t')
                if (tab <= 0) return@forEach
                val key = line.substring(0, tab)
                val chosen = line.substring(tab + 1)
                    .split(VALUE_SEPARATOR)
                    .filter { it.isNotEmpty() }
                if (FIELDS.any { it.key == key } && chosen.isNotEmpty()) values[key] = chosen
            }
            FilterSet(values)
        }
        return decoded.ifEmpty { listOf(FilterSet()) }
    }
}

data class FilterField(val key: String, val label: String)

/** One set of choices. Values keep their insertion order like the plugin's arrays. */
data class FilterSet(val values: Map<String, List<String>> = emptyMap()) {
    fun of(field: String): List<String> = values[field].orEmpty()

    fun toggle(field: String, value: String): FilterSet {
        val current = of(field)
        val next = if (value in current) current - value else current + value
        val map = values.toMutableMap()
        if (next.isEmpty()) map.remove(field) else map[field] = next
        return FilterSet(map)
    }

    fun clear(field: String): FilterSet = FilterSet(values - field)

    val isEmpty: Boolean get() = values.values.all { it.isEmpty() }
}
