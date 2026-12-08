package com.mcq_tracker.domain

import java.text.Normalizer

/** Port of `src/card-grading.js`; the deterministic grader runs before any AI. */
object CardGrading {
    val ANSWER_MODES = listOf("flip", "type", "speak", "auto")
    val STRICTNESS = listOf("strict", "standard", "lenient")

    private val ARTICLES = setOf(
        "a", "an", "the", "el", "la", "los", "las", "un", "una", "unos", "unas",
        "le", "les", "l'", "der", "die", "das", "ein", "eine"
    )
    private val STOP_WORDS = ARTICLES + setOf(
        "is", "are", "was", "were", "be", "been", "being",
        "of", "to", "in", "on", "for", "with", "and", "or",
        "that", "this", "it", "as", "at", "by", "from"
    )

    data class Verdict(
        val verdict: String,
        val suggestedGrade: String,
        val reason: String,
        val matchedBy: String,
        val confidence: Double,
        val missing: List<String> = emptyList(),
        val present: List<String> = emptyList()
    )

    fun normalizeAnswerMode(value: String?, fallback: String? = null): String {
        val mode = value.orEmpty().trim().lowercase()
        return if (mode in ANSWER_MODES) mode else fallback ?: "flip"
    }

    fun resolveAnswerMode(value: String?, isMobile: Boolean): String {
        val mode = normalizeAnswerMode(value, "flip")
        return if (mode == "auto") if (isMobile) "flip" else "type" else mode
    }

    fun normalizeStrictness(value: String?, fallback: String? = null): String {
        val level = value.orEmpty().trim().lowercase()
        return if (level in STRICTNESS) level else fallback ?: "standard"
    }

    fun plainText(value: String?): String = value.orEmpty()
        .replace(Regex("!\\[[^\\]]*\\]\\([^)]*\\)"), " ")
        .replace(Regex("\\[([^\\]]+)\\]\\([^)]*\\)"), "$1")
        .replace(Regex("[*_`>#]"), " ")
        .replace(Regex("^\\s*[-+]\\s+", RegexOption.MULTILINE), " ")

    fun normalized(value: String?, strictness: String = "standard"): String {
        val level = normalizeStrictness(strictness)
        var text = Normalizer.normalize(plainText(value), Normalizer.Form.NFKC).trim().lowercase()
        text = text.replace(Regex("[’‘`´]"), "'").replace(Regex("[“”]"), "\"")
        if (level != "strict") {
            text = Normalizer.normalize(text, Normalizer.Form.NFD)
                .replace(Regex("[\\u0300-\\u036f]"), "")
        }
        text = text.replace(Regex("[^\\p{L}\\p{N}\\s'-]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (level != "strict") {
            val words = text.split(" ").filter { it.isNotEmpty() }.toMutableList()
            while (words.size > 1 && ARTICLES.contains(words.first())) words.removeAt(0)
            text = words.joinToString(" ")
        }
        return text
    }

    fun contentTokens(value: String?, strictness: String = "standard"): List<String> =
        normalized(value, strictness).split(" ").filter { it.isNotEmpty() && !STOP_WORDS.contains(it) }

    fun parseVariants(value: List<String>?): List<String> = value.orEmpty().map { it.trim() }.filter { it.isNotEmpty() }

    fun parseVariants(value: String?): List<String> = value.orEmpty()
        .split(Regex("\\s*(?:\\||;|\\n)\\s*")).map { it.trim() }.filter { it.isNotEmpty() }

    fun editDistance(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        var previous = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val current = IntArray(b.length + 1)
            current[0] = i
            for (j in 1..b.length) {
                current[j] = minOf(
                    current[j - 1] + 1,
                    previous[j] + 1,
                    previous[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1
                )
            }
            previous = current
        }
        return previous[b.length]
    }

    fun fuzzyLimit(length: Int, strictness: String): Int {
        val level = normalizeStrictness(strictness)
        if (level == "strict" || length <= 4) return 0
        if (level == "lenient") return when {
            length <= 8 -> 2
            length <= 20 -> 3
            else -> 4
        }
        return when {
            length <= 8 -> 1
            length <= 20 -> 2
            else -> 3
        }
    }

    private fun numberIn(value: String): Double? {
        val text = plainText(value).replace(",", "").replace(Regex("[−–—]"), "-")
        Regex("(-?\\d+(?:\\.\\d+)?)\\s*(?:x|×|\\*)\\s*10\\s*\\^?\\s*([+-]?\\d+)", RegexOption.IGNORE_CASE).find(text)?.let {
            return it.groupValues[1].toDoubleOrNull()?.times(Math.pow(10.0, it.groupValues[2].toDoubleOrNull() ?: 0.0))
        }
        return Regex("-?\\d+(?:\\.\\d+)?(?:e[+-]?\\d+)?", RegexOption.IGNORE_CASE).find(text)?.value?.toDoubleOrNull()
    }

    private fun closeNumbers(a: Double?, b: Double?, strictness: String): Boolean {
        if (a == null || b == null || !a.isFinite() || !b.isFinite()) return false
        val level = normalizeStrictness(strictness)
        val tolerance = when (level) {
            "strict" -> 1e-9
            "lenient" -> 0.02
            else -> 0.005
        }
        return kotlin.math.abs(a - b) <= maxOf(tolerance, kotlin.math.abs(a) * tolerance)
    }

    private fun numericMatch(expected: String, typed: String, strictness: String): Boolean {
        val a = NumericGrading.parseQuantity(expected)
        val b = NumericGrading.parseQuantity(typed)
        if (a != null && b != null) {
            var value = b.value
            if (a.unit.isNotEmpty() && b.unit.isNotEmpty() && a.unit != b.unit) {
                val (converted, error) = NumericGrading.convertValue(b.value, b.unit, a.unit)
                if (error.isNotEmpty() || converted == null) return false
                value = converted
            }
            return closeNumbers(a.value, value, strictness)
        }
        val na = numberIn(expected) ?: return false
        val nb = numberIn(typed) ?: return false
        if (!na.isFinite() || !nb.isFinite()) return false
        val expectedWords = normalized(expected, strictness)
            .replace(Regex("[-+]?\\d*\\.?\\d+(?:e[-+]?\\d+)?"), " ")
            .replace(Regex("\\b(?:x|times|10)\\b"), " ")
            .split(" ").filter { it.isNotEmpty() && !STOP_WORDS.contains(it) }
        val typedText = normalized(typed, strictness)
        if (expectedWords.isNotEmpty() && !expectedWords.all { typedText.contains(it) }) return false
        return closeNumbers(na, nb, strictness)
    }

    private fun verdict(
        verdict: String,
        reason: String,
        matchedBy: String,
        confidence: Double,
        missing: List<String> = emptyList()
    ): Verdict = Verdict(
        verdict = verdict,
        suggestedGrade = when (verdict) {
            "correct" -> "good"
            "partial" -> "hard"
            else -> "again"
        },
        reason = reason,
        matchedBy = matchedBy,
        confidence = confidence,
        missing = missing
    )

    fun gradeTypedAnswer(expected: String?, typed: String?, strictness: String = "standard", variants: List<String>? = null): Verdict {
        val level = normalizeStrictness(strictness)
        val expectedText = expected.orEmpty().trim()
        val typedText = typed.orEmpty().trim()
        if (typedText.isEmpty()) return verdict("incorrect", "Type or dictate an answer first.", "empty", 0.0)
        if (expectedText.isEmpty()) return verdict("incorrect", "This card has no stored answer to compare with.", "missing-key", 0.0)
        val candidates = (listOf(expectedText) + parseVariants(variants)).toMutableList()
        if (expectedText.contains(" · ")) candidates += expectedText.split(Regex("\\s*·\\s*")).filter { it.isNotEmpty() }
        val typedNorm = normalized(typedText, level)
        candidates.forEach { candidate ->
            if (candidate.isNotEmpty() && normalized(candidate, level) == typedNorm) {
                val exact = candidate == expectedText
                return verdict("correct", if (exact) "Exact match." else "Matched an accepted answer.", if (exact) "exact" else "variant", 1.0)
            }
        }
        candidates.forEach { candidate ->
            if (candidate.isNotEmpty() && numericMatch(candidate, typedText, level)) {
                return verdict("correct", "Matched numerically.", "numeric", 0.9)
            }
        }
        var bestDistance = Int.MAX_VALUE
        var bestCandidate = ""
        candidates.forEach { candidate ->
            val candidateNorm = normalized(candidate, level)
            val distance = editDistance(candidateNorm, typedNorm)
            if (distance < bestDistance) {
                bestDistance = distance
                bestCandidate = candidateNorm
            }
        }
        val limit = fuzzyLimit(bestCandidate.length, level)
        if (limit > 0 && bestDistance <= limit && bestDistance.toDouble() / maxOf(1, bestCandidate.length) <= 0.34) {
            return verdict("correct", "A small spelling difference; treated as correct.", "typo", 0.7)
        }
        val expectedTokens = contentTokens(expectedText, level)
        val typedTokens = contentTokens(typedText, level).toSet()
        val missing = expectedTokens.filter { !typedTokens.contains(it) }
        val coverage = if (expectedTokens.isEmpty()) 0.0 else (expectedTokens.size - missing.size).toDouble() / expectedTokens.size
        val partialAt = when (level) {
            "lenient" -> 0.4
            "strict" -> 0.9
            else -> 0.6
        }
        if (coverage >= partialAt && expectedTokens.isNotEmpty()) {
            return verdict(
                "partial",
                if (missing.isNotEmpty()) "Partly there. Missing: ${missing.joinToString(", ")}." else "The key idea is there, but the wording differs.",
                "tokens",
                coverage,
                missing
            )
        }
        return verdict(
            "incorrect",
            if (missing.isNotEmpty()) "Not enough of the answer. Missing: ${missing.joinToString(", ")}." else "That does not match the stored answer.",
            "none",
            maxOf(0.0, coverage),
            missing
        )
    }
}
