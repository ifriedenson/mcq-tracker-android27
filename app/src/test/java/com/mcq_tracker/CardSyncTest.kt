package com.mcq_tracker

import com.mcq_tracker.domain.CardSync
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CardSyncTest {
    @Test
    fun `an action carries the plugin version and its params`() {
        val body = JSONObject(CardSync.findCards("Biology::Cells"))
        assertEquals("findCards", body.optString("action"))
        assertEquals(CardSync.VERSION, body.optInt("version"))
        assertEquals("deck:\"Biology::Cells\"", body.optJSONObject("params").optString("query"))
    }

    @Test
    fun `a deck name with a quote cannot break the query`() {
        val body = JSONObject(CardSync.findCards("Odd \"deck\""))
        assertEquals("deck:\"Odd deck\"", body.optJSONObject("params").optString("query"))
    }

    @Test
    fun `deck names come from a result array and an error gives none`() {
        val ok = """{"result":["Default","Biology"],"error":null}"""
        assertEquals(listOf("Default", "Biology"), CardSync.deckNames(ok))
        assertEquals(emptyList<String>(), CardSync.deckNames("""{"result":null,"error":"no such deck"}"""))
        assertEquals(emptyList<String>(), CardSync.deckNames("not json"))
    }

    @Test
    fun `card ids ignore a zero and a missing reply`() {
        assertEquals(listOf(12L, 34L), CardSync.cardIds("""{"result":[12,34],"error":null}"""))
        assertEquals(listOf(12L), CardSync.cardIds("""{"result":[12,0],"error":null}"""))
        assertEquals(emptyList<Long>(), CardSync.cardIds("{}"))
    }

    @Test
    fun `a card keeps its fields with the html stripped and mod in milliseconds`() {
        val body = """
            {"result":[{"cardId":7,"deckName":"Biology","mod":1700000000,
            "fields":{"Front":{"value":"<b>Mitochondrion</b>"},"Back":{"value":"Powerhouse<br>of the cell"}}}],
            "error":null}
        """.trimIndent()
        val card = CardSync.cards(body).single()
        assertEquals(7L, card.ankiId)
        assertEquals("Mitochondrion", card.front)
        assertEquals("Powerhouse of the cell", card.back)
        assertEquals("Biology", card.deck)
        assertEquals(1_700_000_000_000L, card.modifiedMs)
    }

    @Test
    fun `a card with no front is dropped`() {
        val body = """{"result":[{"cardId":8,"mod":1,"fields":{"Front":{"value":" "},"Back":{"value":"x"}}}],"error":null}"""
        assertTrue(CardSync.cards(body).isEmpty())
    }

    @Test
    fun `an add-on error is readable and an empty one is not`() {
        assertEquals("cannot connect", CardSync.error("""{"result":null,"error":"cannot connect"}"""))
        assertEquals("", CardSync.error("""{"result":[],"error":null}"""))
        assertEquals("", CardSync.error("not json"))
    }

    private fun local(id: String, front: String, back: String, at: Long) = CardSync.Local(id, front, back, at)

    private fun remote(id: Long, front: String, back: String, at: Long) = CardSync.Remote(id, front, back, "Default", at)

    @Test
    fun `a remote card with no local match is created and a same back is unchanged`() {
        val merge = CardSync.merge(
            listOf(local("c1", "Same", "Back", 10L)),
            listOf(remote(1, "New one", "Back", 10L), remote(2, "Same", "Back", 10L))
        )
        assertEquals(1, merge.create.size)
        assertEquals("New one", merge.create.single().front)
        assertEquals(1, merge.unchanged)
        assertTrue(merge.update.isEmpty())
    }

    @Test
    fun `a newer remote card wins and both sides changed is a conflict`() {
        val merge = CardSync.merge(
            listOf(local("c1", "Front", "Old", 100L)),
            listOf(remote(1, "Front", "New", 200L))
        )
        assertEquals(1, merge.update.size)
        assertEquals("New", merge.update.single().second.back)
        assertEquals(1, merge.conflicts)
    }

    @Test
    fun `a newer local card is kept and an equal time with other text is a conflict`() {
        val kept = CardSync.merge(
            listOf(local("c1", "Front", "Mine", 300L)),
            listOf(remote(1, "Front", "Theirs", 200L))
        )
        assertEquals(1, kept.localKept)
        assertTrue(kept.update.isEmpty())

        val clash = CardSync.merge(
            listOf(local("c1", "Front", "Mine", 300L)),
            listOf(remote(1, "Front", "Theirs", 300L))
        )
        assertEquals(1, clash.conflicts)
        assertTrue(clash.update.isEmpty())
    }

    @Test
    fun `matching ignores case and html in the front`() {
        val merge = CardSync.merge(
            listOf(local("c1", "<b>Mitochondrion</b>", "Old", 100L)),
            listOf(remote(1, "mitochondrion", "Old", 100L))
        )
        assertEquals(1, merge.unchanged)
        assertFalse(merge.create.isNotEmpty())
    }
}
