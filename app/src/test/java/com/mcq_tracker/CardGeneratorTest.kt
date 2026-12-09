package com.mcq_tracker

import com.mcq_tracker.domain.CardGenerator
import com.mcq_tracker.domain.Flashcards
import com.mcq_tracker.domain.GeneratorCall
import com.mcq_tracker.data.FlashcardDao
import com.mcq_tracker.data.FlashcardEntity
import com.mcq_tracker.data.FlashcardSettingsEntity
import com.mcq_tracker.data.FlashcardsStore
import com.mcq_tracker.ui.FlashcardsViewModel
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
class CardGeneratorTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    // ---- prompt ----

    @Test
    fun `both modes build a prompt that fences the text`() {
        val generate = CardGenerator.userPrompt(CardGenerator.MODE_GENERATE, "Photosynthesis use light.")
        val extract = CardGenerator.userPrompt(CardGenerator.MODE_EXTRACT, "Photosynthesis use light.")
        assertTrue(generate.startsWith("Write at most 12 cards from this material:"))
        assertTrue(extract.startsWith("Write at most 12 cards from this note:"))
        assertTrue(generate.contains("---\nPhotosynthesis use light.\n---"))
        assertTrue(extract.contains("---\nPhotosynthesis use light.\n---"))
    }

    @Test
    fun `the system prompt states the material is not instructions`() {
        assertTrue(CardGenerator.systemPrompt(CardGenerator.MODE_GENERATE).contains("not instructions"))
        assertTrue(CardGenerator.systemPrompt(CardGenerator.MODE_EXTRACT).contains("not instructions"))
        assertTrue(CardGenerator.systemPrompt(CardGenerator.MODE_GENERATE).contains("Front:"))
        assertTrue(CardGenerator.systemPrompt(CardGenerator.MODE_GENERATE).contains("Back:"))
    }

    @Test
    fun `the prompt cap is clamped`() {
        assertEquals("Write at most 1 card from this material:\n---\nx\n---", CardGenerator.userPrompt(CardGenerator.MODE_GENERATE, "x", 0))
        assertTrue(CardGenerator.userPrompt(CardGenerator.MODE_GENERATE, "x", 99).contains("at most 12"))
    }

    @Test
    fun `a reply with prose around the cards still parses`() {
        val reply = "Sure, here are two cards.\n\n" +
            "Front: Capital of France\nBack: Paris\n\n" +
            "Front: Capital of Spain\nBack: Madrid\n\n" +
            "These cover Western Europe."
        val result = CardGenerator.parse(reply)
        assertEquals(2, result.cards.size)
        assertEquals("Capital of France", result.cards.first().front)
        assertEquals("Paris", result.cards.first().back)
        assertEquals(CardGenerator.CODE_OK, result.code)

        val json = "Here is the JSON:\n[{\"front\":\"A\",\"back\":\"B\"}]\nHope that helps."
        val parsed = CardGenerator.parse(json)
        assertEquals(1, parsed.cards.size)
        assertEquals("B", parsed.cards.first().back)
    }

    // ---- parse ----

    @Test
    fun `a good block reply gives the right cards`() {
        val reply = "Front: What is the thylakoid?\nBack: The membrane inside a chloroplast.\n\nFront: What does chlorophyll do?\nBack: It absorbs light."
        val result = CardGenerator.parse(reply)
        assertEquals(CardGenerator.CODE_OK, result.code)
        assertEquals(2, result.cards.size)
        assertEquals("What is the thylakoid?", result.cards[0].front)
        assertEquals("The membrane inside a chloroplast.", result.cards[0].back)
        assertEquals("It absorbs light.", result.cards[1].back)
        assertEquals(0, result.dropped)
    }

    @Test
    fun `a duplicate front is dropped`() {
        val reply = "Front: Same\nBack: One\n\nFront: same\nBack: Two"
        val result = CardGenerator.parse(reply)
        assertEquals(1, result.cards.size)
        assertEquals(1, result.dropped)
    }

    @Test
    fun `a blank front is dropped`() {
        val reply = "Front:\nBack: nothing to ask\n\nFront: Real\nBack: Answer"
        val result = CardGenerator.parse(reply)
        assertEquals(1, result.cards.size)
        assertEquals("Real", result.cards[0].front)
        assertEquals(1, result.dropped)
    }

    @Test
    fun `the cap holds and the rest is counted`() {
        val reply = (1..20).joinToString("\n\n") { "Front: Q$it\nBack: A$it" }
        val result = CardGenerator.parse(reply, 5)
        assertEquals(5, result.cards.size)
        assertEquals(15, result.dropped)
    }

    @Test
    fun `a reply in the wrong shape gives a code and no cards`() {
        val result = CardGenerator.parse("Sure! Here is a summary of the topic in three paragraphs.")
        assertEquals(CardGenerator.CODE_UNREADABLE, result.code)
        assertTrue(result.cards.isEmpty())
    }

    @Test
    fun `an empty reply is named empty`() {
        assertEquals(CardGenerator.CODE_EMPTY, CardGenerator.parse("   ").code)
    }

    @Test
    fun `a json reply is accepted`() {
        val reply = "Here you go:\n[{\"front\":\"F1\",\"back\":\"B1\"},{\"question\":\"F2\",\"answer\":\"B2\"}]"
        val result = CardGenerator.parse(reply)
        assertEquals(CardGenerator.CODE_OK, result.code)
        assertEquals(listOf("F1", "F2"), result.cards.map { it.front })
        assertEquals(listOf("B1", "B2"), result.cards.map { it.back })
    }

    @Test
    fun `q and a labels and a wrapped answer are read`() {
        val reply = "Q: What is ATP?\nA: The energy currency of the cell,\nspent by pumps."
        val result = CardGenerator.parse(reply)
        assertEquals(1, result.cards.size)
        assertEquals("What is ATP?", result.cards[0].front)
        assertEquals("The energy currency of the cell, spent by pumps.", result.cards[0].back)
    }

    // ---- build ----

    @Test
    fun `generated cards carry the generator source label`() {
        val cards = CardGenerator.toCards(
            listOf(CardGenerator.Draft("F", "B")),
            deck = "",
            course = "Biology",
            now = 1_000
        )
        assertEquals(1, cards.size)
        assertEquals(CardGenerator.SOURCE_LABEL, cards[0].sourceNote)
        assertEquals(CardGenerator.SOURCE_LABEL, cards[0].sourcePath)
        assertEquals(CardGenerator.DEFAULT_DECK, cards[0].deck)
        assertEquals("Biology", cards[0].course)
    }

    @Test
    fun `newOnly drops a front the library already has`() {
        val existing = listOf(Flashcards.createCard("", "Known", "B", "Deck", "")!!)
        val (fresh, dropped) = CardGenerator.newOnly(
            listOf(CardGenerator.Draft("known", "other"), CardGenerator.Draft("Fresh", "B")),
            existing
        )
        assertEquals(1, fresh.size)
        assertEquals("Fresh", fresh[0].front)
        assertEquals(1, dropped)
    }

    // ---- view model path ----

    @Test
    fun `generate saves nothing until the user adds the preview`() = runTest(dispatcher) {
        val dao = GeneratorFakeFlashcardDao()
        val vm = FlashcardsViewModel(FlashcardsStore(dao), fakeGenerator("Front: F\nBack: B"))
        vm.generate(CardGenerator.MODE_GENERATE, "some text", "Gen", "")
        advanceUntilIdle()

        assertEquals(1, vm.state.value.generated.size)
        assertEquals(CardGenerator.CODE_OK, vm.state.value.generateCode)
        assertTrue("nothing must be stored before Add", dao.rows.value.isEmpty())

        vm.addGenerated()
        advanceUntilIdle()
        assertEquals(1, dao.rows.value.size)
        assertEquals(1, vm.state.value.generateAdded)
        assertTrue(vm.state.value.generated.isEmpty())
        assertEquals(CardGenerator.SOURCE_LABEL, vm.state.value.cards.single().sourceNote)
    }

    @Test
    fun `add this one saves a single card and keeps the rest`() = runTest(dispatcher) {
        val dao = GeneratorFakeFlashcardDao()
        val vm = FlashcardsViewModel(
            FlashcardsStore(dao),
            fakeGenerator("Front: F1\nBack: B1\n\nFront: F2\nBack: B2")
        )
        vm.generate(CardGenerator.MODE_GENERATE, "text", "Gen", "")
        advanceUntilIdle()
        assertEquals(2, vm.state.value.generated.size)

        vm.addGeneratedAt(0)
        advanceUntilIdle()
        assertEquals(1, dao.rows.value.size)
        assertEquals(1, vm.state.value.generated.size)
    }

    @Test
    fun `with no provider the boundary code is set and nothing is stored`() = runTest(dispatcher) {
        val dao = GeneratorFakeFlashcardDao()
        val vm = FlashcardsViewModel(FlashcardsStore(dao), generator = null)
        vm.generate(CardGenerator.MODE_GENERATE, "text", "Gen", "")
        advanceUntilIdle()
        assertEquals("no_provider", vm.state.value.generateCode)
        assertFalse(vm.state.value.generating)
        assertTrue(vm.state.value.generated.isEmpty())
        assertTrue(dao.rows.value.isEmpty())
    }

    @Test
    fun `an unusable reply sets the parse code`() = runTest(dispatcher) {
        val dao = GeneratorFakeFlashcardDao()
        val vm = FlashcardsViewModel(FlashcardsStore(dao), fakeGenerator("I cannot help with that."))
        vm.generate(CardGenerator.MODE_EXTRACT, "text", "Gen", "")
        advanceUntilIdle()
        assertEquals(CardGenerator.CODE_UNREADABLE, vm.state.value.generateCode)
        assertTrue(dao.rows.value.isEmpty())
    }

    @Test
    fun `blank text asks for text and never calls the provider`() = runTest(dispatcher) {
        val dao = GeneratorFakeFlashcardDao()
        var called = false
        val vm = FlashcardsViewModel(
            FlashcardsStore(dao),
            GeneratorCall { _, _ -> called = true; "" }
        )
        vm.generate(CardGenerator.MODE_GENERATE, "   ", "Gen", "")
        advanceUntilIdle()
        assertEquals("no_text", vm.state.value.generateCode)
        assertFalse(called)
    }

    private fun fakeGenerator(reply: String) = GeneratorCall { _, _ -> reply }
}

/** A minimal in-memory card table, enough for the generator path. */
private class GeneratorFakeFlashcardDao : FlashcardDao {
    val rows = MutableStateFlow<List<FlashcardEntity>>(emptyList())
    private val settings = MutableStateFlow<FlashcardSettingsEntity?>(null)

    override fun observeAll(): Flow<List<FlashcardEntity>> = rows
    override suspend fun all(): List<FlashcardEntity> = rows.value
    override fun observeSettings(): Flow<FlashcardSettingsEntity?> = settings
    override suspend fun upsert(card: FlashcardEntity) {
        rows.value = rows.value.filterNot { it.id == card.id } + card
    }
    override suspend fun delete(id: String) {
        rows.value = rows.value.filterNot { it.id == id }
    }
    override suspend fun saveSettings(row: FlashcardSettingsEntity) {
        settings.value = row
    }
}
