package com.mcq_tracker.domain

/** What every grading path returns, so all views can explain the decision. */
data class GradedAnswer(
    val correct: Boolean,
    val mode: String,
    val interpreted: String = "",
    val reason: String = "",
    val expected: String = ""
)
