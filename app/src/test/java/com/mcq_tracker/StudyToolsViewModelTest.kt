package com.mcq_tracker

import com.mcq_tracker.data.StudyWorkspaceDao
import com.mcq_tracker.data.StudyWorkspaceEntity
import com.mcq_tracker.data.StudyWorkspaceStore
import com.mcq_tracker.ui.StudyToolsViewModel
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
class StudyToolsViewModelTest {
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
    fun `adding a goal saves it and progress can finish and reopen it`() = runTest(dispatcher) {
        val store = StudyWorkspaceStore(ToolsFakeDao())
        val vm = StudyToolsViewModel(store)
        advanceUntilIdle()

        assertTrue(vm.addGoal("Finish unit 3", "Biology", "60", "2026-12-20"))
        advanceUntilIdle()
        val goal = vm.state.value.workspace.goals.single()
        assertEquals("Goal added.", vm.state.value.message)

        vm.addGoalProgress(goal.id, 15)
        advanceUntilIdle()
        assertEquals(15, vm.state.value.workspace.goals.single().minutes)

        vm.setGoalDone(goal.id, true)
        advanceUntilIdle()
        assertTrue(vm.state.value.workspace.goals.single().done)

        vm.setGoalDone(goal.id, false)
        advanceUntilIdle()
        val reopened = vm.state.value.workspace.goals.single()
        assertFalse(reopened.done)
        assertEquals(59, reopened.minutes)
    }

    @Test
    fun `bulk lectures keep the parsed rows and issues`() = runTest(dispatcher) {
        val vm = StudyToolsViewModel(StudyWorkspaceStore(ToolsFakeDao()))
        advanceUntilIdle()

        vm.addBulkLectures(
            "Biology | 2026-12-05 | Cellular respiration | glycolysis\n" +
                "broken line"
        )
        advanceUntilIdle()

        assertEquals(1, vm.state.value.workspace.lectures.size)
        assertEquals("Added 1 lecture.", vm.state.value.message)
        assertEquals(listOf("Line 2: use Course | YYYY-MM-DD | Lecture title."), vm.state.value.issues)
    }

    @Test
    fun `creating a Cornell note stores local Markdown and requires a title`() = runTest(dispatcher) {
        val vm = StudyToolsViewModel(StudyWorkspaceStore(ToolsFakeDao()))
        advanceUntilIdle()

        assertFalse(vm.createCornellNote("   ", "Biology"))
        assertEquals("Add a title first.", vm.state.value.message)

        assertTrue(vm.createCornellNote("Cellular respiration", "Biology"))
        advanceUntilIdle()
        val note = vm.state.value.workspace.cornellNotes.single()
        assertEquals("Cellular respiration", note.title)
        assertTrue(note.source.startsWith("---\ncornell: true"))
        assertTrue(note.source.contains("```cornell-note"))
    }
}

private class ToolsFakeDao : StudyWorkspaceDao {
    private val row = MutableStateFlow<StudyWorkspaceEntity?>(null)

    override fun observe(): Flow<StudyWorkspaceEntity?> = row

    override suspend fun load(): StudyWorkspaceEntity? = row.value

    override suspend fun save(row: StudyWorkspaceEntity) {
        this.row.value = row
    }
}
