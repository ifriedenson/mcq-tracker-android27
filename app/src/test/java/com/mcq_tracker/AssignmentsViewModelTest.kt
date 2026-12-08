package com.mcq_tracker

import com.mcq_tracker.data.AssignmentDao
import com.mcq_tracker.data.AssignmentEntity
import com.mcq_tracker.data.AssignmentSettingsEntity
import com.mcq_tracker.data.AssignmentsStore
import com.mcq_tracker.domain.Assignments
import com.mcq_tracker.ui.AssignmentFilter
import com.mcq_tracker.ui.AssignmentsViewModel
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
class AssignmentsViewModelTest {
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
    fun `create edit mark done and delete an assignment`() = runTest(dispatcher) {
        val store = AssignmentsStore(FakeAssignmentDao())
        val vm = AssignmentsViewModel(store)
        advanceUntilIdle()

        vm.startNew("BIOL 201")
        vm.save("Problem set", "BIOL 201", "homework", "2026-12-10", "todo", "100", "88", "1", "45")
        advanceUntilIdle()

        var assignment = vm.state.value.assignments.single()
        assertEquals("Problem set", assignment.title)
        assertEquals(88.0, assignment.percent!!, 0.001)
        assertEquals("BIOL 201", assignment.course)
        assertEquals("Assignment added.", vm.state.value.message)

        vm.edit(assignment.id)
        vm.save("Problem set revised", "BIOL 201", "test", "2026-12-11", "graded", "100", "92", "2", "60")
        advanceUntilIdle()
        assignment = vm.state.value.assignments.single()
        assertEquals("Problem set revised", assignment.title)
        assertEquals("test", assignment.type)
        assertEquals(92.0, assignment.percent!!, 0.001)

        vm.selectFilter(AssignmentFilter.GRADED)
        assertEquals(1, vm.state.value.visibleTasks.size)

        vm.markSubmitted(assignment.id)
        advanceUntilIdle()
        assertEquals("submitted", vm.state.value.assignments.single().status)

        vm.delete(assignment.id)
        advanceUntilIdle()
        assertTrue(vm.state.value.assignments.isEmpty())
        assertEquals("Assignment deleted.", vm.state.value.message)
    }

    @Test
    fun `missing title and course keep the plugin messages`() = runTest(dispatcher) {
        val vm = AssignmentsViewModel(AssignmentsStore(FakeAssignmentDao()))
        advanceUntilIdle()

        vm.startNew("Biology")
        vm.save("", "Biology", "homework", "", "todo", "", "", "1", "")
        advanceUntilIdle()
        assertEquals("Give the assignment a title.", vm.state.value.message)

        vm.save("Essay", "", "homework", "", "todo", "", "", "1", "")
        advanceUntilIdle()
        assertEquals("Add a course so the grade can be calculated.", vm.state.value.message)
    }

    @Test
    fun `settings persist category weights and course overrides`() = runTest(dispatcher) {
        val store = AssignmentsStore(FakeAssignmentDao())
        val vm = AssignmentsViewModel(store)
        advanceUntilIdle()
        val changed = vm.state.value.settings.copy(
            targetGrade = 95.0,
            categories = vm.state.value.settings.categories.map {
                if (it.id == "homework") it.copy(weight = 40.0) else it
            },
            courses = listOf(Assignments.CourseConfig("BIOL 201", credits = 4.0, target = 96.0))
        )

        vm.saveSettings(changed)
        advanceUntilIdle()

        val loaded = vm.state.value.settings
        assertEquals(95.0, loaded.targetGrade, 0.001)
        assertEquals(40.0, loaded.categories.first { it.id == "homework" }.weight, 0.001)
        assertEquals(4.0, loaded.courses.single().credits, 0.001)
        assertEquals(96.0, loaded.courses.single().target!!, 0.001)
        assertFalse(vm.state.value.loading)
    }
}

private class FakeAssignmentDao : AssignmentDao {
    private val assignments = MutableStateFlow<List<AssignmentEntity>>(emptyList())
    private val settings = MutableStateFlow<AssignmentSettingsEntity?>(null)

    override fun observeAll(): Flow<List<AssignmentEntity>> = assignments

    override fun observeSettings(): Flow<AssignmentSettingsEntity?> = settings

    override suspend fun upsert(assignment: AssignmentEntity) {
        assignments.value = assignments.value.filterNot { it.id == assignment.id } + assignment
    }

    override suspend fun delete(id: String) {
        assignments.value = assignments.value.filterNot { it.id == id }
    }

    override suspend fun saveSettings(row: AssignmentSettingsEntity) {
        settings.value = row
    }
}
