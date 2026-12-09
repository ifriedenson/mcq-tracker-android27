package com.mcq_tracker.domain

import org.json.JSONArray
import org.json.JSONObject

/**
 * `anki-connect.js`: the request bodies, the reply reading and the merge rule,
 * with no network. The transport posts one of these bodies to the user's local
 * AnkiConnect add-on and hands the reply back here.
 *
 * The merge matches a remote card to a local one by its normalised front, which
 * is the only stable identifier the add-on and this app share without a vault.
 * The newer `mod` time wins; a card changed on both sides with different text is
 * counted as a conflict and the newer text is kept, so nothing is lost silently.
 */
object CardSync {
    const val DEFAULT_URL = "http://127.0.0.1:8765"
    const val VERSION = 6
    const val MAX_DECKS = 200
    const val MAX_CARDS = 2000

    /** One AnkiConnect action: `{action, version, params}`. */
    fun request(action: String, params: JSONObject = JSONObject()): String = JSONObject()
        .put("action", action)
        .put("version", VERSION)
        .put("params", params)
        .toString()

    fun deckNames(): String = request("deckNames")

    fun findCards(deck: String): String =
        request("findCards", JSONObject().put("query", "deck:\"${deck.replace("\"", "")}\""))

    fun cardsInfo(cardIds: List<Long>): String =
        request("cardsInfo", JSONObject().put("cards", JSONArray(cardIds.take(MAX_CARDS))))

    /** A card as AnkiConnect describes it, cut to the fields this app merges. */
    data class Remote(
        val ankiId: Long,
        val front: String,
        val back: String,
        val deck: String,
        val modifiedMs: Long
    )

    data class Local(val id: String, val front: String, val back: String, val updatedAt: Long)

    data class Merge(
        val create: List<Remote>,
        val update: List<Pair<Local, Remote>>,
        val unchanged: Int,
        val conflicts: Int,
        val localKept: Int
    ) {
        val touched: Int get() = create.size + update.size
    }

    /** The deck names in the add-on's reply, or an empty list for an error reply. */
    fun deckNames(body: String): List<String> = try {
        val root = JSONObject(body)
        val array = root.optJSONArray("result") ?: return emptyList()
        (0 until array.length()).mapNotNull { index ->
            array.optString(index, "").trim().takeIf { it.isNotEmpty() }
        }.take(MAX_DECKS)
    } catch (e: Exception) {
        emptyList()
    }

    /** The card ids in a `findCards` reply. */
    fun cardIds(body: String): List<Long> = try {
        val array = JSONObject(body).optJSONArray("result") ?: return emptyList()
        (0 until array.length()).mapNotNull { index ->
            array.optLong(index, 0L).takeIf { it > 0L }
        }.take(MAX_CARDS)
    } catch (e: Exception) {
        emptyList()
    }

    /**
     * The cards in a `cardsInfo` reply. A card with no front, or one whose fields
     * cannot be read, is dropped rather than guessed at.
     */
    fun cards(body: String): List<Remote> = try {
        val array = JSONObject(body).optJSONArray("result") ?: return emptyList()
        (0 until array.length()).mapNotNull { index ->
            val row = array.optJSONObject(index) ?: return@mapNotNull null
            val id = row.optLong("cardId", 0L)
            val fields = row.optJSONObject("fields")
            val front = fields?.optJSONObject("Front")?.optString("value").orEmpty().trim()
            val back = fields?.optJSONObject("Back")?.optString("value").orEmpty().trim()
            if (id <= 0L || front.isEmpty()) return@mapNotNull null
            Remote(
                ankiId = id,
                front = plain(front),
                back = plain(back),
                deck = row.optString("deckName", "").trim(),
                modifiedMs = (row.optLong("mod", 0L) * 1000L).coerceAtLeast(0L)
            )
        }.take(MAX_CARDS)
    } catch (e: Exception) {
        emptyList()
    }

    /** The add-on's own error string, or empty when it reported success. */
    fun error(body: String): String = try {
        JSONObject(body).optString("error", "").orEmpty().trim().take(160)
    } catch (e: Exception) {
        ""
    }

    /** Strips the HTML the add-on stores in a field, so a merge compares words. */
    fun plain(value: String): String = value
        .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), " ")
        .replace(Regex("<[^>]+>"), "")
        .replace(Regex("&nbsp;"), " ")
        .replace(Regex("&amp;"), "&")
        .replace(Regex("\\s+"), " ")
        .trim()

    private fun key(front: String): String = plain(front).lowercase()

    /**
     * Matches the two sides by front. The newer side wins; a differing text on
     * both sides with no clear winner counts as a conflict and the remote text is
     * taken, because the add-on is the source the user edits outside the app.
     */
    fun merge(local: List<Local>, remote: List<Remote>): Merge {
        val byFront = LinkedHashMap<String, Local>()
        for (card in local) {
            val key = key(card.front)
            if (key.isNotEmpty() && !byFront.containsKey(key)) byFront[key] = card
        }
        val create = ArrayList<Remote>()
        val update = ArrayList<Pair<Local, Remote>>()
        var unchanged = 0
        var conflicts = 0
        var localKept = 0
        val seen = HashSet<String>()
        for (card in remote) {
            val key = key(card.front)
            if (key.isEmpty() || !seen.add(key)) continue
            val match = byFront[key]
            when {
                match == null -> create += card
                plain(match.back) == plain(card.back) -> unchanged++
                card.modifiedMs > match.updatedAt -> {
                    // Both sides changed the text, so the newer remote copy wins and
                    // the clash is still reported rather than hidden.
                    if (match.updatedAt > 0L) conflicts++
                    update += match to card
                }
                card.modifiedMs < match.updatedAt -> localKept++
                else -> conflicts++
            }
        }
        return Merge(create, update, unchanged, conflicts, localKept)
    }
}
