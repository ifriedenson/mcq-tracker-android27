package com.mcq_tracker.domain

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Port of the card half of `src/notes.js`, `src/sm2.js`, `src/fsrs.js` and
 * `src/cram.js`. The question-side ladder in Scheduler.kt is deliberately not
 * reused: the plugin's card ladder adds explicit Easy/Hard rungs and a
 * separate same-day rule, so sharing it would change the spacing.
 */
object CardScheduler {
    val GRADES = listOf("again", "hard", "good", "easy")
    val DEFAULT_INTERVALS = listOf(1, 3, 7, 21, 60)
    val CRAM_MINUTES = mapOf("again" to 3, "hard" to 5, "good" to 10, "easy" to 1440)
    val RATING = mapOf("again" to 1, "hard" to 2, "good" to 3, "easy" to 4)
    private const val DAY_MS = 86_400_000.0
    private val STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss")

    data class Result(
        val nextReview: String,
        val nextReviewAt: String,
        val intervalDays: Int,
        val streak: Int,
        val correct: Boolean,
        val rating: Int,
        val sm2: String,
        val fsrs: String,
        val scheduler: String,
        val due: LocalDateTime
    )

    data class Sm2State(
        val reps: Int,
        val interval: Int,
        val ease: Double,
        val due: LocalDateTime?,
        val last: LocalDateTime?,
        val lapses: Int,
        val encoded: String = ""
    )

    data class FsrsState(
        val state: Int,
        val due: LocalDateTime?,
        val last: LocalDateTime?,
        val stability: Double,
        val difficulty: Double,
        val elapsed: Double,
        val scheduled: Double,
        val steps: Int,
        val reps: Int,
        val lapses: Int
    )

    data class Sm2Settings(
        val startingEase: Double = 2.5,
        val minEase: Double = 1.3,
        val graduatingInterval: Int = 1,
        val easyInterval: Int = 4,
        val hardMultiplier: Double = 1.2,
        val easyBonus: Double = 1.3,
        val easeDecrement: Double = 0.2,
        val easeIncrement: Double = 0.15,
        val maxInterval: Int = 3650
    )

    private val DEFAULT_W = doubleArrayOf(
        0.212, 1.2931, 2.3065, 8.2956, 6.4133, 0.8334, 3.0194, 1e-3,
        1.8722, 0.1666, 0.796, 1.4835, 0.0614, 0.2629, 1.6483, 0.6014,
        1.8729, 0.5425, 0.0912, 0.0658, 0.1542
    )
    private const val S_MIN = 1e-3
    private const val S_MAX = 36500.0

    fun normalizeSm2(value: Sm2Settings): Sm2Settings = value.copy(
        minEase = value.minEase.coerceIn(1.3, 5.0),
        startingEase = max(value.minEase, value.startingEase.coerceIn(1.3, 5.0)),
        graduatingInterval = value.graduatingInterval.coerceIn(1, 365),
        easyInterval = value.easyInterval.coerceIn(1, 3650),
        hardMultiplier = value.hardMultiplier.coerceIn(1.0, 10.0),
        easyBonus = value.easyBonus.coerceIn(1.0, 10.0),
        easeDecrement = value.easeDecrement.coerceIn(0.0, 2.0),
        easeIncrement = value.easeIncrement.coerceIn(0.0, 2.0),
        maxInterval = value.maxInterval.coerceIn(1, 36500)
    )

    fun ladderDays(streak: Int, intervals: List<Int>, grade: String): Int {
        val iv = intervals.ifEmpty { DEFAULT_INTERVALS }
        val s = streak.coerceAtLeast(0)
        return when (grade) {
            "again" -> 1
            "hard" -> 2
            "easy" -> iv[min(max(s, 1), iv.size - 1)]
            else -> iv[min(max(s, 1) - 1, iv.size - 1)]
        }
    }

    fun adaptiveIntervalDays(days: Int, streak: Int, enabled: Boolean): Int {
        val base = max(1, days)
        if (!enabled) return base
        val known = (streak - 1).coerceIn(0, 4)
        return min(3650, max(base, (base * (1 + known * 0.15)).roundToInt()))
    }

    fun sameDay(grade: String, enabled: Boolean): Boolean =
        enabled && (grade == "again" || grade == "hard")

    fun cramDueAt(now: LocalDateTime, grade: String): LocalDateTime? {
        val minutes = CRAM_MINUTES[grade] ?: return null
        return now.plusMinutes(minutes.toLong())
    }

    fun cramLabel(grade: String): String = when (val minutes = CRAM_MINUTES[grade] ?: 0) {
        0 -> ""
        3, 5, 10 -> "${minutes}m"
        1440 -> "1d"
        else -> if (minutes % 1440 == 0) "${minutes / 1440}d" else "${(minutes / 60.0).roundToInt()}h"
    }

    fun formatInterval(days: Int): String {
        val d = days.coerceAtLeast(0)
        return when {
            d == 0 -> "today"
            d == 1 -> "1d"
            d < 14 -> "${d}d"
            d < 60 -> "${(d / 7.0).roundToInt()}w"
            d < 365 -> "${(d / 30.0).roundToInt()}mo"
            else -> String.format(java.util.Locale.US, "%.1fy", d / 365.0)
        }
    }

    fun review(card: Flashcards.Card, grade: String, now: LocalDateTime, settings: Flashcards.Settings, cram: Boolean = false): Result {
        val g = grade.lowercase().takeIf { it in GRADES } ?: "good"
        val scheduler = Flashcards.effectiveScheduler(card, settings)
        val intervals = Flashcards.effectiveIntervals(settings, card.deck)
        val prev = card.streak.coerceAtLeast(0)
        val streak = when (g) {
            "again" -> 0
            "hard" -> prev
            else -> prev + 1
        }
        var days = ladderDays(prev, intervals, g)
        if (settings.adaptiveFrequency && g != "again" && scheduler == "ladder") {
            days = adaptiveIntervalDays(days, streak, true)
        }
        val same = sameDay(g, settings.sameDayReviews)
        val sm2 = if (scheduler == "sm2") sm2Review(sm2Seed(card, now), RATING[g] ?: 3, now) else null
        val fsrs = if (scheduler == "fsrs") fsrsResult(fsrsSeed(card, now, settings.fsrsRetention), RATING[g] ?: 3, now, settings.fsrsRetention) else null
        val cramDue = if (cram) cramDueAt(now, g) else null
        val due = when {
            cramDue != null -> cramDue
            same -> now.toLocalDate().atStartOfDay()
            fsrs != null -> now.toLocalDate().plusDays(fsrs.interval.toLong()).atStartOfDay()
            sm2 != null -> now.toLocalDate().plusDays(sm2.interval.toLong()).atStartOfDay()
            else -> now.toLocalDate().plusDays(days.toLong()).atStartOfDay()
        }
        val interval = when {
            cramDue != null -> 0
            same -> 0
            fsrs != null -> fsrs.interval
            sm2 != null -> sm2.interval
            else -> days
        }
        return Result(
            nextReview = due.toLocalDate().toString(),
            nextReviewAt = if (cramDue != null) clam(cramDue) else "",
            intervalDays = interval.coerceAtLeast(0),
            streak = streak,
            correct = g != "again",
            rating = RATING[g] ?: 3,
            sm2 = sm2?.encoded ?: card.sm2,
            fsrs = fsrs?.encoded ?: card.fsrs,
            scheduler = if (fsrs != null) "fsrs" else if (sm2 != null) "sm2" else "ladder",
            due = due
        )
    }

    /** Read-only previews for the four rating buttons. */
    fun previews(card: Flashcards.Card, settings: Flashcards.Settings, now: LocalDateTime = LocalDateTime.now()): Map<String, Int> =
        GRADES.associateWith { review(card, it, now, settings).intervalDays }

    fun decodeSm2(value: String): Sm2State? {
        val text = value.trim()
        if (!text.startsWith("sm2|")) return null
        val p = text.split("|")
        if (p.size != 7) return null
        val reps = p[1].toIntOrNull() ?: return null
        val interval = p[2].toIntOrNull() ?: return null
        val ease = p[3].toDoubleOrNull() ?: return null
        val due = parseIso(p[4]) ?: return null
        val last = if (p[5] == "-") null else parseIso(p[5])
        val lapses = p[6].toIntOrNull() ?: return null
        if (reps < 0 || interval < 0 || lapses < 0 || ease !in 1.0..10.0) return null
        if (p[5] != "-" && last == null) return null
        return Sm2State(reps, interval, ease, due, last, lapses)
    }

    fun sm2Review(encoded: String, rating: Int, now: LocalDateTime): Sm2State {
        val settings = normalizeSm2(Sm2Settings())
        val previous = decodeSm2(encoded) ?: Sm2State(0, 0, settings.startingEase, now, null, 0)
        var reps = previous.reps
        var interval = previous.interval
        var ease = previous.ease.coerceIn(1.3, 10.0)
        var lapses = previous.lapses
        val grade = if (rating in 1..4) rating else 3
        when {
            grade == 1 -> {
                reps = 0
                interval = 1
                lapses += 1
                ease = max(settings.minEase, ease - settings.easeDecrement)
            }
            reps == 0 -> {
                interval = if (grade == 4) settings.easyInterval else settings.graduatingInterval
                reps = 1
                if (grade == 4) ease += settings.easeIncrement
            }
            reps == 1 -> {
                interval = when (grade) {
                    2 -> max(1, (interval * settings.hardMultiplier).roundToInt())
                    4 -> max(6, (6 * ease * settings.easyBonus).roundToInt())
                    else -> 6
                }
                reps = 2
                if (grade == 4) ease += settings.easeIncrement
            }
            else -> {
                val multiplier = when (grade) {
                    2 -> settings.hardMultiplier
                    4 -> ease * settings.easyBonus
                    else -> ease
                }
                interval = max(1, (interval * multiplier).roundToInt())
                reps += 1
                if (grade == 4) ease += settings.easeIncrement
            }
        }
        if (grade == 2) ease = max(settings.minEase, ease - settings.easeDecrement)
        interval = min(settings.maxInterval, interval)
        ease = min(5.0, max(settings.minEase, ease))
        val state = Sm2State(reps, interval, round6(ease), now.plusDays(interval.toLong()), now, lapses)
        return state.copy(encoded = encodeSm2(state))
    }

    fun decodeFsrs(value: String): FsrsState? {
        val text = value.trim()
        if (!text.startsWith("fsrs6|")) return null
        val p = text.split("|")
        if (p.size != 11) return null
        val state = p[1].toIntOrNull() ?: return null
        val due = parseIso(p[2]) ?: return null
        val last = if (p[3] == "-") null else parseIso(p[3])
        val numbers = p.drop(4).map { it.toDoubleOrNull() ?: return null }
        val lapses = p[10].toIntOrNull() ?: return null
        if (state !in 0..3 || p[3] != "-" && last == null) return null
        if (state != 0 && last == null) return null
        return FsrsState(
            state = state,
            due = due,
            last = last,
            stability = max(0.0, numbers[0]),
            difficulty = numbers[1].coerceIn(1.0, 10.0),
            elapsed = max(0.0, numbers[2]),
            scheduled = max(0.0, numbers[3]),
            steps = max(0, numbers[4].roundToInt()),
            reps = max(0, numbers[5].roundToInt()),
            lapses = max(0, lapses)
        )
    }

    /** Current FSRS recall estimate, or null for a card without a reviewed stability. */
    fun memoryNow(encoded: String, at: LocalDateTime): Double? {
        val state = decodeFsrs(encoded) ?: return null
        val last = state.last ?: return null
        if (state.stability <= 0) return null
        val elapsed = java.time.Duration.between(last, at).toMinutes().coerceAtLeast(0) / 1440.0
        return forgettingCurve(elapsed, state.stability).coerceIn(0.0, 1.0)
    }

    data class FsrsEncoded(val interval: Int, val encoded: String)

    fun fsrsResult(encoded: String, rating: Int, now: LocalDateTime, retention: Double): FsrsEncoded {
        val previous = decodeFsrs(encoded)
        val ret = retention.takeIf { it.isFinite() }?.coerceIn(0.85, 0.95) ?: 0.9
        val g = if (rating in 1..4) rating else 3
        val newCard = previous == null || previous.state == 0 || previous.stability <= 0
        val elapsed = if (previous == null || previous.last == null) 0.0 else {
            Duration.between(previous.last, now).toMillis().toDouble().div(DAY_MS).coerceAtLeast(0.0)
        }
        val oldStability = previous?.stability ?: 0.0
        val oldDifficulty = previous?.difficulty ?: 0.0
        val stabilityByGrade = DoubleArray(5)
        val difficultyByGrade = DoubleArray(5)
        for (grade in 1..4) {
            if (newCard) {
                stabilityByGrade[grade] = max(DEFAULT_W[grade - 1], 0.1)
                difficultyByGrade[grade] = initDifficulty(grade)
            } else {
                stabilityByGrade[grade] = if (grade == 1) {
                    val retrievability = forgettingCurve(elapsed, oldStability)
                    val afterFail = nextForgetStability(oldDifficulty, oldStability, retrievability)
                    min(oldStability, afterFail).coerceIn(S_MIN, S_MAX)
                } else {
                    val retrievability = forgettingCurve(elapsed, oldStability)
                    nextRecallStability(oldDifficulty, oldStability, retrievability, grade)
                }
                difficultyByGrade[grade] = nextDifficulty(oldDifficulty, grade)
            }
        }
        val modifier = intervalModifier(ret)
        val intervals = IntArray(5)
        for (grade in 1..4) intervals[grade] = nextInterval(stabilityByGrade[grade], modifier)
        intervals[1] = min(intervals[1], intervals[2])
        intervals[2] = max(intervals[2], intervals[1] + 1)
        intervals[3] = max(intervals[3], intervals[2] + 1)
        intervals[4] = max(intervals[4], intervals[3] + 1)
        val interval = max(1, intervals[g])
        val due = now.plusDays(interval.toLong())
        val state = FsrsState(
            state = 2,
            due = due,
            last = now,
            stability = round6(stabilityByGrade[g]),
            difficulty = round6(difficultyByGrade[g]),
            elapsed = round6(elapsed),
            scheduled = interval.toDouble(),
            steps = 0,
            reps = (previous?.reps ?: 0) + 1,
            lapses = (previous?.lapses ?: 0) + if (g == 1) 1 else 0
        )
        return FsrsEncoded(interval, encodeFsrs(state))
    }

    /** Replay the local append-only history when a card switches to SM-2. */
    private fun sm2Seed(card: Flashcards.Card, now: LocalDateTime): String {
        if (card.sm2.isNotBlank()) return card.sm2
        var state = Sm2State(0, 0, 2.5, now, null, 0)
        historyGrades(card, now).forEach { (at, grade) ->
            state = sm2Review(state.encoded, RATING[grade] ?: 3, at)
        }
        return state.encoded
    }

    /** Replay the local append-only history when a card switches to FSRS. */
    private fun fsrsSeed(card: Flashcards.Card, now: LocalDateTime, retention: Double): String {
        if (card.fsrs.isNotBlank()) return card.fsrs
        var state = ""
        historyGrades(card, now).forEach { (at, grade) ->
            state = fsrsResult(state, RATING[grade] ?: 3, at, retention).encoded
        }
        return state
    }

    private fun historyGrades(card: Flashcards.Card, now: LocalDateTime): List<Pair<LocalDateTime, String>> {
        if (card.historyJson.isBlank()) return emptyList()
        return runCatching {
            val array = org.json.JSONArray(card.historyJson)
            (0 until array.length()).mapNotNull { index ->
                val row = array.optJSONObject(index) ?: return@mapNotNull null
                val at = runCatching { LocalDateTime.parse(row.optString("when", "")) }.getOrNull()
                    ?: return@mapNotNull null
                val grade = row.optString("grade", "").lowercase()
                if (at.isAfter(now) || grade !in GRADES) null else at to grade
            }.sortedBy { it.first }
        }.getOrDefault(emptyList())
    }

    private fun initDifficultyRaw(grade: Int): Double =
        DEFAULT_W[4] - exp((grade - 1) * DEFAULT_W[5]) + 1

    private fun initDifficulty(grade: Int): Double = initDifficultyRaw(grade).coerceIn(1.0, 10.0)

    private fun nextDifficulty(difficulty: Double, grade: Int): Double {
        val delta = -DEFAULT_W[6] * (grade - 3)
        val next = difficulty + delta * (10 - difficulty) / 9
        return (DEFAULT_W[7] * initDifficultyRaw(4) + (1 - DEFAULT_W[7]) * next).coerceIn(1.0, 10.0)
    }

    private fun nextRecallStability(difficulty: Double, stability: Double, retrievability: Double, grade: Int): Double {
        val hardPenalty = if (grade == 2) DEFAULT_W[15] else 1.0
        val easyBound = if (grade == 4) DEFAULT_W[16] else 1.0
        val value = stability * (
            1 + exp(DEFAULT_W[8]) * (11 - difficulty) * stability.pow(-DEFAULT_W[9]) *
                (exp((1 - retrievability) * DEFAULT_W[10]) - 1) * hardPenalty * easyBound
            )
        return value.coerceIn(S_MIN, S_MAX)
    }

    private fun nextForgetStability(difficulty: Double, stability: Double, retrievability: Double): Double {
        val value = DEFAULT_W[11] * difficulty.pow(-DEFAULT_W[12]) *
            ((stability + 1).pow(DEFAULT_W[13]) - 1) * exp((1 - retrievability) * DEFAULT_W[14])
        return value.coerceIn(S_MIN, S_MAX)
    }

    private fun forgettingCurve(elapsedDays: Double, stability: Double): Double {
        val decay = -DEFAULT_W[20]
        val factor = exp((1 / decay) * ln(0.9)) - 1
        return (1 + factor * elapsedDays / stability).pow(decay)
    }

    private fun intervalModifier(retention: Double): Double {
        val decay = -DEFAULT_W[20]
        val factor = exp((1 / decay) * ln(0.9)) - 1
        return (retention.pow(1 / decay) - 1) / factor
    }

    private fun nextInterval(stability: Double, modifier: Double): Int =
        (stability * modifier).roundToInt().coerceIn(1, S_MAX.toInt())

    private fun encodeSm2(state: Sm2State): String = listOf(
        "sm2",
        state.reps.toString(),
        state.interval.toString(),
        format6(state.ease),
        iso(state.due),
        iso(state.last),
        state.lapses.toString()
    ).joinToString("|")

    private fun encodeFsrs(state: FsrsState): String = listOf(
        "fsrs6",
        state.state.toString(),
        iso(state.due),
        iso(state.last),
        format6(state.stability),
        format6(state.difficulty),
        format6(state.elapsed),
        format6(state.scheduled),
        state.steps.toString(),
        state.reps.toString(),
        state.lapses.toString()
    ).joinToString("|")

    private fun parseIso(value: String): LocalDateTime? {
        if (value == "-" || value.isBlank()) return null
        runCatching { return Instant.parse(value).atZone(ZoneId.systemDefault()).toLocalDateTime() }
        runCatching { return LocalDateTime.parse(value) }
        return null
    }

    private fun iso(value: LocalDateTime?): String =
        value?.atZone(ZoneId.systemDefault())?.toInstant()?.toString() ?: "-"

    private fun clam(value: LocalDateTime): String = value.format(STAMP)
    private fun round6(value: Double): Double = (value * 1_000_000).roundToInt() / 1_000_000.0
    private fun format6(value: Double): String = String.format(java.util.Locale.US, "%.6f", value).trimEnd('0').trimEnd('.')

    private val Sm2State.encoded get() = encodeSm2(this)
}
