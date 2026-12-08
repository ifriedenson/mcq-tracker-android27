package com.mcq_tracker.domain

/**
 * Provider boundary for the local Study agent.
 *
 * This is intentionally an interface, not a hidden HTTP client. The Android app
 * has no configured provider, key or desktop OpenCode server, so it ships no
 * implementation and never pretends a model answered. Tests inject a local fake
 * provider; a future real backend can implement this without changing the
 * prompts, parsing, review or write-back code.
 */
fun interface AgentProvider {
    suspend fun complete(request: AgentRequest): String
}

data class AgentImage(val base64: String, val mime: String = "image/png")

data class AgentRequest(
    val system: String,
    val messages: List<Agent.Message>,
    val model: String,
    /** The plugin's API chunk request uses `maxTokens: 8000`; OCR uses 1800; chat leaves this null. */
    val maxTokens: Int? = null,
    /** `aiVision`'s image list: base64 bytes plus MIME type, never a URL. */
    val images: List<AgentImage> = emptyList()
)

class AgentProviderUnavailable(message: String) : IllegalStateException(message)

/** `api-client.js` presets and `chat-models.js` resolution, without any network call. */
object AgentProviders {
    const val MAX_MODEL_ID = 200
    const val MAX_COMMAND_MODELS = 80
    const val OPEN_CODE_DEFAULT_URL = "http://127.0.0.1:4096"
    const val MISSING_PROVIDER =
        "No AI provider is configured on this device. Android stores the chat, prompts and review actions locally, but it does not ship a provider, API key or OpenCode server."

    data class Preset(val id: String, val label: String, val base: String, val defaultModel: String, val local: Boolean = false, val noKey: Boolean = false)

    val PRESETS = listOf(
        Preset("anthropic", "Anthropic (Claude)", "https://api.anthropic.com", "claude-sonnet-5-5"),
        Preset("openai", "OpenAI", "https://api.openai.com/v1", ""),
        Preset("openrouter", "OpenRouter", "https://openrouter.ai/api/v1", ""),
        Preset("together", "Together AI", "https://api.together.xyz/v1", ""),
        Preset("google", "Google Gemini", "https://generativelanguage.googleapis.com/v1beta/openai", ""),
        Preset("qwen", "Qwen (DashScope)", "https://dashscope-intl.aliyuncs.com/compatible-mode/v1", "qwen-plus"),
        Preset("ollama", "Ollama (local, offline)", "http://localhost:11434/v1", "", true, true),
        Preset("lmstudio", "LM Studio (local, offline)", "http://localhost:1234/v1", "", true, true),
        Preset("llamacpp", "llama.cpp server (local, offline)", "http://localhost:9931/v1", "", true, true),
        Preset("jan", "Jan (local, offline)", "http://127.0.0.1:1337/v1", "", true, true),
        Preset("custom", "Other OpenAI-compatible", "", "")
    )

    data class Settings(
        val backend: String = "api",
        val preset: String = "",
        val baseUrl: String = "",
        val model: String = "",
        val openCodeUrl: String = OPEN_CODE_DEFAULT_URL,
        val agent: String = "",
        val reviewAgentEdits: Boolean = true,
        val agentShell: Boolean = false,
        val commandModels: Map<String, String> = emptyMap()
    )

    data class ModelPlan(
        val model: String,
        val source: String,
        val requested: String,
        val requestedSource: String,
        val fallbacks: List<Pair<String, String>>,
        val availableModels: List<String>,
        val backend: String
    )

    fun normalizeBackend(value: String): String = if (value.trim() == "opencode") "opencode" else "api"

    fun normalizeModel(value: String): String =
        value.replace(Regex("[\\u0000-\\u001f]"), "").trim().take(MAX_MODEL_ID)

    fun normalizeCommandModels(value: Map<String, String>): Map<String, String> {
        val out = linkedMapOf<String, String>()
        value.forEach { (rawId, rawModel) ->
            val id = rawId.trim().removePrefix("/").lowercase()
            val model = normalizeModel(rawModel)
            if (Regex("^[a-z0-9][a-z0-9-]*$").matches(id) && model.isNotEmpty() && out.size < MAX_COMMAND_MODELS) out[id] = model
        }
        return out
    }

    fun commandModelsText(value: Map<String, String>): String =
        normalizeCommandModels(value).toSortedMap().entries.joinToString("\n") { "${it.key} | ${it.value}" }

    fun parseCommandModelsText(text: String): Map<String, String> {
        val out = linkedMapOf<String, String>()
        text.lines().forEach { line ->
            val raw = line.trim()
            val at = raw.indexOf("|")
            if (at < 0) return@forEach
            val id = raw.take(at).trim().removePrefix("/").lowercase()
            val model = normalizeModel(raw.drop(at + 1))
            if (Regex("^[a-z0-9][a-z0-9-]*$").matches(id) && model.isNotEmpty() && out.size < MAX_COMMAND_MODELS) out[id] = model
        }
        return out
    }

    fun commandIdFromText(text: String): String =
        Regex("^/([a-z0-9][a-z0-9-]*)\\b", RegexOption.IGNORE_CASE).find(text.trim())?.groupValues?.get(1)?.lowercase().orEmpty()

    fun availableList(models: List<String>): List<String> =
        models.map(::normalizeModel).filter { it.isNotEmpty() }.distinct()

    fun modelChoices(globalModel: String, available: List<String>, ownModel: String): List<String> =
        listOf(globalModel, ownModel).plus(available).map(::normalizeModel).filter { it.isNotEmpty() }.distinct()

    fun modelAvailability(requested: String, backend: String, available: List<String>): Pair<Boolean, String> {
        val model = normalizeModel(requested)
        if (model.isEmpty()) return false to "no model name"
        if (normalizeBackend(backend) == "opencode" && !Regex("^[^/\\s]+/[^/\\s]+$").matches(model)) {
            return false to "OpenCode models must be written provider/model"
        }
        val list = availableList(available)
        if (list.isNotEmpty() && model !in list) return false to "not in the provider's fetched model list"
        return true to ""
    }

    fun resolveChatModel(
        backend: String,
        globalModel: String,
        available: List<String>,
        chatModel: String,
        commandModel: String
    ): ModelPlan {
        val mode = normalizeBackend(backend)
        val global = normalizeModel(globalModel)
        val models = availableList(available)
        val fallbacks = mutableListOf<Pair<String, String>>()
        listOf("chat" to normalizeModel(chatModel), "command" to normalizeModel(commandModel)).forEach { (source, requested) ->
            if (requested.isEmpty()) return@forEach
            if (global.isNotEmpty() && requested == global) {
                return ModelPlan(global, source, requested, source, fallbacks, models, mode)
            }
            val check = modelAvailability(requested, mode, models)
            if (check.first) return ModelPlan(requested, source, requested, source, fallbacks, models, mode)
            fallbacks += source to check.second
        }
        return ModelPlan(global, if (global.isNotEmpty()) "global" else "default", "", "", fallbacks, models, mode)
    }

    fun modelSourceLabel(source: String): String = when (source) {
        "chat" -> "chat override"
        "command" -> "command override"
        "global" -> "global chat model"
        else -> "provider default"
    }

    fun effectiveModelLabel(plan: ModelPlan): String = plan.model.ifBlank { "provider default" }

    /**
     * The app has no real provider implementation. This returns the one concrete
     * blocker instead of an invented answer.
     */
    fun blocker(hasProvider: Boolean): String = if (hasProvider) "" else MISSING_PROVIDER
}
