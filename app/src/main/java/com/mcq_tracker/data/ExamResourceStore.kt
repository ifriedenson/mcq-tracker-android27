package com.mcq_tracker.data

import android.content.Context
import com.mcq_tracker.domain.TodayDashboard
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The resources the user attached to a dated exam, the local half of
 * `ap-resources.js`. Preferences only: one encoded string, so there is no
 * schema change, and the official AP link is never replaced by this.
 */
class ExamResourceStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("mcq-exam-resources", Context.MODE_PRIVATE)
    private val state = MutableStateFlow(read())
    val resources: StateFlow<Map<String, List<TodayDashboard.ExamResource>>> = state.asStateFlow()

    fun attach(course: String, examDay: String, resource: TodayDashboard.ExamResource) {
        save(TodayDashboard.ExamResources.add(state.value, course, examDay, resource))
    }

    fun remove(course: String, examDay: String, url: String) {
        save(TodayDashboard.ExamResources.remove(state.value, course, examDay, url))
    }

    private fun save(next: Map<String, List<TodayDashboard.ExamResource>>) {
        prefs.edit().putString(KEY, TodayDashboard.ExamResources.encode(next)).apply()
        state.value = next
    }

    private fun read(): Map<String, List<TodayDashboard.ExamResource>> =
        TodayDashboard.ExamResources.decode(prefs.getString(KEY, "").orEmpty())

    private companion object {
        const val KEY = "attached"
    }
}
