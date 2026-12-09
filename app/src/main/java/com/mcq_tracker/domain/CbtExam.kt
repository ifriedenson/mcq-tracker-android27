package com.mcq_tracker.domain

/**
 * Port of `cbt-exam.js`: the computer-based-test runner over the same exam items
 * the timed test uses. It owns the navigation, the review screen flag and the
 * answer grid; it never owns the clock, the scheduler or the question source, so
 * the host keeps those and both layouts grade the same way.
 */
object CbtExam {
    /** Where the runner is: the current index and whether the review screen is open. */
    data class Nav(val index: Int = 0, val review: Boolean = false)

    data class Summary(val total: Int, val answered: Int, val blank: Int, val flagged: Int)

    fun start(count: Int): Nav = Nav(index = 0)

    fun clamp(index: Int, count: Int): Int = if (count <= 0) 0 else index.coerceIn(0, count - 1)

    /** A jump keeps every answer and flag: they live on the items, not on the index. */
    fun go(nav: Nav, index: Int, count: Int): Nav =
        if (count <= 0) nav else nav.copy(index = clamp(index, count))

    fun next(nav: Nav, count: Int): Nav = go(nav, nav.index + 1, count)

    fun back(nav: Nav, count: Int): Nav = go(nav, nav.index - 1, count)

    fun openReview(nav: Nav): Nav = nav.copy(review = true)

    fun closeReview(nav: Nav): Nav = nav.copy(review = false)

    /** One answer per question: the newest pick replaces the older one. */
    fun answer(items: List<ExamItem>, index: Int, value: String): List<ExamItem> {
        val item = items.getOrNull(index) ?: return items
        if (item.sel == value) return items
        return items.toMutableList().also { it[index] = item.copy(sel = value) }
    }

    fun toggleFlag(items: List<ExamItem>, index: Int): List<ExamItem> {
        val item = items.getOrNull(index) ?: return items
        return items.toMutableList().also { it[index] = item.copy(flagged = !item.flagged) }
    }

    fun isAnswered(item: ExamItem): Boolean = Exam.itemAnswered(item.question, item.sel)

    fun summary(items: List<ExamItem>): Summary {
        val answered = items.count { isAnswered(it) }
        return Summary(
            total = items.size,
            answered = answered,
            blank = items.size - answered,
            flagged = items.count { it.flagged }
        )
    }

    /** The first question without an answer, for the review screen's shortcut. */
    fun firstBlank(items: List<ExamItem>): Int? =
        items.indexOfFirst { !isAnswered(it) }.takeIf { it >= 0 }
}
