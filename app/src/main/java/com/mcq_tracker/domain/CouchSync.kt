package com.mcq_tracker.domain

import org.json.JSONArray
import org.json.JSONObject

/**
 * `couchdb-sync.js` for the review state: the document shape, the pull and push
 * bodies, the `_rev` conflict rule and the merge by card id.
 *
 * One document per card, named `card:<id>`, so a card's review state is the unit
 * that conflicts. A push that the server answers with `409` refetches once and
 * retries once; a second `409` stops with a code instead of looping.
 */
object CouchSync {
    const val DOC_PREFIX = "card:"
    const val MAX_DOCS = 500
    const val STATUS_OK = 0
    const val STATUS_CONFLICT = 409

    data class Review(
        val cardId: String,
        val attempts: Int,
        val correct: Int,
        val lastRating: String,
        val nextReview: String,
        val intervalDays: Int,
        val updatedAt: Long,
        val rev: String = ""
    )

    data class Merge(val push: List<Review>, val pull: List<Review>, val same: Int, val conflicts: Int)

    fun docId(cardId: String): String = DOC_PREFIX + cardId.trim()

    fun cardIdOf(docId: String): String? =
        if (docId.startsWith(DOC_PREFIX)) docId.removePrefix(DOC_PREFIX).trim().ifEmpty { null } else null

    /** One document, as the server stores it. */
    fun doc(review: Review): JSONObject = JSONObject()
        .put("_id", docId(review.cardId))
        .also { if (review.rev.isNotBlank()) it.put("_rev", review.rev) }
        .put("cardId", review.cardId)
        .put("attempts", review.attempts)
        .put("correct", review.correct)
        .put("lastRating", review.lastRating)
        .put("nextReview", review.nextReview)
        .put("intervalDays", review.intervalDays)
        .put("updatedAt", review.updatedAt)
        .put("app", "mcq-tracker")

    /** `POST {db}/_bulk_docs` with the documents to write. */
    fun pushBody(reviews: List<Review>): String = JSONObject()
        .put("docs", JSONArray().apply { reviews.take(MAX_DOCS).forEach { put(doc(it)) } })
        .toString()

    /** `POST {db}/_all_docs?include_docs=true` for the ids one pull asks about. */
    fun pullBody(cardIds: List<String>): String = JSONObject()
        .put("include_docs", true)
        .put("keys", JSONArray().apply { cardIds.take(MAX_DOCS).forEach { put(docId(it)) } })
        .toString()

    /**
     * The `_rev` rule: a `409` gets exactly one refetch-and-retry, and a second
     * `409` stops so a broken document cannot loop forever.
     */
    fun retryAfterConflict(status: Int, attempt: Int): Boolean =
        status == STATUS_CONFLICT && attempt < 1

    /** The server's answer to a bulk write: how many were written and how many hit a conflict. */
    data class WriteResult(val written: Int, val conflicts: Int, val errors: Int)

    fun writeResult(status: Int, body: String): WriteResult {
        if (status == STATUS_CONFLICT) return WriteResult(0, 1, 0)
        if (status !in 200..299) return WriteResult(0, 0, 1)
        return try {
            val array = JSONArray(body)
            var written = 0
            var conflicts = 0
            var errors = 0
            for (index in 0 until array.length()) {
                val row = array.optJSONObject(index) ?: continue
                when {
                    row.optBoolean("ok", false) && row.optString("rev").isNotEmpty() -> written++
                    row.optString("error") == "conflict" -> conflicts++
                    row.has("error") -> errors++
                }
            }
            WriteResult(written, conflicts, errors)
        } catch (e: Exception) {
            WriteResult(0, 0, 1)
        }
    }

    /** The reviews in an `_all_docs` answer; a missing or deleted row is skipped. */
    fun rows(body: String): List<Review> = try {
        val rows = JSONObject(body).optJSONArray("rows") ?: return emptyList()
        (0 until rows.length()).mapNotNull { index ->
            val row = rows.optJSONObject(index) ?: return@mapNotNull null
            if (row.optBoolean("deleted", false)) return@mapNotNull null
            val doc = row.optJSONObject("doc") ?: return@mapNotNull null
            val cardId = doc.optString("cardId", "").trim()
            if (cardId.isEmpty()) return@mapNotNull null
            Review(
                cardId = cardId,
                attempts = doc.optInt("attempts", 0),
                correct = doc.optInt("correct", 0),
                lastRating = doc.optString("lastRating", ""),
                nextReview = doc.optString("nextReview", ""),
                intervalDays = doc.optInt("intervalDays", 0),
                updatedAt = doc.optLong("updatedAt", 0L),
                rev = doc.optString("_rev", "")
            )
        }.take(MAX_DOCS)
    } catch (e: Exception) {
        emptyList()
    }

    /**
     * Keeps the newer review per card. A newer local review is pushed, a newer
     * remote one is pulled, and an equal time with different values counts as a
     * conflict that is reported and left alone, so a retry cannot flip it back.
     */
    fun merge(local: List<Review>, remote: List<Review>): Merge {
        val remoteById = remote.associateBy { it.cardId }
        val push = ArrayList<Review>()
        val pull = ArrayList<Review>()
        var same = 0
        var conflicts = 0
        for (row in local) {
            val other = remoteById[row.cardId]
            when {
                other == null -> push += row
                other.updatedAt > row.updatedAt -> pull += other
                other.updatedAt < row.updatedAt -> push += row
                sameReview(row, other) -> same++
                else -> conflicts++
            }
        }
        val localIds = local.map { it.cardId }.toHashSet()
        for (row in remote) {
            if (row.cardId !in localIds) pull += row
        }
        return Merge(push, pull, same, conflicts)
    }

    private fun sameReview(a: Review, b: Review): Boolean =
        a.attempts == b.attempts &&
            a.correct == b.correct &&
            a.lastRating == b.lastRating &&
            a.nextReview == b.nextReview &&
            a.intervalDays == b.intervalDays
}
