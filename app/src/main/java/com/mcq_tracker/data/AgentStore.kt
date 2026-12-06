package com.mcq_tracker.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import com.mcq_tracker.domain.Agent
import com.mcq_tracker.domain.AgentEdits
import com.mcq_tracker.domain.AgentProviders
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

@Entity(tableName = "agent_sessions")
data class AgentSessionEntity(
    @PrimaryKey val id: String,
    val title: String,
    val messagesJson: String,
    val model: String,
    val project: String,
    val updatedAt: Long,
    val pinned: Boolean,
    val archived: Boolean
)

@Entity(tableName = "agent_state")
data class AgentStateEntity(
    @PrimaryKey val id: Int = 1,
    val stateJson: String,
    val updatedAt: Long
)

@Dao
interface AgentDao {
    @Query("SELECT * FROM agent_sessions ORDER BY pinned DESC, updatedAt DESC")
    fun observeSessions(): Flow<List<AgentSessionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSession(session: AgentSessionEntity)

    @Query("DELETE FROM agent_sessions WHERE id = :id")
    suspend fun deleteSession(id: String)

    @Query("SELECT * FROM agent_state WHERE id = 1 LIMIT 1")
    fun observeState(): Flow<AgentStateEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveState(state: AgentStateEntity)
}

/** Local transcript and bounded agent settings. No message or key leaves the device. */
class AgentStore(private val dao: AgentDao) {
    fun observeSessions(): Flow<List<Agent.Session>> = dao.observeSessions().map { rows -> rows.map(::decodeSession) }

    fun observeSettings(): Flow<Agent.Settings> = dao.observeState().map { row -> decodeSettings(row?.stateJson.orEmpty()) }

    suspend fun saveSession(session: Agent.Session) {
        val normalized = session.copy(
            title = session.title.replace(Regex("\\s+"), " ").trim().take(Agent.MAX_TITLE),
            messages = Agent.normalizeHistory(session.messages)
        )
        if (normalized.id.isBlank()) return
        dao.upsertSession(
            AgentSessionEntity(
                normalized.id,
                normalized.title.ifBlank { Agent.titleFromMessages(normalized.messages) },
                encodeMessages(normalized.messages),
                normalized.model,
                normalized.project,
                normalized.updatedAt,
                normalized.pinned,
                normalized.archived
            )
        )
    }

    suspend fun deleteSession(id: String) = dao.deleteSession(id)

    suspend fun saveSettings(settings: Agent.Settings) {
        dao.saveState(AgentStateEntity(stateJson = encodeSettings(settings), updatedAt = System.currentTimeMillis()))
    }

    private fun encodeMessages(messages: List<Agent.Message>): String = JSONArray().apply {
        messages.forEach { message ->
            put(
                JSONObject()
                    .put("role", message.role)
                    .put("content", message.content)
                    .put("createdAt", message.createdAt)
            )
        }
    }.toString()

    private fun decodeMessages(source: String): List<Agent.Message> {
        if (source.isBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(source)
            (0 until array.length()).mapNotNull { index ->
                val row = array.optJSONObject(index) ?: return@mapNotNull null
                val content = row.optString("content").trim()
                if (content.isEmpty()) null else Agent.Message(row.optString("role"), content, row.optLong("createdAt"))
            }
        }.getOrDefault(emptyList())
    }

    private fun decodeSession(row: AgentSessionEntity): Agent.Session = Agent.Session(
        row.id,
        row.title,
        Agent.normalizeHistory(decodeMessages(row.messagesJson)),
        row.model,
        row.project,
        row.updatedAt,
        row.pinned,
        row.archived
    )

    private fun encodeSettings(settings: Agent.Settings): String = JSONObject()
        .put("role", Agent.normalizeRole(settings.role))
        .put("mode", Agent.normalizeMode(settings.mode))
        .put("context", JSONObject()
            .put("includeNote", settings.context.includeNote)
            .put("includeSelection", settings.context.includeSelection)
            .put("includeMentions", settings.context.includeMentions)
            .put("includeMemory", settings.context.includeMemory)
            .put("includeSkills", settings.context.includeSkills)
            .put("includeVaultIndex", settings.context.includeVaultIndex))
        .put("memory", JSONArray().apply {
            Agent.normalizeFacts(settings.memory).forEach { fact ->
                put(JSONObject().put("id", fact.id).put("text", fact.text).put("createdAt", fact.createdAt))
            }
        })
        .put("projects", JSONArray().apply {
            Agent.normalizeProjects(settings.projects).forEach { project ->
                put(JSONObject().put("id", project.id).put("name", project.name).put("createdAt", project.createdAt))
            }
        })
        .put("skills", JSONArray().apply {
            Agent.normalizeSkills(settings.skills).forEach { skill ->
                put(JSONObject().put("path", skill.path).put("title", skill.title).put("text", skill.text))
            }
        })
        .put("pdfs", JSONArray().apply {
            Agent.normalizePdfs(settings.pdfs).forEach { pdf ->
                put(JSONObject().put("path", pdf.path).put("pages", pdf.pages).put("text", pdf.text))
            }
        })
        .put("journal", AgentEdits.encode(settings.journal))
        .put("provider", JSONObject()
            .put("backend", AgentProviders.normalizeBackend(settings.provider.backend))
            .put("preset", settings.provider.preset)
            .put("baseUrl", settings.provider.baseUrl)
            .put("model", AgentProviders.normalizeModel(settings.provider.model))
            .put("openCodeUrl", settings.provider.openCodeUrl)
            .put("agent", settings.provider.agent)
            .put("reviewAgentEdits", settings.provider.reviewAgentEdits)
            .put("agentShell", settings.provider.agentShell)
            .put("commandModels", JSONObject(settings.provider.commandModels)))
        .put("selectedSessionId", settings.selectedSessionId)
        .toString()

    private fun decodeSettings(source: String): Agent.Settings {
        if (source.isBlank()) return Agent.Settings()
        return runCatching {
            val root = JSONObject(source)
            val context = root.optJSONObject("context")
            val memory = mutableListOf<Agent.Fact>()
            root.optJSONArray("memory")?.let { list ->
                for (index in 0 until list.length()) {
                    val row = list.optJSONObject(index) ?: continue
                    memory += Agent.Fact(row.optString("id"), row.optString("text"), row.optLong("createdAt"))
                }
            }
            val projects = mutableListOf<Agent.Project>()
            root.optJSONArray("projects")?.let { list ->
                for (index in 0 until list.length()) {
                    val row = list.optJSONObject(index) ?: continue
                    projects += Agent.Project(row.optString("id"), row.optString("name"), row.optLong("createdAt"))
                }
            }
            val skills = mutableListOf<Agent.Skill>()
            root.optJSONArray("skills")?.let { list ->
                for (index in 0 until list.length()) {
                    val row = list.optJSONObject(index) ?: continue
                    skills += Agent.Skill(row.optString("path"), row.optString("title"), row.optString("text"))
                }
            }
            val pdfs = mutableListOf<Agent.PdfAttachment>()
            root.optJSONArray("pdfs")?.let { list ->
                for (index in 0 until list.length()) {
                    val row = list.optJSONObject(index) ?: continue
                    pdfs += Agent.PdfAttachment(row.optString("path"), row.optInt("pages", 1), row.optString("text"))
                }
            }
            val provider = root.optJSONObject("provider")
            val commandModels = mutableMapOf<String, String>()
            provider?.optJSONObject("commandModels")?.let { map ->
                map.keys().forEach { key -> commandModels[key] = map.optString(key) }
            }
            Agent.Settings(
                role = Agent.normalizeRole(root.optString("role", "private")),
                mode = Agent.normalizeMode(root.optString("mode", "tutor")),
                context = Agent.ContextOptions(
                    includeNote = context?.optBoolean("includeNote") == true,
                    includeSelection = context?.optBoolean("includeSelection") == true,
                    includeMentions = context?.optBoolean("includeMentions") == true,
                    includeMemory = context?.optBoolean("includeMemory") == true,
                    includeSkills = context?.optBoolean("includeSkills") == true,
                    includeVaultIndex = context?.optBoolean("includeVaultIndex") == true
                ),
                memory = Agent.normalizeFacts(memory),
                projects = Agent.normalizeProjects(projects),
                skills = Agent.normalizeSkills(skills),
                pdfs = Agent.normalizePdfs(pdfs),
                journal = AgentEdits.decode(root.optString("journal")),
                provider = AgentProviders.Settings(
                    backend = AgentProviders.normalizeBackend(provider?.optString("backend", "api").orEmpty()),
                    preset = provider?.optString("preset").orEmpty(),
                    baseUrl = provider?.optString("baseUrl").orEmpty(),
                    model = AgentProviders.normalizeModel(provider?.optString("model").orEmpty()),
                    openCodeUrl = provider?.optString("openCodeUrl", AgentProviders.OPEN_CODE_DEFAULT_URL).orEmpty(),
                    agent = provider?.optString("agent").orEmpty(),
                    reviewAgentEdits = provider?.optBoolean("reviewAgentEdits", true) != false,
                    agentShell = provider?.optBoolean("agentShell") == true,
                    commandModels = AgentProviders.normalizeCommandModels(commandModels)
                ),
                selectedSessionId = root.optString("selectedSessionId")
            )
        }.getOrDefault(Agent.Settings())
    }
}
