package com.mcq_tracker.domain

/**
 * Port of the plugin's `src/matching.js` for the grading half: pairs are read
 * from a note's `## Pairs` section and an attempt stores each row's chosen
 * index in the note's own pair order, so a restart grades identically.
 */
object Matching {
    /** Case, whitespace, surrounding punctuation and a leading article are ignored. */
    fun normalizeTextAnswer(value: String): String =
        value.replace(Regex("\\s+"), " ")
            .trim()
            .lowercase()
            .replace(Regex("^[\\s\"'“”‘’\\(\\[\\{]+|[\\s\"'“”‘’)\\]}.,;:!?]+$"), "")
            .replace(Regex("^(?:a|an|the)\\s+"), "")
            .replace(Regex("\\s+"), " ")

    /** One `- Left :: Right` line, or null when the line is not a pair. */
    fun parsePairLine(line: String): Pair<String, String>? {
        val text = line.replace(Regex("^\\s*[-*+]\\s+"), "")
            .replace(Regex("^\\s*\\d+[.)]\\s+"), "")
            .trim()
        val match = Regex("^(.+?)\\s*(?:::|=>|->)\\s*(.+)$").find(text) ?: return null
        val left = match.groupValues[1].trim()
        val right = match.groupValues[2].trim()
        if (left.isEmpty() || right.isEmpty()) return null
        return left to right
    }

    /** Pairs from a `## Pairs` section; a repeated left item is ignored. */
    fun parsePairs(text: String): List<Pair<String, String>> {
        val out = ArrayList<Pair<String, String>>()
        val seen = HashSet<String>()
        for (line in text.split("\n")) {
            val pair = parsePairLine(line) ?: continue
            val key = normalizeTextAnswer(pair.first)
            if (key.isEmpty() || seen.contains(key)) continue
            seen.add(key)
            out.add(pair)
        }
        return out
    }

    /** FNV-1a 32-bit, as `seedValue` in `src/matching.js:50-57`. */
    fun seedValue(seed: String): Int {
        var h = 2166136261L.toInt()
        for (ch in seed) {
            h = h xor ch.code
            h *= 16777619
        }
        return h
    }

    /**
     * Port of `shuffleForSeed` (`src/matching.js:60-75`): a stable xorshift
     * shuffle, so a re-render or a restart keeps the same option order.
     */
    fun shuffleForSeed(list: List<Int>, seed: String): List<Int> {
        val arr = list.toMutableList()
        var h = seedValue(seed).takeIf { it != 0 } ?: 1
        for (i in arr.size - 1 downTo 1) {
            h = h xor (h shl 13)
            h = h xor (h ushr 17)
            h = h xor (h shl 5)
            val j = ((h.toLong() and 0xFFFFFFFFL) % (i + 1)).toInt()
            val swap = arr[i]
            arr[i] = arr[j]
            arr[j] = swap
        }
        return arr
    }

    /** Reads `[2,0,1]`; a missing or malformed pick becomes -1. */
    fun parsePicks(value: String): List<Int> {
        val text = value.trim()
        if (text.isEmpty()) return emptyList()
        val inner = text.removePrefix("[").removeSuffix("]").trim()
        if (inner.isEmpty()) return emptyList()
        return inner.split(",").map { part -> part.trim().toIntOrNull() ?: -1 }
    }

    /** Grades a full matching attempt against the note's pairs. */
    fun grade(pairs: List<Pair<String, String>>, chosen: String): GradedAnswer {
        val picks = parsePicks(chosen)
        var right = 0
        for ((index, pair) in pairs.withIndex()) {
            val at = picks.getOrNull(index) ?: -1
            val picked = if (at in pairs.indices) pairs[at].second.trim() else ""
            if (picked.isNotEmpty() && normalizeTextAnswer(picked) == normalizeTextAnswer(pair.second)) {
                right++
            }
        }
        val total = pairs.size
        val missed = total - right
        return GradedAnswer(
            correct = total > 0 && right == total,
            mode = "match",
            interpreted = "$right of $total pairs matched",
            reason = if (missingReason(missed).isEmpty()) "" else "${missingReason(missed)} not matched",
            expected = pairs.joinToString("; ") { "${it.first} → ${it.second}" }
        )
    }

    private fun missingReason(missed: Int): String =
        if (missed == 0) "" else "$missed pair${if (missed == 1) "" else "s"}"
}
