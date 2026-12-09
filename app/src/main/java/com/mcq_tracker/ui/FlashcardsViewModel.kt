package com.mcq_tracker.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mcq_tracker.data.FlashcardsStore
import com.mcq_tracker.domain.CardFormats
import com.mcq_tracker.domain.CardGenerator
import com.mcq_tracker.domain.CardGrading
import com.mcq_tracker.domain.GeneratorCall
import com.mcq_tracker.domain.ProviderHttpError
import com.mcq_tracker.domain.CardScheduler
import com.mcq_tracker.domain.Flashcards
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject

enum class FlashcardsMode { BROWSE, REVIEW, SUMMARY }

data class CardDraft(
    val id: String = "",
    val title: String = "",
    val front: String = "",
    val back: String = "",
    val deck: String = "",
    val course: String = "",
    val kind: String = "card",
    val cardType: String = "basic",
    val answerMode: String = "",
    val gradingStrictness: String = "",
    val scheduler: String = "",
    val image: String = "",
    val maskLabel: String = "",
    val maskX: Double = 0.0,
    val maskY: Double = 0.0,
    val maskW: Double = 100.0,
    val maskH: Double = 100.0
)

data class ReviewSession(
    val reviewed: Int = 0,
    val correct: Int = 0,
    val again: Int = 0,
    val hard: Int = 0,
    val good: Int = 0,
    val easy: Int = 0,
    val motherUnknown: Int = 0
)

data class FlashcardsUi(
    val loading: Boolean = true,
    val cards: List<Flashcards.Card> = emptyList(),
    val settings: Flashcards.Settings = Flashcards.Settings(),
    val deckFilter: String = "",
    val courseFilter: String = "",
    val query: String = "",
    val triageOnly: Boolean = false,
    val mode: FlashcardsMode = FlashcardsMode.BROWSE,
    val queue: List<String> = emptyList(),
    val index: Int = 0,
    val currentId: String? = null,
    val revealed: Boolean = false,
    val typedAnswer: String = "",
    val verdict: CardGrading.Verdict? = null,
    val cram: Boolean = false,
    val mother: Boolean = false,
    val motherTotal: Int = 0,
    val session: ReviewSession = ReviewSession(),
    val draft: CardDraft? = null,
    val settingsOpen: Boolean = false,
    val message: String = "",
    /** True while a provider run is in flight, so the button can show a busy state. */
    val generating: Boolean = false,
    /** Cards the last run produced, shown for review before anything is saved. */
    val generated: List<Flashcards.Card> = emptyList(),
    /** Stable code for the last generator run; the sentence is built on screen. */
    val generateCode: String = "",
    /** Drafts the last run dropped, because the reply or the library already had them. */
    val generateDropped: Int = 0,
    /** Cards the last **Add** saved, so the screen can say how many. */
    val generateAdded: Int = 0
) {
    val today: String get() = LocalDate.now().toString()
    val now: LocalDateTime get() = LocalDateTime.now()
    val stats: Flashcards.Summary get() = Flashcards.stats(cards, today, now)
    val visibleCards: List<Flashcards.Card>
        get() {
            val q = query.trim().lowercase()
            return cards.filter { card ->
                (deckFilter.isBlank() || card.deck.equals(deckFilter, true)) &&
                    (courseFilter.isBlank() || card.course.equals(courseFilter, true)) &&
                    (q.isEmpty() || listOf(card.title, card.front, card.back, card.deck, card.course)
                        .any { it.lowercase().contains(q) })
            }.sortedWith(
                compareBy<Flashcards.Card> { Flashcards.nextReviewTime(it) ?: LocalDateTime.MAX }
                    .thenBy { it.nextReview }
                    .thenBy { it.id }
            )
        }
    val triage: List<Flashcards.TriageRow> get() = Flashcards.triageIssues(visibleCards)
    val decks: List<Flashcards.DeckSummary> get() = Flashcards.deckSummary(cards, settings, today, now)
    val courses: List<String> get() = Flashcards.courseOptions(cards)
    val current: Flashcards.Card? get() = currentId?.let { id -> cards.firstOrNull { it.id == id } }
    val dueHere: Int
        get() = visibleCards.count { Flashcards.isDue(it, today, now) || Flashcards.isNew(it) }
    val previews: Map<String, Int>
        get() = current?.let { CardScheduler.previews(it, settings, now) } ?: emptyMap()
}

/** The local card library, review loop and editor actions. */
class FlashcardsViewModel(
    private val store: FlashcardsStore,
    /** Null when no provider can be called; the screen then shows the boundary. */
    private val generator: GeneratorCall? = null
) : ViewModel() {
    private val _state = MutableStateFlow(FlashcardsUi())
    val state: StateFlow<FlashcardsUi> = _state.asStateFlow()
    private val lock = Mutex()

    init {
        viewModelScope.launch {
            combine(store.observeCards(), store.observeSettings()) { cards, settings -> cards to settings }
                .collect { (cards, settings) ->
                    _state.value = _state.value.copy(loading = false, cards = cards, settings = settings)
                }
        }
    }

    fun selectDeck(deck: String) = _state.value.let { _state.value = it.copy(deckFilter = if (it.deckFilter == deck) "" else deck) }
    fun selectCourse(course: String) = _state.value.let { _state.value = it.copy(courseFilter = if (it.courseFilter == course) "" else course) }
    fun setQuery(query: String) { _state.value = _state.value.copy(query = query) }
    fun toggleTriage() { _state.value = _state.value.copy(triageOnly = !_state.value.triageOnly) }
    fun clearMessage() { _state.value = _state.value.copy(message = "") }

    fun startNew() {
        val s = _state.value
        _state.value = s.copy(
            draft = CardDraft(deck = s.deckFilter.ifBlank { s.settings.defaultDeck }, course = s.courseFilter),
            message = ""
        )
    }

    fun edit(card: Flashcards.Card) {
        _state.value = _state.value.copy(
            draft = CardDraft(
                id = card.id,
                title = card.title,
                front = if (card.cardType == "cloze" && card.rawFront.isNotBlank()) card.rawFront else card.front,
                back = if (card.cardType == "cloze" && card.rawBack.isNotBlank()) card.rawBack else card.back,
                deck = card.deck,
                course = card.course,
                kind = card.kind,
                cardType = card.cardType,
                answerMode = card.answerMode,
                gradingStrictness = card.gradingStrictness,
                scheduler = card.scheduler,
                image = card.image,
                maskLabel = card.maskLabel,
                maskX = card.maskX,
                maskY = card.maskY,
                maskW = card.maskW,
                maskH = card.maskH
            ),
            message = ""
        )
    }

    fun updateDraft(draft: CardDraft) { _state.value = _state.value.copy(draft = draft) }
    fun cancelDraft() { _state.value = _state.value.copy(draft = null) }

    fun saveDraft() {
        val s = _state.value
        val d = s.draft ?: return
        if (d.front.trim().isEmpty() || d.back.trim().isEmpty()) {
            _state.value = s.copy(message = "A card needs both sides filled in.")
            return
        }
        val existing = s.cards.firstOrNull { it.id == d.id }
        val next = if (existing == null) {
            Flashcards.createCard(
                title = d.title, front = d.front, back = d.back, deck = d.deck, course = d.course,
                kind = d.kind, cardType = d.cardType, answerMode = d.answerMode,
                gradingStrictness = d.gradingStrictness, scheduler = d.scheduler,
                image = d.image, maskLabel = d.maskLabel,
                maskX = d.maskX, maskY = d.maskY, maskW = d.maskW, maskH = d.maskH
            )
        } else {
            Flashcards.updateCard(
                existing, d.title, d.front, d.back, d.deck, d.course, d.kind, d.cardType,
                d.answerMode, d.gradingStrictness, d.scheduler, d.image, d.maskLabel,
                d.maskX, d.maskY, d.maskW, d.maskH
            )
        }
        if (next == null) {
            _state.value = s.copy(message = "Could not save the card. Check both sides.")
            return
        }
        viewModelScope.launch {
            lock.withLock {
                store.saveCard(next)
                _state.value = _state.value.copy(
                    draft = null,
                    message = if (existing == null) "Card created." else "Card saved."
                )
            }
        }
    }

    /** Save format-imported cards, skipping a card that already has the same id or front/back/deck. */
    fun importCards(cards: List<Flashcards.Card>, overwrite: Boolean, success: String) {
        if (cards.isEmpty()) return
        viewModelScope.launch {
            lock.withLock {
                val existing = _state.value.cards
                val ids = existing.mapTo(HashSet()) { it.id }
                val keys = existing.mapTo(HashSet()) { cardKey(it) }
                var saved = 0
                var skipped = 0
                for (card in cards) {
                    if (!overwrite && (card.id in ids || cardKey(card) in keys)) {
                        skipped++
                        continue
                    }
                    val now = System.currentTimeMillis()
                    store.saveCard(card.copy(updatedAt = now))
                    ids += card.id
                    keys += cardKey(card)
                    saved++
                }
                _state.value = _state.value.copy(
                    message = success + if (skipped > 0) " Skipped $skipped already stored card${if (skipped == 1) "" else "s"}." else "",
                    draft = null,
                    mode = FlashcardsMode.BROWSE
                )
            }
        }
    }

    private fun cardKey(card: Flashcards.Card): String =
        listOf(card.front.trim(), card.back.trim(), card.deck.trim().lowercase()).joinToString("\u0001")

    /**
     * `card-generator.js`: one provider run, then a preview. Nothing is saved until
     * the user picks **Add all** or **Add this one**.
     */
    fun generate(mode: String, text: String, deck: String, course: String) {
        val current = _state.value
        if (current.generating) return
        if (text.isBlank()) {
            _state.value = current.copy(generateCode = "no_text", generated = emptyList(), generateDropped = 0)
            return
        }
        val call = generator
        if (call == null) {
            _state.value = current.copy(generateCode = "no_provider", generated = emptyList(), generateDropped = 0)
            return
        }
        _state.value = current.copy(generating = true, generateCode = "", generated = emptyList(), generateDropped = 0)
        viewModelScope.launch {
            val reply = try {
                call.complete(CardGenerator.systemPrompt(mode), CardGenerator.userPrompt(mode, text))
            } catch (e: ProviderHttpError) {
                _state.value = _state.value.copy(generating = false, generateCode = e.code)
                return@launch
            } catch (e: Exception) {
                _state.value = _state.value.copy(generating = false, generateCode = "failed")
                return@launch
            }
            val parsed = CardGenerator.parse(reply)
            if (parsed.cards.isEmpty()) {
                _state.value = _state.value.copy(generating = false, generateCode = parsed.code)
                return@launch
            }
            val (fresh, already) = CardGenerator.newOnly(parsed.cards, _state.value.cards)
            val cards = CardGenerator.toCards(fresh, deck, course)
            _state.value = _state.value.copy(
                generating = false,
                generated = cards,
                generateCode = if (cards.isEmpty()) "already_have" else parsed.code,
                generateDropped = parsed.dropped + already
            )
        }
    }

    /** Saves every previewed card; a second press has nothing left to add. */
    fun addGenerated() {
        val preview = _state.value.generated
        if (preview.isEmpty()) return
        viewModelScope.launch {
            lock.withLock {
                val now = System.currentTimeMillis()
                preview.forEachIndexed { index, card -> store.saveCard(card.copy(updatedAt = now + index)) }
                _state.value = _state.value.copy(
                    generated = emptyList(),
                    generateCode = "added",
                    generateAdded = preview.size
                )
            }
        }
    }

    /** Saves one previewed card and keeps the rest for review. */
    fun addGeneratedAt(index: Int) {
        val preview = _state.value.generated
        val card = preview.getOrNull(index) ?: return
        viewModelScope.launch {
            lock.withLock {
                store.saveCard(card.copy(updatedAt = System.currentTimeMillis()))
                _state.value = _state.value.copy(
                    generated = preview.filterIndexed { position, _ -> position != index },
                    generateCode = if (preview.size == 1) "added" else "added_one",
                    generateAdded = 1
                )
            }
        }
    }

    fun clearGenerated() {
        _state.value = _state.value.copy(
            generated = emptyList(),
            generateCode = "",
            generateDropped = 0,
            generateAdded = 0
        )
    }

    fun delete(id: String) {
        viewModelScope.launch {
            lock.withLock {
                store.deleteCard(id)
                val s = _state.value
                _state.value = s.copy(
                    queue = s.queue - id,
                    currentId = if (s.currentId == id) null else s.currentId,
                    mode = if (s.currentId == id) FlashcardsMode.BROWSE else s.mode,
                    message = "Card deleted."
                )
            }
        }
    }

    fun startReview(order: String = "", cram: Boolean = false, mother: Boolean = false) {
        val s = _state.value
        val pool = s.visibleCards
        val chosenOrder = order.ifEmpty { if (s.dueHere > 0) "due" else "all" }
        val limited = if (cram || mother) {
            pool.filter { it.studyable }.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title })
        } else {
            Flashcards.queue(pool, s.settings, order = chosenOrder, today = s.today, now = s.now)
        }
        if (limited.isEmpty()) {
            _state.value = s.copy(message = "Nothing to review in this deck. Try another deck or review all cards.")
            return
        }
        _state.value = s.copy(
            mode = FlashcardsMode.REVIEW,
            queue = limited.map { it.id },
            index = 0,
            currentId = limited.first().id,
            revealed = false,
            typedAnswer = "",
            verdict = null,
            cram = cram && !mother,
            mother = mother,
            motherTotal = if (mother) limited.size else 0,
            session = ReviewSession(),
            message = ""
        )
    }

    /** Starts a review from explicit local card ids, used by Today and the due queue. */
    fun startIds(ids: List<String>) {
        val s = _state.value
        val byId = s.cards.associateBy { it.id }
        val chosen = ids.mapNotNull { byId[it] }.filter { it.studyable }
        if (chosen.isEmpty()) {
            _state.value = s.copy(message = "Nothing to review in this deck. Try another deck or review all cards.")
            return
        }
        _state.value = s.copy(
            mode = FlashcardsMode.REVIEW,
            queue = chosen.map { it.id },
            index = 0,
            currentId = chosen.first().id,
            revealed = false,
            typedAnswer = "",
            verdict = null,
            cram = false,
            mother = false,
            motherTotal = 0,
            session = ReviewSession(),
            message = ""
        )
    }

    fun updateTypedAnswer(answer: String) { _state.value = _state.value.copy(typedAnswer = answer) }

    fun showAnswer() {
        val s = _state.value
        if (s.current == null) return
        _state.value = s.copy(revealed = true)
    }

    fun checkTyped(answer: String) {
        val s = _state.value
        val current = s.current ?: return
        val verdict = CardGrading.gradeTypedAnswer(
            current.displayBack,
            answer,
            Flashcards.effectiveStrictness(current, s.settings),
            current.acceptedVariants
        )
        _state.value = s.copy(revealed = true, typedAnswer = answer, verdict = verdict)
    }

    fun rate(grade: String) {
        val s = _state.value
        val current = s.current ?: return
        if (s.mother) return
        val result = CardScheduler.review(current, grade, s.now, s.settings, cram = s.cram)
        val updated = current.copy(
            attempts = current.attempts + 1,
            correctCount = current.correctCount + if (result.correct) 1 else 0,
            streak = result.streak,
            nextReview = result.nextReview,
            nextReviewAt = result.nextReviewAt,
            intervalDays = result.intervalDays,
            sm2 = result.sm2,
            fsrs = result.fsrs,
            scheduler = result.scheduler,
            lastRating = grade,
            historyJson = appendHistory(current.historyJson, grade, result.correct, s.now),
            updatedAt = System.currentTimeMillis()
        )
        viewModelScope.launch {
            lock.withLock {
                store.saveCard(updated)
                val session = s.session.copy(
                    reviewed = s.session.reviewed + 1,
                    correct = s.session.correct + if (result.correct) 1 else 0,
                    again = s.session.again + if (grade == "again") 1 else 0,
                    hard = s.session.hard + if (grade == "hard") 1 else 0,
                    good = s.session.good + if (grade == "good") 1 else 0,
                    easy = s.session.easy + if (grade == "easy") 1 else 0
                )
                advance(_state.value.copy(session = session))
            }
        }
    }

    fun rateMother(known: Boolean) {
        val s = _state.value
        if (!s.mother) return
        val current = s.current ?: return
        val queue = s.queue.toMutableList()
        if (queue.isNotEmpty()) queue.removeAt(0)
        if (!known) queue.add(current.id)
        val session = s.session.copy(
            reviewed = s.session.reviewed + 1,
            correct = s.session.correct + if (known) 1 else 0,
            motherUnknown = s.session.motherUnknown + if (known) 0 else 1
        )
        if (queue.isEmpty()) {
            _state.value = s.copy(mode = FlashcardsMode.SUMMARY, queue = emptyList(), currentId = null, session = session)
            return
        }
        _state.value = s.copy(
            queue = queue,
            index = 0,
            currentId = queue.first(),
            revealed = false,
            typedAnswer = "",
            verdict = null,
            session = session
        )
    }

    private fun advance(after: FlashcardsUi) {
        val nextIndex = after.index + 1
        if (nextIndex >= after.queue.size) {
            _state.value = after.copy(mode = FlashcardsMode.SUMMARY, index = nextIndex, currentId = null, revealed = false)
        } else {
            _state.value = after.copy(
                index = nextIndex,
                currentId = after.queue[nextIndex],
                revealed = false,
                typedAnswer = "",
                verdict = null
            )
        }
    }

    fun backToBrowse() {
        _state.value = _state.value.copy(
            mode = FlashcardsMode.BROWSE,
            queue = emptyList(),
            index = 0,
            currentId = null,
            revealed = false,
            typedAnswer = "",
            verdict = null,
            session = ReviewSession(),
            cram = false,
            mother = false,
            motherTotal = 0
        )
    }

    fun setStatus(id: String, status: String) {
        val card = _state.value.cards.firstOrNull { it.id == id } ?: return
        val updated = card.copy(studyStatus = Flashcards.normalizeStatus(status), updatedAt = System.currentTimeMillis())
        viewModelScope.launch {
            lock.withLock {
                store.saveCard(updated)
                val s = _state.value
                val queue = if (status == "active") s.queue else s.queue - id
                _state.value = s.copy(
                    queue = queue,
                    currentId = if (queue.isEmpty()) null else s.currentId,
                    mode = if (status != "active" && s.currentId == id) FlashcardsMode.BROWSE else s.mode,
                    message = when (status) {
                        "suspended" -> "Card suspended."
                        "excluded" -> "Card excluded."
                        else -> "Card restored."
                    }
                )
            }
        }
    }

    fun openSettings() { _state.value = _state.value.copy(settingsOpen = true) }
    fun closeSettings() { _state.value = _state.value.copy(settingsOpen = false) }

    fun saveSettings(settings: Flashcards.Settings) {
        viewModelScope.launch {
            lock.withLock {
                store.saveSettings(settings)
                _state.value = _state.value.copy(settingsOpen = false, message = "Flashcard settings saved.")
            }
        }
    }

    private fun appendHistory(source: String, grade: String, correct: Boolean, now: LocalDateTime): String {
        val array = runCatching { JSONArray(source.ifBlank { "[]" }) }.getOrDefault(JSONArray())
        array.put(
            JSONObject()
                .put("when", now.format(DateTimeFormatter.ISO_LOCAL_DATE_TIME))
                .put("grade", grade)
                .put("correct", correct)
        )
        while (array.length() > 500) array.remove(0)
        return array.toString()
    }
}
