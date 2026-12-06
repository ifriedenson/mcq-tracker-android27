package com.mcq_tracker.domain

/** Port of the label/link half of `src/provenance.js` used by the results CSV. */
object SourceRef {
    /** Strips wiki brackets, an alias, a heading and surrounding slashes. */
    fun cleanPath(value: String): String {
        var text = value.trim()
        val wiki = Regex("^\\[\\[([^\\]]+)\\]\\]$").find(text)
        if (wiki != null) text = wiki.groupValues[1].split("|")[0]
        text = text.split("|")[0].split("#")[0].trim()
        return text.replace("\\", "/").trimStart('/').trimEnd('/')
    }

    fun normalizePage(value: String): String {
        val text = value.trim().replace(Regex("^page\\s*", RegexOption.IGNORE_CASE), "")
        if (text.isEmpty()) return ""
        val match = Regex("^(\\d+)(?:\\s*[-–—]\\s*(\\d+))?$").find(text)
        if (match != null) {
            val a = match.groupValues[1].toInt()
            val bText = match.groupValues[2]
            if (bText.isEmpty()) return if (a >= 1) a.toString() else ""
            val b = bText.toInt()
            return if (a >= 1 && b >= a) "$a-$b" else if (a >= 1) a.toString() else ""
        }
        return text.take(40)
    }

    fun headingPart(value: String): String =
        value.trim().replace(Regex("^#+\\s*"), "").replace("|", "-")

    /** `page` wins over `heading` for PDFs, as in `sourceTarget`. */
    fun target(path: String, page: String, heading: String): String {
        val clean = cleanPath(path)
        if (clean.isEmpty()) return ""
        val normalizedPage = normalizePage(page)
        val normalizedHeading = headingPart(heading)
        if (normalizedPage.isNotEmpty() && clean.endsWith(".pdf", ignoreCase = true)) {
            return "$clean#page=$normalizedPage"
        }
        if (normalizedHeading.isNotEmpty()) return "$clean#$normalizedHeading"
        return clean
    }

    fun link(path: String, page: String, heading: String): String {
        val target = target(path, page, heading)
        return if (target.isEmpty()) "" else "[[$target]]"
    }

    fun label(path: String): String =
        cleanPath(path).split("/").lastOrNull().orEmpty().ifEmpty { "source" }
}
