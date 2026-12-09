package com.mcq_tracker.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mcq_tracker.data.FlashcardsStore
import com.mcq_tracker.data.HttpProviderTransport
import com.mcq_tracker.data.ProviderTransport
import com.mcq_tracker.data.SyncStore
import com.mcq_tracker.domain.CardSync
import com.mcq_tracker.domain.CouchSync
import com.mcq_tracker.domain.Flashcards
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * The two manual syncs from rows #43 and #59. Nothing here runs on its own: a
 * test or a sync is one tap, and the transport is the same seam the provider uses.
 *
 * Ledger: both directions only touch review state. A card's text is changed by
 * AnkiConnect alone, and a CouchDB push never creates or deletes a card.
 */
class SyncViewModel(
    private val store: SyncStore,
    private val flashcards: FlashcardsStore,
    private val transport: ProviderTransport = HttpProviderTransport()
) : ViewModel() {
    data class Ui(
        val ankiUrl: String = CardSync.DEFAULT_URL,
        val couchUrl: String = "http://127.0.0.1:5984",
        val couchDb: String = "mcq-tracker",
        val busy: Boolean = false,
        /** `ok`, `no_url`, `unreachable`, `refused`, `error` or empty before a run. */
        val ankiCode: String = "",
        val ankiDecks: Int = 0,
        val ankiTouched: Int = 0,
        val ankiConflicts: Int = 0,
        /** `ok`, `no_url`, `unreachable`, `conflict`, `error` or empty before a run. */
        val couchCode: String = "",
        val pushed: Int = 0,
        val pulled: Int = 0,
        val couchConflicts: Int = 0,
        /** The add-on's own words for a refused request, trimmed. */
        val ankiError: String = "",
        /** True after the addresses were written once, so the screen can confirm it. */
        val savedOnce: Boolean = false
    )

    private val _state = MutableStateFlow(Ui())
    val state: StateFlow<Ui> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            store.addresses.collect { addresses ->
                _state.value = _state.value.copy(
                    ankiUrl = addresses.ankiUrl,
                    couchUrl = addresses.couchUrl,
                    couchDb = addresses.couchDb
                )
            }
        }
    }

    fun setAnkiUrl(value: String) {
        _state.value = _state.value.copy(ankiUrl = value, ankiCode = "")
    }

    fun setCouchUrl(value: String) {
        _state.value = _state.value.copy(couchUrl = value, couchCode = "")
    }

    fun setCouchDb(value: String) {
        _state.value = _state.value.copy(couchDb = value, couchCode = "")
    }

    /** Writes the three addresses; a blank one falls back to its default. */
    fun saveAddresses() {
        val current = _state.value
        store.save(
            SyncStore.Addresses(
                ankiUrl = current.ankiUrl,
                couchUrl = current.couchUrl,
                couchDb = current.couchDb
            )
        )
        _state.value = _state.value.copy(savedOnce = true)
    }

    /** Asks the add-on for its deck names; a reply with no decks still means reachable. */
    fun testAnki() {
        if (_state.value.busy) return
        runAnki(namesOnly = true)
    }

    /** Reads the cards from each deck and applies the merge to the local store. */
    fun syncAnki() {
        if (_state.value.busy) return
        runAnki(namesOnly = false)
    }

    private fun runAnki(namesOnly: Boolean) {
        val url = _state.value.ankiUrl.trim()
        if (url.isEmpty()) {
            _state.value = _state.value.copy(ankiCode = "no_url")
            return
        }
        _state.value = _state.value.copy(busy = true, ankiCode = "", ankiTouched = 0, ankiConflicts = 0)
        viewModelScope.launch {
            var code = "ok"
            var decks = 0
            var touched = 0
            var conflicts = 0
            var detail = ""
            try {
                val names = transport.post(url, emptyMap(), CardSync.deckNames())
                code = when {
                    names.status !in 200..299 -> {
                        detail = CardSync.error(names.body)
                        "refused"
                    }
                    else -> ""
                }
                val deckNames = CardSync.deckNames(names.body)
                decks = deckNames.size
                if (namesOnly) {
                    if (decks == 0) code = "no_decks"
                } else {
                    val local = flashcards.cards().map {
                        CardSync.Local(it.id, it.front, it.back, it.updatedAt)
                    }
                    val remote = ArrayList<CardSync.Remote>()
                    for (deck in deckNames) {
                        val found = transport.post(url, emptyMap(), CardSync.findCards(deck))
                        val ids = CardSync.cardIds(found.body)
                        if (ids.isEmpty()) continue
                        for (batch in ids.chunked(200)) {
                            val info = transport.post(url, emptyMap(), CardSync.cardsInfo(batch))
                            remote += CardSync.cards(info.body)
                        }
                    }
                    if (remote.isNotEmpty()) {
                        val merge = CardSync.merge(local, remote)
                        for (card in merge.create) {
                            flashcards.saveCard(
                                Flashcards.Card(
                                    id = "anki-${card.ankiId}",
                                    title = card.front,
                                    deck = card.deck.ifBlank { "Anki" },
                                    front = card.front,
                                    back = card.back,
                                    sourcePath = "anki:${card.ankiId}",
                                    updatedAt = card.modifiedMs
                                )
                            )
                        }
                        for ((match, card) in merge.update) {
                            val existing = flashcards.cards().firstOrNull { it.id == match.id } ?: continue
                            flashcards.saveCard(
                                existing.copy(back = card.back, updatedAt = card.modifiedMs)
                            )
                        }
                        touched = merge.touched
                        conflicts = merge.conflicts
                    }
                    if (decks == 0) code = "no_decks"
                }
            } catch (e: Exception) {
                code = if (e.message?.contains("reach", ignoreCase = true) == true) "unreachable" else "error"
            }
            _state.value = _state.value.copy(
                busy = false,
                ankiCode = code,
                ankiDecks = decks,
                ankiTouched = touched,
                ankiConflicts = conflicts,
                ankiError = detail
            )
        }
    }

    /**
     * Pulls the documents for the local card ids, merges by `updatedAt`, applies the
     * newer remote state locally and pushes the newer local state back. A `409` is
     * refetched and retried once; a second one stops with `conflict`.
     */
    fun syncCouch() {
        if (_state.value.busy) return
        val url = _state.value.couchUrl.trim().trimEnd('/')
        val db = _state.value.couchDb.trim()
        if (url.isEmpty() || db.isEmpty()) {
            _state.value = _state.value.copy(couchCode = "no_url")
            return
        }
        _state.value = _state.value.copy(busy = true, couchCode = "", pushed = 0, pulled = 0, couchConflicts = 0)
        viewModelScope.launch {
            var code = "ok"
            var pushed = 0
            var pulled = 0
            var conflicts = 0
            try {
                val cards = flashcards.cards()
                val local = cards.map { it.toReview() }
                val first = transport.post("$url/$db/_all_docs", emptyMap(), CouchSync.pullBody(local.map { it.cardId }))
                if (first.status !in 200..299) {
                    code = "unreachable"
                } else {
                    val remote = CouchSync.rows(first.body)
                    val merge = CouchSync.merge(local, remote)
                    conflicts = merge.conflicts
                    for (row in merge.pull) {
                        val card = cards.firstOrNull { it.id == row.cardId } ?: continue
                        flashcards.saveCard(card.applyReview(row))
                        pulled++
                    }
                    if (merge.push.isNotEmpty()) {
                        val known = remote.associateBy { it.cardId }
                        val docs = merge.push.map { row ->
                            known[row.cardId]?.let { row.copy(rev = it.rev) } ?: row
                        }
                        var attempt = 0
                        while (true) {
                            val write = transport.post("$url/$db/_bulk_docs", emptyMap(), CouchSync.pushBody(docs))
                            val result = CouchSync.writeResult(write.status, write.body)
                            if (CouchSync.retryAfterConflict(write.status, attempt)) {
                                attempt++
                                continue
                            }
                            if (write.status == CouchSync.STATUS_CONFLICT) code = "conflict"
                            if (write.status !in 200..299) code = if (write.status == CouchSync.STATUS_CONFLICT) "conflict" else "error"
                            pushed = result.written
                            conflicts += result.conflicts
                            break
                        }
                    }
                }
            } catch (e: Exception) {
                code = if (e.message?.contains("reach", ignoreCase = true) == true) "unreachable" else "error"
            }
            _state.value = _state.value.copy(
                busy = false,
                couchCode = code,
                pushed = pushed,
                pulled = pulled,
                couchConflicts = conflicts
            )
        }
    }
}

/** The review state one card contributes to the CouchDB document. */
internal fun Flashcards.Card.toReview(): CouchSync.Review = CouchSync.Review(
    cardId = id,
    attempts = attempts,
    correct = correctCount,
    lastRating = lastRating,
    nextReview = nextReview,
    intervalDays = intervalDays,
    updatedAt = updatedAt
)

/** The card with the server's review state applied, leaving its text alone. */
internal fun Flashcards.Card.applyReview(review: CouchSync.Review): Flashcards.Card = copy(
    attempts = review.attempts,
    correctCount = review.correct,
    lastRating = review.lastRating,
    nextReview = review.nextReview,
    intervalDays = review.intervalDays,
    updatedAt = review.updatedAt
)
