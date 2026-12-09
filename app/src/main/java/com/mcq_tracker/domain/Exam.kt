package com.mcq_tracker.domain

import com.mcq_tracker.data.QuestionEntity
import java.util.Base64

/**
 * Port of the timed-test rules in `exam-view.js` and `exam-sections.js`:
 * sequential sections with their own timer, questions picked once and split in
 * order, navigation inside the current section, and a test that can be left and
 * picked back up (an expired saved test is marked on restore).
 */
data class SectionSpec(val name: String, val count: Int, val minutes: Int)

data class ExamSection(
    val name: String,
    val count: Int,
    val minutes: Int,
    val start: Int,
    val end: Int,
    val endAt: Long
)

data class ExamItem(
    val question: QuestionEntity,
    val section: Int,
    val sel: String = "",
    val confidence: Int = 0,
    val flagged: Boolean = false,
    val seconds: Double = 0.0
)

data class ExamSetup(
    val sections: List<SectionSpec> = listOf(SectionSpec("Section 1", 10, 12)),
    val from: Int = 1,
    val to: Int = 0,
    val mode: SessionMode = SessionMode.SMART,
    val passScore: Int = 0,
    /** `cbt-exam.js`: the computer-based layout, not a second exam engine. */
    val cbt: Boolean = false
)

data class PackedItem(
    val id: String,
    val sel: String,
    val confidence: Int,
    val flagged: Boolean,
    val seconds: Double
)

data class PackedExam(
    val specs: List<SectionSpec>,
    val ends: List<Long>,
    val idx: Int,
    val sectionIdx: Int,
    val startedAt: Long,
    val deadline: Long,
    val allowedSeconds: Int,
    val mode: SessionMode,
    val from: Int,
    val to: Int,
    val passScore: Int = 0,
    val items: List<PackedItem>
)

object Exam {
    private const val VERSION = "v1"

    /** `normalizeSections`: fit the blueprint's shape to the requested totals. */
    fun normalizeSections(raw: List<SectionSpec>, totalCount: Int, totalMinutes: Int): List<SectionSpec> {
        val count = totalCount.coerceIn(1, 200)
        val minutes = totalMinutes.coerceIn(1, 300)
        var list = raw.mapIndexed { index, spec ->
            SectionSpec(
                name = spec.name.trim().take(60).ifEmpty { "Section ${index + 1}" },
                count = spec.count.coerceIn(1, 200),
                minutes = spec.minutes.coerceIn(1, 300)
            )
        }.toMutableList()
        if (list.isEmpty()) list = mutableListOf(SectionSpec("Section 1", count, minutes))
        while (list.size > count) list.removeAt(list.size - 1)
        if (list.isEmpty()) list = mutableListOf(SectionSpec("Section 1", count, minutes))

        var sum = list.sumOf { it.count }
        if (sum > count) {
            var excess = sum - count
            for (i in list.indices.reversed()) {
                if (excess <= 0) break
                val take = minOf(list[i].count - 1, excess)
                list[i] = list[i].copy(count = list[i].count - take)
                excess -= take
            }
            list = list.filter { it.count > 0 }.toMutableList()
        } else if (sum < count) {
            list[list.size - 1] = list[list.size - 1].copy(count = list[list.size - 1].count + count - sum)
        }

        var mins = list.sumOf { it.minutes }
        if (mins < minutes) {
            list[list.size - 1] = list[list.size - 1].copy(minutes = list[list.size - 1].minutes + minutes - mins)
        } else if (mins > minutes) {
            var excess = mins - minutes
            for (i in list.indices.reversed()) {
                if (excess <= 0) break
                val take = minOf(list[i].minutes - 1, excess)
                list[i] = list[i].copy(minutes = list[i].minutes - take)
                excess -= take
            }
        }
        if (list.isEmpty()) list = mutableListOf(SectionSpec("Section 1", count, minutes))
        return list
    }

    /** `buildSections`: bounds and cumulative absolute end times. */
    fun buildSections(itemCount: Int, specs: List<SectionSpec>, startedAt: Long): List<ExamSection> {
        val total = itemCount.coerceAtLeast(0)
        val totalMinutes = specs.sumOf { it.minutes.coerceIn(1, 300) }.coerceAtLeast(1)
        val clean = normalizeSections(specs, if (total > 0) total else 1, totalMinutes)
        val out = mutableListOf<ExamSection>()
        var cursor = 0
        for (spec in clean) {
            if (cursor >= total) break
            val take = minOf(spec.count, total - cursor)
            if (take <= 0) continue
            out += ExamSection(spec.name, take, spec.minutes, cursor, cursor + take, 0L)
            cursor += take
        }
        if (out.isEmpty()) return emptyList()
        if (cursor < total) {
            val last = out.last()
            out[out.size - 1] = last.copy(count = total - last.start, end = total)
        }
        var elapsed = 0
        return out.map { section ->
            elapsed += section.minutes
            section.copy(endAt = startedAt + elapsed * 60_000L)
        }
    }

    fun sectionAt(sections: List<ExamSection>, index: Int): Int {
        if (sections.isEmpty()) return -1
        for ((at, section) in sections.withIndex()) {
            if (index in section.start until section.end) return at
        }
        return sections.size - 1
    }

    /** `sliceQuestionRange`: 1-based, inclusive; `to` 0 or empty means the end. */
    fun <T> sliceRange(items: List<T>, from: Int, to: Int): List<T> {
        val start = maxOf(1, from)
        val end = if (to <= 0) items.size else minOf(items.size, to)
        if (end < start) return emptyList()
        return items.subList(start - 1, end)
    }

    /** A matching item is answered only when every row has a pick. */
    fun itemAnswered(question: QuestionEntity, sel: String): Boolean {
        if (question.questionType == QuestionMode.MATCH) {
            val picks = Matching.parsePicks(sel)
            return picks.size == question.pairs.size && picks.all { it >= 0 }
        }
        return sel.trim().isNotEmpty()
    }

    fun totalCount(specs: List<SectionSpec>): Int = specs.sumOf { it.count.coerceIn(1, 200) }

    fun totalMinutes(specs: List<SectionSpec>): Int = specs.sumOf { it.minutes.coerceIn(1, 300) }

    fun encodeSections(specs: List<SectionSpec>): String = specs.joinToString("\n") {
        "${encodeText(it.name)}|${it.count}|${it.minutes}"
    }

    fun decodeSections(raw: String?): List<SectionSpec> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.lines().mapNotNull { line ->
            val parts = line.split("|")
            if (parts.size != 3) return@mapNotNull null
            val count = parts[1].toIntOrNull() ?: return@mapNotNull null
            val minutes = parts[2].toIntOrNull() ?: return@mapNotNull null
            SectionSpec(decodeText(parts[0]).ifEmpty { "Section" }, count, minutes)
        }
    }

    fun pack(exam: PackedExam): String {
        val lines = mutableListOf(
            VERSION,
            listOf(
                exam.idx, exam.sectionIdx, exam.startedAt, exam.deadline, exam.allowedSeconds,
                exam.from, exam.to, exam.mode.name
            ).joinToString("|")
        )
        exam.specs.forEach { lines += "s|${encodeText(it.name)}|${it.count}|${it.minutes}" }
        exam.ends.forEach { lines += "e|$it" }
        lines += "p|${exam.passScore}"
        exam.items.forEach {
            lines += "i|${encodeText(it.id)}|${encodeText(it.sel)}|${it.confidence}|" +
                "${if (it.flagged) 1 else 0}|${Math.round(it.seconds * 1000)}"
        }
        return lines.joinToString("\n")
    }

    fun unpack(raw: String?): PackedExam? {
        if (raw.isNullOrBlank()) return null
        val lines = raw.split("\n")
        if (lines.firstOrNull() != VERSION) return null
        val head = lines.getOrNull(1)?.split("|") ?: return null
        if (head.size < 8) return null
        val idx = head[0].toIntOrNull() ?: return null
        val sectionIdx = head[1].toIntOrNull() ?: return null
        val startedAt = head[2].toLongOrNull() ?: return null
        val deadline = head[3].toLongOrNull() ?: return null
        val allowed = head[4].toIntOrNull() ?: return null
        val from = head[5].toIntOrNull() ?: return null
        val to = head[6].toIntOrNull() ?: return null
        val mode = runCatching { SessionMode.parseOr(head[7]) }.getOrDefault(SessionMode.SMART)
        val specs = lines.filter { it.startsWith("s|") }.mapNotNull { line ->
            val parts = line.split("|")
            if (parts.size != 4) return@mapNotNull null
            val count = parts[2].toIntOrNull() ?: return@mapNotNull null
            val minutes = parts[3].toIntOrNull() ?: return@mapNotNull null
            SectionSpec(decodeText(parts[1]), count, minutes)
        }
        val ends = lines.filter { it.startsWith("e|") }.mapNotNull { it.removePrefix("e|").toLongOrNull() }
        val passScore = lines.firstOrNull { it.startsWith("p|") }
            ?.removePrefix("p|")?.toIntOrNull() ?: 0
        val items = lines.filter { it.startsWith("i|") }.mapNotNull { line ->
            val parts = line.split("|", limit = 6)
            if (parts.size != 6) return@mapNotNull null
            val confidence = parts[3].toIntOrNull() ?: 0
            val seconds = parts[5].toLongOrNull() ?: 0L
            PackedItem(
                id = decodeText(parts[1]),
                sel = decodeText(parts[2]),
                confidence = confidence,
                flagged = parts[4] == "1",
                seconds = seconds / 1000.0
            )
        }
        if (items.isEmpty() || startedAt <= 0L || deadline <= 0L) return null
        return PackedExam(specs, ends, idx, sectionIdx, startedAt, deadline, allowed, mode, from, to, passScore, items)
    }

    private fun encodeText(value: String): String =
        Base64.getUrlEncoder().withoutPadding().encodeToString(value.toByteArray(Charsets.UTF_8))

    private fun decodeText(value: String): String =
        runCatching { String(Base64.getUrlDecoder().decode(value), Charsets.UTF_8) }.getOrDefault("")
}
