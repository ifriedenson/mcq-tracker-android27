package com.mcq_tracker

import com.mcq_tracker.domain.CouchSync
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CouchSyncTest {
    private fun review(
        cardId: String,
        attempts: Int = 1,
        correct: Int = 1,
        rating: String = "good",
        next: String = "2026-12-10",
        interval: Int = 3,
        at: Long = 100L,
        rev: String = ""
    ) = CouchSync.Review(cardId, attempts, correct, rating, next, interval, at, rev)

    @Test
    fun `a document id is the card id and reads back`() {
        assertEquals("card:c1", CouchSync.docId(" c1 "))
        assertEquals("c1", CouchSync.cardIdOf("card:c1"))
        assertNull(CouchSync.cardIdOf("other:c1"))
        assertNull(CouchSync.cardIdOf("card:  "))
    }

    @Test
    fun `a document keeps the review state and its rev when there is one`() {
        val fresh = CouchSync.doc(review("c1"))
        assertEquals("card:c1", fresh.optString("_id"))
        assertEquals("c1", fresh.optString("cardId"))
        assertEquals(3, fresh.optInt("intervalDays"))
        assertEquals("mcq-tracker", fresh.optString("app"))
        assertTrue(!fresh.has("_rev"))

        val known = CouchSync.doc(review("c1", rev = "1-abc"))
        assertEquals("1-abc", known.optString("_rev"))
    }

    @Test
    fun `a push carries the docs and a pull asks by key`() {
        val push = JSONObject(CouchSync.pushBody(listOf(review("c1"), review("c2"))))
        assertEquals(2, push.optJSONArray("docs").length())

        val pull = JSONObject(CouchSync.pullBody(listOf("c1", "c2")))
        assertEquals(true, pull.optBoolean("include_docs"))
        assertEquals("card:c1", pull.optJSONArray("keys").optString(0))
    }

    @Test
    fun `a bulk write counts written rows and conflicts`() {
        val ok = CouchSync.writeResult(201, """[{"ok":true,"rev":"2-a"},{"ok":true,"rev":"2-b"}]""")
        assertEquals(2, ok.written)
        assertEquals(0, ok.conflicts)

        val mixed = CouchSync.writeResult(201, """[{"ok":true,"rev":"2-a"},{"error":"conflict"}]""")
        assertEquals(1, mixed.written)
        assertEquals(1, mixed.conflicts)

        assertEquals(1, CouchSync.writeResult(409, "").conflicts)
        assertEquals(1, CouchSync.writeResult(500, "").errors)
        assertEquals(1, CouchSync.writeResult(201, "not json").errors)
    }

    @Test
    fun `a pull reads docs and skips a deleted or nameless row`() {
        val body = """
            {"rows":[
              {"id":"card:c1","doc":{"cardId":"c1","attempts":2,"correct":1,"lastRating":"hard",
                "nextReview":"2026-12-11","intervalDays":5,"updatedAt":50,"_rev":"3-x"}},
              {"id":"card:c2","deleted":true},
              {"id":"card:c3","doc":{}}
            ]}
        """.trimIndent()
        val rows = CouchSync.rows(body)
        assertEquals(1, rows.size)
        assertEquals("c1", rows.single().cardId)
        assertEquals("3-x", rows.single().rev)
        assertEquals(5, rows.single().intervalDays)
    }

    @Test
    fun `a newer local review is pushed and a newer remote one is pulled`() {
        val merge = CouchSync.merge(
            listOf(review("c1", at = 200L), review("c2", at = 100L)),
            listOf(review("c1", at = 100L), review("c2", at = 300L, rev = "2-b"))
        )
        assertEquals(listOf("c1"), merge.push.map { it.cardId })
        assertEquals(listOf("c2"), merge.pull.map { it.cardId })
    }

    @Test
    fun `the same review at the same time is counted once and a different one conflicts`() {
        val same = CouchSync.merge(listOf(review("c1", at = 100L)), listOf(review("c1", at = 100L)))
        assertEquals(1, same.same)
        assertEquals(0, same.conflicts)

        val clash = CouchSync.merge(
            listOf(review("c1", at = 100L, rating = "good")),
            listOf(review("c1", at = 100L, rating = "again"))
        )
        assertEquals(1, clash.conflicts)
        assertTrue(clash.push.isEmpty())
        assertTrue(clash.pull.isEmpty())
    }

    @Test
    fun `a review the device has never seen is pulled`() {
        val merge = CouchSync.merge(listOf(review("c1", at = 100L)), listOf(review("c9", at = 10L)))
        assertEquals(listOf("c9"), merge.pull.map { it.cardId })
    }

    @Test
    fun `a conflict is retried once and a second one stops`() {
        assertTrue(CouchSync.retryAfterConflict(409, 0))
        assertTrue(!CouchSync.retryAfterConflict(409, 1))
        assertTrue(!CouchSync.retryAfterConflict(201, 0))
    }
}
