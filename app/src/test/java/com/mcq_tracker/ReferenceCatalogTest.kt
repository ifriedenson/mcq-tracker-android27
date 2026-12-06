package com.mcq_tracker

import com.mcq_tracker.domain.ReferenceCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReferenceCatalogTest {
    @Test
    fun `the bundled catalog keeps the plugin's seeded counts`() {
        assertEquals(84, ReferenceCatalog.FORMULAS.size)
        assertEquals(20, ReferenceCatalog.CONSTANTS.size)
        assertEquals(118, ReferenceCatalog.ELEMENTS.size)
        assertEquals(5, ReferenceCatalog.SUBJECTS.size)
        assertEquals(10, ReferenceCatalog.ELEMENT_CATEGORIES.size)
        assertEquals(16, ReferenceCatalog.UNIT_CIRCLE.size)
        assertEquals(5, ReferenceCatalog.TRIG_IDENTITIES.size)
        assertEquals(64, ReferenceCatalog.CODONS.size)
    }

    @Test
    fun `formula search is case-insensitive and can stay inside one subject`() {
        val quadratic = ReferenceCatalog.searchFormulas("  QUADRATIC ").single()
        assertEquals("quadratic", quadratic.id)
        assertEquals("math", quadratic.subject)

        val chemistry = ReferenceCatalog.searchFormulas("", "chemistry")
        assertEquals(ReferenceCatalog.FORMULAS.count { it.subject == "chemistry" }, chemistry.size)
        assertTrue(chemistry.all { it.subject == "chemistry" })

        assertEquals(ReferenceCatalog.FORMULAS.size, ReferenceCatalog.searchFormulas("", "all").size)
        assertTrue(ReferenceCatalog.searchFormulas("not-a-real-formula").isEmpty())
    }

    @Test
    fun `constant search matches symbol, name, value and unit`() {
        assertEquals("planck", ReferenceCatalog.searchConstants("Planck").single().id)
        assertEquals("planck", ReferenceCatalog.searchConstants("6.626").single().id)
        assertEquals(ReferenceCatalog.CONSTANTS.size, ReferenceCatalog.searchConstants("").size)
        assertTrue(ReferenceCatalog.searchConstants("zzzz").isEmpty())
    }

    @Test
    fun `element lookup uses symbol and search covers number, name and category`() {
        val iron = ReferenceCatalog.elementBySymbol(" fe ")
        assertEquals(26, iron?.z)
        assertEquals("Iron", iron?.name)
        assertEquals("55.85", iron?.mass)
        assertEquals("Transition metal", ReferenceCatalog.categoryLabel("transition"))
        assertEquals("iron", ReferenceCatalog.searchElements("iron").single().name.lowercase())
        assertEquals(26, ReferenceCatalog.searchElements("26").single().z)
        assertTrue(ReferenceCatalog.searchElements("noble").all { it.category == "noble" })
        assertNull(ReferenceCatalog.elementBySymbol("Xx"))
        assertEquals("", ReferenceCatalog.ELEMENTS.first { it.z == 43 }.mass)
    }

    @Test
    fun `codon lookup accepts RNA or DNA spelling`() {
        val aug = ReferenceCatalog.codonEntry("aug")!!
        assertEquals("AUG", aug.codon)
        assertEquals("M", aug.code)
        assertEquals("Methionine", aug.aminoAcid)
        assertEquals(aug, ReferenceCatalog.codonEntry("ATG"))
        assertTrue(ReferenceCatalog.codonEntry("UAA")!!.stop)
        assertEquals("AUG", ReferenceCatalog.searchCodons("methionine").single().codon)
        assertEquals("UAA", ReferenceCatalog.searchCodons("stop").first().codon)
        assertEquals(64, ReferenceCatalog.searchCodons("").size)
        assertNull(ReferenceCatalog.codonEntry("XYZ"))
    }

    @Test
    fun `the Punnett square keeps the plugin's cell order and ratio`() {
        val cross = ReferenceCatalog.punnettSquare("Aa", "Aa")
        assertEquals(listOf("AA", "Aa", "Aa", "aa"), cross.cells)
        assertEquals(mapOf("AA" to 1, "Aa" to 2, "aa" to 1), cross.counts)
        assertEquals("1:2:1", cross.ratio)
        assertEquals(3, cross.dominant)
        assertEquals(1, cross.recessive)

        val allHeterozygous = ReferenceCatalog.punnettSquare("AA", "aa")
        assertTrue(allHeterozygous.cells.all { it == "Aa" })
        assertEquals("0:4:0", allHeterozygous.ratio)

        assertEquals("Aa", ReferenceCatalog.normalizeGenotype("aA"))
        assertEquals("AA", ReferenceCatalog.normalizeGenotype("AA"))
        assertEquals("aa", ReferenceCatalog.normalizeGenotype("aa"))
        assertEquals("Aa", ReferenceCatalog.normalizeGenotype("not a genotype"))
    }

    @Test
    fun `the bundled sheets keep their notable values`() {
        val rightAngle = ReferenceCatalog.UNIT_CIRCLE.first { it.degrees == 90 }
        assertEquals("undefined", rightAngle.tan)
        assertEquals("1", rightAngle.sin)
        assertEquals("0", rightAngle.cos)

        val pythagorean = ReferenceCatalog.TRIG_IDENTITIES.first().items.first()
        assertEquals("Pythagorean identity", pythagorean.name)
        assertEquals("sin²θ + cos²θ = 1", pythagorean.formula)
    }
}
