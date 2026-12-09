package com.mcq_tracker

import com.mcq_tracker.data.*
import com.mcq_tracker.domain.Agent
import com.mcq_tracker.domain.AgentProvider
import com.mcq_tracker.domain.AgentProviders
import com.mcq_tracker.domain.AgentRequest
import com.mcq_tracker.domain.Flashcards
import com.mcq_tracker.ui.AgentViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AgentViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `without a provider the app refuses instead of inventing an answer`() = runTest(dispatcher) {
        val vm = AgentViewModel(AgentStore(FakeAgentDao()), McqRepository(FakeQuestionDao()), FlashcardsStore(AgentFakeFlashcardDao()))
        advanceUntilIdle()
        vm.setDraft("Explain osmosis")
        vm.send()
        advanceUntilIdle()

        assertEquals(AgentProviders.MISSING_PROVIDER, vm.state.value.error)
        assertEquals("Explain osmosis", vm.state.value.draft)
        assertTrue(vm.state.value.messages.isEmpty())
        assertFalse(vm.state.value.busy)
    }

    @Test
    fun `agent send parses proposals and approved creates are journalled and undoable`() = runTest(dispatcher) {
        val questions = FakeQuestionDao().apply {
            questions.value = listOf(
                QuestionEntity(
                    id = "Q1",
                    course = "Biology",
                    skill = "Cells",
                    stem = "The mitochondrion makes ATP through respiration.",
                    answer = "B",
                    choicesJson = com.mcq_tracker.domain.Codec.pack(listOf(listOf("A", "Nucleus"), listOf("B", "Mitochondrion"))),
                    explanation = "Respiration happens in the mitochondrion.",
                    attempts = 3,
                    correctCount = 2,
                    result = "correct"
                )
            )
        }
        val cards = AgentFakeFlashcardDao()
        val provider = FakeProvider(
            """
            I can add both.
            ```mcqtool
            {"tool":"create_question","question":"What organelle makes ATP?","choices":["Nucleus","Mitochondrion"],"answer":"B","explanation":"Respiration.","course":"Biology","skill":"Cells","difficulty":"easy"}
            ```
            ```mcqtool
            {"tool":"create_card","front":"Mitochondrion","back":"Makes ATP","deck":"Cells","course":"Biology"}
            ```
            """.trimIndent()
        )
        val vm = AgentViewModel(AgentStore(FakeAgentDao()), McqRepository(questions), FlashcardsStore(cards), provider)
        advanceUntilIdle()
        vm.setMode("agent")
        vm.setRole("socratic")
        vm.setDraft("Make practice material")
        vm.send()
        advanceUntilIdle()

        assertEquals(2, vm.state.value.proposals.size)
        assertTrue(provider.last!!.system.contains("allow-listed tool protocol"))
        assertTrue(provider.last!!.system.contains("Socratic tutor"))
        assertEquals("user", vm.state.value.messages.first().role)
        assertEquals("assistant", vm.state.value.messages.last().role)

        vm.applyProposal(0)
        advanceUntilIdle()
        assertEquals(2, questions.questions.value.size)
        assertTrue(questions.questions.value.any { it.stem == "What organelle makes ATP?" })
        assertEquals(1, vm.state.value.proposals.size)
        assertEquals("partial", vm.state.value.proposalStatus)
        assertEquals(1, vm.state.value.settings.journal.size)

        vm.applyProposal(0)
        advanceUntilIdle()
        assertEquals(1, cards.cards.value.size)
        assertEquals("applied", vm.state.value.proposalStatus)
        assertEquals(2, vm.state.value.settings.journal.size)

        val record = vm.state.value.settings.journal.first()
        vm.undoEdit(record.id)
        advanceUntilIdle()
        assertTrue(cards.cards.value.isEmpty())
        assertTrue(vm.state.value.settings.journal.first().undone)
    }

    @Test
    fun `context switches include the selected local note and memory only when on`() = runTest(dispatcher) {
        val question = QuestionEntity(id = "Q9", stem = "A cell membrane is selectively permeable.", notes = "Remember diffusion.", result = "incorrect", attempts = 4)
        val questions = FakeQuestionDao().apply { questions.value = listOf(question) }
        val provider = FakeProvider("Tutor answer")
        val vm = AgentViewModel(AgentStore(FakeAgentDao()), McqRepository(questions), FlashcardsStore(AgentFakeFlashcardDao()), provider)
        advanceUntilIdle()
        vm.selectQuestion("Q9")
        vm.setSelection("permeable means some things pass")
        vm.addMemory("I sit the SAT in May")
        advanceUntilIdle()
        vm.toggleContext("note")
        vm.toggleContext("selection")
        vm.toggleContext("memory")
        advanceUntilIdle()
        vm.setDraft("What should I review?")
        vm.send()
        advanceUntilIdle()

        val system = provider.last!!.system
        assertTrue(system.contains("CURRENT NOTE CONTEXT"))
        assertTrue(system.contains("A cell membrane is selectively permeable."))
        assertTrue(system.contains("Remember diffusion."))
        assertTrue(system.contains("permeable means some things pass"))
        assertTrue(system.contains("I sit the SAT in May"))
        assertTrue(system.contains("Result: incorrect; attempts: 4"))

        vm.toggleContext("note")
        vm.toggleContext("memory")
        advanceUntilIdle()
        vm.setDraft("Second")
        vm.send()
        advanceUntilIdle()
        assertFalse(provider.last!!.system.contains("A cell membrane is selectively permeable."))
        assertFalse(provider.last!!.system.contains("I sit the SAT in May"))
    }

    @Test
    fun `an explicit mention loads the local note even without search terms`() = runTest(dispatcher) {
        val questions = FakeQuestionDao().apply {
            questions.value = listOf(QuestionEntity(id = "Q4", stem = "Osmosis moves water across a membrane.", notes = "Check the direction."))
        }
        val provider = FakeProvider("Use the mentioned note")
        val vm = AgentViewModel(AgentStore(FakeAgentDao()), McqRepository(questions), FlashcardsStore(AgentFakeFlashcardDao()), provider)
        advanceUntilIdle()
        vm.toggleContext("mentions")
        advanceUntilIdle()
        vm.setDraft("Please use @[[Questions/Q4.md]]")
        vm.send()
        advanceUntilIdle()
        assertTrue(provider.last!!.system.contains("Osmosis moves water across a membrane."))
        assertTrue(provider.last!!.system.contains("[[Questions/Q4.md#L"))
    }

    @Test
    fun `local search cites questions and cards and includes their stats`() = runTest(dispatcher) {
        val questions = FakeQuestionDao().apply {
            questions.value = listOf(
                QuestionEntity(
                    id = "Q1",
                    stem = "The mitochondrion makes ATP through respiration.",
                    answer = "B",
                    explanation = "ATP is made in the mitochondrion.",
                    notes = "Respiration review.",
                    attempts = 3,
                    correctCount = 2,
                    result = "correct"
                )
            )
        }
        val cards = AgentFakeFlashcardDao().apply {
            cards.value = listOf(FlashcardEntity("card-1", "Osmosis", "Cells", "Biology", "card", "basic", "Water moves", "Across a membrane"))
        }
        val vm = AgentViewModel(AgentStore(FakeAgentDao()), McqRepository(questions), FlashcardsStore(cards))
        advanceUntilIdle()
        vm.setSearchQuery("mitochondrion ATP")
        vm.search()
        advanceUntilIdle()

        assertTrue(vm.state.value.passages.isNotEmpty())
        assertTrue(vm.state.value.passages.all { it.path.startsWith("Questions/") })
        assertTrue(vm.state.value.notice.contains("cited result"))
        vm.setSearchQuery("water membrane")
        vm.search()
        assertEquals("Cards/Osmosis.md", vm.state.value.passages.first().path)

        val provider = FakeProvider("Use the mitochondrion.")
        val prompting = AgentViewModel(AgentStore(FakeAgentDao()), McqRepository(questions), FlashcardsStore(cards), provider)
        advanceUntilIdle()
        prompting.setSearchQuery("mitochondrion")
        prompting.search()
        prompting.setDraft("Why is ATP important?")
        prompting.send()
        advanceUntilIdle()
        assertTrue(provider.last!!.system.contains("Local vault excerpts for the latest question:"))
        assertTrue(provider.last!!.system.contains("mitochondrion"))
    }

    @Test
    fun `an update section lands on a kept note and the journal puts the old text back`() = runTest(dispatcher) {
        val note = "# Photosynthesis\n\n## My Notes\nOld note\n"
        val writes = mutableListOf<String>()
        val dao = FakeQuestionDao().apply {
            questions.value = listOf(
                QuestionEntity(
                    id = "Q1",
                    course = "Biology",
                    skill = "Light reactions",
                    path = "Notes/Q1.md",
                    sourcePath = "Notes/Q1.md",
                    sourceUri = "content://docs/q1"
                )
            )
        }
        val provider = FakeProvider(
            """
            ```mcqtool
            {"tool":"update_section","path":"Notes/Q1.md","heading":"My Notes","content":"New note"}
            ```
            """.trimIndent()
        )
        val vm = AgentViewModel(
            AgentStore(FakeAgentDao()),
            McqRepository(dao),
            FlashcardsStore(AgentFakeFlashcardDao()),
            provider,
            noteRead = { note },
            noteWrite = { _, text -> writes += text; true }
        )
        advanceUntilIdle()
        vm.setMode("agent")
        vm.setDraft("Change my note")
        vm.send()
        advanceUntilIdle()
        assertEquals(1, vm.state.value.proposals.size)
        vm.applyProposal(0)
        advanceUntilIdle()
        assertEquals(1, writes.size)
        assertTrue(writes.first().contains("## My Notes\n\nNew note"))
        assertTrue(writes.first().contains("# Photosynthesis"))
        assertEquals(0, vm.state.value.proposals.size)
        val record = vm.state.value.settings.journal.first()
        assertEquals("note:Notes/Q1.md", record.changes.first().path)
        vm.undoEdit(record.id)
        advanceUntilIdle()
        assertEquals(2, writes.size)
        assertEquals(note, writes.last())
    }

    @Test
    fun `update section is reviewed but cannot write without a kept file`() = runTest(dispatcher) {
        val provider = FakeProvider(
            """
            ```mcqtool
            {"tool":"update_section","path":"Notes/Q1.md","heading":"My Notes","content":"New note"}
            ```
            """.trimIndent()
        )
        val vm = AgentViewModel(AgentStore(FakeAgentDao()), McqRepository(FakeQuestionDao()), FlashcardsStore(AgentFakeFlashcardDao()), provider)
        advanceUntilIdle()
        vm.setMode("agent")
        vm.setDraft("Change my note")
        vm.send()
        advanceUntilIdle()
        assertEquals(1, vm.state.value.proposals.size)
        vm.applyProposal(0)
        advanceUntilIdle()
        assertEquals(1, vm.state.value.proposals.size)
        // The row's blocker moved: the app now writes a section through a kept
        // document URI, so the refusal names the missing file, not a vault.
        assertEquals("note_not_kept", vm.state.value.errorCode)
        assertTrue(vm.state.value.error.contains("No kept file matches Notes/Q1.md"))
    }

    @Test
    fun `session send history rewind and role settings persist in the local store`() = runTest(dispatcher) {
        val dao = FakeAgentDao()
        val provider = FakeProvider("First answer")
        val vm = AgentViewModel(AgentStore(dao), McqRepository(FakeQuestionDao()), FlashcardsStore(AgentFakeFlashcardDao()), provider)
        advanceUntilIdle()
        vm.setRole("objective")
        vm.setDraft("First question")
        vm.send()
        advanceUntilIdle()

        assertEquals(1, dao.sessions.value.size)
        assertEquals("First question", vm.state.value.title)
        assertTrue(dao.state.value!!.stateJson.contains("\"role\":\"objective\""))
        assertEquals("First answer", vm.state.value.messages.last().content)

        provider.reply = "Second answer"
        vm.setDraft("Second question")
        vm.send()
        advanceUntilIdle()
        assertEquals(4, vm.state.value.messages.size)

        vm.rewindLast()
        advanceUntilIdle()
        assertEquals(2, vm.state.value.messages.size)
        assertEquals("Second question", vm.state.value.draft)

        vm.send()
        advanceUntilIdle()
        assertEquals(4, vm.state.value.messages.size)
        vm.forkLast()
        advanceUntilIdle()
        assertTrue(vm.state.value.title.endsWith("(fork)"))
        assertEquals(2, dao.sessions.value.size)
    }

    private class FakeProvider(var reply: String) : AgentProvider {
        var last: AgentRequest? = null

        override suspend fun complete(request: AgentRequest): String {
            last = request
            return reply
        }
    }
}

internal class FakeAgentDao : AgentDao {
    val sessions = MutableStateFlow<List<AgentSessionEntity>>(emptyList())
    val state = MutableStateFlow<AgentStateEntity?>(null)

    override fun observeSessions(): Flow<List<AgentSessionEntity>> = sessions
    override suspend fun upsertSession(session: AgentSessionEntity) {
        sessions.value = sessions.value.filterNot { it.id == session.id } + session
    }

    override suspend fun deleteSession(id: String) {
        sessions.value = sessions.value.filterNot { it.id == id }
    }

    override fun observeState(): Flow<AgentStateEntity?> = state
    override suspend fun saveState(state: AgentStateEntity) {
        this.state.value = state
    }
}

internal class AgentFakeFlashcardDao : FlashcardDao {
    val cards = MutableStateFlow<List<FlashcardEntity>>(emptyList())
    private val settings = MutableStateFlow<FlashcardSettingsEntity?>(null)

    override fun observeAll(): Flow<List<FlashcardEntity>> = cards
    override suspend fun all(): List<FlashcardEntity> = cards.value
    override fun observeSettings(): Flow<FlashcardSettingsEntity?> = settings
    override suspend fun upsert(card: FlashcardEntity) {
        cards.value = cards.value.filterNot { it.id == card.id } + card
    }

    override suspend fun delete(id: String) {
        cards.value = cards.value.filterNot { it.id == id }
    }

    override suspend fun saveSettings(row: FlashcardSettingsEntity) {
        settings.value = row
    }
}

internal class FakeQuestionDao : QuestionDao {
    val questions = MutableStateFlow<List<QuestionEntity>>(emptyList())
    private val attempts = MutableStateFlow<List<AttemptEntity>>(emptyList())

    override fun observeAll(): Flow<List<QuestionEntity>> = questions
    override suspend fun all(): List<QuestionEntity> = questions.value
    override suspend fun byId(id: String): QuestionEntity? = questions.value.firstOrNull { it.id == id }
    override suspend fun upsert(q: QuestionEntity) {
        questions.value = questions.value.filterNot { it.id == q.id } + q
    }

    override suspend fun deleteById(id: String) {
        questions.value = questions.value.filterNot { it.id == id }
    }

    override suspend fun upsertAll(qs: List<QuestionEntity>) {
        qs.forEach { upsert(it) }
    }

    override suspend fun setFlagged(id: String, flagged: Boolean, now: Long) {
        questions.value = questions.value.map { if (it.id == id) it.copy(flagged = flagged, updatedAt = now) else it }
    }

    override suspend fun insertAttempt(attempt: AttemptEntity) {
        attempts.value += attempt
    }

    override fun observeAttempts(): Flow<List<AttemptEntity>> = attempts
    override suspend fun attempts(): List<AttemptEntity> = attempts.value
    override suspend fun attemptsFor(qid: String, limit: Int): List<AttemptEntity> = attempts.value.filter { it.questionId == qid }.take(limit)
    override suspend fun attemptCount(qid: String, createdAt: Long): Int =
        attempts.value.count { it.questionId == qid && it.createdAt == createdAt }
    override suspend fun count(): Int = questions.value.size
    override fun observePresets(): Flow<List<FilterPresetEntity>> = MutableStateFlow(emptyList())
    override suspend fun presets(): List<FilterPresetEntity> = emptyList()
    override suspend fun upsertPreset(preset: FilterPresetEntity) = Unit
    override suspend fun deletePreset(id: String) = Unit
    override fun observeBlueprints(): Flow<List<TestBlueprintEntity>> = MutableStateFlow(emptyList())
    override suspend fun upsertBlueprint(blueprint: TestBlueprintEntity) = Unit
    override suspend fun trimBlueprints() = Unit
    override fun observeNoteReviews(): Flow<List<NoteReviewEntity>> = MutableStateFlow(emptyList())
    override suspend fun noteReviewByPath(path: String): NoteReviewEntity? = null
    override fun observeWelcomeState(): Flow<WelcomeStateEntity?> = MutableStateFlow(null)
    override suspend fun pomodoroState(): PomodoroStateEntity? = null
    override suspend fun upsertPomodoroState(state: PomodoroStateEntity) = Unit
    override suspend fun whatsNewState(): WhatsNewStateEntity? = null
    override suspend fun upsertWhatsNewState(state: WhatsNewStateEntity) = Unit
    override fun observeDailyQuizState(): Flow<DailyQuizStateEntity?> = MutableStateFlow(null)
    override suspend fun dailyQuizState(): DailyQuizStateEntity? = null
    override suspend fun upsertDailyQuizState(state: DailyQuizStateEntity) = Unit
    override fun observeStudySessions(): Flow<List<StudySessionEntity>> = MutableStateFlow(emptyList())
    override suspend fun upsertStudySession(session: StudySessionEntity) = Unit
    override suspend fun trimStudySessions() = Unit
    override fun observeFocusSession(): Flow<FocusSessionEntity?> = MutableStateFlow(null)
    override suspend fun focusSession(): FocusSessionEntity? = null
    override suspend fun upsertFocusSession(session: FocusSessionEntity) = Unit
    override suspend fun clearFocusSession() = Unit
    override suspend fun upsertWelcomeState(state: WelcomeStateEntity) = Unit
    override suspend fun upsertNoteReview(note: NoteReviewEntity) = Unit
    override suspend fun upsertNoteReviews(notes: List<NoteReviewEntity>) = Unit
}
