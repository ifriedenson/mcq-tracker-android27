package com.mcq_tracker

import com.mcq_tracker.domain.ReferenceGraph
import com.mcq_tracker.domain.ReferenceGraphExport
import com.mcq_tracker.domain.ReferenceGraphFolders
import com.mcq_tracker.domain.ReferenceGraphFolders.Entry
import com.mcq_tracker.domain.ReferenceGraphHistory
import com.mcq_tracker.domain.ReferenceGraphImage
import com.mcq_tracker.domain.ReferenceGraphTable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Date

class ReferenceGraphBatch4cTest {
    @Test
    fun `folders are positional headers with a sixty character name limit`() {
        assertEquals("A very long folder name", ReferenceGraphFolders.normalizeFolderName("A very  long\n folder name"))
        assertEquals(60, ReferenceGraphFolders.normalizeFolderName("x".repeat(80)).length)
        val entries = listOf(
            Entry(folder = "  Trig  "),
            Entry("sin(x)"),
            Entry("cos(x)", hidden = true),
            Entry(folder = "", collapsed = true),
            Entry("x^2"),
            Entry("x^3"),
        )
        val groups = ReferenceGraphFolders.folderGroups(entries)
        assertEquals(2, groups.size)
        assertEquals("Trig", groups[0].name)
        assertEquals(2, groups[0].count)
        assertEquals(0, groups[0].index)
        assertEquals(3, groups[0].end)
        assertEquals("Untitled folder", groups[1].name)
        assertEquals(2, groups[1].count)
        assertEquals(
            "Folders: Trig (2 expressions, expanded), Untitled folder (2 expressions, collapsed). " +
                "Collapsed folders are not drawn.",
            ReferenceGraphFolders.folderSummary(entries),
        )
    }

    @Test
    fun `collapsed folders and hidden rows do not reach the parser`() {
        val entries = listOf(
            Entry(folder = "Hidden", collapsed = true),
            Entry("sin(x)"),
            Entry(folder = "Shown"),
            Entry("x^2"),
            Entry("x^3", hidden = true),
        )
        assertEquals(listOf(false, false, false, true, true), ReferenceGraphFolders.rowVisibility(entries))
        assertEquals(listOf("", "", "", "x^2", ""), ReferenceGraphFolders.drawableRows(entries))
        assertEquals(listOf("x^2"), ReferenceGraphFolders.visibleExpressions(entries))
        val added = ReferenceGraphFolders.addFolder(listOf(Entry("sin(x)")))
        assertEquals(3, added.size)
        assertTrue(added[1].isFolder)
        assertEquals("Folder", added[1].folder)
        assertEquals(Entry("sin(x)"), ReferenceGraphFolders.removeFolder(added, 1)[0])
        assertEquals(listOf(Entry()), ReferenceGraphFolders.removeFolder(listOf(Entry(folder = "Only")), 0))
    }

    @Test
    fun `folder rename and collapse keep grouped rows`() {
        val entries = listOf(Entry(folder = "A"), Entry("sin(x)"), Entry("cos(x)"))
        val renamed = ReferenceGraphFolders.renameFolder(entries, 0, "  Unit   circle ")
        assertEquals("Unit circle", renamed[0].folder)
        assertEquals(listOf("sin(x)", "cos(x)"), renamed.drop(1).map { it.text })
        val collapsed = ReferenceGraphFolders.toggleFolder(renamed, 0)
        assertTrue(collapsed[0].collapsed)
        assertEquals(listOf("", "", ""), ReferenceGraphFolders.drawableRows(collapsed))
    }

    @Test
    fun `history caps at fifty drops redo on a new edit and restores whole rows`() {
        var history = ReferenceGraphHistory.create()
        for (i in 0 until 60) {
            history = ReferenceGraphHistory.record(history, listOf(Entry("row $i")))
        }
        assertEquals(50, history.past.size)
        assertEquals("row 10", history.past.first().single().text)
        val undid = ReferenceGraphHistory.undo(history, listOf(Entry("current")))
        assertTrue(undid.ok)
        assertEquals("row 59", undid.snapshot!!.single().text)
        assertEquals(1, undid.history.future.size)
        val redone = ReferenceGraphHistory.redo(undid.history, undid.snapshot)
        assertTrue(redone.ok)
        assertEquals("current", redone.snapshot!!.single().text)
        val cleared = ReferenceGraphHistory.record(redone.history, listOf(Entry("new edit")))
        assertTrue(cleared.future.isEmpty())
        assertEquals(
            "Nothing to undo.",
            ReferenceGraphHistory.undo(ReferenceGraphHistory.create(), emptyList()).message,
        )
        assertEquals(
            "Nothing to redo.",
            ReferenceGraphHistory.redo(ReferenceGraphHistory.create(), emptyList()).message,
        )
        assertEquals(200, ReferenceGraphHistory.normalizeLimit(999))
        assertEquals(1, ReferenceGraphHistory.normalizeLimit(0))
    }

    @Test
    fun `history does not stack an unchanged snapshot and duplicates below the row`() {
        val entries = listOf(Entry(folder = "A"), Entry("sin(x)"), Entry("x^2"))
        var history = ReferenceGraphHistory.record(ReferenceGraphHistory.create(), entries)
        history = ReferenceGraphHistory.record(history, entries)
        assertEquals(1, history.past.size)
        val duplicate = ReferenceGraphHistory.duplicate(entries, 1)
        assertTrue(duplicate.ok)
        assertEquals(listOf("sin(x)", "sin(x)", "x^2"), duplicate.entries.drop(1).map { it.text })
        assertEquals(2, duplicate.index)
        assertEquals("Folders cannot be duplicated.", ReferenceGraphHistory.duplicate(entries, 0).message)
        assertEquals(
            "Duplicated expression 2. The list has 3 expressions.",
            ReferenceGraphHistory.message("duplicate", duplicate.entries, 1),
        )
    }

    @Test
    fun `image calibration follows the two point placement and refusals`() {
        val defaults = ReferenceGraphImage.normalize(null)
        assertEquals(0.45, defaults.opacity, 0.0)
        assertEquals(ReferenceGraphImage.Point(0.0, 0.0, -10.0, 10.0), defaults.pointA)
        assertEquals(ReferenceGraphImage.Point(1.0, 1.0, 10.0, -10.0), defaults.pointB)
        assertEquals(1.0, ReferenceGraphImage.normalizeOpacity(4.0), 0.0)
        assertEquals(0.0, ReferenceGraphImage.normalizeOpacity(-2.0), 0.0)

        val placed = ReferenceGraphImage.placement(defaults)
        assertTrue(placed.ok)
        assertEquals(-10.0, placed.x0, 1e-12)
        assertEquals(10.0, placed.y0, 1e-12)
        assertEquals(20.0, placed.scaleX, 1e-12)
        assertEquals(-20.0, placed.scaleY, 1e-12)

        val rect = ReferenceGraphImage.rectPixels(
            defaults,
            ReferenceGraph.GraphView(-10.0, 10.0, -10.0, 10.0),
            400.0,
            320.0,
        )
        assertTrue(rect.ok)
        assertEquals(0.0, rect.left, 1e-12)
        assertEquals(0.0, rect.top, 1e-12)
        assertEquals(400.0, rect.width, 1e-12)
        assertEquals(320.0, rect.height, 1e-12)

        val sameAcross = defaults.copy(pointB = defaults.pointB.copy(imageX = 0.0))
        assertEquals(
            "The two calibration points must differ in their image across positions.",
            ReferenceGraphImage.placement(sameAcross).message,
        )
        val outside = defaults.copy(pointA = defaults.pointA.copy(imageX = 1.2))
        assertEquals(
            "Image point 1 must sit between 0 and 1 across and down.",
            ReferenceGraphImage.placement(outside).message,
        )
        assertEquals(
            "Background image diagram.png calibrated with image point 1 at graph (-10, 10) " +
                "and image point 2 at graph (10, -10).",
            ReferenceGraphImage.summary(defaults.copy(path = "diagram.png")),
        )
        assertEquals("", ReferenceGraphImage.summary(defaults))
    }

    @Test
    fun `CSV escapes commas quotes and line breaks and skips blank rows`() {
        assertEquals("\"a,b\"", ReferenceGraphExport.csvCell("a,b"))
        assertEquals("\"say \"\"hi\"\"\"", ReferenceGraphExport.csvCell("say \"hi\""))
        assertEquals("\"line\nbreak\"", ReferenceGraphExport.csvCell("line\nbreak"))
        val headers = listOf("x", "a,b")
        val rows = listOf(
            mapOf("x" to "1", "a,b" to "2"),
            mapOf("x" to "", "a,b" to ""),
            mapOf("x" to "3", "a,b" to "say \"hi\""),
        )
        assertEquals(
            "x,\"a,b\"\n1,2\n3,\"say \"\"hi\"\"\"",
            ReferenceGraphExport.tableCsv(rows, headers),
        )
        assertEquals("", ReferenceGraphExport.tableCsv(emptyList(), headers))
    }

    @Test
    fun `expression text and filenames match the plugin`() {
        val entries = listOf(Entry(folder = "A"), Entry("sin(x)"), Entry(""), Entry("x^2", hidden = true))
        assertEquals("sin(x)\nx^2", ReferenceGraphExport.expressionsText(entries))
        assertTrue(
            Regex("^graph-\\d{8}-\\d{6}\\.png$")
                .matches(ReferenceGraphExport.fileName("graph", Date(), "png")),
        )
        assertEquals(1.0, ReferenceGraphExport.exportScale(0.5), 1e-12)
        assertEquals(3.0, ReferenceGraphExport.exportScale(4.0), 1e-12)
        assertEquals(2.5, ReferenceGraphExport.exportScale(2.5), 1e-12)
        assertEquals(1.0, ReferenceGraphExport.exportScale(Double.NaN), 1e-12)
    }

    @Test
    fun `export plan uses width by 320 logical pixels and refuses over budget`() {
        val normal = ReferenceGraphExport.plan(400.0, 320.0, 2.5)
        assertTrue(normal.ok)
        assertEquals(1000, normal.width)
        assertEquals(800, normal.height)
        assertEquals(800_000L, normal.pixels)
        val tooBig = ReferenceGraphExport.plan(4000.0, 1000.0, 3.0)
        assertFalse(tooBig.ok)
        assertTrue(tooBig.message.contains("12,000,000-pixel local budget") || tooBig.message.contains("12000000"))
        assertFalse(ReferenceGraphExport.plan(0.0, 320.0, 1.0).ok)
    }

    @Test
    fun `drawable content requires an actual row or data point`() {
        val empty = ReferenceGraph.buildGraph(emptyList(), ReferenceGraph.DEFAULT_VIEW, samples = 10)
        assertFalse(ReferenceGraphExport.hasDrawableContent(empty))
        assertTrue(ReferenceGraphExport.hasDrawableContent(empty, complexImage = true))
        val explicit = ReferenceGraph.buildGraph(listOf("sin(x)"), ReferenceGraph.DEFAULT_VIEW, samples = 10)
        assertTrue(ReferenceGraphExport.hasDrawableContent(explicit))
    }

    @Test
    fun `print sheet escapes text and refuses an empty graph or missing image`() {
        val table = ReferenceGraphTable.TableExport(
            listOf("a\"b"),
            listOf(mapOf("a\"b" to "<1>")),
        )
        val built = ReferenceGraphExport.printDocument(
            title = "Graph <test>",
            imageDataUrl = "data:image/png;base64,AAAA",
            expressions = listOf("sin(x)", "<x>", "  "),
            view = ReferenceGraph.DEFAULT_VIEW,
            table = table,
            regression = ReferenceGraphTable.RegressionSelection("x", "y"),
        )
        assertTrue(built.ok)
        assertEquals("Graph <test>", built.title)
        assertEquals(2, built.expressions)
        assertEquals(1, built.columns)
        assertEquals(1, built.rows)
        assertTrue(built.html.contains("<h1>Graph &lt;test&gt;</h1>"))
        assertTrue(built.html.contains("<li>&lt;x&gt;</li>"))
        assertTrue(built.html.contains("<th>a&quot;b</th>"))
        assertTrue(built.html.contains("<td>&lt;1&gt;</td>"))
        assertTrue(built.html.contains("Regression uses x and y."))
        assertEquals(
            "Print sheet with the graph image, 2 expressions and a 1-column table with 1 row.",
            ReferenceGraphExport.printSummary(listOf("sin(x)", "<x>"), table),
        )
        assertEquals(
            "empty",
            ReferenceGraphExport.printDocument("Graph", "data:image/png;base64,AAAA", emptyList(), ReferenceGraph.DEFAULT_VIEW, table).reason,
        )
        assertEquals(
            "canvas",
            ReferenceGraphExport.printDocument("Graph", "", listOf("sin(x)"), ReferenceGraph.DEFAULT_VIEW, table).reason,
        )
    }

    @Test
    fun `print sheet limits expressions table rows and title`() {
        val table = ReferenceGraphTable.TableExport(
            listOf("x", "y"),
            (0 until 600).map { mapOf("x" to "$it", "y" to "2") },
        )
        val built = ReferenceGraphExport.printDocument(
            title = "T".repeat(200),
            imageDataUrl = "data:image/png;base64,AAAA",
            expressions = (0 until 250).map { "x+$it" },
            view = ReferenceGraph.DEFAULT_VIEW,
            table = table,
        )
        assertTrue(built.ok)
        assertEquals(120, built.title.length)
        assertEquals(200, built.expressions)
        assertEquals(500, built.rows)
    }
}
