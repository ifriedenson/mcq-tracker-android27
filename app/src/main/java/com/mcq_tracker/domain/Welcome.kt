package com.mcq_tracker.domain

import com.mcq_tracker.data.QuestionEntity

/**
 * Port of `src/welcome.js` and the quick-start page of `src/welcome-modal.js`.
 *
 * The plugin keeps `{seenVersion, dismissed, completed}` in per-device local
 * storage and shows the guide only when `seenVersion` is blank. The app stores
 * the same state in Room, so it is once per install and survives preferences.
 * Android has no command palette, so the example teaches the app's Today tab
 * instead of asking where the Obsidian guide opens.
 */
object Welcome {
    const val EXAMPLE_ID = "Getting started example"
    const val STORAGE_VERSION = "seen"

    data class State(
        val seenVersion: String = "",
        val dismissed: Boolean = false,
        val completed: List<String> = emptyList()
    ) {
        val seen: Boolean get() = seenVersion.isNotBlank()
    }

    data class Step(val id: String, val title: String, val body: String)

    val SETUP_STEPS = listOf(
        Step(
            "example",
            "Try a ready-made question",
            "Use the example below. It adds one ordinary question to your study set and opens it in practice."
        ),
        Step(
            "answer",
            "Answer and check",
            "Choose an answer, submit, and read the explanation. The result is saved to that question."
        ),
        Step(
            "review",
            "Let the review come back",
            "MCQ Tracker schedules the next review. Today shows what is due."
        )
    )

    val STEP_IDS: List<String> = SETUP_STEPS.map { it.id }

    data class Example(
        val question: String,
        val choices: List<String>,
        val answer: String,
        val explanation: String,
        val course: String,
        val skill: String,
        val difficulty: String
    )

    val EXAMPLE = Example(
        question = "You just installed MCQ Tracker for Android. Where do you see the questions that are due today?",
        choices = listOf(
            "The Today tab in the bottom bar.",
            "Delete the app.",
            "Turn off every module.",
            "Email the app your password."
        ),
        answer = "A",
        explanation = "Open Today from the bottom bar. It lists what is due, including this example once its next review date arrives.",
        course = "Getting started",
        skill = "Plugin setup",
        difficulty = "easy"
    )

    const val LEAD =
        "Turn a question into practice, and let the app schedule the next review. No setup is needed to try it. " +
            "Import your own notes whenever you are ready; nothing here is locked in."

    const val TOMORROW =
        "After you answer, the example gets a next review date. Come back tomorrow: Today lists it when that date arrives."

    fun normalize(seenVersion: String?, dismissed: Boolean, completed: List<String>): State {
        val known = completed.filter { it in STEP_IDS }.distinct()
        return State(
            seenVersion = seenVersion.orEmpty().trim(),
            dismissed = dismissed,
            completed = known
        )
    }

    fun markSeen(state: State, version: String = STORAGE_VERSION): State =
        state.copy(seenVersion = version.ifBlank { STORAGE_VERSION }, dismissed = true)

    fun markStep(state: State, stepId: String): State =
        if (stepId in STEP_IDS && stepId !in state.completed) {
            state.copy(completed = state.completed + stepId)
        } else {
            state
        }

    /** Shown once, never while the question list is still loading, and never over existing notes. */
    fun shouldShow(state: State, hasQuestions: Boolean, loading: Boolean): Boolean =
        !loading && !hasQuestions && !state.seen

    /** The plugin's quick-add example: one ordinary MCQ with the same metadata. */
    fun exampleQuestion(): QuestionEntity = QuestionEntity(
        id = EXAMPLE_ID,
        officialId = EXAMPLE_ID,
        course = EXAMPLE.course,
        skill = EXAMPLE.skill,
        difficulty = EXAMPLE.difficulty,
        questionType = QuestionMode.MCQ,
        stem = EXAMPLE.question,
        choicesJson = Codec.pack(EXAMPLE.choices.mapIndexed { index, text -> listOf("ABCD"[index].toString(), text) }),
        answer = EXAMPLE.answer,
        explanation = EXAMPLE.explanation,
        path = "Questions/$EXAMPLE_ID.md",
        origin = "welcome"
    )
}
