package com.mcq_tracker

import com.mcq_tracker.domain.ReferenceSmiles
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReferenceSmilesTest {
    @Test
    fun `the parser keeps the plugin's organic atoms and bonds`() {
        val ethanol = ReferenceSmiles.parse("CCO")
        assertTrue(ethanol.ok)
        assertEquals(3, ethanol.graph!!.atoms.size)
        assertEquals(2, ethanol.graph.bonds.size)
        assertEquals(listOf("C", "C", "O"), ethanol.graph.atoms.map { it.element })

        val acetic = ReferenceSmiles.parse("CC(=O)O").graph!!
        assertEquals(4, acetic.atoms.size)
        assertEquals(3, acetic.bonds.size)
        assertEquals(2.0, acetic.bonds.first { it.order == 2.0 }.order, 0.0)
    }

    @Test
    fun `aromatic rings and ring labels become closed rings`() {
        val benzene = ReferenceSmiles.parse("c1ccccc1").graph!!
        assertEquals(6, benzene.atoms.size)
        assertEquals(6, benzene.bonds.size)
        assertTrue(benzene.atoms.all { it.aromatic })
        assertEquals("C", ReferenceSmiles.atomLabel(benzene.atoms.first()))

        val cyclohexane = ReferenceSmiles.parse("C1CCCCC1").graph!!
        assertEquals(6, cyclohexane.atoms.size)
        assertEquals(6, cyclohexane.bonds.size)

        val percent = ReferenceSmiles.parse("C%12CCCCC%12").graph!!
        assertEquals(6, percent.atoms.size)
        assertEquals(6, percent.bonds.size)
    }

    @Test
    fun `branches disconnected fragments charges and hydrogens are kept`() {
        val branched = ReferenceSmiles.parse("CC(C)O").graph!!
        assertEquals(4, branched.atoms.size)
        assertEquals(3, branched.bonds.size)

        val salt = ReferenceSmiles.parse("[NH4+].[Cl-]").graph!!
        assertEquals(2, salt.atoms.size)
        assertEquals(0, salt.bonds.size)
        assertEquals(4, salt.atoms[0].hydrogens)
        assertEquals(1, salt.atoms[0].charge)
        assertEquals(-1, salt.atoms[1].charge)
        assertEquals("NH4+", ReferenceSmiles.atomLabel(salt.atoms[0]))
        assertEquals("Cl-", ReferenceSmiles.atomLabel(salt.atoms[1]))
    }

    @Test
    fun `triple bonds and their three drawn lines are preserved`() {
        val cyanide = ReferenceSmiles.render("C#N")
        assertTrue(cyanide.ok)
        assertEquals(2, cyanide.atomCount)
        assertEquals(1, cyanide.bondCount)
        assertEquals(3, cyanide.lines.size)
        assertEquals(listOf("N"), cyanide.labels.map { it.text })
    }

    @Test
    fun `the canvas renderer matches the plugin's viewBox and label counts`() {
        val benzene = ReferenceSmiles.render("c1ccccc1")
        assertTrue(benzene.ok)
        assertEquals(6, benzene.lines.size)
        assertEquals(6, benzene.labels.size)
        assertEquals(108.0, benzene.width, 1.0)
        assertEquals(117.0, benzene.height, 1.0)

        val ethanol = ReferenceSmiles.render("CCO")
        assertEquals(2, ethanol.lines.size)
        assertEquals(1, ethanol.labels.size)
        assertEquals("O", ethanol.labels.first().text)
        assertEquals(126.0, ethanol.width, 1.0)
    }

    @Test
    fun `the parser returns the plugin's errors instead of guessing`() {
        assertEquals("Enter a SMILES string.", ReferenceSmiles.parse("").error)
        assertEquals("SMILES cannot contain whitespace.", ReferenceSmiles.parse("C C").error)
        assertEquals("An atom bracket is not closed.", ReferenceSmiles.parse("[C").error)
        assertEquals("A branch is not closed.", ReferenceSmiles.parse("C(").error)
        assertEquals("A branch closes without opening.", ReferenceSmiles.parse("C)").error)
        assertEquals("Unclosed ring label.", ReferenceSmiles.parse("C1CC").error)
        assertEquals("A % ring label needs two digits.", ReferenceSmiles.parse("C%1").error)
        assertEquals("Unexpected character \"Q\".", ReferenceSmiles.parse("Q").error)
        assertEquals("Unsupported bracket atom: [Xx].", ReferenceSmiles.parse("[Xx]").error)
        assertFalse(ReferenceSmiles.render("Q").ok)
    }

    @Test
    fun `layout places each component and leaves ring atoms distinct`() {
        val graph = ReferenceSmiles.parse("c1ccccc1").graph
        assertNotNull(graph)
        val positions = ReferenceSmiles.layout(graph!!)
        assertEquals(6, positions.size)
        assertEquals(6, positions.values.toSet().size)
        assertTrue(positions.values.all { it.x.isFinite() && it.y.isFinite() })

        val salt = ReferenceSmiles.parse("[NH4+].[Cl-]").graph!!
        val saltPositions = ReferenceSmiles.layout(salt)
        assertEquals(2, saltPositions.size)
        assertEquals(1, saltPositions.values.toSet().size)
    }
}
