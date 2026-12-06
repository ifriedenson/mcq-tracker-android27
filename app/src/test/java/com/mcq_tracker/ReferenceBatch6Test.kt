package com.mcq_tracker

import com.mcq_tracker.domain.ReferenceApResources
import com.mcq_tracker.domain.ReferenceApScore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URI

class ReferenceBatch6Test {
    private fun biologyScores(): Map<String, Map<String, String?>> = mapOf(
        "mcq" to mapOf("score" to "50"),
        "frq" to mapOf(
            "long1" to "8",
            "long2" to "7",
            "short1" to "4",
            "short2" to "3",
            "short3" to "3",
            "short4" to "3",
        ),
    )

    @Test
    fun `ap score profiles keep the plugin's 2027 weights and point totals`() {
        assertEquals(8, ReferenceApScore.PROFILES.size)
        assertTrue(ReferenceApScore.PROFILES.all { it.year == "2027" })
        assertTrue(ReferenceApScore.PROFILES.all { kotlin.math.abs(it.sections.sumOf { section -> section.weight } - 1.0) < 1e-12 })
        assertEquals(ReferenceApScore.PROFILES.size, ReferenceApScore.PROFILES.map { it.name }.toSet().size)
        assertTrue(ReferenceApScore.PROFILES.all { it.source.startsWith("https://apcentral.collegeboard.org/courses/") })
        val biology = ReferenceApScore.profileById("ap-biology")
        assertEquals(0.5, biology.sections.first { it.id == "mcq" }.weight, 0.0)
        assertEquals(34.0, ReferenceApScore.sectionMax(biology.sections.first { it.id == "frq" }), 0.0)
        val calculus = ReferenceApScore.profileById("ap-calculus-ab")
        assertEquals(42.0, calculus.sections[0].max, 0.0)
        assertEquals(54.0, ReferenceApScore.sectionMax(calculus.sections[1]), 0.0)
        val language = ReferenceApScore.profileById("ap-english-language")
        assertEquals(0.45, language.sections[0].weight, 0.0)
        assertEquals(0.55, language.sections[1].weight, 0.0)
        assertEquals(18.0, ReferenceApScore.sectionMax(language.sections[1]), 0.0)
        val history = ReferenceApScore.profileById("ap-us-history")
        assertEquals(1.0, history.sections.sumOf { it.weight }, 1e-12)
        val world = ReferenceApScore.profileById("ap-world-history")
        assertEquals(0.2, world.sections.first { it.id == "saq" }.weight, 0.0)
        assertEquals(7.0, ReferenceApScore.sectionMax(world.sections.first { it.id == "dbq" }), 0.0)
        assertEquals(6.0, ReferenceApScore.sectionMax(world.sections.first { it.id == "leq" }), 0.0)
        assertEquals(60.0, ReferenceApScore.profileById("ap-chemistry").sections[0].max, 0.0)
        assertEquals(46.0, ReferenceApScore.sectionMax(ReferenceApScore.profileById("ap-chemistry").sections[1]), 0.0)
        assertEquals(54.0, ReferenceApScore.sectionMax(ReferenceApScore.profileById("ap-calculus-bc").sections[1]), 0.0)
        assertEquals(40.0, ReferenceApScore.sectionMax(ReferenceApScore.profileById("ap-statistics").sections[1]), 0.0)
    }

    @Test
    fun `ap score complete biology result matches the plugin composite and band`() {
        val result = ReferenceApScore.calculate(
            ReferenceApScore.profileById("ap-biology"),
            biologyScores(),
            ReferenceApScore.DEFAULT_CUTOFFS,
        )
        assertTrue(result.complete)
        assertEquals(82.8, result.composite!!, 1e-12)
        assertEquals(5, result.estimated)
        assertEquals(5 to 5, result.range)
        val frq = result.sections.first { it.id == "frq" }
        assertEquals(28.0, frq.earned!!, 0.0)
        assertEquals(34.0, frq.max, 0.0)
        assertEquals(listOf(8.0, 7.0, 4.0, 3.0, 3.0, 3.0), frq.parts.map { it.earned })
    }

    @Test
    fun `ap score missing sections stay incomplete instead of becoming zero`() {
        val result = ReferenceApScore.calculate(
            ReferenceApScore.profileById("ap-biology"),
            mapOf("mcq" to mapOf("score" to "50")),
            ReferenceApScore.DEFAULT_CUTOFFS,
        )
        assertFalse(result.complete)
        assertNull(result.composite)
        assertNull(result.estimated)
        assertNull(result.range)
        val frq = result.sections.first { it.id == "frq" }
        assertFalse(frq.complete)
        assertNull(frq.earned)
        assertNull(frq.percent)
        assertTrue(frq.parts.all { it.earned == null })
    }

    @Test
    fun `ap score values are clamped and junk is ignored`() {
        val allMax = biologyScores().toMutableMap()
        allMax["mcq"] = mapOf("score" to "999")
        allMax["frq"] = mapOf(
            "long1" to "99",
            "long2" to "99",
            "short1" to "99",
            "short2" to "99",
            "short3" to "99",
            "short4" to "99",
        )
        val full = ReferenceApScore.calculate(
            ReferenceApScore.profileById("ap-biology"),
            allMax,
            ReferenceApScore.DEFAULT_CUTOFFS,
        )
        assertEquals(100.0, full.composite!!, 1e-12)

        val junk = biologyScores().toMutableMap()
        junk["mcq"] = mapOf("score" to "not a number")
        val invalid = ReferenceApScore.calculate(
            ReferenceApScore.profileById("ap-biology"),
            junk,
            ReferenceApScore.DEFAULT_CUTOFFS,
        )
        assertFalse(invalid.complete)
        assertNull(invalid.sections.first { it.id == "mcq" }.earned)
    }

    @Test
    fun `ap score cutoff normalisation bounds values and rejects a reversed curve`() {
        assertEquals(
            ReferenceApScore.Cutoffs(90.0, 80.0, 70.0, 60.0),
            ReferenceApScore.normalizeCutoffs(mapOf(5 to 90.0, 4 to 80.0, 3 to 70.0, 2 to 60.0)),
        )
        assertEquals(
            ReferenceApScore.DEFAULT_CUTOFFS,
            ReferenceApScore.normalizeCutoffs(mapOf(5 to 50.0, 4 to 80.0, 3 to 20.0, 2 to 10.0)),
        )
        assertEquals(
            ReferenceApScore.Cutoffs(100.0, 62.0, 50.0, 38.0),
            ReferenceApScore.normalizeCutoffs(mapOf(5 to 120.0, 4 to 62.0, 3 to 50.0, 2 to 38.0)),
        )
        assertEquals(
            ReferenceApScore.Cutoffs(90.0, 80.0, 70.0, 60.0),
            ReferenceApScore.normalizeCutoffText(mapOf(5 to " 90 ", 4 to "80", 3 to "70", 2 to "60")),
        )
        assertEquals(5, ReferenceApScore.estimateScore(75.0, ReferenceApScore.DEFAULT_CUTOFFS))
        assertEquals(4, ReferenceApScore.estimateScore(74.9, ReferenceApScore.DEFAULT_CUTOFFS))
    }

    @Test
    fun `ap score reverse plan matches the plugin's required points`() {
        val profile = ReferenceApScore.profileById("ap-calculus-ab")
        val result = ReferenceApScore.requiredForTarget(
            profile,
            mapOf("mcq" to mapOf("score" to "30")),
            4,
            ReferenceApScore.DEFAULT_CUTOFFS,
        )!!
        assertEquals(62.0, result.cutoff, 0.0)
        val frq = result.requirements.first { it.sectionId == "frq" }
        assertEquals(true, frq.possible)
        assertEquals(52.6, frq.neededPercent!!, 0.0)
        assertEquals(28.4, frq.neededPoints!!, 0.0)
        assertEquals(54.0, frq.max, 0.0)
        val impossible = ReferenceApScore.requiredForTarget(
            profile,
            mapOf("mcq" to mapOf("score" to "0")),
            5,
            ReferenceApScore.Cutoffs(95.0, 80.0, 65.0, 50.0),
        )!!
        assertEquals(false, impossible.requirements.first { it.sectionId == "frq" }.possible)
    }

    @Test
    fun `ap score reverse plan asks for the other sections first`() {
        val plan = ReferenceApScore.requiredForTarget(
            ReferenceApScore.profileById("ap-biology"),
            mapOf("mcq" to mapOf("score" to "50")),
            5,
            ReferenceApScore.DEFAULT_CUTOFFS,
        )!!
        assertNull(plan.requirements.first { it.sectionId == "mcq" }.possible)
        assertEquals("Enter the other sections first.", plan.requirements.first { it.sectionId == "mcq" }.reason)
        assertEquals(true, plan.requirements.first { it.sectionId == "frq" }.possible)
        assertNull(ReferenceApScore.requiredForTarget(ReferenceApScore.profileById("ap-biology"), emptyMap(), 1, ReferenceApScore.DEFAULT_CUTOFFS))
    }

    @Test
    fun `ap score us history keeps its four weighted sections`() {
        val result = ReferenceApScore.calculate(
            ReferenceApScore.profileById("ap-us-history"),
            mapOf(
                "mcq" to mapOf("score" to "45"),
                "saq" to mapOf("saq1" to "3", "saq2" to "3", "saq3" to "2"),
                "dbq" to mapOf("score" to "5"),
                "leq" to mapOf("score" to "4"),
            ),
            ReferenceApScore.DEFAULT_CUTOFFS,
        )
        assertEquals(78.4, result.composite!!, 1e-12)
        assertEquals(5, result.estimated)
        assertEquals(8.0, result.sections.first { it.id == "saq" }.earned!!, 0.0)
    }

    @Test
    fun `ap resources cover every calculator course with official https links`() {
        assertEquals(
            ReferenceApScore.PROFILES.map { it.id },
            ReferenceApResources.COURSES.map { it.id },
        )
        assertEquals(ReferenceApResources.COURSES.size, ReferenceApResources.COURSES.map { it.name }.toSet().size)
        for (course in ReferenceApResources.COURSES) {
            val pack = ReferenceApResources.resourcesForCourse(course.id)
            assertEquals(course.id, pack.course.id)
            assertEquals(ReferenceApResources.CHECKED_ON, pack.checkedOn)
            assertEquals(6, pack.resources.size)
            assertEquals("course", pack.resources[0].type)
            assertTrue(pack.resources[0].url.endsWith("/courses/${course.slug}"))
            assertTrue(pack.resources[1].url.endsWith("/exam"))
            assertTrue(pack.resources[2].url.endsWith("/exam/past-exam-questions"))
            assertTrue(pack.resources[3].url.endsWith("/courses/${course.studentsSlug}"))
            assertEquals("https://apclassroom.collegeboard.org/", pack.resources[4].url)
            assertEquals("https://apstudents.collegeboard.org/exam-calendar", pack.resources[5].url)
            assertEquals(pack.resources.size, pack.resources.map { it.id }.toSet().size)
        }
        val resources = ReferenceApResources.allResources()
        assertEquals(34, resources.size)
        assertEquals(resources.size, resources.map { it.resource.url }.toSet().size)
        assertEquals(1, resources.count { it.resource.id == "ap-classroom" })
        assertEquals(1, resources.count { it.resource.id == "exam-calendar" })
        val hosts = setOf(
            "apcentral.collegeboard.org",
            "apstudents.collegeboard.org",
            "apclassroom.collegeboard.org",
        )
        for (entry in resources) {
            val url = URI(entry.resource.url)
            assertEquals("https", url.scheme)
            assertTrue(hosts.contains(url.host))
            assertTrue(entry.resource.title.isNotBlank())
            assertTrue(entry.resource.description.isNotBlank())
            assertEquals(ReferenceApResources.TYPES[entry.resource.type], ReferenceApResources.resourceTypeLabel(entry.resource.type))
            assertTrue(ReferenceApResources.actionLabel(entry.resource.type).isNotBlank())
        }
    }

    @Test
    fun `ap resources fall back safely and keep the link-only policy`() {
        assertEquals(
            ReferenceApResources.COURSES.first().id,
            ReferenceApResources.resourcesForCourse("not-a-course").course.id,
        )
        assertEquals(
            ReferenceApResources.COURSES.first().id,
            ReferenceApResources.resourcesForCourse(null).course.id,
        )
        val text = ReferenceApResources.POLICY.joinToString(" ")
        assertTrue(text.contains("not a copy", ignoreCase = true))
        assertTrue(text.contains("never signs in, scrapes or stores", ignoreCase = true))
        assertTrue(text.contains("not affiliated", ignoreCase = true))
        assertTrue(text.contains("trademark", ignoreCase = true))
        val english = ReferenceApResources.resourcesForCourse("ap-english-language")
        assertEquals("ap-english-language-and-composition", english.course.slug)
        assertEquals("Released free-response questions", english.resources[2].title)
    }
}
