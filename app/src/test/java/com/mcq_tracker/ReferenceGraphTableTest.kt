package com.mcq_tracker

import com.mcq_tracker.domain.ReferenceGraphTable
import com.mcq_tracker.domain.ReferenceGraphTable.Column
import com.mcq_tracker.domain.ReferenceGraphTable.RegressionSelection
import com.mcq_tracker.domain.ReferenceGraphTable.Row
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReferenceGraphTableTest {
    @Test
    fun `column limits names and expressions match the plugin`() {
        assertEquals(listOf("x", "y"), ReferenceGraphTable.normalizeColumns(emptyList()).map { it.name })
        assertEquals(
            listOf("x", "y", "z", "w", "u", "v", "s", "t"),
            ReferenceGraphTable.normalizeColumns(List(9) { Column("") }).map { it.name },
        )
        val names = ReferenceGraphTable.normalizeColumns(
            listOf(
                Column(" first name ", " 2  *  time "),
                Column("first name"),
                Column("9 lives"),
                Column(""),
                Column("a"),
                Column("a"),
            )
        )
        assertEquals(
            listOf("first_name", "first_name_2", "c_9_lives", "w", "a", "a_2"),
            names.map { it.name },
        )
        assertEquals("2 * time", names[0].expression)
        assertEquals(24, ReferenceGraphTable.normalizeColumns(listOf(Column("x".repeat(30)), Column("y")))[0].name.length)
        assertEquals(200, ReferenceGraphTable.normalizeExpression("a ".repeat(300)).length)
        assertEquals("x", ReferenceGraphTable.sanitizeColumnName("", "x"))
    }

    @Test
    fun `rows are bounded and normalized to the current columns`() {
        val columns = listOf(Column("x"), Column("y"))
        val rows = ReferenceGraphTable.normalizeRows(
            listOf(Row(mapOf("x" to "1", "y" to "2", "extra" to "9"))) + List(1005) { Row(emptyMap()) },
            columns,
        )
        assertEquals(1000, rows.size)
        assertEquals(mapOf("x" to "1", "y" to "2"), rows[0].cells)
        assertEquals(mapOf("x" to "", "y" to ""), rows[1].cells)
    }

    @Test
    fun `column expressions use only the table grammar`() {
        val fn = ReferenceGraphTable.compileTableExpression("2 * time + 1", listOf("time"))
        assertTrue(fn.ok)
        assertEquals(7.0, fn.evaluate(mapOf("time" to 3.0)), 0.0)
        assertEquals(listOf("time"), fn.references)

        val combined = ReferenceGraphTable.compileTableExpression(
            "pow(2, 3) + sqrt(9) - min(5, 2) + max(1, 4)",
            listOf("x"),
        )
        assertTrue(combined.ok)
        assertEquals(13.0, combined.evaluate(emptyMap()), 1e-12)

        val rightAssociative = ReferenceGraphTable.compileTableExpression("2^3^2", listOf("x"))
        assertEquals(512.0, rightAssociative.evaluate(emptyMap()), 1e-12)

        val implicit = ReferenceGraphTable.compileTableExpression("2x", listOf("x"))
        assertFalse(implicit.ok)
        assertEquals("Unexpected input (at character 2).", implicit.message)
        assertEquals("syntax", implicit.reason)
    }

    @Test
    fun `expression errors include the plugin's character positions`() {
        assertEquals(
            "Unknown column \"foo\" (at character 4).",
            ReferenceGraphTable.compileTableExpression("foo", listOf("x")).message,
        )
        assertEquals(
            "Unknown function \"bar\" (at character 5).",
            ReferenceGraphTable.compileTableExpression("bar(2)", listOf("x")).message,
        )
        assertEquals(
            "Expected a number, a column name or a parenthesis (at character 4).",
            ReferenceGraphTable.compileTableExpression("1 +", listOf("x")).message,
        )
        assertEquals(
            "Enter a column expression.",
            ReferenceGraphTable.compileTableExpression("   ", listOf("x")).message,
        )
        val extra = ReferenceGraphTable.compileTableExpression("pow(2, 3, 4)", listOf("x"))
        assertTrue(extra.ok)
        assertEquals(8.0, extra.evaluate(emptyMap()), 1e-12)
        assertTrue(ReferenceGraphTable.compileTableExpression("sqrt()", listOf("x")).evaluate(emptyMap()).isNaN())
    }

    @Test
    fun `typed and computed columns resolve by name`() {
        val columns = listOf(
            Column("x"),
            Column("y"),
            Column("double", "2 * x"),
        )
        val resolved = ReferenceGraphTable.resolveTable(
            columns,
            listOf(Row(mapOf("x" to "2", "y" to "3")), Row(mapOf("x" to "4", "y" to ""))),
        )
        assertEquals(listOf(2.0, 4.0), resolved.byName["x"]!!.values)
        assertEquals(listOf(4.0, 8.0), resolved.byName["double"]!!.values)
        assertTrue(resolved.byName["double"]!!.computed)
        assertTrue(resolved.errors.isEmpty())
        val sum = ReferenceGraphTable.resolveTable(
            listOf(Column("a"), Column("b"), Column("sum", "a + b * 2")),
            listOf(Row(mapOf("a" to "1", "b" to "2")), Row(mapOf("a" to "", "b" to "3"))),
        )
        assertEquals(listOf(5.0, null), sum.byName["sum"]!!.values)
        assertTrue(sum.errors.isEmpty())
    }

    @Test
    fun `cycles invalid typed cells and bad computed expressions become errors`() {
        val cycle = ReferenceGraphTable.resolveTable(
            listOf(Column("a", "b"), Column("b", "a")),
            listOf(Row(emptyMap())),
        )
        assertEquals("Column \"a\" depends on itself.", cycle.errors.first().message)
        assertEquals(listOf(null), cycle.byName["a"]!!.values)

        val invalid = ReferenceGraphTable.resolveTable(
            listOf(Column("x"), Column("y")),
            listOf(Row(mapOf("x" to "no", "y" to "2"))),
        )
        assertEquals(
            "Column \"x\" has a value that is not a number (row 1).",
            invalid.errors.first().message,
        )

        val bad = ReferenceGraphTable.resolveTable(
            listOf(Column("x"), Column("z", "2 +")),
            listOf(Row(mapOf("x" to "1"))),
        )
        assertTrue(bad.errors.first().message.startsWith("Column \"z\": "))
        assertEquals(listOf(null), bad.byName["z"]!!.values)
    }

    @Test
    fun `computed columns may use any other column and blank references stay blank`() {
        val resolved = ReferenceGraphTable.resolveTable(
            listOf(Column("a", "b + 1"), Column("b"), Column("x")),
            listOf(Row(mapOf("b" to "2", "x" to "9"))),
        )
        assertEquals(listOf(3.0), resolved.byName["a"]!!.values)
        val blank = ReferenceGraphTable.resolveTable(
            listOf(Column("a", "x + 1"), Column("x")),
            listOf(Row(mapOf("x" to ""))),
        )
        assertEquals(listOf(null), blank.byName["a"]!!.values)
    }

    @Test
    fun `regression pair chooses columns and skips blanks or bad numbers`() {
        val columns = listOf(Column("time"), Column("value"))
        val rows = listOf(
            Row(mapOf("time" to "1", "value" to "3")),
            Row(mapOf("time" to "2", "value" to "5")),
            Row(mapOf("time" to "", "value" to "7")),
            Row(mapOf("time" to "4", "value" to "bad")),
            Row(mapOf("time" to "5", "value" to "9")),
        )
        val pair = ReferenceGraphTable.regressionPair(columns, rows)
        assertTrue(pair.ok)
        assertEquals("time", pair.xName)
        assertEquals("value", pair.yName)
        assertEquals(3, pair.points.size)
        assertEquals(2, pair.skipped)
        assertEquals(ReferenceGraphTable.TablePoint(1.0, 3.0), pair.points[0])

        val chosen = ReferenceGraphTable.regressionPair(columns, rows, "value", "time")
        assertTrue(chosen.ok)
        assertEquals("value", chosen.xName)
        assertEquals("time", chosen.yName)
        assertEquals(ReferenceGraphTable.TablePoint(3.0, 1.0), chosen.points[0])

        val missing = ReferenceGraphTable.regressionPair(columns, rows, "nope", "value")
        assertFalse(missing.ok)
        assertEquals("There is no table column named \"nope\".", missing.message)
        assertEquals(ReferenceGraphTable.RegressionSelection("time", "value"), ReferenceGraphTable.normalizeRegressionPair(null, columns))
        assertEquals(
            ReferenceGraphTable.RegressionSelection("time", "value"),
            ReferenceGraphTable.normalizeRegressionPair(RegressionSelection("nope", "nope"), columns),
        )
    }

    @Test
    fun `table values use twelve significant digits and export skips empty rows`() {
        assertEquals("0.333333333333", ReferenceGraphTable.formatTableValue(1.0 / 3))
        assertEquals("10000000", ReferenceGraphTable.formatTableValue(10_000_000.0))
        assertEquals("1e-7", ReferenceGraphTable.formatTableValue(1e-7))
        assertEquals("1e+21", ReferenceGraphTable.formatTableValue(1e21))
        assertEquals("100000000000000000000", ReferenceGraphTable.formatTableValue(1e20))
        assertEquals("0", ReferenceGraphTable.formatTableValue(-0.0))
        assertEquals("", ReferenceGraphTable.formatTableValue(Double.NaN))

        val export = ReferenceGraphTable.tableExport(
            listOf(Column("x"), Column("y", "2 * x"), Column("note")),
            listOf(
                Row(mapOf("x" to "1", "note" to "a")),
                Row(mapOf("x" to "", "note" to "")),
            ),
        )
        assertEquals(listOf("x", "y", "note"), export.headers)
        assertEquals(1, export.rows.size)
        assertEquals(mapOf("x" to "1", "y" to "2", "note" to "a"), export.rows[0])
    }

    @Test
    fun `summary names computed columns and the chosen pair`() {
        val columns = listOf(Column("x"), Column("y"), Column("twice", "2 * x"))
        val rows = listOf(Row(mapOf("x" to "1", "y" to "2")))
        assertEquals(
            "Data table with 3 columns: x, y, twice (computed) and 1 row. Regression uses y and twice.",
            ReferenceGraphTable.tableSummary(columns, rows, RegressionSelection("y", "twice")),
        )
        assertEquals("2", ReferenceGraphTable.computedDisplay(2.0))
        assertEquals("1e-9", ReferenceGraphTable.computedDisplay(1e-9))
        assertEquals("1e+21", ReferenceGraphTable.computedDisplay(1e21))
    }
}
