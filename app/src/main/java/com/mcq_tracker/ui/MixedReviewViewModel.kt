package com.mcq_tracker.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mcq_tracker.data.FlashcardsStore
import com.mcq_tracker.data.McqRepository
import com.mcq_tracker.data.QuestionEntity
import com.mcq_tracker.data.SettingsStore
import com.mcq_tracker.domain.CardScheduler
import com.mcq_tracker.domain.Flashcards
import com.mcq_tracker.domain.MixedReview
import com.mcq_tracker.domain.TodayDashboard
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject

data class MixedSession(
    val reviewed: Int = 0,
    val correct: Int = 0,
    val again: Int = 0,
    val hard: Int = 0,
    val good: Int = 0,
    val easy: Int = 0
)

data class MixedUi(
    val loading: Boolean = true,
    val queue: List<TodayDashboard.DueItem> = emptyList(),
    val index: Int = 0,
    val revealed: Boolean = false,
    val questions: List<QuestionEntity> = emptyList(),
    val cards: List<Flashcards.Card> = emptyList(),
    val session: MixedSession = MixedSession(),
    val deferred: Int = 0,
    val done: Boolean = false,
    val message: String = ""
) {
    val current: TodayDashboard.DueItem? get() = queue.getOrNull(index)
    val total: Int get() = queue.size
    val progress: String get() = if (queue.isEmpty()) "" else MixedReview.progress(index, queue.size)
}

/**
 * Drives one interleaved session over the app's existing schedulers.
 *
 * A question rating is an ordinary [McqRepository.submit] attempt with the
 * plugin's confidence/rating pair, and a card rating is [CardScheduler.review]
 * saved exactly as the Flashcards screen saves it. Nothing here re-implements
 * grading or scheduling.
 */
class MixedReviewViewModel(
    private val repo: McqRepository,
    private val flashcardsStore: FlashcardsStore,
    private val settingsStore: SettingsStore
) : ViewModel() {
    private val _state = MutableStateFlow(MixedUi())
    val state: StateFlow<MixedUi> = _state.asStateFlow()
    private val lock = Mutex()
    private var shownAt = System.currentTimeMillis()

    fun start() {
        viewModelScope.launch {
            _state.value = _state.value.copy(loading = true, message = "")
            val questions = repo.all()
            val cards = flashcardsStore.observeCards().first()
            val cardSettings = flashcardsStore.observeSettings().first()
            val app = settingsStore.settings.value
            val queue = MixedReview.build(
                questions = questions,
                cards = cards,
                cardsEnabled = cardSettings.enabled,
                today = LocalDate.now().toString(),
                dailyCap = app.dailyCap,
                limit = MixedReview.LIMIT
            )
            shownAt = System.currentTimeMillis()
            _state.value = MixedUi(
                loading = false,
                queue = queue.items,
                questions = questions,
                cards = cards,
                deferred = queue.deferred,
                done = queue.items.isEmpty()
            )
        }
    }

    fun reveal() {
        val s = _state.value
        if (s.current == null || s.revealed) return
        _state.value = s.copy(revealed = true)
    }

    fun rate(key: String) {
        val s = _state.value
        val item = s.current ?: return
        if (!s.revealed) return
        val grade = MixedReview.gradeOf(key)
        val seconds = ((System.currentTimeMillis() - shownAt) / 1000).toInt().coerceAtLeast(0)
        val session = s.session.copy(
            reviewed = s.session.reviewed + 1,
            correct = s.session.correct + if (grade.correct) 1 else 0,
            again = s.session.again + if (grade.key == "again") 1 else 0,
            hard = s.session.hard + if (grade.key == "hard") 1 else 0,
            good = s.session.good + if (grade.key == "good") 1 else 0,
            easy = s.session.easy + if (grade.key == "easy") 1 else 0
        )
        viewModelScope.launch {
            lock.withLock {
                val failure = when (item.type) {
                    TodayDashboard.ItemType.QUESTION -> {
                        val question = repo.byId(item.id)
                        if (question == null) {
                            "Could not open ${item.title}."
                        } else {
                            runCatching {
                                repo.submit(
                                    question,
                                    grade.correct,
                                    grade.confidence,
                                    seconds,
                                    "",
                                    LocalDateTime.now(),
                                    settingsStore.settings.value.ladder
                                )
                            }.exceptionOrNull()?.let { "Could not save this review: ${it.message.orEmpty()}. The review was not recorded; try again." }
                        }
                    }

                    else -> {
                        val card = _state.value.cards.firstOrNull { it.id == item.id }
                        if (card == null) {
                            "Could not open ${item.title}."
                        } else {
                            runCatching { saveCardReview(card, grade.key) }
                                .exceptionOrNull()
                                ?.let { "Could not save this review: ${it.message.orEmpty()}. The review was not recorded; try again." }
                        }
                    }
                }
                if (failure != null) {
                    _state.value = _state.value.copy(message = failure)
                } else {
                    advance(_state.value.copy(session = session, message = ""))
                }
            }
        }
    }

    fun reviewAgain() = start()

    fun clearMessage() {
        _state.value = _state.value.copy(message = "")
    }

    private fun advance(after: MixedUi) {
        val next = after.index + 1
        shownAt = System.currentTimeMillis()
        _state.value = if (next >= after.queue.size) {
            after.copy(index = next, revealed = false, done = true)
        } else {
            after.copy(index = next, revealed = false, done = false)
        }
    }

    /** The same card write `FlashcardsViewModel.rate` performs, through [CardScheduler]. */
    private suspend fun saveCardReview(card: Flashcards.Card, grade: String) {
        val settings = flashcardsStore.observeSettings().first()
        val now = LocalDateTime.now()
        val result = CardScheduler.review(card, grade, now, settings)
        val updated = card.copy(
            attempts = card.attempts + 1,
            correctCount = card.correctCount + if (result.correct) 1 else 0,
            streak = result.streak,
            nextReview = result.nextReview,
            nextReviewAt = result.nextReviewAt,
            intervalDays = result.intervalDays,
            sm2 = result.sm2,
            fsrs = result.fsrs,
            scheduler = result.scheduler,
            lastRating = grade,
            historyJson = appendHistory(card.historyJson, grade, result.correct, now),
            updatedAt = System.currentTimeMillis()
        )
        flashcardsStore.saveCard(updated)
        _state.value = _state.value.copy(
            cards = _state.value.cards.map { if (it.id == updated.id) updated else it }
        )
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
