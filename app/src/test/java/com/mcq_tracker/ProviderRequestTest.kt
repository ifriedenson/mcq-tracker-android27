package com.mcq_tracker

import com.mcq_tracker.data.ProviderKeyStore
import com.mcq_tracker.domain.Agent
import com.mcq_tracker.domain.AgentProviders
import com.mcq_tracker.domain.ProviderHttpError
import com.mcq_tracker.domain.ProviderRequest
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class ProviderRequestTest {
    private val openAi = AgentProviders.PRESETS.first { it.id == "openai" }
    private val anthropic = AgentProviders.PRESETS.first { it.id == "anthropic" }
    private val local = AgentProviders.PRESETS.first { it.id == "ollama" }

    private fun history() = listOf(
        Agent.Message("user", "What is a mitochondrion?", 1L),
        Agent.Message("assistant", "The cell's power plant.", 2L),
        Agent.Message("user", "And a chloroplast?", 3L)
    )

    @Test
    fun `an openai request carries the system message and a bearer key`() {
        val built = ProviderRequest.build(
            openAi,
            "sk-test-1234567890",
            "",
            "gpt-x",
            "You are a tutor.",
            history()
        )
        assertEquals("https://api.openai.com/v1/chat/completions", built.url)
        assertEquals("Bearer sk-test-1234567890", built.headers["Authorization"])
        val body = JSONObject(built.body)
        assertEquals("gpt-x", body.getString("model"))
        val messages = body.getJSONArray("messages")
        assertEquals(4, messages.length())
        assertEquals("system", messages.getJSONObject(0).getString("role"))
        assertEquals("You are a tutor.", messages.getJSONObject(0).getString("content"))
        assertEquals("user", messages.getJSONObject(1).getString("role"))
        assertEquals("assistant", messages.getJSONObject(2).getString("role"))
    }

    @Test
    fun `a blank model falls back to the preset default`() {
        val built = ProviderRequest.build(anthropic, "", "", "", "sys", history())
        assertEquals("claude-sonnet-5-5", JSONObject(built.body).getString("model"))
    }

    @Test
    fun `an anthropic request uses the messages endpoint and its own headers`() {
        val built = ProviderRequest.build(
            anthropic,
            "sk-ant-1234567890",
            "",
            "claude-x",
            "You are a tutor.",
            history()
        )
        assertEquals("https://api.anthropic.com/v1/messages", built.url)
        assertEquals("sk-ant-1234567890", built.headers["x-api-key"])
        assertEquals(ProviderRequest.ANTHROPIC_VERSION, built.headers["anthropic-version"])
        assertFalse(built.headers.containsKey("Authorization"))
        val body = JSONObject(built.body)
        assertEquals("You are a tutor.", body.getString("system"))
        assertEquals(ProviderRequest.DEFAULT_MAX_TOKENS, body.getInt("max_tokens"))
        // Anthropic takes the system prompt as a field, not as a message.
        assertEquals(3, body.getJSONArray("messages").length())
    }

    @Test
    fun `a local preset sends no key header`() {
        val built = ProviderRequest.build(local, "", "", "llama", "sys", history())
        assertEquals("http://localhost:11434/v1/chat/completions", built.url)
        assertFalse(built.headers.containsKey("Authorization"))
        assertFalse(built.headers.containsKey("x-api-key"))
        assertTrue(local.noKey)
    }

    @Test
    fun `a base url in settings wins over the preset`() {
        val built = ProviderRequest.build(openAi, "", "https://example.test/v1/", "m", "s", history())
        assertEquals("https://example.test/v1/chat/completions", built.url)
    }

    @Test
    fun `an openai reply gives its text and usage`() {
        val body = """
            {"choices":[{"message":{"role":"assistant","content":"A chloroplast fixes carbon."}}],
             "usage":{"prompt_tokens":42,"completion_tokens":7}}
        """.trimIndent()
        val reply = ProviderRequest.reply(openAi, 200, body)
        assertEquals("A chloroplast fixes carbon.", reply.text)
        assertEquals(42, reply.promptTokens)
        assertEquals(7, reply.completionTokens)
        assertTrue(reply.exact)
    }

    @Test
    fun `an anthropic reply joins its text blocks`() {
        val body = """
            {"content":[{"type":"text","text":"Part one. "},{"type":"text","text":"Part two."}],
             "usage":{"input_tokens":11,"output_tokens":5}}
        """.trimIndent()
        val reply = ProviderRequest.reply(anthropic, 200, body)
        assertEquals("Part one. Part two.", reply.text)
        assertEquals(11, reply.promptTokens)
        assertEquals(5, reply.completionTokens)
        assertTrue(reply.exact)
    }

    @Test
    fun `a reply with no usage is estimated`() {
        val body = """{"choices":[{"message":{"content":"Short answer."}}]}"""
        val reply = ProviderRequest.reply(openAi, 200, body)
        assertEquals("Short answer.", reply.text)
        assertFalse(reply.exact)
        assertTrue(reply.promptTokens > 0)
        assertTrue(reply.completionTokens > 0)
    }

    @Test
    fun `a rejected key becomes a short code without the key`() {
        val body = """{"error":{"message":"Incorrect API key provided: sk-live-abcdefgh12345"}}"""
        try {
            ProviderRequest.reply(openAi, 401, body)
            fail("a 401 must throw")
        } catch (e: ProviderHttpError) {
            assertEquals("rejected_key", e.code)
            assertEquals(401, e.status)
            assertFalse(e.message!!.contains("sk-live-abcdefgh12345"))
        }
    }

    @Test
    fun `rate limiting and server errors get their own codes`() {
        assertEquals("rate_limited", codeOf(429))
        assertEquals("server", codeOf(503))
        assertEquals("not_found", codeOf(404))
        assertEquals("http", codeOf(418))
    }

    @Test
    fun `an empty reply is refused`() {
        try {
            ProviderRequest.reply(openAi, 200, """{"choices":[{"message":{"content":""}}]}""")
            fail("an empty reply must throw")
        } catch (e: ProviderHttpError) {
            assertEquals("empty_reply", e.code)
        }
    }

    @Test
    fun `a key is cleaned, capped and never keeps whitespace`() {
        assertEquals("sk-abc", ProviderKeyStore.clean(" sk-abc \n"))
        assertEquals("sk-abc", ProviderKeyStore.clean("sk-\nabc\t"))
        assertEquals(ProviderKeyStore.MAX_KEY, ProviderKeyStore.clean("k".repeat(900)).length)
    }

    private fun codeOf(status: Int): String = try {
        ProviderRequest.reply(openAi, status, """{"error":{"message":"nope"}}""")
        ""
    } catch (e: ProviderHttpError) {
        e.code
    }
}
