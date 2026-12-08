package com.mcq_tracker.domain

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * Local port of `src/cards.js`, `card-triage.js` and the card modal fields.
 *
 * The plugin stores each card as a Markdown note. Android has no vault, so a
 * card is a local record with the same fields; source note/path metadata is
 * kept for the card-to-note link but the note itself cannot be opened.
 */
object Flashcards {
    val CARD_TYPES = listOf("basic", "reversed", "cloze", "image-occlusion")
    val CARD_TYPE_LABELS = mapOf(
        "basic" to "Basic",
        "reversed" to "Reversed",
        "cloze" to "Cloze",
        "image-occlusion" to "Image occlusion"
    )
    val CARD_GRADES = listOf("again", "hard", "good", "easy")
    val GRADE_LABELS = mapOf("again" to "Again", "hard" to "Hard", "good" to "Good", "easy" to "Easy")
    val ANSWER_MODES = listOf("flip", "type", "auto")
    val GRADING_STRICTNESS = listOf("strict", "standard", "lenient")
    val SCHEDULERS = listOf("ladder", "sm2", "fsrs")
    val REVEAL_ANIMATIONS = listOf("instant", "fade", "flip")
    val STATUSES = listOf("active", "suspended", "excluded", "buried")
    const val MAX_TITLE = 160
    const val MAX_FRONT = 4000
    const val MAX_BACK = 4000

    data class Card(
        val id: String,
        val title: String,
        val deck: String = "Unsorted",
        val course: String = "",
        val kind: String = "card",
        val cardType: String = "basic",
        val front: String,
        val back: String,
        val rawFront: String = "",
        val rawBack: String = "",
        val example: String = "",
        val partOfSpeech: String = "",
        val language: String = "",
        val notes: String = "",
        val image: String = "",
        val maskX: Double = 0.0,
        val maskY: Double = 0.0,
        val maskW: Double = 100.0,
        val maskH: Double = 100.0,
        val maskLabel: String = "",
        val acceptedVariants: List<String> = emptyList(),
        val answerMode: String = "",
        val gradingStrictness: String = "",
        val scheduler: String = "",
        val tags: List<String> = emptyList(),
        val sourceNote: String = "",
        val sourcePath: String = "",
        val sourceQuestionId: String = "",
        val studyStatus: String = "active",
        val attempts: Int = 0,
        val correctCount: Int = 0,
        val streak: Int = 0,
        val nextReview: String = "",
        val nextReviewAt: String = "",
        val intervalDays: Int = 0,
        val sm2: String = "",
        val fsrs: String = "",
        val lastRating: String = "",
        val historyJson: String = "[]",
        val createdAt: Long = 0L,
        val updatedAt: Long = 0L
    ) {
        val studyable: Boolean get() = studyStatus == "active"
        val open: Boolean get() = studyable
        val displayFront: String
            get() = if (cardType == "reversed") back else front
        val displayBack: String
            get() = if (cardType == "reversed") front else back
        val isVocab: Boolean get() = kind == "vocab"
        val typeLabel: String
            get() = if (isVocab) "Vocabulary" else CARD_TYPE_LABELS[cardType] ?: "Flashcard"
    }

    data class Deck(
        val name: String,
        val folder: String = "",
        val course: String = "",
        val scheduler: String = "",
        val intervals: List<Int> = emptyList(),
        val fsrsRetention: Double = 0.0,
        val answerMode: String = "",
        val gradingStrictness: String = ""
    )

    data class Settings(
        val enabled: Boolean = true,
        val newCardFolder: String = "Cards",
        val defaultDeck: String = "General",
        val reviewLimit: Int = 20,
        val order: String = "due",
        val answerMode: String = "flip",
        val revealAnimation: String = "instant",
        val gradingStrictness: String = "standard",
        val sameDayReviews: Boolean = false,
        val adaptiveFrequency: Boolean = false,
        val fileExplorerDue: Boolean = false,
        val decks: List<Deck> = emptyList(),
        val intervals: List<Int> = listOf(1, 3, 7, 21, 60),
        val scheduler: String = "ladder",
        val fsrsRetention: Double = 0.9
    )

    data class Summary(val total: Int, val due: Int, val fresh: Int)
    data class DeckSummary(val name: String, val folder: String, val course: String, val total: Int, val due: Int, val fresh: Int)
    data class TriageReason(val code: String, val label: String)
    data class TriageRow(val id: String, val title: String, val deck: String, val reasons: List<TriageReason>)
    data class TriageCounts(
        val duplicate: Int = 0,
        val tooLong: Int = 0,
        val answerInQuestion: Int = 0,
        val singleCloze: Int = 0
    ) { val total: Int get() = duplicate + tooLong + answerInQuestion + singleCloze }

    fun normalizeDeck(value: String): String = value.trim().ifEmpty { "Unsorted" }
    fun normalizeFolder(value: String): String = value.trim().replace(Regex("^/+|/+$"), "")

    fun normalizeCardType(value: String, kind: String = "card"): String {
        if (kind == "vocab") return "basic"
        val v = value.trim().lowercase()
        return if (v in CARD_TYPES) v else "basic"
    }

    fun normalizeAnswerMode(value: String, fallback: String = "flip"): String {
        val v = value.trim().lowercase()
        return if (v in ANSWER_MODES) v else fallback
    }

    fun resolveAnswerMode(value: String, isMobile: Boolean): String {
        val mode = normalizeAnswerMode(value, "flip")
        return if (mode == "auto") if (isMobile) "flip" else "type" else mode
    }

    fun normalizeStrictness(value: String, fallback: String = "standard"): String {
        val v = value.trim().lowercase()
        return if (v in GRADING_STRICTNESS) v else fallback
    }

    fun normalizeSchedulerChoice(value: String): String {
        val v = value.trim().lowercase()
        return if (v in SCHEDULERS) v else ""
    }

    fun normalizeStatus(value: String): String =
        value.trim().lowercase().takeIf { it in STATUSES } ?: "active"

    fun normalizeRevealAnimation(value: String): String {
        val v = value.trim().lowercase()
        return if (v in REVEAL_ANIMATIONS) v else "instant"
    }

    fun normalizeIntervals(value: List<Int>): List<Int> =
        value.filter { it in 1..3650 }.distinct().sorted().take(20)

    fun normalizeDeckRetention(value: Double): Double =
        if (!value.isFinite() || value <= 0) 0.0 else value.coerceIn(0.85, 0.95)

    fun normalizeDecks(value: List<Deck>): List<Deck> {
        val seen = HashSet<String>()
        return value.mapNotNull { raw ->
            val name = raw.name.trim().take(120)
            if (name.isEmpty() || !seen.add(name.lowercase())) return@mapNotNull null
            Deck(
                name = name,
                folder = normalizeFolder(raw.folder),
                course = raw.course.trim().take(160),
                scheduler = normalizeSchedulerChoice(raw.scheduler),
                intervals = normalizeIntervals(raw.intervals),
                fsrsRetention = normalizeDeckRetention(raw.fsrsRetention),
                answerMode = normalizeAnswerMode(raw.answerMode, ""),
                gradingStrictness = normalizeStrictness(raw.gradingStrictness, "")
            )
        }.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
    }

    fun normalizeSettings(source: Settings): Settings = source.copy(
        enabled = source.enabled,
        newCardFolder = normalizeFolder(source.newCardFolder),
        defaultDeck = source.defaultDeck.trim().ifEmpty { "General" },
        reviewLimit = source.reviewLimit.coerceIn(1, 100),
        order = if (source.order == "all") "all" else "due",
        answerMode = normalizeAnswerMode(source.answerMode, "flip"),
        revealAnimation = normalizeRevealAnimation(source.revealAnimation),
        gradingStrictness = normalizeStrictness(source.gradingStrictness, "standard"),
        decks = normalizeDecks(source.decks),
        intervals = normalizeIntervals(source.intervals).ifEmpty { listOf(1, 3, 7, 21, 60) },
        scheduler = if (source.scheduler.trim().lowercase() == "fsrs") "fsrs" else "ladder",
        fsrsRetention = source.fsrsRetention.takeIf { it.isFinite() }?.coerceIn(0.85, 0.95) ?: 0.9
    )

    fun deckConfig(settings: Settings, name: String): Deck? =
        settings.decks.firstOrNull { it.name.equals(name.trim(), ignoreCase = true) }

    fun deckFor(card: Card): String = normalizeDeck(card.deck)

    fun courseOf(card: Card): String = card.course.trim()

    fun effectiveAnswerMode(card: Card, settings: Settings, deckName: String = card.deck): String {
        if (card.cardType == "image-occlusion") return "flip"
        if (card.answerMode.trim().isNotEmpty()) return normalizeAnswerMode(card.answerMode, "")
        val deck = deckConfig(settings, deckName)
        if (deck != null && deck.answerMode.isNotEmpty()) return deck.answerMode
        return normalizeAnswerMode(settings.answerMode, "flip")
    }

    fun effectiveStrictness(card: Card, settings: Settings, deckName: String = card.deck): String {
        if (card.gradingStrictness.trim().isNotEmpty()) return normalizeStrictness(card.gradingStrictness, "standard")
        val deck = deckConfig(settings, deckName)
        if (deck != null && deck.gradingStrictness.isNotEmpty()) return deck.gradingStrictness
        return normalizeStrictness(settings.gradingStrictness, "standard")
    }

    fun effectiveScheduler(card: Card, settings: Settings, deckName: String = card.deck): String {
        val own = normalizeSchedulerChoice(card.scheduler)
        if (own.isNotEmpty()) return own
        val deck = deckConfig(settings, deckName)
        if (deck != null && deck.scheduler.isNotEmpty()) return deck.scheduler
        return if (settings.scheduler.trim().lowercase() == "fsrs") "fsrs" else "ladder"
    }

    fun effectiveIntervals(settings: Settings, deckName: String): List<Int> {
        val deck = deckConfig(settings, deckName)
        if (deck != null && deck.intervals.isNotEmpty()) return deck.intervals
        return settings.intervals.ifEmpty { listOf(1, 3, 7, 21, 60) }
    }

    fun effectiveRetention(settings: Settings, deckName: String): Double {
        val deck = deckConfig(settings, deckName)
        if (deck != null && deck.fsrsRetention > 0) return deck.fsrsRetention
        return settings.fsrsRetention.coerceIn(0.85, 0.95)
    }

    fun slugify(text: String, fallback: String = "Card"): String {
        val clean = text
            .replace(Regex("[*_`#>\\[\\]()]"), "")
            .replace(Regex("[\\\\/:*?\"<>|]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(60)
            .replace(Regex("[. ]+$"), "")
        return clean.ifEmpty { fallback }
    }

    fun newId(now: Long = System.currentTimeMillis()): String =
        "c-${now.toString(36)}-${(0..46655).random().toString(36).padStart(3, '0')}"

    fun createCard(
        title: String,
        front: String,
        back: String,
        deck: String,
        course: String,
        kind: String = "card",
        cardType: String = "basic",
        answerMode: String = "",
        gradingStrictness: String = "",
        scheduler: String = "",
        sourceNote: String = "",
        sourcePath: String = "",
        sourceQuestionId: String = "",
        image: String = "",
        maskLabel: String = "",
        maskX: Double = 0.0,
        maskY: Double = 0.0,
        maskW: Double = 100.0,
        maskH: Double = 100.0,
        now: Long = System.currentTimeMillis()
    ): Card? {
        val f = front.trim()
        val b = back.trim()
        if (f.isEmpty() || b.isEmpty()) return null
        val actualKind = if (kind == "vocab") "vocab" else "card"
        val type = normalizeCardType(cardType, actualKind)
        val cloze = if (type == "cloze") parseCloze(f) else null
        val displayFront = cloze?.first ?: f
        val displayBack = cloze?.second?.joinToString(" · ") ?: b
        return normalizeCard(
            Card(
                id = newId(now),
                title = title.trim().ifEmpty { slugify(displayFront, if (actualKind == "vocab") "Vocabulary" else "Card") }.take(MAX_TITLE),
                deck = normalizeDeck(deck),
                course = course.trim(),
                kind = actualKind,
                cardType = type,
                front = displayFront,
                back = displayBack,
                rawFront = if (type == "cloze") f else "",
                rawBack = if (type == "cloze") b else "",
                answerMode = normalizeAnswerMode(answerMode, ""),
                gradingStrictness = normalizeStrictness(gradingStrictness, ""),
                scheduler = normalizeSchedulerChoice(scheduler),
                sourceNote = sourceNote.trim(),
                sourcePath = sourcePath.trim(),
                sourceQuestionId = sourceQuestionId.trim(),
                image = image.trim(),
                maskLabel = maskLabel.trim(),
                maskX = maskX,
                maskY = maskY,
                maskW = maskW,
                maskH = maskH,
                createdAt = now,
                updatedAt = now
            )
        )
    }

    fun updateCard(
        card: Card,
        title: String,
        front: String,
        back: String,
        deck: String,
        course: String,
        kind: String,
        cardType: String,
        answerMode: String,
        gradingStrictness: String,
        scheduler: String,
        image: String = card.image,
        maskLabel: String = card.maskLabel,
        maskX: Double = card.maskX,
        maskY: Double = card.maskY,
        maskW: Double = card.maskW,
        maskH: Double = card.maskH,
        now: Long = System.currentTimeMillis()
    ): Card? {
        val f = front.trim()
        val b = back.trim()
        if (f.isEmpty() || b.isEmpty()) return null
        val actualKind = if (kind == "vocab") "vocab" else "card"
        val type = normalizeCardType(cardType, actualKind)
        val cloze = if (type == "cloze") parseCloze(f) else null
        return normalizeCard(
            card.copy(
                title = title.trim().ifEmpty { slugify(f, "Card") }.take(MAX_TITLE),
                front = cloze?.first ?: f,
                back = cloze?.second?.joinToString(" · ") ?: b,
                rawFront = if (type == "cloze") f else "",
                rawBack = if (type == "cloze") b else "",
                deck = normalizeDeck(deck),
                course = course.trim(),
                kind = actualKind,
                cardType = type,
                answerMode = normalizeAnswerMode(answerMode, ""),
                gradingStrictness = normalizeStrictness(gradingStrictness, ""),
                scheduler = normalizeSchedulerChoice(scheduler),
                image = image.trim(),
                maskLabel = maskLabel.trim(),
                maskX = maskX,
                maskY = maskY,
                maskW = maskW,
                maskH = maskH,
                updatedAt = now
            )
        )
    }

    fun normalizeCard(card: Card): Card? {
        val front = card.front.trim().take(MAX_FRONT)
        val back = card.back.trim().take(MAX_BACK)
        if (front.isEmpty() || back.isEmpty()) return null
        val kind = if (card.kind == "vocab") "vocab" else "card"
        val type = normalizeCardType(card.cardType, kind)
        return card.copy(
            title = card.title.trim().ifEmpty { slugify(front, "Card") }.take(MAX_TITLE),
            deck = normalizeDeck(card.deck),
            course = card.course.trim().take(160),
            kind = kind,
            cardType = type,
            front = front,
            back = back,
            rawFront = card.rawFront.take(MAX_FRONT),
            rawBack = card.rawBack.take(MAX_BACK),
            example = card.example.trim().take(1000),
            partOfSpeech = card.partOfSpeech.trim().take(80),
            language = card.language.trim().take(80),
            notes = card.notes.trim().take(2000),
            image = card.image.trim().take(500),
            maskX = card.maskX.coerceIn(0.0, 99.0),
            maskY = card.maskY.coerceIn(0.0, 99.0),
            maskW = card.maskW.coerceIn(1.0, 100.0 - card.maskX.coerceIn(0.0, 99.0)),
            maskH = card.maskH.coerceIn(1.0, 100.0 - card.maskY.coerceIn(0.0, 99.0)),
            maskLabel = card.maskLabel.trim().take(200),
            acceptedVariants = card.acceptedVariants.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(50),
            answerMode = normalizeAnswerMode(card.answerMode, ""),
            gradingStrictness = normalizeStrictness(card.gradingStrictness, ""),
            scheduler = normalizeSchedulerChoice(card.scheduler),
            tags = card.tags.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(30),
            studyStatus = normalizeStatus(card.studyStatus),
            attempts = card.attempts.coerceAtLeast(0),
            correctCount = card.correctCount.coerceAtLeast(0),
            streak = card.streak.coerceAtLeast(0),
            nextReview = normalizeDate(card.nextReview),
            intervalDays = card.intervalDays.coerceAtLeast(0),
            createdAt = card.createdAt.coerceAtLeast(0),
            updatedAt = card.updatedAt.coerceAtLeast(0)
        )
    }

    fun normalizeDate(value: String): String {
        val text = value.trim()
        if (text.isEmpty()) return ""
        Regex("\\d{4}-\\d{2}-\\d{2}").find(text)?.let { return it.value }
        Regex("\\d{4}/\\d{1,2}/\\d{1,2}").find(text)?.let {
            return runCatching { LocalDate.parse(it.value.replace('/', '-')).toString() }.getOrDefault("")
        }
        return ""
    }

    fun nextReviewTime(card: Card): LocalDateTime? {
        if (card.nextReviewAt.isNotBlank()) {
            runCatching { return LocalDateTime.parse(card.nextReviewAt) }
            runCatching { return LocalDateTime.parse(card.nextReviewAt, DateTimeFormatter.ISO_DATE_TIME) }
        }
        val day = normalizeDate(card.nextReview)
        if (day.isEmpty()) return null
        return runCatching { LocalDate.parse(day).atTime(23, 59, 59) }.getOrNull()
    }

    fun isDue(card: Card, today: String, now: LocalDateTime = LocalDateTime.now()): Boolean {
        if (!card.studyable || card.attempts <= 0) return false
        if (card.nextReviewAt.isNotBlank()) {
            val at = runCatching { LocalDateTime.parse(card.nextReviewAt) }.getOrNull()
            if (at != null) return !at.isAfter(now)
        }
        return card.nextReview.isNotEmpty() && card.nextReview.take(10) <= normalizeDate(today)
    }

    fun isNew(card: Card): Boolean = card.studyable && card.attempts == 0

    fun queue(
        cards: List<Card>,
        settings: Settings,
        deck: String = "",
        course: String = "",
        order: String = settings.order,
        today: String = LocalDate.now().toString(),
        now: LocalDateTime = LocalDateTime.now()
    ): List<Card> {
        val d = deck.trim().lowercase()
        val c = course.trim().lowercase()
        val pool = cards.filter { card ->
            card.studyable &&
                (d.isEmpty() || d == "all" || card.deck.lowercase() == d) &&
                (c.isEmpty() || c == "all" || card.course.lowercase() == c) &&
                (order == "all" || isDue(card, today, now) || isNew(card))
        }
        val sorted = pool.sortedWith(
            compareBy<Card> {
                when {
                    isDue(it, today, now) -> 0
                    isNew(it) -> 1
                    else -> 2
                }
            }.thenBy { nextReviewTime(it) ?: LocalDateTime.MAX }
                .thenBy { it.nextReview }
                .thenBy { it.id }
        )
        return sorted.take(settings.reviewLimit.coerceIn(1, 100))
    }

    fun stats(cards: List<Card>, today: String, now: LocalDateTime = LocalDateTime.now()): Summary = Summary(
        total = cards.size,
        due = cards.count { isDue(it, today, now) },
        fresh = cards.count { it.studyable && isNew(it) }
    )

    fun deckSummary(cards: List<Card>, settings: Settings, today: String, now: LocalDateTime = LocalDateTime.now()): List<DeckSummary> {
        val map = LinkedHashMap<String, DeckSummary>()
        fun ensure(name: String): String {
            val key = normalizeDeck(name).lowercase()
            if (!map.containsKey(key)) {
                val cfg = deckConfig(settings, name)
                map[key] = DeckSummary(
                    name = cfg?.name ?: normalizeDeck(name),
                    folder = cfg?.folder ?: "",
                    course = cfg?.course ?: "",
                    total = 0,
                    due = 0,
                    fresh = 0
                )
            }
            return key
        }
        settings.decks.forEach { ensure(it.name) }
        cards.forEach { card ->
            val key = ensure(card.deck)
            val row = map[key]!!
            map[key] = row.copy(
                total = row.total + 1,
                due = row.due + if (isDue(card, today, now)) 1 else 0,
                fresh = row.fresh + if (card.studyable && isNew(card)) 1 else 0
            )
        }
        return map.values.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
    }

    fun courseOptions(cards: List<Card>): List<String> =
        cards.map { it.course.trim() }.filter { it.isNotEmpty() }.distinct()
            .sortedWith(String.CASE_INSENSITIVE_ORDER)

    /** Port of `parseCloze`; `==text==` and `{{c1::text}}` are both accepted. */
    fun parseCloze(text: String): Pair<String, List<String>> {
        val answers = ArrayList<String>()
        val regex = Regex("==([^=\\n]+)==|\\{\\{c?\\d*::([\\s\\S]*?)\\}\\}")
        val prompt = regex.replace(text) { match ->
            val answer = (match.groupValues[1].ifEmpty { match.groupValues[2] }).trim()
            answers += answer
            "[…]"
        }.trim()
        return prompt to answers
    }

    fun clozeCount(front: String): Int {
        val open = 0x7B.toChar()
        return Regex(Regex.escape("$open$open") + "c\\d+::", RegexOption.IGNORE_CASE).findAll(front).count() +
            Regex("==[^=\\n]+==").findAll(front).count()
    }

    fun normalizeMask(x: Double, y: Double, w: Double, h: Double, label: String): DoubleArray {
        val nx = x.coerceIn(0.0, 99.0)
        val ny = y.coerceIn(0.0, 99.0)
        return doubleArrayOf(nx, ny, w.coerceIn(1.0, 100.0 - nx), h.coerceIn(1.0, 100.0 - ny))
    }

    fun parseMaskRows(text: String): List<DoubleArray> = text.lineSequence().mapNotNull { line ->
        val parts = line.split(',').map { it.trim() }
        if (parts.size < 5) return@mapNotNull null
        val numbers = parts.take(4).map { it.toDoubleOrNull() ?: return@mapNotNull null }
        val label = parts.drop(4).joinToString(",").trim()
        if (label.isEmpty()) null else normalizeMask(numbers[0], numbers[1], numbers[2], numbers[3], label)
    }.toList()

    fun frontKey(text: String): String = text.lowercase()
        .replace(Regex("\\s+"), " ")
        .replace(Regex("[^\\p{L}\\p{N} ]"), "")
        .trim()

    fun triageIssues(cards: List<Card>): List<TriageRow> {
        val byFront = cards.groupBy { frontKey(it.displayFront) }.filterKeys { it.isNotEmpty() }
        return cards.mapNotNull { card ->
            val reasons = ArrayList<TriageReason>()
            val key = frontKey(card.displayFront)
            if (key.isNotEmpty() && (byFront[key]?.size ?: 0) > 1) {
                reasons += TriageReason("duplicate", "Same front as another flashcard")
            }
            if (card.displayFront.length > 220) {
                reasons += TriageReason("too-long", "Front is ${card.displayFront.length} characters long")
            }
            val echo = frontKey(card.displayBack)
            if (echo.length >= 4 && key.contains(echo)) {
                reasons += TriageReason("answer-in-question", "The answer appears in the front")
            }
            if (card.cardType == "cloze" && clozeCount(card.rawFront.ifEmpty { card.front }) <= 1) {
                reasons += TriageReason("single-cloze", "Only one cloze deletion")
            }
            if (reasons.isEmpty()) null else TriageRow(card.id, card.title.take(80), card.deck, reasons)
        }
    }

    fun triageCounts(rows: List<TriageRow>): TriageCounts = TriageCounts(
        duplicate = rows.count { row -> row.reasons.any { it.code == "duplicate" } },
        tooLong = rows.count { row -> row.reasons.any { it.code == "too-long" } },
        answerInQuestion = rows.count { row -> row.reasons.any { it.code == "answer-in-question" } },
        singleCloze = rows.count { row -> row.reasons.any { it.code == "single-cloze" } }
    )

    /** A plain, copyable Markdown representation; no vault write happens. */
    fun toMarkdown(card: Card): String {
        val lines = ArrayList<String>()
        lines += "---"
        lines += "card_id: \"${card.id}\""
        lines += "item_type: ${if (card.isVocab) "vocab" else "card"}"
        lines += "deck: \"${card.deck}\""
        if (card.course.isNotBlank()) lines += "course: \"${card.course}\""
        if (card.cardType != "basic" && !card.isVocab) lines += "card_type: ${card.cardType}"
        lines += "attempts: ${card.attempts}"
        lines += "correct_count: ${card.correctCount}"
        lines += "streak: ${card.streak}"
        lines += "next_review: \"${card.nextReview}\""
        lines += "---"
        lines += ""
        if (card.isVocab) {
            lines += "## Term"; lines += ""; lines += card.front
            lines += ""; lines += "## Definition"; lines += ""; lines += card.back
        } else {
            lines += "## Front"; lines += ""; lines += card.displayFront
            lines += ""; lines += "## Back"; lines += ""; lines += card.displayBack
        }
        if (card.example.isNotBlank()) { lines += ""; lines += "## Example"; lines += ""; lines += card.example }
        if (card.notes.isNotBlank()) { lines += ""; lines += "## Notes"; lines += ""; lines += card.notes }
        if (card.image.isNotBlank() && card.cardType == "image-occlusion") {
            lines += ""; lines += "## Image"; lines += ""; lines += "![[${card.image}]]"
        }
        return lines.joinToString("\n") + "\n"
    }
}
