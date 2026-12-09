package com.mcq_tracker.domain

import org.json.JSONArray
import org.json.JSONObject

/** A provider call that failed in a way the screen can name. */
class ProviderHttpError(
    val code: String,
    val status: Int,
    message: String
) : IllegalStateException(message)

/**
 * `api-client.js` request shape and `chat-models.js` reply parsing, without any
 * network call. Two body shapes are supported: the Anthropic messages API and
 * the OpenAI-compatible chat completions most presets speak.
 */
object ProviderRequest {
    const val ANTHROPIC_VERSION = "2023-06-01"
    const val DEFAULT_MAX_TOKENS = 4096
    const val MAX_ERROR_CHARS = 160

    data class Built(val url: String, val headers: Map<String, String>, val body: String)

    data class Reply(val text: String, val promptTokens: Int, val completionTokens: Int, val exact: Boolean)

    /** The preset that speaks the Anthropic messages API; every other one is OpenAI-compatible. */
    fun isAnthropic(preset: AgentProviders.Preset): Boolean = preset.id == "anthropic"

    fun endpoint(preset: AgentProviders.Preset, baseUrl: String): String {
        val base = baseUrl.trim().ifBlank { preset.base }.trimEnd('/')
        if (base.isEmpty()) return ""
        return if (isAnthropic(preset)) "$base/v1/messages" else "$base/chat/completions"
    }

    fun build(
        preset: AgentProviders.Preset,
        key: String,
        baseUrl: String,
        model: String,
        system: String,
        messages: List<Agent.Message>,
        maxTokens: Int? = null
    ): Built {
        val url = endpoint(preset, baseUrl)
        val headers = linkedMapOf("Content-Type" to "application/json", "Accept" to "application/json")
        val cleanKey = key.trim()
        if (isAnthropic(preset)) {
            if (cleanKey.isNotEmpty()) headers["x-api-key"] = cleanKey
            headers["anthropic-version"] = ANTHROPIC_VERSION
        } else if (cleanKey.isNotEmpty()) {
            headers["Authorization"] = "Bearer $cleanKey"
        }
        val chosen = model.trim().ifBlank { preset.defaultModel }
        val body = if (isAnthropic(preset)) {
            JSONObject()
                .put("model", chosen)
                .put("max_tokens", maxTokens ?: DEFAULT_MAX_TOKENS)
                .put("system", system)
                .put(
                    "messages",
                    JSONArray().apply {
                        messages.forEach { message ->
                            val role = if (message.role == "assistant") "assistant" else "user"
                            put(JSONObject().put("role", role).put("content", message.content))
                        }
                    }
                )
                .toString()
        } else {
            JSONObject()
                .put("model", chosen)
                .put(
                    "messages",
                    JSONArray().apply {
                        if (system.isNotBlank()) {
                            put(JSONObject().put("role", "system").put("content", system))
                        }
                        messages.forEach { message ->
                            val role = if (message.role == "assistant") "assistant" else "user"
                            put(JSONObject().put("role", role).put("content", message.content))
                        }
                    }
                )
                .also { if (maxTokens != null) it.put("max_tokens", maxTokens) }
                .toString()
        }
        return Built(url, headers, body)
    }

    /**
     * Reads the reply and the token usage from either response shape. A non-2xx
     * status becomes a [ProviderHttpError] that carries a short code, never the
     * whole body and never the key.
     */
    fun reply(preset: AgentProviders.Preset, status: Int, body: String): Reply {
        if (status !in 200..299) {
            throw ProviderHttpError(errorCode(status), status, errorMessage(status, body))
        }
        val root = try {
            JSONObject(body)
        } catch (e: Exception) {
            throw ProviderHttpError("bad_body", status, "The provider reply could not be read.")
        }
        val text: String
        var prompt = 0
        var completion = 0
        var exact = false
        if (isAnthropic(preset)) {
            text = root.optJSONArray("content")?.let { blocks ->
                (0 until blocks.length()).mapNotNull { index ->
                    val block = blocks.optJSONObject(index) ?: return@mapNotNull null
                    if (block.optString("type") != "text") null else block.optString("text")
                }.joinToString("")
            }.orEmpty()
            val usage = root.optJSONObject("usage")
            if (usage != null) {
                prompt = usage.optInt("input_tokens", 0)
                completion = usage.optInt("output_tokens", 0)
                exact = true
            }
        } else {
            val message = root.optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("message")
            text = when (val content = message?.opt("content")) {
                is String -> content
                is JSONArray -> (0 until content.length()).mapNotNull { index ->
                    content.optJSONObject(index)?.optString("text")
                }.joinToString("")
                else -> ""
            }
            val usage = root.optJSONObject("usage")
            if (usage != null) {
                prompt = usage.optInt("prompt_tokens", 0)
                completion = usage.optInt("completion_tokens", 0)
                exact = true
            }
        }
        if (!exact) {
            prompt = Agent.estimateTokens(body)
            completion = Agent.estimateTokens(text)
        }
        if (text.isBlank()) {
            throw ProviderHttpError("empty_reply", status, "The provider returned an empty reply.")
        }
        return Reply(text, prompt, completion, exact)
    }

    fun errorCode(status: Int): String = when (status) {
        0 -> "unreachable"
        401, 403 -> "rejected_key"
        404 -> "not_found"
        429 -> "rate_limited"
        in 500..599 -> "server"
        else -> "http"
    }

    fun errorMessage(status: Int, body: String): String {
        val code = errorCode(status)
        val base = when (code) {
            "rejected_key" -> "The provider rejected the API key, or the key can't use this model."
            "rate_limited" -> "The provider says the key is rate limited or out of credit."
            "unreachable" -> "Couldn't reach the provider. Check your internet connection and the base URL."
            "not_found" -> "The provider does not have that endpoint or model."
            "server" -> "The provider had a server error."
            else -> "The provider returned HTTP $status."
        }
        return base + detail(body, code)
    }

    /** The provider's own words, trimmed, with anything key-shaped removed. */
    fun detail(body: String, code: String = ""): String {
        val raw = try {
            JSONObject(body).optJSONObject("error")?.optString("message").orEmpty()
        } catch (e: Exception) {
            ""
        }.ifBlank { body }
        val cleaned = raw
            .replace(Regex("(?i)bearer\\s+\\S+"), "[key]")
            .replace(Regex("sk-[A-Za-z0-9_-]{8,}"), "[key]")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (cleaned.isEmpty() || cleaned == "{}") return ""
        return " " + cleaned.take(MAX_ERROR_CHARS)
    }
}
