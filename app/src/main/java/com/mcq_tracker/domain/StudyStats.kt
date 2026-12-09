package com.mcq_tracker.domain

import com.mcq_tracker.data.NoteReviewEntity
import com.mcq_tracker.data.QuestionEntity
import java.time.LocalDate
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * Port of `src/study-stats.js` for the histories Android actually keeps:
 * question attempts and whole-note reviews. Card-only metrics stay empty
 * because the app has no card model; they are not filled with question rows
 * pretending to be cards.
 */
object StudyStats {
    val MATURITY_LABELS = linkedMapOf(
        "learning" to "Learning (<1d)",
        "young" to "Young (<21d)",
        "mature" to "Mature (21d+)"
    )
    val MATURITY_ORDER = listOf("learning", "young", "mature")
    val WEEK_DAYS = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
    val RATINGS = listOf("again", "hard", "good", "easy")

    data class Settings(
        val leechThreshold: Int = 5,
        val maxRows: Int = 200,
        val durableDays: Int = 2,
        val heatmapWeeks: Int = 12
    )

    data class ReviewRow(
        val kind: String,
        val path: String,
        val title: String,
        val date: String,
        val whenText: String,
        val correct: Boolean,
        val seconds: Int,
        val target: Int,
        val maturity: String,
        val rating: String,
        val interval: Int,
        val answer: String = ""
    )

    data class MaturityBucket(
        val maturity: String,
        val label: String,
        val attempts: Int,
        val correct: Int,
        val retention: Double?
    )

    data class Retention(val byMaturity: Map<String, MaturityBucket>, val all: MaturityBucket)

    data class DistBucket(val label: String, val count: Int, val share: Double)

    data class Distribution(
        val buckets: List<DistBucket>,
        val total: Int,
        val min: Double?,
        val max: Double?,
        val median: Double?
    )

    data class SlowRow(
        val path: String,
        val title: String,
        val date: String,
        val seconds: Int,
        val target: Int,
        val ratio: Double
    )

    data class Slow(
        val count: Int,
        val total: Int,
        val share: Double?,
        val threshold: Double,
        val rows: List<SlowRow>
    )

    data class Timing(
        val seconds: Distribution,
        val averageSeconds: Double?,
        val medianSeconds: Double?,
        val targeted: Int,
        val slow: Slow,
        val fast: Int,
        val fastShare: Double?
    )

    data class CardMetrics(
        val intervals: Distribution,
        val ease: Distribution,
        val stability: Distribution,
        val difficulty: Distribution,
        val memoryNow: Double?,
        val memoryCards: Int,
        val intervalCards: Int
    )

    data class Weekday(val label: String, val attempts: Int, val correct: Int, val accuracy: Double?)

    data class DayBucket(
        val date: String,
        val attempts: Int,
        val correct: Int,
        val seconds: Int,
        val cards: Int,
        val questions: Int,
        val notes: Int,
        val items: List<ReviewRow>,
        val accuracy: Double?,
        val minutes: Double
    )

    data class HeatCell(
        val date: String,
        val reviews: Int,
        val minutes: Double,
        val accuracy: Double?,
        val future: Boolean,
        val level: Int
    )

    data class HeatWeek(val days: List<HeatCell>)

    data class Heatmap(
        val weeks: List<HeatWeek>,
        val days: List<HeatCell>,
        val max: Int,
        val activeDays: Int
    )

    data class RatingBucket(val rating: String, val count: Int, val share: Double)

    data class RatingMix(
        val again: Int,
        val hard: Int,
        val good: Int,
        val easy: Int,
        val total: Int,
        val againRate: Double?,
        val buckets: List<RatingBucket>
    )

    data class SplitMix(
        val byMaturity: Map<String, RatingMix>,
        val all: RatingMix
    )

    data class DurabilityRow(
        val path: String,
        val title: String,
        val days: List<String>,
        val count: Int,
        val durable: Boolean,
        val requiredDays: Int,
        val durableOn: String
    )

    data class Durability(
        val rows: List<DurabilityRow>,
        val total: Int,
        val durable: Int,
        val learning: Int,
        val retention: Double?
    )

    data class Leech(val kind: String, val path: String, val title: String, val lapses: Int)

    /** One deck row: the plugin's per-deck breakdown, read from the local cards. */
    data class DeckRow(
        val deck: String,
        val cards: Int,
        val reviews: Int,
        val due: Int,
        val averageInterval: Double?
    )

    data class Totals(
        val cards: Int,
        val questions: Int,
        val notes: Int,
        val reviews: Int,
        val cardReviews: Int,
        val studyDays: Int
    )

    data class Report(
        val rows: List<ReviewRow>,
        val retention: Retention,
        val metrics: CardMetrics,
        val timing: Timing,
        val weekday: List<Weekday>,
        val days: List<DayBucket>,
        val decks: List<DeckRow>,
        val cardMaturity: Map<String, Int>,
        val buttonMix: RatingMix,
        val buttonMixByMaturity: SplitMix,
        val heatmap: Heatmap,
        val durability: Durability,
        val leeches: List<Leech>,
        val totals: Totals,
        val settings: Settings
    )

    fun normalizeSettings(maxRows: Int = 200, heatmapWeeks: Int = 12, leechThreshold: Int = 5, durableDays: Int = 2): Settings =
        Settings(
            leechThreshold = leechThreshold.coerceIn(1, 50),
            maxRows = maxRows.coerceIn(20, 500),
            durableDays = durableDays.coerceIn(2, 10),
            heatmapWeeks = heatmapWeeks.coerceIn(4, 52)
        )

    fun maturityOf(intervalDays: Double): String = when {
        intervalDays < 1 -> "learning"
        intervalDays < 21 -> "young"
        else -> "mature"
    }

    fun build(
        questions: List<QuestionEntity>,
        notes: List<NoteReviewEntity>,
        today: String,
        settings: Settings = normalizeSettings(),
        cards: List<Flashcards.Card> = emptyList()
    ): Report {
        val day = StudyWorkspace.day(today).ifEmpty { LocalDate.now().toString() }
        val questionRows = questions.flatMap { questionRows(it) }
        val noteRows = notes.flatMap { noteRows(it) }
        val rows = (questionRows + noteRows).sortedByDescending { it.whenText }
        val days = dayDetail(rows)
        val timing = timingMetrics(rows)
        return Report(
            rows = rows.take(settings.maxRows),
            retention = retentionByMaturity(),
            metrics = cardMetrics(cards, day),
            timing = timing,
            weekday = weekdayRhythm(rows),
            days = days,
            decks = deckRows(cards, day),
            cardMaturity = cardMaturity(cards),
            buttonMix = buttonMix(notes),
            buttonMixByMaturity = emptySplitMix(),
            heatmap = heatmap(rows, settings.heatmapWeeks, day),
            durability = Durability(emptyList(), 0, 0, 0, null),
            leeches = leechList(notes, settings.leechThreshold),
            totals = Totals(
                cards = cards.size,
                questions = questions.size,
                notes = notes.size,
                reviews = rows.size,
                cardReviews = cards.sumOf { it.attempts.coerceAtLeast(0) },
                studyDays = days.size
            ),
            settings = settings
        )
    }

    private fun questionRows(question: QuestionEntity): List<ReviewRow> {
        val path = question.path
        val title = path.substringAfterLast('/').removeSuffix(".md").ifEmpty { question.officialId.ifEmpty { question.id } }
        return History.parse(question.historyJson).mapNotNull { entry ->
            if (entry.result != "correct" && entry.result != "incorrect") return@mapNotNull null
            val date = reviewDate(entry.whenText) ?: return@mapNotNull null
            ReviewRow(
                kind = "question",
                path = path,
                title = title,
                date = date,
                whenText = entry.whenText,
                correct = entry.result == "correct",
                seconds = entry.seconds,
                target = question.targetSeconds.coerceAtLeast(0),
                maturity = "learning",
                rating = if (entry.result == "correct") "good" else "again",
                interval = 0,
                answer = entry.answer
            )
        }
    }

    private fun noteRows(note: NoteReviewEntity): List<ReviewRow> = History.parse(note.historyJson).mapNotNull { entry ->
        if (entry.result != "correct" && entry.result != "incorrect") return@mapNotNull null
        val date = reviewDate(entry.whenText) ?: return@mapNotNull null
        ReviewRow(
            kind = "note",
            path = note.path,
            title = note.title.ifBlank { note.path.substringAfterLast('/').removeSuffix(".md") },
            date = date,
            whenText = entry.whenText,
            correct = entry.result == "correct",
            seconds = entry.seconds,
            target = 0,
            maturity = "learning",
            rating = if (entry.result == "correct") "good" else "again",
            interval = 0,
            answer = entry.answer.trim().lowercase()
        )
    }

    private fun reviewDate(value: String): String? {
        val text = value.take(10)
        return text.takeIf { Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(it) }
    }

    fun distribution(values: List<Double>, edges: List<Double>, labels: List<String>): Distribution {
        val list = values.filter { it.isFinite() }.sorted()
        val buckets = ArrayList<DistBucket>()
        var last = Double.NEGATIVE_INFINITY
        edges.forEachIndexed { index, edge ->
            val count = list.count { it >= last && it < edge }
            buckets += DistBucket(labels.getOrElse(index) { "$last–$edge" }, count, if (list.isEmpty()) 0.0 else count.toDouble() / list.size)
            last = edge
        }
        val tail = list.count { it >= last }
        buckets += DistBucket(labels.lastOrNull() ?: "$last+", tail, if (list.isEmpty()) 0.0 else tail.toDouble() / list.size)
        val median = if (list.isEmpty()) null else {
            val middle = list.size / 2
            val raw = if (list.size % 2 == 1) list[middle] else (list[middle - 1] + list[middle]) / 2
            (raw * 100).roundToInt() / 100.0
        }
        return Distribution(buckets, list.size, list.firstOrNull(), list.lastOrNull(), median)
    }

    fun timingMetrics(rows: List<ReviewRow>): Timing {
        val list = rows.filter { it.seconds > 0 }
        val seconds = distribution(
            list.map { it.seconds.toDouble() },
            listOf(10.0, 30.0, 60.0, 120.0, 300.0),
            listOf("<10s", "10–30s", "30–60s", "60–120s", "2–5m", "5m+")
        )
        val targeted = list.filter { it.target > 0 }
        val slowRows = targeted
            .filter { it.seconds > it.target * 1.5 }
            .sortedByDescending { it.seconds.toDouble() / it.target }
            .take(10)
            .map {
                SlowRow(
                    it.path,
                    it.title,
                    it.date,
                    it.seconds,
                    it.target,
                    (it.seconds.toDouble() / it.target * 100).roundToInt() / 100.0
                )
            }
        val slowCount = targeted.count { it.seconds > it.target * 1.5 }
        val fast = targeted.count { it.seconds <= it.target * 0.75 }
        val totalSeconds = list.sumOf { it.seconds }
        return Timing(
            seconds = seconds,
            averageSeconds = if (list.isEmpty()) null else (totalSeconds.toDouble() / list.size * 10).roundToInt() / 10.0,
            medianSeconds = seconds.median,
            targeted = targeted.size,
            slow = Slow(
                slowCount,
                targeted.size,
                if (targeted.isEmpty()) null else slowCount.toDouble() / targeted.size,
                1.5,
                slowRows
            ),
            fast = fast,
            fastShare = if (targeted.isEmpty()) null else fast.toDouble() / targeted.size
        )
    }

    fun weekdayRhythm(rows: List<ReviewRow>): List<Weekday> {
        val buckets = WEEK_DAYS.map { Weekday(it, 0, 0, null) }.toMutableList()
        rows.forEach { row ->
            val parsed = runCatching { LocalDate.parse(row.date) }.getOrNull() ?: return@forEach
            val index = parsed.dayOfWeek.value - 1
            val bucket = buckets[index]
            buckets[index] = bucket.copy(
                attempts = bucket.attempts + 1,
                correct = bucket.correct + if (row.correct) 1 else 0
            )
        }
        return buckets.map { it.copy(accuracy = if (it.attempts > 0) it.correct.toDouble() / it.attempts else null) }
    }

    fun dayDetail(rows: List<ReviewRow>): List<DayBucket> {
        val map = LinkedHashMap<String, MutableDay>()
        rows.forEach { row ->
            val bucket = map.getOrPut(row.date) { MutableDay(row.date) }
            bucket.attempts++
            if (row.correct) bucket.correct++
            bucket.seconds += row.seconds
            when (row.kind) {
                "card" -> bucket.cards++
                "note" -> bucket.notes++
                else -> bucket.questions++
            }
            bucket.items += row
        }
        return map.values.map { bucket ->
            DayBucket(
                date = bucket.date,
                attempts = bucket.attempts,
                correct = bucket.correct,
                seconds = bucket.seconds,
                cards = bucket.cards,
                questions = bucket.questions,
                notes = bucket.notes,
                items = bucket.items.takeLast(50),
                accuracy = if (bucket.attempts > 0) bucket.correct.toDouble() / bucket.attempts else null,
                minutes = (bucket.seconds / 60.0 * 10).roundToInt() / 10.0
            )
        }.sortedByDescending { it.date }
    }

    fun heatmap(rows: List<ReviewRow>, weeks: Int, today: String): Heatmap {
        val count = weeks.coerceIn(1, 52)
        val end = runCatching { LocalDate.parse(today) }.getOrDefault(LocalDate.now())
        val offset = end.dayOfWeek.value - 1
        val start = end.minusDays((offset + (count - 1) * 7).toLong())
        val byDay = rows.groupBy { it.date }
        val all = ArrayList<HeatCell>()
        var max = 0
        for (index in 0 until count * 7) {
            val date = start.plusDays(index.toLong()).toString()
            val list = byDay[date].orEmpty()
            val reviews = list.size
            max = maxOf(max, reviews)
            all += HeatCell(
                date = date,
                reviews = reviews,
                minutes = (list.sumOf { it.seconds } / 60.0 * 10).roundToInt() / 10.0,
                accuracy = if (reviews > 0) list.count { it.correct }.toDouble() / reviews else null,
                future = runCatching { LocalDate.parse(date).isAfter(end) }.getOrDefault(false),
                level = 0
            )
        }
        val cells = all.map { cell ->
            cell.copy(
                level = if (cell.reviews <= 0) 0 else minOf(4, 1 + floor(cell.reviews.toDouble() / maxOf(1, max) * 3).toInt())
            )
        }
        return Heatmap(
            weeks = (0 until count).map { index -> HeatWeek(cells.subList(index * 7, index * 7 + 7)) },
            days = cells,
            max = max,
            activeDays = cells.count { it.reviews > 0 }
        )
    }

    fun buttonMix(notes: List<NoteReviewEntity>): RatingMix {
        val counts = linkedMapOf("again" to 0, "hard" to 0, "good" to 0, "easy" to 0)
        notes.forEach { note ->
            History.parse(note.historyJson).forEach { entry ->
                val rating = entry.answer.trim().lowercase()
                if (rating in RATINGS) counts[rating] = (counts[rating] ?: 0) + 1
            }
        }
        val total = counts.values.sum()
        return RatingMix(
            again = counts["again"] ?: 0,
            hard = counts["hard"] ?: 0,
            good = counts["good"] ?: 0,
            easy = counts["easy"] ?: 0,
            total = total,
            againRate = if (total > 0) (counts["again"] ?: 0).toDouble() / total else null,
            buckets = RATINGS.map { rating ->
                RatingBucket(rating, counts[rating] ?: 0, if (total > 0) (counts[rating] ?: 0).toDouble() / total else 0.0)
            }
        )
    }

    fun leechList(notes: List<NoteReviewEntity>, threshold: Int): List<Leech> {
        val limit = threshold.coerceAtLeast(1)
        return notes.mapNotNull { note ->
            var streak = 0
            History.parse(note.historyJson).forEach { entry ->
                streak = if (entry.answer.trim().equals("again", ignoreCase = true)) streak + 1 else 0
            }
            if (streak >= limit) {
                Leech(
                    "note",
                    note.path,
                    note.title.ifBlank { note.path.substringAfterLast('/').removeSuffix(".md") },
                    streak
                )
            } else null
        }.sortedWith(compareByDescending<Leech> { it.lapses }.thenBy { it.path })
    }

    fun retentionByMaturity(): Retention {
        val buckets = MATURITY_ORDER.associateWith { maturity ->
            MaturityBucket(maturity, MATURITY_LABELS.getValue(maturity), 0, 0, null)
        }
        return Retention(buckets, MaturityBucket("all", "All reviews", 0, 0, null))
    }

    /**
     * The five card figures, read from the local card store: interval days, the
     * SM-2 ease, the FSRS stability and difficulty, and the FSRS recall
     * estimate over the cards that carry a stability. A card on another
     * scheduler simply has no value for that figure, so it is not counted.
     */
    fun cardMetrics(cards: List<Flashcards.Card>, today: String = LocalDate.now().toString()): CardMetrics {
        val intervals = distribution(
            cards.map { it.intervalDays.toDouble() }.filter { it > 0 },
            listOf(1.0, 7.0, 21.0, 60.0, 180.0),
            listOf("<1d", "1–7d", "7–21d", "21–60d", "60–180d", "180d+")
        )
        val ease = distribution(
            cards.mapNotNull { CardScheduler.decodeSm2(it.sm2)?.ease },
            listOf(1.5, 2.0, 2.5, 3.0),
            listOf("<1.5", "1.5–2", "2–2.5", "2.5–3", "3+")
        )
        val fsrs = cards.mapNotNull { CardScheduler.decodeFsrs(it.fsrs) }
        val stability = distribution(
            fsrs.map { it.stability }.filter { it > 0 },
            listOf(1.0, 7.0, 30.0, 90.0, 365.0),
            listOf("<1d", "1–7d", "7–30d", "30–90d", "90–365d", "365d+")
        )
        val difficulty = distribution(
            fsrs.map { it.difficulty },
            listOf(3.0, 5.0, 7.0, 9.0),
            listOf("<3", "3–5", "5–7", "7–9", "9–10")
        )
        val at = recallMoment(today)
        val memory = cards.mapNotNull { CardScheduler.memoryNow(it.fsrs, at) }
        return CardMetrics(
            intervals = intervals,
            ease = ease,
            stability = stability,
            difficulty = difficulty,
            memoryNow = if (memory.isEmpty()) null else memory.average(),
            memoryCards = memory.size,
            intervalCards = intervals.total
        )
    }

    /** The maturity split, from each card's stored interval in days. */
    fun cardMaturity(cards: List<Flashcards.Card>): Map<String, Int> =
        MATURITY_ORDER.associateWith { maturity ->
            cards.count { maturityOf(it.intervalDays.toDouble()) == maturity }
        }

    /** Per-deck rows over the local cards, biggest deck first. */
    fun deckRows(cards: List<Flashcards.Card>, today: String): List<DeckRow> =
        cards.groupBy { it.deck.trim().ifEmpty { "Unsorted" } }
            .map { (deck, list) ->
                val intervals = list.map { it.intervalDays }.filter { it > 0 }
                DeckRow(
                    deck = deck,
                    cards = list.size,
                    reviews = list.sumOf { it.attempts.coerceAtLeast(0) },
                    due = list.count { it.studyable && it.nextReview.take(10).isNotEmpty() && it.nextReview.take(10) <= today },
                    averageInterval = if (intervals.isEmpty()) null else intervals.average()
                )
            }
            .sortedWith(compareByDescending<DeckRow> { it.cards }.thenBy { it.deck.lowercase() })

    private fun recallMoment(today: String): java.time.LocalDateTime =
        runCatching { LocalDate.parse(today).atTime(12, 0) }.getOrDefault(java.time.LocalDateTime.now())

    fun emptyCardMetrics(): CardMetrics = CardMetrics(
        intervals = distribution(emptyList(), listOf(1.0, 7.0, 21.0, 60.0, 180.0), listOf("<1d", "1–7d", "7–21d", "21–60d", "60–180d", "180d+")),
        ease = distribution(emptyList(), listOf(1.5, 2.0, 2.5, 3.0), listOf("<1.5", "1.5–2", "2–2.5", "2.5–3", "3+")),
        stability = distribution(emptyList(), listOf(1.0, 7.0, 30.0, 90.0, 365.0), listOf("<1d", "1–7d", "7–30d", "30–90d", "90–365d", "365d+")),
        difficulty = distribution(emptyList(), listOf(3.0, 5.0, 7.0, 9.0), listOf("<3", "3–5", "5–7", "7–9", "9–10")),
        memoryNow = null,
        memoryCards = 0,
        intervalCards = 0
    )

    fun emptySplitMix(): SplitMix {
        val empty = RatingMix(0, 0, 0, 0, 0, null, RATINGS.map { RatingBucket(it, 0, 0.0) })
        return SplitMix(MATURITY_ORDER.associateWith { empty }, empty)
    }

    private class MutableDay(val date: String) {
        var attempts = 0
        var correct = 0
        var seconds = 0
        var cards = 0
        var questions = 0
        var notes = 0
        val items = ArrayList<ReviewRow>()
    }
}
