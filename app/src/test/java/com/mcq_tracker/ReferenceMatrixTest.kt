package com.mcq_tracker

import com.mcq_tracker.domain.ReferenceMatrix
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ReferenceMatrixTest {
    private val a = listOf(listOf(1.0, 2.0), listOf(3.0, 4.0))
    private val b = listOf(listOf(5.0, 6.0), listOf(7.0, 8.0))

    @Test
    fun `add subtract multiply and transpose match the plugin`() {
        assertEquals(listOf(listOf(6.0, 8.0), listOf(10.0, 12.0)), ReferenceMatrix.add(a, b))
        assertEquals(listOf(listOf(-4.0, -4.0), listOf(-4.0, -4.0)), ReferenceMatrix.subtract(a, b))
        assertEquals(listOf(listOf(19.0, 22.0), listOf(43.0, 50.0)), ReferenceMatrix.multiply(a, b))
        assertEquals(listOf(listOf(1.0, 3.0), listOf(2.0, 4.0)), ReferenceMatrix.transpose(a))
        assertEquals(listOf(listOf(2.0, 4.0), listOf(6.0, 8.0)), ReferenceMatrix.scalarMultiply(a, 2.0))
        assertEquals(ReferenceMatrix.Dimensions(2, 2), ReferenceMatrix.dimensions(a))
    }

    @Test
    fun `determinant inverse and rank use the plugin's elimination`() {
        assertEquals(-2.0, ReferenceMatrix.determinant(a), 1e-12)
        assertEquals(
            listOf(listOf(-2.0, 1.0), listOf(1.5, -0.5)),
            ReferenceMatrix.inverse(a).map { row -> row.map { kotlin.math.round(it * 1e12) / 1e12 } }
        )
        assertEquals(2, ReferenceMatrix.rank(a))
        val reduced = ReferenceMatrix.rref(a)
        assertEquals(listOf(listOf(1.0, 0.0), listOf(0.0, 1.0)), reduced.matrix)
        assertEquals(listOf(0, 1), reduced.pivots)
        assertEquals(0.0, ReferenceMatrix.determinant(listOf(listOf(1.0, 2.0), listOf(2.0, 4.0))), 1e-12)
        assertEquals(-306.0, ReferenceMatrix.determinant(
            listOf(listOf(6.0, 1.0, 1.0), listOf(4.0, -2.0, 5.0), listOf(2.0, 8.0, 7.0))
        ), 1e-12)
    }

    @Test
    fun `solve reports unique no-solution and infinite systems`() {
        assertEquals(
            listOf(2.0, 1.0),
            ReferenceMatrix.solve(listOf(listOf(2.0, 1.0), listOf(1.0, -1.0)), listOf(listOf(5.0), listOf(1.0)))
        )
        assertEquals(
            "This system has no solution.",
            assertThrows(IllegalArgumentException::class.java) {
                ReferenceMatrix.solve(listOf(listOf(1.0, 1.0), listOf(1.0, 1.0)), listOf(listOf(1.0), listOf(2.0)))
            }.message
        )
        assertEquals(
            "This system has infinitely many solutions.",
            assertThrows(IllegalArgumentException::class.java) {
                ReferenceMatrix.solve(listOf(listOf(1.0, 1.0), listOf(1.0, 1.0)), listOf(listOf(1.0), listOf(1.0)))
            }.message
        )
    }

    @Test
    fun `matrix errors keep the plugin's wording`() {
        assertEquals(
            "Matrix addition needs the same number of rows and columns.",
            assertThrows(IllegalArgumentException::class.java) {
                ReferenceMatrix.add(a, listOf(listOf(1.0, 2.0, 3.0)))
            }.message
        )
        assertEquals(
            "Matrix multiplication needs the columns in A to equal the rows in B.",
            assertThrows(IllegalArgumentException::class.java) {
                ReferenceMatrix.multiply(a, listOf(listOf(1.0, 2.0)))
            }.message
        )
        assertEquals(
            "A determinant needs a square matrix.",
            assertThrows(IllegalArgumentException::class.java) {
                ReferenceMatrix.determinant(listOf(listOf(1.0, 2.0)))
            }.message
        )
        assertEquals(
            "Matrix is singular; it has no inverse.",
            assertThrows(IllegalArgumentException::class.java) {
                ReferenceMatrix.inverse(listOf(listOf(1.0, 2.0), listOf(2.0, 4.0)))
            }.message
        )
        assertEquals(
            "Matrix A row 1, column 2 must be a finite number.",
            assertThrows(IllegalArgumentException::class.java) {
                ReferenceMatrix.gridFromStrings(listOf(listOf("1", "")), "Matrix A")
            }.message
        )
        assertEquals(
            "Matrix A rows must all have the same number of columns.",
            assertThrows(IllegalArgumentException::class.java) {
                ReferenceMatrix.gridFromStrings(listOf(listOf("1", "2"), listOf("3")), "Matrix A")
            }.message
        )
    }

    @Test
    fun `formatting and editable state match the plugin`() {
        assertEquals("0.3333333333", ReferenceMatrix.formatNumber(1.0 / 3))
        assertEquals("0", ReferenceMatrix.formatNumber(-0.0))
        assertEquals("—", ReferenceMatrix.formatNumber(Double.NaN))
        assertEquals("[ 1  2 ]\n[ 3  4 ]", ReferenceMatrix.formatMatrix(a))
        val defaults = ReferenceMatrix.normalizeState(null, null)
        assertEquals(2, defaults.a.size)
        assertEquals(2, defaults.a.first().size)
        assertEquals("", defaults.a[0][0])

        val state = ReferenceMatrix.normalizeState(
            listOf(listOf("1", "2"), listOf("3", "4")),
            listOf(listOf("5"), listOf("6"), listOf("7"))
        )
        assertEquals(listOf(listOf("1", "2"), listOf("3", "4")), state.a)
        assertEquals(listOf(listOf("5"), listOf("6"), listOf("7")), state.b)
        assertTrue(ReferenceMatrix.identity(3)[1][1] == 1.0)
    }
}
