package com.mcq_tracker

import com.mcq_tracker.data.FlashcardDao
import com.mcq_tracker.data.FlashcardEntity
import com.mcq_tracker.data.FlashcardSettingsEntity
import com.mcq_tracker.data.FlashcardsStore
import com.mcq_tracker.domain.Flashcards
import com.mcq_tracker.ui.CardDraft
import com.mcq_tracker.ui.FlashcardsMode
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FlashcardsViewModelTest {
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
    fun `create a card review it and reach the summary`() = runTest(dispatcher) {
        val vm = FlashcardsViewModel(FlashcardsStore(FakeFlashcardDao()))
        advanceUntilIdle()

        vm.startNew()
        vm.updateDraft(
            CardDraft(
                front = "Capital of France",
                back = "Paris",
                deck = "General",
                course = "French",
                cardType = "basic"
            )
        )
        vm.saveDraft()
        advanceUntilIdle()

        val card = vm.state.value.cards.single()
        assertEquals("Capital of France", card.front)
        assertEquals("General", card.deck)
        assertEquals("Card created.", vm.state.value.message)

        vm.startReview(order = "all")
        advanceUntilIdle()
        assertEquals(FlashcardsMode.REVIEW, vm.state.value.mode)
        assertEquals(card.id, vm.state.value.currentId)
        vm.showAnswer()
        vm.rate("good")
        advanceUntilIdle()

        val reviewed = vm.state.value.cards.single()
        assertEquals(1, reviewed.attempts)
        assertEquals(1, reviewed.correctCount)
        assertEquals(1, reviewed.streak)
        assertTrue(reviewed.nextReview.isNotEmpty())
        assertEquals(FlashcardsMode.SUMMARY, vm.state.value.mode)
        assertEquals(1, vm.state.value.session.reviewed)
        assertEquals(1, vm.state.value.session.good)
    }

    @Test
    fun `typed check and mother cram use the local rules`() = runTest(dispatcher) {
        val dao = FakeFlashcardDao()
        val store = FlashcardsStore(dao)
        val card = Flashcards.createCard("", "Capital", "Paris", "General", "", cardType = "basic")!!
        store.saveCard(card)
        val vm = FlashcardsViewModel(store)
        advanceUntilIdle()

        vm.startReview(order = "all")
        vm.checkTyped("Paris")
        advanceUntilIdle()
        assertEquals("correct", vm.state.value.verdict!!.verdict)
        assertEquals("Paris", vm.state.value.typedAnswer)

        vm.backToBrowse()
        vm.startReview("all", mother = true)
        vm.showAnswer()
        vm.rateMother(true)
        advanceUntilIdle()
        assertEquals(FlashcardsMode.SUMMARY, vm.state.value.mode)
        assertEquals(1, vm.state.value.session.correct)
        assertEquals(0, vm.state.value.cards.single().attempts)
    }

    @Test
    fun `settings and edited card fields persist through the store`() = runTest(dispatcher) {
        val store = FlashcardsStore(FakeFlashcardDao())
        val vm = FlashcardsViewModel(store)
        advanceUntilIdle()
        val changed = vm.state.value.settings.copy(
            defaultDeck = "Biology",
            reviewLimit = 55,
            answerMode = "type",
            sameDayReviews = true,
            decks = listOf(Flashcards.Deck("Biology", course = "BIOL 201", scheduler = "sm2"))
        )
        vm.saveSettings(changed)
        advanceUntilIdle()
        assertEquals("Biology", vm.state.value.settings.defaultDeck)
        assertEquals(55, vm.state.value.settings.reviewLimit)
        assertEquals("type", vm.state.value.settings.answerMode)
        assertEquals("BIOL 201", vm.state.value.settings.decks.single().course)

        val card = Flashcards.createCard("", "Cell", "Unit of life", "Biology", "BIOL 201")!!
        store.saveCard(card)
        advanceUntilIdle()
        val loaded = vm.state.value.cards.single()
        assertEquals("Unit of life", loaded.back)
        assertNotNull(loaded.createdAt)
        vm.edit(loaded)
        val draft = vm.state.value.draft!!
        vm.updateDraft(draft.copy(title = "Cell theory", front = "Cell is", back = "The unit of life"))
        vm.saveDraft()
        advanceUntilIdle()
        assertEquals("Cell theory", vm.state.value.cards.single().title)
        assertEquals("The unit of life", vm.state.value.cards.single().back)
    }

    @Test
    fun `image occlusion fields survive the store`() = runTest(dispatcher) {
        val store = FlashcardsStore(FakeFlashcardDao())
        val card = Flashcards.createCard(
            "", "Cell diagram", "Mitochondria", "Biology", "BIOL 201",
            cardType = "image-occlusion", image = "diagrams/cell.png", maskLabel = "Powerhouse"
        )!!
        store.saveCard(card)
        val vm = FlashcardsViewModel(store)
        advanceUntilIdle()
        val loaded = vm.state.value.cards.single()
        assertEquals("diagrams/cell.png", loaded.image)
        assertEquals("Powerhouse", loaded.maskLabel)
        assertEquals("image-occlusion", loaded.cardType)
    }

    @Test
    fun `exclude removes a card from the review queue`() = runTest(dispatcher) {
        val store = FlashcardsStore(FakeFlashcardDao())
        val card = Flashcards.createCard("", "A", "B", "Deck", "")!!
        store.saveCard(card)
        val vm = FlashcardsViewModel(store)
        advanceUntilIdle()
        vm.startReview(order = "all")
        vm.setStatus(card.id, "excluded")
        advanceUntilIdle()
        assertEquals("excluded", vm.state.value.cards.single().studyStatus)
        assertTrue(vm.state.value.queue.isEmpty())
        assertEquals(FlashcardsMode.BROWSE, vm.state.value.mode)
    }
}

private class FakeFlashcardDao : FlashcardDao {
    private val cards = MutableStateFlow<List<FlashcardEntity>>(emptyList())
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
