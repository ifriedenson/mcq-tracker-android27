package com.mcq_tracker

import androidx.lifecycle.SavedStateHandle
import com.mcq_tracker.data.StudyWorkspaceDao
import com.mcq_tracker.data.StudyWorkspaceEntity
import com.mcq_tracker.data.StudyWorkspaceStore
import com.mcq_tracker.domain.Cornell
import com.mcq_tracker.domain.StudyWorkspace
import com.mcq_tracker.ui.StudyTab
import com.mcq_tracker.ui.StudyViewModel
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
class StudyDraftPersistenceTest {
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
    fun activeTabAndHalfWrittenAnswerSurviveRotation() = runTest(dispatcher) {
        val store = StudyWorkspaceStore(FakeStudyWorkspaceDao())
        val handle = SavedStateHandle()
        val first = StudyViewModel(store, handle)
        first.selectTab(StudyTab.ANNOTATIONS)
        first.setDraft("annotations.answer", "The membrane is selectively permeable because")
        advanceUntilIdle()

        val rotated = StudyViewModel(store, handle)
        advanceUntilIdle()

        assertEquals(StudyTab.ANNOTATIONS, rotated.state.value.tab)
        assertEquals(
            "The membrane is selectively permeable because",
            rotated.state.value.drafts["annotations.answer"]
        )
    }

    @Test
    fun anOldOrdinalTabRestoresToTheSameSection() = runTest(dispatcher) {
        val store = StudyWorkspaceStore(FakeStudyWorkspaceDao())
        val handle = SavedStateHandle(mapOf<String, Any?>("study.tab" to 6))
        val viewModel = StudyViewModel(store, handle)
        advanceUntilIdle()
        assertEquals(StudyTab.DEEP_NOTES, viewModel.state.value.tab)
    }

    @Test
    fun activeTabAndDraftSurviveProcessDeath() = runTest(dispatcher) {
        val store = StudyWorkspaceStore(FakeStudyWorkspaceDao())
        val handle = SavedStateHandle()
        val first = StudyViewModel(store, handle)
        first.selectTab(StudyTab.FLOW)
        first.setDraft("flow.quote", "ATP synthase lets protons flow back across the membrane")
        first.setDraft("flow.filter", "inbox")
        advanceUntilIdle()

        val restoredHandle = SavedStateHandle(
            handle.keys().associateWith { key -> handle.get<Any?>(key) }
        )
        val restored = StudyViewModel(store, restoredHandle)
        advanceUntilIdle()

        assertEquals(StudyTab.FLOW, restored.state.value.tab)
        assertEquals(
            "ATP synthase lets protons flow back across the membrane",
            restored.state.value.drafts["flow.quote"]
        )
        assertEquals("inbox", restored.state.value.drafts["flow.filter"])
    }

    @Test
    fun addingAnExcerptPersistsItAndClearsItsDraft() = runTest(dispatcher) {
        val store = StudyWorkspaceStore(FakeStudyWorkspaceDao())
        val viewModel = StudyViewModel(store, SavedStateHandle())
        advanceUntilIdle()
        viewModel.setDraft("flow.quote", "Protons move down their gradient.")
        viewModel.setDraft("flow.understanding", "That movement does work.")

        viewModel.addFlow("Biology/Cells.md", "Protons move down their gradient.", "That movement does work.", "")
        advanceUntilIdle()

        assertEquals(1, viewModel.state.value.workspace.flow.size)
        assertFalse(viewModel.state.value.drafts.containsKey("flow.quote"))
        assertFalse(viewModel.state.value.drafts.containsKey("flow.understanding"))
        assertTrue(store.load().flow.single().quote == "Protons move down their gradient.")
    }

    @Test
    fun gradesLecturesTimeBlocksAndRepeatsRoundTripThroughTheWorkspaceCodec() = runTest(dispatcher) {
        val store = StudyWorkspaceStore(FakeStudyWorkspaceDao())
        val grade = StudyWorkspace.createGrade("Biology", "Midterm", "88", "2", "2026-12-01", 1000L)!!
        val lecture = StudyWorkspace.createLecture("Biology", "2026-12-05", "Cells", "ATP, membranes", 2000L)!!
        val block = StudyWorkspace.createTimeBlock(
            "Deep work", "2026-12-06", "09:00", "10:30", "study", "Biology", "Read chapter 4", 3000L
        )!!
        val task = StudyWorkspace.createTask(
            "Review", "Biology", "2026-12-07", "exam", "18:00", "weekly", 4000L
        )!!
        store.save(
            StudyWorkspace.State(
                grades = listOf(grade),
                lectures = listOf(lecture),
                blocks = listOf(block),
                tasks = listOf(task)
            )
        )

        val loaded = store.load()
        assertEquals(listOf(grade), loaded.grades)
        assertEquals(listOf(lecture), loaded.lectures)
        assertEquals(listOf("ATP", "membranes"), loaded.lectures.single().topicList)
        assertEquals(listOf(block), loaded.blocks)
        assertEquals("18:00", loaded.tasks.single().time)
        assertEquals("weekly", loaded.tasks.single().repeat)
    }

    @Test
    fun goalsAndCornellNotesRoundTripThroughTheWorkspaceCodec() = runTest(dispatcher) {
        val store = StudyWorkspaceStore(FakeStudyWorkspaceDao())
        val goal = StudyWorkspace.createStudyGoal("Finish unit 3", "Biology", "120", "2026-12-20", 1000L)!!
        val note = StudyWorkspace.CornellNote(
            id = "cornell-1",
            title = "Cellular respiration",
            course = "Biology",
            source = Cornell.buildNote("Cellular respiration", "Biology", "2026-12-06"),
            createdAt = 2000L
        )
        store.save(StudyWorkspace.State(goals = listOf(goal), cornellNotes = listOf(note)))

        val loaded = store.load()
        assertEquals(listOf(goal), loaded.goals)
        assertEquals(note.id, loaded.cornellNotes.single().id)
        assertEquals(note.source, loaded.cornellNotes.single().source)
    }

    @Test
    fun flowAndAnnotationsRoundTripThroughTheWorkspaceCodec() = runTest(dispatcher) {
        val store = StudyWorkspaceStore(FakeStudyWorkspaceDao())
        val excerpt = StudyWorkspace.createFlow("Readings/biology.pdf", "Protons flow.", "It stores energy.", "Q :: A", 1000L)!!
        val annotation = StudyWorkspace.createAnnotation("Biology/Cells.md", "Cells are small.", "Why?", "Surface area.", 2000L)!!
        store.save(StudyWorkspace.State(flow = listOf(excerpt), annotations = listOf(annotation)))

        val loaded = store.load()
        assertEquals(listOf(excerpt), loaded.flow)
        assertEquals(listOf(annotation), loaded.annotations)
    }
}

private class FakeStudyWorkspaceDao : StudyWorkspaceDao {
    private val row = MutableStateFlow<StudyWorkspaceEntity?>(null)

    override fun observe(): Flow<StudyWorkspaceEntity?> = row

    override suspend fun load(): StudyWorkspaceEntity? = row.value

    override suspend fun save(row: StudyWorkspaceEntity) {
        this.row.value = row
    }
}
