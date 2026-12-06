package com.mcq_tracker.domain

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Port of `src/graph-export.js` and `src/graph-print.js`. The drawing stays in
 * the view; these functions own CSV text, names, the export scale/pixel budget
 * and the self-contained print sheet.
 */
object ReferenceGraphExport {
    const val MAX_EXPRESSIONS = 200
    const val MAX_TABLE_ROWS = 500
    const val MAX_TITLE = 120
    const val MAX_EXPORT_PIXELS = 12_000_000

    data class Plan(
        val ok: Boolean,
        val width: Int = 0,
        val height: Int = 0,
        val scale: Double = 1.0,
        val pixels: Long = 0,
        val message: String = "",
    )

    data class PrintResult(
        val ok: Boolean,
        val html: String = "",
        val title: String = "",
        val expressions: Int = 0,
        val columns: Int = 0,
        val rows: Int = 0,
        val reason: String = "",
        val message: String = "",
    )

    private val HTML_ESCAPES = mapOf(
        '&' to "&amp;",
        '<' to "&lt;",
        '>' to "&gt;",
        '"' to "&quot;",
        '\'' to "&#39;",
    )

    fun escapeHtml(value: String?): String =
        (value ?: "").map { HTML_ESCAPES[it] ?: it.toString() }.joinToString("")

    /** One CSV field: quoted only when it contains a comma, a quote or a line break. */
    fun csvCell(value: String?): String {
        val text = value ?: ""
        return if (text.any { it == '"' || it == ',' || it == '\n' || it == '\r' }) {
            "\"" + text.replace("\"", "\"\"") + "\""
        } else {
            text
        }
    }

    /** Exactly the table's strings, in table order; a fully blank row is skipped. */
    fun tableCsv(rows: List<Map<String, String>>, headers: List<String>): String {
        val names = if (headers.isNotEmpty()) headers.map { it } else listOf("x", "y")
        val filled = rows.filter { row -> names.any { (row[it] ?: "").isNotEmpty() } }
        if (filled.isEmpty()) return ""
        val lines = mutableListOf(names.joinToString(",") { csvCell(it) })
        for (row in filled) lines += names.joinToString(",") { csvCell(row[it]) }
        return lines.joinToString("\n")
    }

    /** The non-blank expression rows' source text, one per line, in list order. */
    fun expressionsText(entries: List<ReferenceGraphFolders.Entry>): String =
        entries.map { if (it.isFolder) "" else it.text }
            .filter { it.isNotBlank() }
            .joinToString("\n")

    /** The device pixel ratio, bounded so a huge ratio cannot exhaust memory. */
    fun exportScale(ratio: Double?): Double =
        (ratio?.takeIf { it.isFinite() } ?: 1.0).coerceIn(1.0, 3.0)

    /**
     * The plugin paints a canvas of the graph's width × 320 logical pixels at
     * [exportScale]. Android refuses a bitmap above the local pixel budget rather
     * than freezing on it and reports the exact size that was too large.
     */
    fun plan(logicalWidth: Double, logicalHeight: Double, ratio: Double?): Plan {
        if (!logicalWidth.isFinite() || !logicalHeight.isFinite() || logicalWidth <= 0 || logicalHeight <= 0) {
            return Plan(false, message = "The graph has no drawable size to export.")
        }
        val scale = exportScale(ratio)
        val width = (logicalWidth * scale).roundToInt().coerceAtLeast(1)
        val height = (logicalHeight * scale).roundToInt().coerceAtLeast(1)
        val pixels = width.toLong() * height.toLong()
        if (pixels > MAX_EXPORT_PIXELS) {
            return Plan(
                false,
                width,
                height,
                scale,
                pixels,
                "This export would be $width × $height ($pixels pixels), above the " +
                    "$MAX_EXPORT_PIXELS-pixel local budget. Rotate to a narrower window or lower the display scale.",
            )
        }
        return Plan(true, width, height, scale, pixels)
    }

    /** A collision-free name such as graph-20261102-220509.png. */
    fun fileName(prefix: String, moment: Date, extension: String): String {
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(moment)
        return "$prefix-$stamp.$extension"
    }

    /** Whether anything was actually drawn: samples, segments, markers, polygons, regions or data. */
    fun hasDrawableContent(built: ReferenceGraph.Built?, complexImage: Boolean = false): Boolean {
        val graph = built ?: return complexImage
        val drawn = graph.rows.any { row ->
            row.points.any { it.y != null && it.y.isFinite() } ||
                row.segments.isNotEmpty() ||
                row.markers.isNotEmpty() ||
                row.polygon.isNotEmpty() ||
                row.region != null
        }
        return drawn || graph.data.isNotEmpty() || complexImage
    }

    fun printSummary(expressions: List<String>, table: ReferenceGraphTable.TableExport): String {
        val count = cleanExpressions(expressions).size
        val clean = cleanTable(table)
        val expressionText = if (count > 0) "$count expression${if (count == 1) "" else "s"}" else "no expressions"
        val tableText = if (clean.headers.isNotEmpty()) {
            " and a ${clean.headers.size}-column table with ${clean.rows.size} " +
                "row${if (clean.rows.size == 1) "" else "s"}"
        } else {
            ""
        }
        return "Print sheet with the graph image, $expressionText$tableText."
    }

    private fun cleanTitle(value: String?): String =
        (value ?: "").replace(Regex("\\s+"), " ").trim().take(MAX_TITLE)

    private fun cleanExpressions(values: List<String>): List<String> =
        values.map { it.trim() }.filter { it.isNotEmpty() }.take(MAX_EXPRESSIONS)

    private fun cleanTable(table: ReferenceGraphTable.TableExport): ReferenceGraphTable.TableExport {
        val headers = table.headers.map { it.trim() }.filter { it.isNotEmpty() }
        if (headers.isEmpty()) return ReferenceGraphTable.TableExport(emptyList(), emptyList())
        val rows = table.rows.take(MAX_TABLE_ROWS).map { row ->
            headers.associateWith { row[it] ?: "" }
        }
        return ReferenceGraphTable.TableExport(headers, rows)
    }

    private fun formatBound(value: Double): String {
        if (!value.isFinite()) return "—"
        val rounded = BigDecimal(value).round(MathContext(8, RoundingMode.HALF_UP)).toDouble()
        return ReferenceGraph.jsNumberToString(rounded)
    }

    /**
     * Assemble the plugin's complete print sheet. [imageDataUrl] must already be
     * a PNG or JPEG data URL painted by the existing graph renderer.
     */
    fun printDocument(
        title: String?,
        imageDataUrl: String,
        expressions: List<String>,
        view: ReferenceGraph.GraphView,
        table: ReferenceGraphTable.TableExport,
        regression: ReferenceGraphTable.RegressionSelection? = null,
    ): PrintResult {
        val cleanExpressions = cleanExpressions(expressions)
        if (cleanExpressions.isEmpty()) {
            return PrintResult(
                false,
                reason = "empty",
                message = "Add an expression before printing the graph.",
            )
        }
        val image = imageDataUrl.trim()
        if (!Regex("^data:image/(?:png|jpeg);base64,[A-Za-z0-9+/=]+$").matches(image)) {
            return PrintResult(
                false,
                reason = "canvas",
                message = "The graph image could not be prepared for printing.",
            )
        }
        val clean = cleanTable(table)
        val documentTitle = cleanTitle(title).ifEmpty { "Graph" }
        val bounds = "x from ${formatBound(view.xMin)} to ${formatBound(view.xMax)}, " +
            "y from ${formatBound(view.yMin)} to ${formatBound(view.yMax)}."
        val pair = if (regression?.x != null && regression.y != null) {
            " Regression uses ${escapeHtml(regression.x)} and ${escapeHtml(regression.y)}."
        } else {
            ""
        }
        val expressionItems = cleanExpressions.joinToString("\n        ") { "<li>${escapeHtml(it)}</li>" }
        val tableHtml = if (clean.headers.isEmpty()) {
            ""
        } else {
            val head = clean.headers.joinToString("") { "<th>${escapeHtml(it)}</th>" }
            val body = clean.rows.joinToString("\n") { row ->
                "          <tr>" + clean.headers.joinToString("") { "<td>${escapeHtml(row[it])}</td>" } + "</tr>"
            }
            "\n      <h2>Data table</h2>\n      <table>\n        <thead><tr>$head</tr></thead>\n" +
                "        <tbody>\n$body\n        </tbody>\n      </table>"
        }
        val summary = printSummary(expressions, clean)
        val html = """<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8">
<title>${escapeHtml(documentTitle)}</title>
<style>${PRINT_STYLES}</style>
</head>
<body>
  <header>
    <h1>${escapeHtml(documentTitle)}</h1>
    <p class="meta">Window: ${escapeHtml(bounds)}</p>
    <p class="meta">${escapeHtml(summary)}$pair</p>
  </header>
  <figure>
    <img src="${escapeHtml(image)}" alt="${escapeHtml(
            "Graph of ${cleanExpressions.size} expression${if (cleanExpressions.size == 1) "" else "s"}"
        )}">
    <figcaption>${escapeHtml(bounds)}</figcaption>
  </figure>
  <h2>Expressions</h2>
  <ol>
        $expressionItems
  </ol>$tableHtml
  <footer>Exported from MCQ Tracker. Everything in this sheet was drawn and computed locally.</footer>
</body>
</html>"""
        return PrintResult(
            true,
            html,
            documentTitle,
            cleanExpressions.size,
            clean.headers.size,
            clean.rows.size,
        )
    }

    val PRINT_STYLES: String = """
@page { margin: 16mm; }
* { box-sizing: border-box; }
html { background: #ffffff; }
body {
  background: #ffffff;
  color: #111111;
  font-family: Georgia, "Times New Roman", serif;
  font-size: 12pt;
  line-height: 1.45;
  margin: 0 auto;
  max-width: 170mm;
  padding: 12mm 6mm;
}
header { border-bottom: 1.5pt solid #111111; margin-bottom: 8mm; padding-bottom: 3mm; }
h1 { font-size: 20pt; margin: 0 0 2mm; }
h2 { font-size: 13pt; margin: 8mm 0 3mm; }
p { margin: 0 0 2mm; }
.meta { color: #444444; font-size: 10pt; }
figure { margin: 0; page-break-inside: avoid; }
figure img { border: 0.75pt solid #333333; display: block; height: auto; max-width: 100%; width: 100%; }
figcaption { color: #444444; font-size: 9.5pt; margin-top: 2mm; }
ol, table { margin: 0; }
ol { padding-left: 7mm; }
ol li { font-family: "Courier New", monospace; font-size: 10.5pt; margin-bottom: 1.5mm; }
table { border-collapse: collapse; font-size: 10pt; width: 100%; }
th, td { border: 0.5pt solid #777777; padding: 1.5mm 2mm; text-align: left; }
th { background: #eeeeee; font-weight: bold; }
tbody tr:nth-child(even) { background: #f7f7f7; }
footer { border-top: 0.5pt solid #999999; color: #555555; font-size: 9pt; margin-top: 10mm; padding-top: 2mm; }
@media print {
  body { max-width: none; padding: 0; }
  a { color: inherit; text-decoration: none; }
  figure, table, ol { page-break-inside: avoid; }
}
"""
}
