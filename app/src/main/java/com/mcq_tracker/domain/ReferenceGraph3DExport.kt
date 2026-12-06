package com.mcq_tracker.domain

/** Port of `src/graph-3d-export.js`, the self-contained printable 3D sheet. */
object ReferenceGraph3DExport {
    data class PrintResult(val ok: Boolean, val html: String = "", val expressions: List<String> = emptyList(), val message: String = "", val reason: String = "")

    fun printSummary(curves: Int, points: Int): String =
        "3D view with $curves curve${if (curves == 1) "" else "s"} and $points point${if (points == 1) "" else "s"}."

    fun printDocument(
        dataUrl: String,
        expressions: List<String>,
        summary: String? = null,
        title: String = "MCQ Tracker 3D view",
    ): PrintResult {
        if (!Regex("^data:image/(png|jpeg);base64,", RegexOption.IGNORE_CASE).containsMatchIn(dataUrl)) {
            return PrintResult(false, message = "The 3D canvas did not produce an image to print.", reason = "canvas")
        }
        val cleanExpressions = expressions.map { it.trim() }.filter { it.isNotEmpty() }
        if (cleanExpressions.isEmpty()) {
            return PrintResult(false, message = "Add a surface or curve before printing the 3D view.", reason = "empty")
        }
        val safeSummary = summary ?: printSummary(0, 0)
        val list = cleanExpressions.joinToString("") { "<li><code>${escapeHtml(it)}</code></li>" }
        val html = """<!doctype html>
<html lang="en"><head><meta charset="utf-8"><title>${escapeHtml(title)}</title>
<style>
@page { margin: 16mm; }
body { color: #111; font: 13px/1.5 -apple-system, BlinkMacSystemFont, "Segoe UI", sans-serif; margin: 0; }
h1 { font-size: 20px; margin: 0 0 4px; }
p { margin: 0 0 12px; color: #444; }
img { display: block; max-width: 100%; height: auto; border: 1px solid #ddd; background: #fff; }
ul { margin: 12px 0 0; padding-left: 20px; }
code { font: 12px/1.5 ui-monospace, SFMono-Regular, Menlo, monospace; white-space: pre-wrap; }
@media print { body { margin: 0; } }
</style></head><body>
<h1>${escapeHtml(title)}</h1>
<p>${escapeHtml(safeSummary)}</p>
<img src="${escapeHtml(dataUrl)}" alt="Rendered 3D scene">
<ul>$list</ul>
</body></html>"""
        return PrintResult(true, html = html, expressions = cleanExpressions)
    }

    fun escapeHtml(text: String): String = text
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&#39;")
}
