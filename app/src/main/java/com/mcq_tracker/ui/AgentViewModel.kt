package com.mcq_tracker.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mcq_tracker.data.FlashcardsStore
import com.mcq_tracker.data.McqRepository
import com.mcq_tracker.data.AgentStore
import com.mcq_tracker.data.ProviderKeyStore
import com.mcq_tracker.data.ProviderTransport
import com.mcq_tracker.data.QuestionEntity
import com.mcq_tracker.domain.Agent
import com.mcq_tracker.domain.AgentEdits
import com.mcq_tracker.domain.AgentProvider
import com.mcq_tracker.domain.AgentProviderUnavailable
import com.mcq_tracker.domain.AgentProviders
import com.mcq_tracker.domain.AgentRequest
import com.mcq_tracker.domain.Codec
import com.mcq_tracker.domain.ProviderHttpError
import com.mcq_tracker.domain.ProviderRequest
import com.mcq_tracker.domain.Flashcards
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class AgentUi(
    val loading: Boolean = true,
    val settings: Agent.Settings = Agent.Settings(),
    val sessions: List<Agent.Session> = emptyList(),
    val activeId: String = "",
    val title: String = "",
    val messages: List<Agent.Message> = emptyList(),
    val draft: String = "",
    val busy: Boolean = false,
    val error: String = "",
    val notice: String = "",
    val passages: List<Agent.Passage> = emptyList(),
    val searchQuery: String = "",
    val proposals: List<Agent.Proposal> = emptyList(),
    val proposalErrors: List<String> = emptyList(),
    val proposalStatus: String = "",
    val selectedQuestionId: String = "",
    val selectedCardId: String = "",
    val selectionText: String = "",
    val questions: List<QuestionEntity> = emptyList(),
    val cards: List<Flashcards.Card> = emptyList(),
    val exportText: String = "",
    /** Stable code for [error]; the English sentence stays on the value. */
    val errorCode: String = "",
    /** Provider presets that have a key saved on this device. A key is never put in the state. */
    val savedKeys: Set<String> = emptySet(),
    /** Tokens the last provider reply reported, or an estimate when it reported none. */
    val usage: ProviderUsage? = null,
    /** Stable code for [notice], with its file name and count when the sentence needs them. */
    val noticeCode: String = "",
    val noticeArg: String = "",
    val noticeCount: Int = 0,
    /** The file name an error code names, for example a refused PDF. */
    val errorArg: String = ""
) {
    /**
     * Note path to kept document URI. A citation or an `update_section` proposal
     * can only be opened or written when its path appears here, because this app
     * keeps the picked file and has no vault.
     */
    val keptUris: Map<String, String>
        get() = questions
            .filter { it.sourceUri.isNotBlank() }
            .associate { notePathOf(it) to it.sourceUri }

    /** A failed send keeps the draft, so the same text can go again. */
    val canRetry: Boolean get() = error.isNotEmpty() && draft.isNotBlank() && !busy

    val role: Agent.Role get() = Agent.role(settings.role)
    val providerBlocker: String get() = AgentProviders.MISSING_PROVIDER
    val contextNote: Agent.NoteContext
        get() {
            val question = questions.firstOrNull { it.id == selectedQuestionId }
            if (question != null) {
                return Agent.NoteContext(
                    path = question.path.ifBlank { "Questions/${question.id}.md" },
                    title = question.id,
                    text = questionDocument(question),
                    selection = selectionText
                )
            }
            val card = cards.firstOrNull { it.id == selectedCardId }
            if (card != null) {
                return Agent.NoteContext(
                    path = "Cards/${card.title}.md",
                    title = card.title,
                    text = cardDocument(card),
                    selection = selectionText
                )
            }
            return Agent.NoteContext(selection = selectionText)
        }
    val budget: Agent.Budget
        get() {
            val parts = mutableListOf("system" to Agent.generalContext(settings.mode, settings.role), "conversation" to messages.joinToString("\n\n") { "${it.role}: ${it.content}" })
            if (draft.isNotBlank()) parts += "message" to draft
            val note = contextNote
            if (settings.context.includeNote && note.text.isNotBlank()) parts += "note" to note.text
            if (settings.context.includeSelection && note.selection.isNotBlank()) parts += "selection" to note.selection
            if (settings.context.includeMemory) parts += "memory" to Agent.factBlock(settings.memory)
            if (settings.context.includeSkills) parts += "skills" to Agent.skillBlock(settings.skills)
            if (settings.pdfs.isNotEmpty()) parts += "pdfs" to Agent.pdfBlock(settings.pdfs)
            if (passages.isNotEmpty()) parts += "excerpts" to Agent.excerptBlock(passages)
            return Agent.budgetState(parts)
        }
    val exportFileName: String
        get() {
            val safe = title.replace(Regex("[\\\\/:*?\"<>|#^\\[\\]]+"), "-").replace(Regex("\\s+"), " ").trim().take(60).trim('.')
            return "${safe.ifBlank { "Conversation" }} ${Instant.now().toString().take(10)}.md"
        }
}

data class ProviderUsage(val promptTokens: Int, val completionTokens: Int, val exact: Boolean)

/**
 * The local Agent state machine. A provider is optional: the app passes a real
 * key-backed transport, and a test passes an [AgentProvider] fake instead.
 */
class AgentViewModel(
    private val store: AgentStore,
    private val repo: McqRepository,
    private val flashcards: FlashcardsStore,
    private val provider: AgentProvider? = null,
    private val transport: ProviderTransport? = null,
    private val keys: ProviderKeyStore? = null,
    /** Reads a kept note through its URI; null when the platform has no resolver yet. */
    private val noteRead: (suspend (String) -> String?)? = null,
    /** Writes a kept note through its URI; returns false when the write failed. */
    private val noteWrite: (suspend (String, String) -> Boolean)? = null,
    /** Reads the text of a PDF the user picked; null when the platform has no reader. */
    private val pdfRead: (suspend (ByteArray) -> Agent.PdfRead)? = null
) : ViewModel() {
    private val _state = MutableStateFlow(AgentUi())
    val state: StateFlow<AgentUi> = _state.asStateFlow()
    private val lock = Mutex()

    init {
        viewModelScope.launch {
            combine(store.observeSessions(), store.observeSettings(), repo.observeQuestions(), flashcards.observeCards()) { sessions, settings, questions, cards ->
                Quad(sessions, settings, questions, cards)
            }.collect { (sessions, settings, questions, cards) ->
                val current = _state.value
                val active = sessions.firstOrNull { it.id == current.activeId }
                _state.value = current.copy(
                    loading = false,
                    sessions = sessions,
                    settings = settings,
                    questions = questions,
                    cards = cards,
                    title = active?.title ?: current.title,
                    messages = active?.messages ?: current.messages,
                    savedKeys = keys?.savedIds() ?: current.savedKeys
                )
            }
        }
    }

    private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)

    fun setDraft(value: String) { _state.value = _state.value.copy(draft = value, error = "") }
    fun setSearchQuery(value: String) { _state.value = _state.value.copy(searchQuery = value) }
    fun setSelection(value: String) { _state.value = _state.value.copy(selectionText = value) }
    fun selectQuestion(id: String) { _state.value = _state.value.copy(selectedQuestionId = if (_state.value.selectedQuestionId == id) "" else id, selectedCardId = "") }
    fun selectCard(id: String) { _state.value = _state.value.copy(selectedCardId = if (_state.value.selectedCardId == id) "" else id, selectedQuestionId = "") }
    fun clearMessage() { _state.value = _state.value.copy(error = "", errorCode = "", notice = "") }
    fun clearExport() { _state.value = _state.value.copy(exportText = "") }

    fun setRole(id: String) = updateSettings { it.copy(role = Agent.normalizeRole(id)) }
    fun setMode(id: String) = updateSettings { it.copy(mode = Agent.normalizeMode(id)) }

    fun toggleContext(key: String) {
        updateSettings { settings ->
            val c = settings.context
            settings.copy(
                context = when (key) {
                    "note" -> c.copy(includeNote = !c.includeNote)
                    "selection" -> c.copy(includeSelection = !c.includeSelection)
                    "mentions" -> c.copy(includeMentions = !c.includeMentions)
                    "memory" -> c.copy(includeMemory = !c.includeMemory)
                    "skills" -> c.copy(includeSkills = !c.includeSkills)
                    "vault" -> c.copy(includeVaultIndex = !c.includeVaultIndex)
                    else -> c
                }
            )
        }
    }

    fun setProviderModel(value: String) =
        updateSettings { it.copy(provider = it.provider.copy(model = AgentProviders.normalizeModel(value))) }

    fun setProviderPreset(id: String) =
        updateSettings { it.copy(provider = it.provider.copy(preset = id)) }

    fun setProviderBaseUrl(value: String) =
        updateSettings { it.copy(provider = it.provider.copy(baseUrl = value.trim().take(300))) }

    /** Stores a key for the chosen preset. The key itself never enters the UI state. */
    fun saveProviderKey(value: String) {
        val store = keys ?: return
        val presetId = _state.value.settings.provider.preset
        if (presetId.isBlank()) return
        val saved = store.save(presetId, value)
        _state.value = _state.value.copy(
            savedKeys = store.savedIds(),
            notice = if (saved.isEmpty()) "" else "Key saved.",
            error = "",
            errorCode = ""
        )
    }

    fun clearProviderKey() {
        val store = keys ?: return
        val presetId = _state.value.settings.provider.preset
        if (presetId.isBlank()) return
        store.clear(presetId)
        _state.value = _state.value.copy(savedKeys = store.savedIds(), notice = "Key cleared.", error = "", errorCode = "")
    }

    fun setReviewAgentEdits(value: Boolean) =
        updateSettings { it.copy(provider = it.provider.copy(reviewAgentEdits = value)) }

    fun newChat() {
        _state.value = _state.value.copy(activeId = "", title = "", messages = emptyList(), proposals = emptyList(), proposalErrors = emptyList(), proposalStatus = "", error = "", errorCode = "", notice = "", exportText = "")
        persistSelected("")
    }

    fun selectSession(id: String) {
        val session = _state.value.sessions.firstOrNull { it.id == id } ?: return
        _state.value = _state.value.copy(
            activeId = session.id,
            title = session.title,
            messages = session.messages,
            proposals = emptyList(),
            proposalErrors = emptyList(),
            proposalStatus = "",
            error = "",
            notice = "",
            exportText = ""
        )
        persistSelected(id)
    }

    fun deleteSession(id: String) {
        viewModelScope.launch {
            store.deleteSession(id)
            if (_state.value.activeId == id) newChat()
        }
    }

    fun togglePinned(id: String) {
        val session = _state.value.sessions.firstOrNull { it.id == id } ?: return
        viewModelScope.launch { store.saveSession(session.copy(pinned = !session.pinned, updatedAt = System.currentTimeMillis())) }
    }

    fun toggleArchived(id: String) {
        val session = _state.value.sessions.firstOrNull { it.id == id } ?: return
        viewModelScope.launch { store.saveSession(session.copy(archived = !session.archived, updatedAt = System.currentTimeMillis())) }
    }

    /** Local retrieval over the questions and cards already on this device. */
    fun search() {
        val query = _state.value.searchQuery.trim()
        if (query.isEmpty()) {
            _state.value = _state.value.copy(passages = emptyList(), notice = "Type a search first.", error = "")
            return
        }
        val docs = documents()
        val hits = Agent.searchText(docs, query)
        _state.value = _state.value.copy(
            passages = hits,
            notice = if (hits.isEmpty()) "No matching notes." else "${hits.size} cited result${if (hits.size == 1) "" else "s"}. These are also shared with the next chat question.",
            error = ""
        )
    }

    fun send() {
        val current = _state.value
        val raw = current.draft.trim()
        if (raw.isEmpty() || current.busy) return
        if (raw.equals("/compact", true)) {
            compactChat()
            return
        }
        if (provider == null && transport == null) {
            _state.value = current.copy(error = AgentProviders.MISSING_PROVIDER, errorCode = "missing_provider", notice = "")
            return
        }
        val command = Agent.parseCommand(raw)
        val text = if (command != null) {
            if (command.rest.isBlank()) command.prompt else "${command.prompt}\n\n${command.rest}"
        } else raw
        val mentioned = if (current.settings.context.includeMentions) Agent.parseMentionTokens(text) else emptyList()
        val allDocuments = documents()
        val mentionPassages = mentioned.flatMap { mention ->
            val matches = if (mention.kind == "folder") {
                allDocuments.filter { it.path.startsWith(mention.path.trimEnd('/') + "/") }.take(Agent.MAX_FOLDER_NOTES)
            } else {
                allDocuments.filter { it.path == mention.path }
            }
            matches.flatMap { doc ->
                Agent.rankDocument(doc.path, doc.text, text).ifEmpty {
                    Agent.passages(doc.text).take(2).map { passage -> passage.copy(path = doc.path) }
                }
            }
        }
        val passages = (mentionPassages + current.passages).distinctBy { "${it.path}#${it.lineNumber}" }
        val system = Agent.buildSystemPrompt(
            current.settings.mode,
            current.settings.role,
            current.contextNote,
            current.settings.context,
            passages = passages,
            skillBlock = if (current.settings.context.includeSkills) Agent.skillBlock(current.settings.skills) else "",
            memoryBlock = if (current.settings.context.includeMemory) Agent.factBlock(current.settings.memory) else "",
            pdfBlock = Agent.pdfBlock(current.settings.pdfs)
        )
        val history = Agent.normalizeHistory(current.messages + Agent.Message("user", text, System.currentTimeMillis()))
        val budget = Agent.budgetState(
            listOf(
                "system" to system,
                "conversation" to history.joinToString("\n\n") { "${it.role}: ${it.content}" }
            )
        )
        if (budget.over) {
            _state.value = current.copy(error = Agent.budgetRefusal(budget), notice = "")
            return
        }
        _state.value = current.copy(busy = true, error = "", notice = "", proposals = emptyList(), proposalErrors = emptyList(), proposalStatus = "", passages = passages)
        viewModelScope.launch {
            val userMessage = Agent.Message("user", text, System.currentTimeMillis())
            val messages = Agent.normalizeHistory(current.messages + userMessage)
            try {
                val (replyText, parsedReply) = callProvider(current, system, messages)
                val reply = replyText.trim()
                if (reply.isEmpty()) throw ProviderHttpError("empty_reply", 0, "The provider returned an empty reply.")
                val assistant = Agent.Message("assistant", reply, System.currentTimeMillis())
                val next = Agent.normalizeHistory(messages + assistant)
                val parsed = if (current.settings.mode == "agent") Agent.parseProposals(reply) else Agent.ParseResult(emptyList(), emptyList())
                val id = current.activeId.ifBlank { UUID.randomUUID().toString() }
                val title = current.title.ifBlank { Agent.titleFromMessages(next) }
                val session = Agent.Session(
                    id,
                    title,
                    next,
                    current.settings.provider.model,
                    project = "",
                    updatedAt = System.currentTimeMillis(),
                    pinned = current.sessions.firstOrNull { it.id == id }?.pinned == true
                )
                store.saveSession(session)
                persistSelected(id)
                _state.value = _state.value.copy(
                    busy = false,
                    activeId = id,
                    title = title,
                    messages = next,
                    draft = "",
                    proposals = parsed.proposals,
                    proposalErrors = parsed.errors,
                    proposalStatus = if (parsed.proposals.isNotEmpty()) "pending" else "",
                    errorCode = "",
                    usage = parsedReply?.let { ProviderUsage(it.promptTokens, it.completionTokens, it.exact) } ?: _state.value.usage,
                    notice = if (parsed.errors.isNotEmpty()) "Some AI actions were ignored: ${parsed.errors.joinToString(" ")}" else ""
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: ProviderHttpError) {
                _state.value = _state.value.copy(
                    busy = false,
                    error = e.message ?: "The provider request failed.",
                    errorCode = e.code,
                    notice = ""
                )
            } catch (e: Exception) {
                val message = e.message ?: "The provider request failed."
                _state.value = _state.value.copy(
                    busy = false,
                    error = if (e is AgentProviderUnavailable) AgentProviders.MISSING_PROVIDER else friendlyProviderError(message),
                    errorCode = if (e is AgentProviderUnavailable) "missing_provider" else "",
                    notice = ""
                )
            }
        }
    }

    /**
     * One place where a request leaves the app. A test passes an [AgentProvider]
     * fake; the app passes the key-backed transport.
     */
    private suspend fun callProvider(
        current: AgentUi,
        system: String,
        messages: List<Agent.Message>
    ): Pair<String, ProviderRequest.Reply?> {
        val preset = AgentProviders.PRESETS.firstOrNull { it.id == current.settings.provider.preset }
        val model = current.settings.provider.model.trim().ifBlank { preset?.defaultModel.orEmpty() }
        val local = provider
        if (local != null) {
            return local.complete(AgentRequest(system, messages, model)).trim() to null
        }
        val remote = transport ?: throw AgentProviderUnavailable(AgentProviders.MISSING_PROVIDER)
        if (AgentProviders.normalizeBackend(current.settings.provider.backend) == "opencode") {
            throw ProviderHttpError("opencode", 0, "OpenCode needs a desktop server, and a phone cannot run one.")
        }
        if (preset == null) throw ProviderHttpError("no_preset", 0, "Choose a provider first.")
        val key = keys?.key(preset.id).orEmpty()
        if (key.isEmpty() && !preset.noKey) {
            throw ProviderHttpError("no_key", 0, "No API key is saved for this provider.")
        }
        if (model.isEmpty()) throw ProviderHttpError("no_model", 0, "Set a model name first.")
        val built = ProviderRequest.build(
            preset,
            key,
            current.settings.provider.baseUrl,
            model,
            system,
            messages
        )
        if (built.url.isBlank()) throw ProviderHttpError("no_base", 0, "No base URL is set for this provider.")
        val response = remote.post(built.url, built.headers, built.body)
        val parsed = ProviderRequest.reply(preset, response.status, response.body)
        return parsed.text to parsed
    }

    /** Sends the kept draft again after a failed call. */
    fun retry() = send()

    private fun friendlyProviderError(message: String): String {
        if (message.startsWith("The provider rejected the API key") || message.startsWith("The provider says you're rate limited") || message.startsWith("Couldn't reach the provider")) return message
        if (message.contains("HTTP 401") || message.contains("HTTP 403")) return "The provider rejected the API key, or the key can't use this model. $message"
        if (message.contains("HTTP 429")) return "The provider says you're rate limited or out of credit. $message"
        if (Regex("ENOTFOUND|ECONNREFUSED|Failed to fetch|net::|ETIMEDOUT", RegexOption.IGNORE_CASE).containsMatchIn(message)) {
            return "Couldn't reach the provider. Check your internet connection and the base URL in settings."
        }
        return message
    }

    fun declineProposal(index: Int) {
        val proposals = _state.value.proposals.toMutableList()
        if (index !in proposals.indices) return
        proposals.removeAt(index)
        _state.value = _state.value.copy(proposals = proposals, proposalStatus = if (proposals.isEmpty()) "declined" else "pending")
    }

    fun applyProposal(index: Int) {
        val current = _state.value
        val proposal = current.proposals.getOrNull(index) ?: return
        if (proposal is Agent.Proposal.UpdateSection) {
            applySectionProposal(index, proposal)
            return
        }
        viewModelScope.launch {
            lock.withLock {
                try {
                    val id = "agent-${System.currentTimeMillis()}-${current.proposals.size}"
                    val change = when (proposal) {
                        is Agent.Proposal.CreateQuestion -> {
                            val qid = "agent-q-$id"
                            val choices = proposal.choices.mapIndexed { choiceIndex, choice -> listOf("ABCDEFGH"[choiceIndex].toString(), choice) }
                            repo.saveQuestion(
                                QuestionEntity(
                                    id = qid,
                                    course = proposal.course,
                                    skill = proposal.skill,
                                    difficulty = proposal.difficulty,
                                    questionType = "mcq",
                                    stem = proposal.question,
                                    choicesJson = Codec.pack(choices),
                                    answer = proposal.answer,
                                    explanation = proposal.explanation,
                                    path = "Questions/$qid.md",
                                    sourcePath = "Study agent",
                                    sourceLabel = "Study agent",
                                    updatedAt = System.currentTimeMillis()
                                )
                            )
                            AgentEdits.Change("question:$qid", null, Agent.proposalPreview(proposal))
                        }
                        is Agent.Proposal.CreateCard -> {
                            val cid = "agent-c-$id"
                            flashcards.saveCard(
                                Flashcards.Card(
                                    id = cid,
                                    title = proposal.front.replace(Regex("\\s+"), " ").trim().take(160),
                                    deck = proposal.deck.ifBlank { "Agent" },
                                    course = proposal.course,
                                    front = proposal.front,
                                    back = proposal.back,
                                    sourcePath = "Study agent",
                                    createdAt = System.currentTimeMillis(),
                                    updatedAt = System.currentTimeMillis()
                                )
                            )
                            AgentEdits.Change("card:$cid", null, Agent.proposalPreview(proposal))
                        }
                        is Agent.Proposal.UpdateSection -> return@withLock
                    }
                    val record = AgentEdits.Record("edit-${System.currentTimeMillis()}", System.currentTimeMillis(), listOf(change))
                    val settings = _state.value.settings.copy(journal = AgentEdits.addRecord(_state.value.settings.journal, record))
                    store.saveSettings(settings)
                    val remaining = _state.value.proposals.toMutableList().also { it.removeAt(index) }
                    _state.value = _state.value.copy(
                        settings = settings,
                        proposals = remaining,
                        proposalStatus = if (remaining.isEmpty()) "applied" else "partial",
                        notice = "Applied ${proposal.tool.replace('_', ' ')}. ${if (remaining.isEmpty()) "Nothing else is waiting for review." else "${remaining.size} proposal${if (remaining.size == 1) "" else "s"} still need review."}",
                        error = ""
                    )
                } catch (e: Exception) {
                    _state.value = _state.value.copy(error = "Could not apply that action: ${e.message ?: "unknown error"}")
                }
            }
        }
    }

    /**
     * `update_section` lands on a note the app keeps. The path is resolved to the
     * document URI stored at import, only the named section changes, and the old
     * text is journaled so Undo can put it back.
     */
    private fun applySectionProposal(index: Int, proposal: Agent.Proposal.UpdateSection) {
        val current = _state.value
        val target = AgentEdits.noteTarget(proposal.path, current.keptUris)
        if (target == null) {
            _state.value = current.copy(
                error = "No kept file matches ${proposal.path}, so this section was not written. Import the note as a file to let the agent edit it.",
                errorCode = "note_not_kept"
            )
            return
        }
        val read = noteRead
        val write = noteWrite
        if (read == null || write == null) {
            _state.value = current.copy(
                error = "This device cannot read or write the kept note, so this section was not written.",
                errorCode = "note_no_io"
            )
            return
        }
        viewModelScope.launch {
            lock.withLock {
                try {
                    val before = read(target.uri)
                    if (before == null) {
                        _state.value = _state.value.copy(
                            error = "The kept file for ${proposal.path} cannot be opened, so this section was not written.",
                            errorCode = "note_unreadable"
                        )
                        return@withLock
                    }
                    val after = AgentEdits.sectionAfter(before, proposal.heading, proposal.content)
                    if (after == null) {
                        _state.value = _state.value.copy(
                            error = "This note has no ${proposal.heading} section, or the heading is not allowed, so nothing was written.",
                            errorCode = "note_section_missing"
                        )
                        return@withLock
                    }
                    if (!write(target.uri, after)) {
                        _state.value = _state.value.copy(
                            error = "The kept file for ${proposal.path} could not be written, so this section was not saved.",
                            errorCode = "note_write_failed"
                        )
                        return@withLock
                    }
                    val record = AgentEdits.Record(
                        "edit-${System.currentTimeMillis()}",
                        System.currentTimeMillis(),
                        listOf(AgentEdits.changeFor(AgentEdits.noteKey(target.path), before, after))
                    )
                    val settings = _state.value.settings.copy(journal = AgentEdits.addRecord(_state.value.settings.journal, record))
                    store.saveSettings(settings)
                    val remaining = _state.value.proposals.toMutableList().also { it.removeAt(index) }
                    _state.value = _state.value.copy(
                        settings = settings,
                        proposals = remaining,
                        proposalStatus = if (remaining.isEmpty()) "applied" else "partial",
                        notice = "Wrote the ${proposal.heading} section of ${proposal.path} through its kept file.",
                        error = "",
                        errorCode = ""
                    )
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    _state.value = _state.value.copy(
                        error = "Could not write that section: ${e.message ?: "unknown error"}",
                        errorCode = "note_write_failed"
                    )
                }
            }
        }
    }

    fun undoEdit(id: String) {
        viewModelScope.launch {
            val (record, records) = AgentEdits.undoRecord(_state.value.settings.journal, id)
            if (record == null) {
                _state.value = _state.value.copy(error = "That edit is no longer in the journal.")
                return@launch
            }
            try {
                record.changes.forEach { change ->
                    when {
                        change.path.startsWith("question:") && change.before == null -> repo.deleteQuestion(change.path.removePrefix("question:"))
                        change.path.startsWith("card:") && change.before == null -> flashcards.deleteCard(change.path.removePrefix("card:"))
                        AgentEdits.notePathFromKey(change.path) != null && change.before != null -> {
                            val path = AgentEdits.notePathFromKey(change.path)!!
                            val target = AgentEdits.noteTarget(path, _state.value.keptUris)
                            val write = noteWrite
                            if (target != null && write != null) write(target.uri, change.before)
                        }
                    }
                }
                val settings = _state.value.settings.copy(journal = records)
                store.saveSettings(settings)
                _state.value = _state.value.copy(settings = settings, notice = "Undid that local edit.", error = "")
            } catch (e: Exception) {
                _state.value = _state.value.copy(error = "Could not undo that edit: ${e.message ?: "unknown error"}")
            }
        }
    }

    fun addMemory(text: String) {
        val (reason, facts) = Agent.addFact(_state.value.settings.memory, text)
        if (reason.isNotEmpty()) {
            _state.value = _state.value.copy(error = Agent.memoryReason(reason))
            return
        }
        updateSettings { it.copy(memory = facts) }
    }

    fun removeMemory(id: String) = updateSettings { it.copy(memory = Agent.removeFact(it.memory, id)) }

    fun addProject(name: String) {
        val project = Agent.Project("project-${System.currentTimeMillis()}", name, System.currentTimeMillis())
        updateSettings { it.copy(projects = Agent.normalizeProjects(listOf(project) + it.projects)) }
    }

    fun removeProject(id: String) = updateSettings { it.copy(projects = it.projects.filterNot { project -> project.id == id }) }

    fun addSkill(title: String, text: String) {
        val skill = Agent.Skill(title.trim(), title.trim(), text)
        if (title.isBlank() || text.isBlank()) {
            _state.value = _state.value.copy(error = "A skill note needs a title and text.")
            return
        }
        updateSettings { it.copy(skills = Agent.normalizeSkills(listOf(skill) + it.skills)) }
    }

    fun removeSkill(path: String) = updateSettings { it.copy(skills = it.skills.filterNot { skill -> skill.path == path }) }

    /**
     * Fills the skill notes from one picked Markdown file. A second import
     * replaces the notes, because the file is the source of truth for them.
     */
    fun importSkills(name: String, text: String) {
        val skills = Agent.skillsFromNote(name, text)
        if (skills.isEmpty()) {
            _state.value = _state.value.copy(error = Agent.pdfReason("skills_empty"), errorCode = "skills_empty")
            return
        }
        updateSettings { it.copy(skills = skills) }
        _state.value = _state.value.copy(
            notice = "Read ${skills.size} skill note${if (skills.size == 1) "" else "s"} from $name.",
            noticeCode = "skills_imported",
            noticeArg = name,
            noticeCount = skills.size,
            error = "",
            errorCode = ""
        )
    }

    fun removePdf(path: String) = updateSettings { it.copy(pdfs = it.pdfs.filterNot { pdf -> pdf.path == path }) }

    /** The screen could not even open the picked bytes, so no reader ran. */
    fun reportPdfUnreadable(name: String) {
        _state.value = _state.value.copy(
            error = Agent.pdfReason("pdf_unreadable"),
            errorCode = "pdf_unreadable",
            errorArg = name
        )
    }

    /**
     * Attaches a picked PDF through the injected reader. A refused file keeps a
     * code and the file name, so the screen can say which PDF and why.
     */
    fun attachPdf(name: String, bytes: ByteArray) {
        if (_state.value.settings.pdfs.size >= Agent.MAX_PDFS) {
            _state.value = _state.value.copy(error = Agent.pdfReason("pdf_limit"), errorCode = "pdf_limit")
            return
        }
        val reader = pdfRead
        if (reader == null) {
            _state.value = _state.value.copy(error = Agent.pdfReason("pdf_no_reader"), errorCode = "pdf_no_reader")
            return
        }
        viewModelScope.launch {
            val read = runCatching { reader(bytes) }.getOrElse { Agent.PdfRead("pdf_unreadable") }
            val code = if (read.ok) "" else read.code.ifBlank { "pdf_unreadable" }
            val attach = if (code.isEmpty()) Agent.attachPdf(name, read.pages) else Agent.PdfAttach(code)
            if (!attach.ok) {
                val failed = attach.code.ifBlank { code }
                _state.value = _state.value.copy(error = Agent.pdfReason(failed), errorCode = failed, errorArg = name)
                return@launch
            }
            val pdf = attach.attachment ?: return@launch
            updateSettings { settings -> settings.copy(pdfs = Agent.normalizePdfs(settings.pdfs + pdf)) }
            _state.value = _state.value.copy(
                notice = "Attached $name, ${pdf.pages} page${if (pdf.pages == 1) "" else "s"}.",
                noticeCode = "pdf_attached",
                noticeArg = name,
                noticeCount = pdf.pages,
                error = "",
                errorCode = ""
            )
        }
    }

    fun compactChat() {
        val current = _state.value
        val result = Agent.compact(current.messages, current.budget.limit)
        if (!result.ok) {
            _state.value = current.copy(error = result.reason)
            return
        }
        val session = Agent.Session(
            current.activeId,
            current.title.ifBlank { Agent.titleFromMessages(result.messages) },
            result.messages,
            current.settings.provider.model,
            updatedAt = System.currentTimeMillis()
        )
        viewModelScope.launch {
            if (session.id.isNotBlank()) store.saveSession(session)
            _state.value = _state.value.copy(
                messages = result.messages,
                title = session.title,
                notice = "Compacted ${result.removed} older messages locally; the newest ${result.kept} stay verbatim.",
                error = ""
            )
        }
    }

    fun rewindLast() {
        val current = _state.value
        val plan = Agent.branchPlan(current.messages, Agent.indexForTurn(current.messages, Agent.lastTurnNumber(current.messages)))
        if (!plan.ok) {
            _state.value = current.copy(error = Agent.branchReason(plan.reason))
            return
        }
        val session = Agent.Session(current.activeId, current.title, plan.messages, current.settings.provider.model, updatedAt = System.currentTimeMillis())
        viewModelScope.launch {
            if (session.id.isNotBlank()) store.saveSession(session)
            _state.value = _state.value.copy(messages = plan.messages, draft = plan.text, notice = "Rewound this conversation. That question is back in the box; the later turns were removed.", error = "")
        }
    }

    fun forkLast() {
        val current = _state.value
        val plan = Agent.forkPlan(current.messages, Agent.indexForTurn(current.messages, Agent.lastTurnNumber(current.messages)), current.title)
        if (!plan.ok) {
            _state.value = current.copy(error = Agent.branchReason(plan.reason))
            return
        }
        val session = Agent.Session(
            UUID.randomUUID().toString(),
            plan.title,
            plan.messages,
            current.settings.provider.model,
            updatedAt = System.currentTimeMillis()
        )
        viewModelScope.launch {
            store.saveSession(session)
            persistSelected(session.id)
            _state.value = _state.value.copy(activeId = session.id, title = session.title, messages = session.messages, proposals = emptyList(), notice = "Forked this conversation into \"${session.title}\". The original is unchanged.", error = "")
        }
    }

    fun previewTranscript() {
        val current = _state.value
        val text = Agent.exportMarkdown(
            Agent.Session(current.activeId, current.title.ifBlank { Agent.titleFromMessages(current.messages) }, current.messages, current.settings.provider.model),
            Instant.now()
        )
        _state.value = current.copy(exportText = text.ifEmpty { "There is nothing to export yet." })
    }

    private fun updateSettings(transform: (Agent.Settings) -> Agent.Settings) {
        val settings = transform(_state.value.settings)
        _state.value = _state.value.copy(settings = settings)
        viewModelScope.launch { store.saveSettings(settings) }
    }

    private fun persistSelected(id: String) {
        val settings = _state.value.settings.copy(selectedSessionId = id)
        _state.value = _state.value.copy(settings = settings)
        viewModelScope.launch { store.saveSettings(settings) }
    }

    private fun documents(): List<Agent.Document> =
        _state.value.questions.map { Agent.Document(notePathOf(it), questionDocument(it) + sourceNoteBlock(it)) } +
            _state.value.cards.map { Agent.Document("Cards/${it.title}.md", cardDocument(it)) }


}

/** The kept note path of a question, the same path a citation names. */
internal fun notePathOf(question: QuestionEntity): String =
    question.path.trim().ifEmpty { question.sourcePath.trim().ifEmpty { "Questions/${question.id}.md" } }

/** The stored body of an imported note, so retrieval can rank the note's own text. */
internal fun sourceNoteBlock(question: QuestionEntity): String =
    if (question.noteBody.isBlank()) "" else buildString {
        appendLine()
        appendLine("## Source Note")
        appendLine(question.noteBody.trim().take(Agent.MAX_NOTE_CHARS))
    }

internal fun questionDocument(question: QuestionEntity): String = buildString {
    appendLine("# ${question.id}")
    appendLine()
    appendLine("## Question")
    appendLine(question.stem)
    if (question.choices.isNotEmpty()) {
        appendLine()
        appendLine("## Answer Choices")
        question.choices.forEach { appendLine("- ${it.letter}. ${it.text}") }
    }
    appendLine()
    appendLine("## Answer")
    appendLine("**Correct Answer: ${question.answer}**")
    if (question.explanation.isNotBlank()) appendLine(question.explanation)
    if (question.notes.isNotBlank()) {
        appendLine()
        appendLine("## My Notes")
        appendLine(question.notes)
    }
    appendLine()
    appendLine("## Tracking")
    appendLine("Course: ${question.course}; skill: ${question.skill}; difficulty: ${question.difficulty}")
    appendLine("Result: ${question.result}; attempts: ${question.attempts}; correct: ${question.correctCount}; streak: ${question.streak}")
}

internal fun cardDocument(card: Flashcards.Card): String = buildString {
    appendLine("# ${card.title}")
    appendLine()
    appendLine("## Front")
    appendLine(card.front)
    appendLine()
    appendLine("## Back")
    appendLine(card.back)
    if (card.notes.isNotBlank()) {
        appendLine()
        appendLine("## Notes")
        appendLine(card.notes)
    }
    appendLine()
    appendLine("## Tracking")
    appendLine("Deck: ${card.deck}; course: ${card.course}; attempts: ${card.attempts}; correct: ${card.correctCount}")
}
