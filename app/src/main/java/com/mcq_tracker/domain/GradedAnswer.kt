package com.mcq_tracker.domain

/**
 * What every grading path returns, so all views can explain the decision.
 *
 * [reason] is the stable English sentence. The export file and older versions
 * read it, so it must not change with the phone language. [reasonKey] and
 * [reasonArgs] carry the same sentence as a string key for the screen.
 */
data class GradedAnswer(
    val correct: Boolean,
    val mode: String,
    val interpreted: String = "",
    val reason: String = "",
    val expected: String = "",
    val reasonKey: String = "",
    val reasonArgs: List<String> = emptyList()
)
