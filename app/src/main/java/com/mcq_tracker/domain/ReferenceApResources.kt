package com.mcq_tracker.domain

/**
 * Port of `src/ap-resources.js`.
 *
 * A link index only: no College Board prompts, rubrics, videos or question
 * banks are copied into the app. The links are baked-in metadata and are
 * opened in the user's browser; the app never fetches or signs in to them.
 */
object ReferenceApResources {
    const val CHECKED_ON = "2026-10-29"

    val TYPES = linkedMapOf(
        "course" to "Course page",
        "exam" to "Exam format",
        "practice" to "Released FRQs",
        "students" to "Dates and registration",
        "account" to "AP Classroom",
        "calendar" to "Exam calendar",
    )

    data class Course(
        val id: String,
        val name: String,
        val slug: String,
        val studentsSlug: String,
    )

    data class Resource(
        val id: String,
        val type: String,
        val title: String,
        val description: String,
        val url: String,
    )

    data class Pack(val course: Course, val checkedOn: String, val resources: List<Resource>)

    data class ResourceWithCourse(val resource: Resource, val courseId: String)

    val COURSES = listOf(
        Course("ap-biology", "AP Biology", "ap-biology", "ap-biology"),
        Course("ap-calculus-ab", "AP Calculus AB", "ap-calculus-ab", "ap-calculus-ab"),
        Course(
            "ap-english-language",
            "AP English Language and Composition",
            "ap-english-language-and-composition",
            "ap-english-language-and-composition",
        ),
        Course("ap-us-history", "AP United States History", "ap-united-states-history", "ap-united-states-history"),
        Course("ap-world-history", "AP World History: Modern", "ap-world-history", "ap-world-history"),
        Course("ap-chemistry", "AP Chemistry", "ap-chemistry", "ap-chemistry"),
        Course("ap-calculus-bc", "AP Calculus BC", "ap-calculus-bc", "ap-calculus-bc"),
        Course("ap-statistics", "AP Statistics", "ap-statistics", "ap-statistics"),
    )

    val POLICY = listOf(
        "This is a link index, not a copy of AP material. Prompts, rubrics, videos and question banks stay on College Board's sites.",
        "AP Classroom and AP Videos need your own College Board account. The plugin never signs in, scrapes or stores that content.",
        "AP is a trademark of the College Board. This plugin is not affiliated with or endorsed by the College Board.",
    )

    private fun apCentral(slug: String, suffix: String = "") =
        "https://apcentral.collegeboard.org/courses/$slug$suffix"

    private fun apStudents(slug: String) = "https://apstudents.collegeboard.org/courses/$slug"

    fun resourcesForCourse(courseId: String?): Pack {
        val course = COURSES.firstOrNull { it.id == courseId } ?: COURSES.first()
        return Pack(
            course = course,
            checkedOn = CHECKED_ON,
            resources = listOf(
                Resource(
                    id = "course-page",
                    type = "course",
                    title = "${course.name} on AP Central",
                    description = "The official course home: course and exam description, unit guides, teacher resources and the current exam overview.",
                    url = apCentral(course.slug),
                ),
                Resource(
                    id = "exam-format",
                    type = "exam",
                    title = "Exam format and section weights",
                    description = "Official section structure, timing, question counts, calculator rules and the exam date for this course.",
                    url = apCentral(course.slug, "/exam"),
                ),
                Resource(
                    id = "released-frqs",
                    type = "practice",
                    title = "Released free-response questions",
                    description = "Past free-response questions with scoring guidelines, sample student responses and reader commentary. Use these for timed practice and self-grading.",
                    url = apCentral(course.slug, "/exam/past-exam-questions"),
                ),
                Resource(
                    id = "ap-students",
                    type = "students",
                    title = "${course.name} on AP Students",
                    description = "The student-facing course page with the exam date, registration and fee deadlines, and what to bring on exam day.",
                    url = apStudents(course.studentsSlug),
                ),
                Resource(
                    id = "ap-classroom",
                    type = "account",
                    title = "AP Classroom and AP Videos",
                    description = "Sign in with your own College Board account for AP Videos (formerly AP Daily), unit progress checks and the question bank. Account-gated; the plugin only opens the page.",
                    url = "https://apclassroom.collegeboard.org/",
                ),
                Resource(
                    id = "exam-calendar",
                    type = "calendar",
                    title = "AP exam calendar",
                    description = "Official dates for every AP exam, including late-testing windows. Check this before adding exam dates to the calendar.",
                    url = "https://apstudents.collegeboard.org/exam-calendar",
                ),
            ),
        )
    }

    fun allResources(): List<ResourceWithCourse> {
        val seen = mutableSetOf<String>()
        val out = mutableListOf<ResourceWithCourse>()
        for (course in COURSES) {
            for (resource in resourcesForCourse(course.id).resources) {
                if (!seen.add(resource.url)) continue
                out += ResourceWithCourse(resource, course.id)
            }
        }
        return out
    }

    fun resourceTypeLabel(type: String): String = TYPES[type] ?: "Resource"

    fun actionLabel(type: String): String = when (type) {
        "course" -> "Open course page"
        "exam" -> "Open exam format"
        "practice" -> "Open released FRQs"
        "students" -> "Open dates and registration"
        "account" -> "Open AP Classroom"
        "calendar" -> "Open exam calendar"
        else -> "Open link"
    }
}
