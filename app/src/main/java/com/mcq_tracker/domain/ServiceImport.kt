package com.mcq_tracker.domain

import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Local port of the plugin's `src/service-import.js`.
 *
 * Every export is untrusted text: parsing is bounded and refuses clearly
 * instead of guessing. This file turns an export into records
 * `{title, body, tags, created, service, url}`, writes one Markdown note per
 * record and resolves file-name collisions. It never touches the network and
 * never invents an external service.
 */
object ServiceImport {
    const val MAX_NOTES = 500
    const val MAX_TITLE = 200
    const val MAX_BODY = 200_000
    const val MAX_TAGS = 60
    const val MAX_TAG = 40
    private const val MAX_FILE_NAME = 120

    val SERVICES = linkedMapOf(
        "evernote" to "Evernote",
        "keep" to "Google Keep",
        "airtable" to "Airtable",
        "notion" to "Notion",
        "bear" to "Bear",
        "roam" to "Roam",
        "database" to "Airtable or Notion CSV"
    )

    private val TITLE_COLUMNS = listOf("name", "title", "page", "item", "note")
    private val TAG_COLUMNS = listOf("tags", "tag", "labels", "label")
    private val DATE_COLUMNS = listOf("created", "created time", "created at", "creation date", "date")
    private val NOT_TITLE_COLUMNS = setOf("id", "url", "link", "last edited time", "last edited", "edited")

    data class Record(
        val title: String,
        val body: String,
        val tags: List<String>,
        val created: String,
        val service: String,
        val url: String
    )

    data class Detection(
        val ok: Boolean,
        val kind: String = "",
        val service: String = "",
        val label: String = "",
        val error: String = ""
    )

    data class Parsed(
        val ok: Boolean,
        val kind: String = "",
        val service: String = "",
        val records: List<Record> = emptyList(),
        val total: Int = 0,
        val skipped: Int = 0,
        val error: String = ""
    )

    private data class PartialParse(
        val records: List<Record> = emptyList(),
        val skipped: Int = 0,
        val total: Int = 0,
        val error: String = ""
    )

    private fun str(value: Any?): String = when (value) {
        null, JSONObject.NULL -> ""
        else -> value.toString()
    }

    /* ------------------------------------------------------------ helpers */

    fun decodeEntities(text: String): String {
        var out = text.replace(Regex("<!\\[CDATA\\[([\\s\\S]*?)]]>"), "$1")
        out = out.replace(Regex("&#x([0-9a-f]+);", RegexOption.IGNORE_CASE)) { match ->
            val code = match.groupValues[1].toIntOrNull(16)
            if (code == null || code !in 0..0x10FFFF) "" else String(Character.toChars(code))
        }
        out = out.replace(Regex("&#(\\d+);")) { match ->
            val code = match.groupValues[1].toIntOrNull()
            if (code == null || code !in 0..0x10FFFF) "" else String(Character.toChars(code))
        }
        return out.replace(Regex("&(lt|gt|amp|quot|apos|nbsp);", RegexOption.IGNORE_CASE)) { match ->
            when (match.groupValues[1].lowercase(Locale.ROOT)) {
                "lt" -> "<"
                "gt" -> ">"
                "amp" -> "&"
                "quot" -> "\""
                "apos" -> "'"
                else -> " "
            }
        }
    }

    /** Plain text from exported HTML: block tags become blank lines. */
    fun htmlToText(html: String): String {
        var text = html
            .replace(Regex("<script[\\s\\S]*?</script>", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("<style[\\s\\S]*?</style>", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("<!--[\\s\\S]*?-->"), " ")
            .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("</(p|div|li|h[1-6]|blockquote|en-note|tr)>", RegexOption.IGNORE_CASE), "\n\n")
            .replace(Regex("<li[^>]*>", RegexOption.IGNORE_CASE), "- ")
            .replace(Regex("<[^>]+>"), " ")
        text = decodeEntities(text)
        return text
            .replace(Regex("\\r\\n?"), "\n")
            .replace(Regex("[ \\t\\u00a0]+"), " ")
            .replace(Regex(" *\\n *"), "\n")
            .replace(Regex("\\n{3,}"), "\n\n")
            .trim()
    }

    /** Tags: lower-case, hash-free, punctuation-safe, unique and bounded. */
    fun normalizeTags(value: Any?): List<String> {
        val list: List<Any?> = when (value) {
            is JSONArray -> (0 until value.length()).map { value.opt(it) }
            is Collection<*> -> value.toList()
            else -> str(value).split(Regex("[,;#\\n]+"))
        }
        val out = mutableListOf<String>()
        for (raw in list) {
            val tag = str(raw)
                .trim()
                .replace(Regex("^#+"), "")
                .replace(Regex("[^A-Za-z0-9/_-]+"), "-")
                .replace(Regex("^-+|-+$"), "")
                .lowercase(Locale.ROOT)
                .take(MAX_TAG)
            if (tag.isNotEmpty() && tag !in out) out += tag
            if (out.size >= MAX_TAGS) break
        }
        return out
    }

    fun cleanTitle(value: Any?, fallback: String = ""): String {
        val text = str(value).replace(Regex("[*_`>]"), " ").replace(Regex("\\s+"), " ").trim()
        return (text.ifEmpty { fallback }.ifEmpty { "Untitled note" }).take(MAX_TITLE)
    }

    fun titleFromBody(body: String, fallback: String = ""): String {
        val line = body.split("\n")
            .map { it.replace(Regex("^[#>\\-*\\s]+"), "").trim() }
            .firstOrNull { it.isNotEmpty() }
            .orEmpty()
        return cleanTitle(line, fallback)
    }

    fun clampBody(value: Any?): String = str(value)
        .replace(Regex("\\r\\n?"), "\n")
        .replace(Regex("\\n{3,}"), "\n\n")
        .trim()
        .take(MAX_BODY)

    /** `20260201T101500Z` (Evernote) -> `2026-02-01T10:15:00Z`. */
    fun evernoteDate(value: String): String {
        val match = Regex("^(\\d{4})(\\d{2})(\\d{2})T(\\d{2})(\\d{2})(\\d{2})Z$")
            .find(value.trim()) ?: return ""
        val group = match.groupValues
        return "${group[1]}-${group[2]}-${group[3]}T${group[4]}:${group[5]}:${group[6]}Z"
    }

    fun isoFrom(value: Any?): String {
        val text = str(value).trim()
        if (text.isEmpty()) return ""
        val direct = Regex("^(\\d{4}-\\d{2}-\\d{2})(?:[T ](\\d{2}:\\d{2}(?::\\d{2})?)(?:\\.\\d+)?Z?)?$")
            .find(text)
        if (direct != null) {
            val date = direct.groupValues[1]
            val time = direct.groupValues[2]
            return if (time.isEmpty()) date else "${date}T${if (time.length == 5) "$time:00" else time}Z"
        }
        return runCatching {
            val parsed = OffsetDateTime.parse(text)
            parsed.withOffsetSameInstant(ZoneOffset.UTC).format(DateTimeFormatter.ISO_INSTANT)
        }.getOrElse {
            runCatching {
                Instant.parse(text).toString().replace(Regex("\\.\\d{3}Z$"), "Z")
            }.getOrDefault("")
        }
    }

    /** Google Keep's microseconds and Roam's milliseconds. */
    fun isoFromEpoch(value: Any?): String {
        val number = when (value) {
            is Number -> value.toDouble()
            else -> str(value).toDoubleOrNull() ?: return ""
        }
        if (!number.isFinite() || number <= 0) return ""
        val ms = if (number > 1e14) Math.round(number / 1000) else Math.round(number)
        return runCatching {
            Instant.ofEpochMilli(ms).toString().replace(Regex("\\.\\d{3}Z$"), "Z")
        }.getOrDefault("")
    }

    private fun serviceOf(kind: String): String = SERVICES[kind] ?: "Export"

    /* ------------------------------------------------------------ Evernote */

    fun parseEvernote(text: String): Parsed {
        if (!Regex("<en-export[\\s>]", RegexOption.IGNORE_CASE).containsMatchIn(text) &&
            !Regex("<note[\\s>]", RegexOption.IGNORE_CASE).containsMatchIn(text)
        ) {
            return Parsed(
                ok = false,
                error = "That file is not an Evernote .enex export: it has no <en-export> notes."
            )
        }
        val records = mutableListOf<Record>()
        var skipped = 0
        Regex("<note>([\\s\\S]*?)</note>", RegexOption.IGNORE_CASE).findAll(text).forEach { match ->
            if (records.size >= MAX_NOTES) return@forEach
            val block = match.groupValues[1]
            val titleMatch = Regex("<title>([\\s\\S]*?)</title>", RegexOption.IGNORE_CASE).find(block)
            val contentMatch = Regex("<content>([\\s\\S]*?)</content>", RegexOption.IGNORE_CASE).find(block)
            val created = evernoteDate(
                Regex("<created>([\\s\\S]*?)</created>", RegexOption.IGNORE_CASE).find(block)?.groupValues?.get(1).orEmpty()
            )
            val tags = Regex("<tag>([\\s\\S]*?)</tag>", RegexOption.IGNORE_CASE).findAll(block)
                .map { decodeEntities(it.groupValues[1]) }.toList()
            val url = decodeEntities(
                Regex("<source-url>([\\s\\S]*?)</source-url>", RegexOption.IGNORE_CASE).find(block)?.groupValues?.get(1).orEmpty()
            )
            val raw = contentMatch?.groupValues?.get(1)
                ?.replace(Regex("<!\\[CDATA\\[([\\s\\S]*?)]]>"), "$1").orEmpty()
            val body = if (raw.isNotEmpty()) htmlToText(raw) else ""
            if (body.isEmpty() && titleMatch == null) {
                skipped += 1
                return@forEach
            }
            records += Record(
                title = cleanTitle(
                    titleMatch?.let { decodeEntities(it.groupValues[1]) },
                    titleFromBody(body)
                ),
                body = clampBody(body),
                tags = normalizeTags(tags),
                created = created,
                service = "Evernote",
                url = url
            )
        }
        if (records.isEmpty()) return Parsed(
            ok = false,
            error = "That Evernote export contains no notes with a title or body."
        )
        return Parsed(
            ok = true,
            service = "Evernote",
            records = records,
            total = records.size + skipped,
            skipped = skipped
        )
    }

    /* ------------------------------------------------------------ Keep */

    private fun keepBody(note: JSONObject): String {
        val parts = mutableListOf<String>()
        val text = clampBody(note.opt("textContent"))
        if (text.isNotEmpty()) parts += text
        val items = note.optJSONArray("listContent")
        if (items != null && items.length() > 0) {
            val lines = (0 until items.length()).mapNotNull { index ->
                val item = items.optJSONObject(index) ?: return@mapNotNull null
                val check = if (item.optBoolean("isChecked")) "[x]" else "[ ]"
                "- $check ${str(item.opt("text")).trim()}"
            }.filter { it.trim() != "- [ ]" }
            if (lines.isNotEmpty()) parts += lines.joinToString("\n")
        }
        return parts.joinToString("\n\n")
    }

    fun parseKeepJson(text: String): Parsed {
        val data = try {
            JSONObject.wrap(org.json.JSONTokener(text).nextValue())
        } catch (e: Exception) {
            return Parsed(ok = false, error = "That Google Keep export is not valid JSON.")
        }
        val list = when (data) {
            is JSONArray -> data
            is JSONObject -> data.optJSONArray("notes")
            else -> null
        } ?: return Parsed(ok = false, error = "That Google Keep JSON is not a list of notes.")
        val records = mutableListOf<Record>()
        var skipped = 0
        for (index in 0 until list.length()) {
            if (records.size >= MAX_NOTES) break
            val note = list.optJSONObject(index) ?: continue
            if (note.optBoolean("isTrashed")) {
                skipped += 1
                continue
            }
            val body = keepBody(note)
            val labels: Any? = note.opt("labels")?.let { raw ->
                if (raw is JSONArray) {
                    (0 until raw.length()).map { at ->
                        val label = raw.opt(at)
                        if (label is JSONObject) label.opt("name") else label
                    }
                } else raw
            }
            if (body.isEmpty() && str(note.opt("title")).trim().isEmpty()) {
                skipped += 1
                continue
            }
            records += Record(
                title = cleanTitle(note.opt("title"), titleFromBody(body)),
                body = clampBody(body),
                tags = normalizeTags(labels),
                created = isoFromEpoch(note.opt("createdTimestampUsec")),
                service = "Google Keep",
                url = ""
            )
        }
        if (records.isEmpty()) return Parsed(
            ok = false,
            error = "That Google Keep export contains no notes (archived and trashed notes are skipped)."
        )
        return Parsed(
            ok = true,
            service = "Google Keep",
            records = records,
            total = records.size + skipped,
            skipped = skipped
        )
    }

    fun parseKeepHtml(text: String): Parsed {
        val content = Regex(
            "<div[^>]*class=\"[^\"]*\\bcontent\\b[^\"]*\"[^>]*>([\\s\\S]*?)</div>\\s*(?:<ul|<div[^>]*class=\"[^\"]*chips|</body|$)",
            RegexOption.IGNORE_CASE
        ).find(text) ?: Regex("<body[^>]*>([\\s\\S]*?)</body>", RegexOption.IGNORE_CASE).find(text)
        val body = content?.let { htmlToText(it.groupValues[1]) }.orEmpty()
        val titleMatch = Regex(
            "<h1[^>]*class=\"[^\"]*\\btitle\\b[^\"]*\"[^>]*>([\\s\\S]*?)</h1>",
            RegexOption.IGNORE_CASE
        ).find(text)
        val labels = Regex(
            "<ul[^>]*class=\"[^\"]*\\blabels\\b[^\"]*\"[^>]*>([\\s\\S]*?)</ul>",
            RegexOption.IGNORE_CASE
        ).find(text)?.groupValues?.get(1)?.let { block ->
            Regex("<li[^>]*>([\\s\\S]*?)</li>", RegexOption.IGNORE_CASE).findAll(block)
                .map { htmlToText(it.groupValues[1]) }.toList()
        }.orEmpty()
        if (body.isEmpty() && titleMatch == null) {
            return Parsed(ok = false, error = "That Google Keep HTML page has no note content.")
        }
        return Parsed(
            ok = true,
            service = "Google Keep",
            records = listOf(
                Record(
                    title = cleanTitle(titleMatch?.let { htmlToText(it.groupValues[1]) }, titleFromBody(body)),
                    body = clampBody(body),
                    tags = normalizeTags(labels),
                    created = "",
                    service = "Google Keep",
                    url = ""
                )
            ),
            total = 1
        )
    }

    /* ------------------------------------------------------------ CSV */

    /** Quoted CSV/TSV: `""` is one quote; commas and newlines may sit inside a field. */
    fun parseCsv(text: String, delimiter: Char? = null): List<List<String>> {
        val source = text.removePrefix("\uFEFF")
        val split = delimiter ?: if (source.split("\n").firstOrNull()?.contains('\t') == true) '\t' else ','
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val field = StringBuilder()
        var quoted = false
        var index = 0
        while (index < source.length) {
            val ch = source[index]
            if (quoted) {
                if (ch == '"' && index + 1 < source.length && source[index + 1] == '"') {
                    field.append('"')
                    index += 1
                } else if (ch == '"') {
                    quoted = false
                } else {
                    field.append(ch)
                }
                index += 1
                continue
            }
            when {
                ch == '"' && field.isEmpty() -> quoted = true
                ch == split -> {
                    row += field.toString()
                    field.clear()
                }
                ch == '\n' -> {
                    row += field.toString()
                    rows += row
                    row = mutableListOf()
                    field.clear()
                }
                ch != '\r' -> field.append(ch)
            }
            index += 1
        }
        if (field.isNotEmpty() || row.isNotEmpty()) {
            row += field.toString()
            rows += row
        }
        return rows.filter { entry -> entry.any { it.trim().isNotEmpty() } }
    }

    private fun recordFromRow(row: List<String>, columns: List<String>, service: String): Record {
        val lower = columns.map { it.trim().lowercase(Locale.ROOT) }
        fun cell(index: Int): String = if (index in row.indices) row[index].trim() else ""
        fun pick(names: List<String>): String {
            for (name in names) {
                val index = lower.indexOf(name)
                if (index >= 0 && cell(index).isNotEmpty()) return cell(index)
            }
            return ""
        }
        val titleIndex = lower.indexOfFirst { it in TITLE_COLUMNS }
        val title = pick(TITLE_COLUMNS).ifEmpty { row.map { it.trim() }.firstOrNull { it.isNotEmpty() }.orEmpty() }
        val tags = normalizeTags(pick(TAG_COLUMNS))
        val created = isoFrom(pick(DATE_COLUMNS))
        val used = mutableSetOf(
            titleIndex,
            lower.indexOf("tags"),
            lower.indexOf("tag"),
            lower.indexOf("labels"),
            lower.indexOfFirst { it in DATE_COLUMNS }
        )
        val sections = mutableListOf<String>()
        columns.forEachIndexed { index, column ->
            if (index in used || lower[index] in NOT_TITLE_COLUMNS) return@forEachIndexed
            val value = cell(index)
            if (value.isEmpty()) return@forEachIndexed
            sections += "## ${column.trim()}\n$value"
        }
        return Record(
            title = cleanTitle(title, "Untitled record"),
            body = clampBody(sections.joinToString("\n\n")),
            tags = tags,
            created = created,
            service = service,
            url = pick(listOf("url", "link"))
        )
    }

    fun parseDatabaseCsv(text: String, service: String): Parsed {
        val rows = parseCsv(text)
        if (rows.size < 2) return Parsed(
            ok = false,
            error = "That CSV export has no data rows: it needs a header row and at least one record."
        )
        val columns = rows.first()
        val records = rows.drop(1).take(MAX_NOTES).map { recordFromRow(it, columns, service) }
        if (records.isEmpty()) return Parsed(ok = false, error = "That CSV export contains no records.")
        return Parsed(ok = true, service = service, records = records, total = records.size)
    }

    /* ------------------------------------------------------------ Airtable */

    fun parseAirtableJson(text: String): Parsed {
        val data = try {
            org.json.JSONTokener(text).nextValue()
        } catch (e: Exception) {
            return Parsed(ok = false, error = "That Airtable export is not valid JSON.")
        }
        val list = when (data) {
            is JSONArray -> data
            is JSONObject -> data.optJSONArray("records")
            else -> null
        } ?: return Parsed(ok = false, error = "That Airtable JSON is not a list of records.")
        val records = mutableListOf<Record>()
        for (index in 0 until list.length()) {
            if (records.size >= MAX_NOTES) break
            val entry = list.optJSONObject(index) ?: JSONObject()
            val fields = entry.optJSONObject("fields") ?: entry
            val lower = linkedMapOf<String, Any?>()
            fields.keys().forEach { key -> lower[key.lowercase(Locale.ROOT)] = fields.opt(key) }
            fun pick(names: List<String>): String {
                for (name in names) {
                    val value = lower[name]
                    val text = if (value is JSONArray) {
                        (0 until value.length()).map { str(value.opt(it)) }.joinToString(", ")
                    } else {
                        str(value).trim()
                    }
                    if (text.isNotEmpty()) return text
                }
                return ""
            }
            val title = pick(TITLE_COLUMNS).ifEmpty { str(entry.opt("id")).trim() }
            val tags = normalizeTags(pick(TAG_COLUMNS))
            val created = isoFrom(pick(DATE_COLUMNS).ifEmpty { str(entry.opt("createdTime")) })
            val sections = fields.keys().asSequence()
                .filter { key ->
                    val keyLower = key.lowercase(Locale.ROOT)
                    keyLower !in TITLE_COLUMNS && keyLower !in TAG_COLUMNS &&
                        keyLower !in DATE_COLUMNS && keyLower != "id"
                }
                .mapNotNull { key ->
                    val value = fields.opt(key)
                    val text = if (value is JSONArray) {
                        (0 until value.length()).map { str(value.opt(it)) }.joinToString(", ")
                    } else {
                        str(value).trim()
                    }
                    if (text.isEmpty()) null else "## $key\n$text"
                }
                .toList()
            records += Record(
                title = cleanTitle(title, "Untitled record"),
                body = clampBody(sections.joinToString("\n\n")),
                tags = tags,
                created = created,
                service = "Airtable",
                url = pick(listOf("url", "link"))
            )
        }
        if (records.isEmpty()) return Parsed(ok = false, error = "That Airtable export contains no records.")
        return Parsed(ok = true, service = "Airtable", records = records, total = records.size)
    }

    /* ------------------------------------------------------------ Notion */

    fun parseNotionMarkdown(text: String, filename: String): Parsed {
        val source = text.replace(Regex("\\r\\n?"), "\n")
        val heading = Regex("^(#{1,3})[ \\t]+(.+)$", RegexOption.MULTILINE).find(source)
        val title = heading?.groupValues?.get(2)?.trim()
            ?: filename.replace(Regex("\\.md$", RegexOption.IGNORE_CASE), "")
        val lines = source.split("\n")
        val body = if (heading != null) lines.drop(lines.indexOf(heading.value) + 1).joinToString("\n") else source
        val tagLine = Regex("^[ \\t]*tags?[ \\t]*:[ \\t]*(.+)$", setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE))
            .find(body)
        val tags = if (tagLine != null) normalizeTags(tagLine.groupValues[1]) else normalizeTags(
            Regex("(^|\\s)#([A-Za-z0-9/_-]+)").findAll(source)
                .map { it.value.trim() }.toList()
        )
        val cleaned = clampBody(
            body.replace(
                Regex("^[ \\t]*tags?[ \\t]*:.*$", setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE)),
                ""
            )
        )
        return Parsed(
            ok = true,
            service = "Notion",
            records = listOf(
                Record(
                    cleanTitle(title, titleFromBody(cleaned)),
                    cleaned,
                    tags,
                    "",
                    "Notion",
                    ""
                )
            ),
            total = 1
        )
    }

    /* ------------------------------------------------------------ Bear */

    fun parseBearMarkdown(text: String, filename: String): Parsed {
        val source = text.replace(Regex("\\r\\n?"), "\n")
        val heading = Regex("^#[ \\t]+(.+)$", RegexOption.MULTILINE).find(source)
            ?: return Parsed(
                ok = false,
                error = "That file is not a Bear Markdown export: it has no \"# Title\" line."
            )
        val firstLine = heading.groupValues[1]
        val tagPattern = Regex("(^|\\s)#([A-Za-z][A-Za-z0-9/_-]*)")
        val tags = tagPattern.findAll(firstLine).map { it.groupValues[2] }.toList()
        val title = firstLine.replace(tagPattern, "$1").trim()
        val body = source.substring(source.indexOf(heading.value) + heading.value.length)
            .replace(tagPattern, "$1")
            .replace(Regex("[ \\t]+$", RegexOption.MULTILINE), "")
        return Parsed(
            ok = true,
            service = "Bear",
            records = listOf(
                Record(
                    title = cleanTitle(
                        title,
                        filename.replace(Regex("\\.md$", RegexOption.IGNORE_CASE), "").ifEmpty { "Untitled note" }
                    ),
                    body = clampBody(body),
                    tags = normalizeTags(tags),
                    created = "",
                    service = "Bear",
                    url = ""
                )
            ),
            total = 1
        )
    }

    /* ------------------------------------------------------------ Roam */

    private fun roamText(blocks: JSONArray?, depth: Int): String {
        if (blocks == null) return ""
        val lines = mutableListOf<String>()
        for (index in 0 until blocks.length()) {
            val block = blocks.optJSONObject(index) ?: continue
            val text = str(block.opt("string")).trim()
            if (text.isNotEmpty()) lines += "${"  ".repeat(depth)}- $text"
            val children = block.optJSONArray("children")
            if (children != null && children.length() > 0) {
                val inner = roamText(children, depth + 1)
                if (inner.isNotEmpty()) lines += inner
            }
        }
        return lines.joinToString("\n")
    }

    fun parseRoamJson(text: String): Parsed {
        val data = try {
            org.json.JSONTokener(text).nextValue()
        } catch (e: Exception) {
            return Parsed(ok = false, error = "That Roam export is not valid JSON.")
        }
        val list = when (data) {
            is JSONArray -> data
            is JSONObject -> data.optJSONArray("pages")
            else -> null
        } ?: return Parsed(ok = false, error = "That Roam JSON is not a list of pages.")
        val records = mutableListOf<Record>()
        for (index in 0 until list.length()) {
            if (records.size >= MAX_NOTES) break
            val page = list.optJSONObject(index) ?: continue
            val children = page.optJSONArray("children")
            val body = roamText(children, 0)
            val title = cleanTitle(page.opt("title"), titleFromBody(body))
            val tokens = mutableListOf<String>()
            for (line in listOf(str(page.opt("title")), body)) {
                Regex("#\\[\\[([^\\]\\n]+)]]|#([A-Za-z][A-Za-z0-9/_-]*)").findAll(line).forEach { match ->
                    tokens += match.groupValues[1].ifEmpty { match.groupValues[2] }
                }
            }
            if (title.isEmpty() && body.isEmpty()) continue
            records += Record(
                title = title,
                body = clampBody(body),
                tags = normalizeTags(tokens),
                created = isoFromEpoch(page.opt("create-time")),
                service = "Roam",
                url = ""
            )
        }
        if (records.isEmpty()) return Parsed(ok = false, error = "That Roam export contains no pages.")
        return Parsed(ok = true, service = "Roam", records = records, total = records.size)
    }

    /* ------------------------------------------------------------ detection */

    fun detectServiceExport(text: String, filename: String): Detection {
        val lower = filename.lowercase(Locale.ROOT)
        val source = text.removePrefix("\uFEFF").trim()
        if (lower.endsWith(".textbundle") || lower.endsWith(".textpack")) {
            return Detection(
                ok = false,
                error = "Bear's .textbundle/.textpack bundles are not imported: they hold attachments " +
                    "and binary resources this importer does not copy. Export the notes as Markdown instead."
            )
        }
        if (lower.endsWith(".enex") || Regex("<en-export[\\s>]", RegexOption.IGNORE_CASE).containsMatchIn(source)) {
            return Detection(true, "evernote", "Evernote", "Evernote")
        }
        if (Regex("<div[^>]*class=\"[^\"]*\\bcontent\\b", RegexOption.IGNORE_CASE).containsMatchIn(source) &&
            Regex("<html[\\s>]", RegexOption.IGNORE_CASE).containsMatchIn(source)
        ) {
            return Detection(true, "keep", "Google Keep", "Google Keep")
        }
        if (source.trimStart().firstOrNull()?.code == 123 || source.trimStart().startsWith("[")) {
            try {
                val data = org.json.JSONTokener(source).nextValue()
                val list = data as? JSONArray
                if (list != null && (0 until list.length()).any { index ->
                        val entry = list.optJSONObject(index)
                        entry != null && (entry.has("textContent") || entry.has("listContent") || entry.has("createdTimestampUsec"))
                    }
                ) {
                    return Detection(true, "keep", "Google Keep", "Google Keep")
                }
                if (list != null && (0 until list.length()).any { index ->
                        val entry = list.optJSONObject(index)
                        entry != null && (entry.has("create-time") || entry.has("children"))
                    }
                ) {
                    return Detection(true, "roam", "Roam", "Roam")
                }
                if (data is JSONObject && data.optJSONArray("records") != null) {
                    return Detection(true, "airtable", "Airtable", "Airtable")
                }
            } catch (e: Exception) {
                return Detection(ok = false, error = "That file starts like JSON but cannot be read as JSON.")
            }
        }
        val sniff = source.replace(Regex("\\r\\n?"), "\n")
        if (lower.endsWith(".csv") ||
            (Regex("^[^,\\n]+,[^\\n]*\\n").containsMatchIn(sniff) && sniff.contains("\n") && !sniff.startsWith("#"))
        ) {
            return Detection(true, "database", "Airtable or Notion CSV", "Airtable or Notion CSV")
        }
        if (lower.endsWith(".md") || Regex("^#{1,3}[ \\t]+\\S", RegexOption.MULTILINE).containsMatchIn(source)) {
            if (Regex("(^|\\s)#[A-Za-z][A-Za-z0-9/_-]*").containsMatchIn(source) &&
                !Regex("^[ \\t]*tags?[ \\t]*:", setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE)).containsMatchIn(source)
            ) {
                return Detection(true, "bear", "Bear", "Bear")
            }
            return Detection(true, "notion", "Notion", "Notion")
        }
        if (Regex("<html[\\s>]", RegexOption.IGNORE_CASE).containsMatchIn(source)) {
            return Detection(
                ok = false,
                error = "That HTML page is not a Google Keep Takeout note (no note content container)."
            )
        }
        return Detection(
            ok = false,
            error = "That export is not one of the supported formats (Evernote .enex, Google Keep JSON/HTML, " +
                "Airtable JSON/CSV, Notion CSV/Markdown, Bear Markdown, Roam JSON)."
        )
    }

    fun parseServiceExport(text: String, kind: String = "", filename: String = ""): Parsed {
        val resolvedKind = kind.ifBlank { detectServiceExport(text, filename).kind }
        if (text.trim().isEmpty()) {
            return Parsed(ok = false, kind = resolvedKind, error = "That export is empty.")
        }
        fun partial(result: Parsed): PartialParse = PartialParse(
            records = result.records,
            skipped = result.skipped,
            total = result.total,
            error = result.error
        )
        val parsed = when (resolvedKind) {
            "evernote" -> partial(parseEvernote(text))
            "keep" -> partial(if (text.trimStart().firstOrNull()?.code == 123 || text.trimStart().startsWith("[")) parseKeepJson(text) else parseKeepHtml(text))
            "airtable" -> partial(
                if (text.trimStart().firstOrNull()?.code == 123 || text.trimStart().startsWith("[")) parseAirtableJson(text)
                else parseDatabaseCsv(text, "Airtable")
            )
            "roam" -> partial(parseRoamJson(text))
            "bear" -> partial(parseBearMarkdown(text, filename))
            "notion" -> partial(
                if (filename.endsWith(".csv", true) ||
                    !Regex("^#{1,3}[ \\t]+\\S", RegexOption.MULTILINE).containsMatchIn(text)
                ) parseDatabaseCsv(text, "Notion") else parseNotionMarkdown(text, filename)
            )
            "database" -> partial(parseDatabaseCsv(text, "Airtable or Notion CSV"))
            else -> PartialParse(
                error = detectServiceExport(text, filename).error.ifEmpty { "That export format is not supported." }
            )
        }
        if (parsed.error.isNotEmpty()) {
            return Parsed(ok = false, kind = resolvedKind, error = parsed.error)
        }
        if (parsed.records.isEmpty()) {
            return Parsed(ok = false, kind = resolvedKind, error = "That export contains no notes.")
        }
        return Parsed(
            ok = true,
            kind = resolvedKind,
            service = serviceOf(resolvedKind),
            records = parsed.records,
            total = if (parsed.total > 0) parsed.total else parsed.records.size,
            skipped = parsed.skipped
        )
    }

    /* ------------------------------------------------------------ notes */

    private fun yamlString(value: Any?): String = JSONObject.quote(str(value))

    /** One note per record: frontmatter, a title heading and the exported body. */
    fun recordMarkdown(record: Record): String {
        val title = cleanTitle(record.title)
        val tags = normalizeTags(record.tags)
        val lines = mutableListOf("---", "title: ${yamlString(title)}")
        if (record.created.trim().isNotEmpty()) lines += "created: ${yamlString(record.created.trim())}"
        if (record.url.trim().isNotEmpty()) lines += "source_url: ${yamlString(record.url.trim())}"
        lines += "imported_from: ${yamlString(record.service.ifEmpty { "Export" })}"
        if (tags.isNotEmpty()) {
            lines += "tags:"
            tags.forEach { lines += "  - $it" }
        }
        lines += listOf("---", "", "# $title", "")
        val body = clampBody(record.body)
        if (body.isNotEmpty()) lines += listOf(body, "")
        return lines.joinToString("\n").replace(Regex("\\n{3,}$"), "\n\n")
    }

    fun noteFileName(title: String): String {
        val base = title
            .replace(Regex("[\\\\/:*?\"<>|#\\[\\]]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(MAX_FILE_NAME)
        return "${base.ifEmpty { "Untitled note" }}.md"
    }

    /** `Folder/Title.md`, then `Folder/Title (2).md` when the name is taken. */
    fun uniqueNotePath(folder: String, title: String, taken: Set<String>): String {
        val dir = folder.trimEnd('/')
        val name = noteFileName(title).replace(Regex("\\.md$", RegexOption.IGNORE_CASE), "")
        var path = if (dir.isEmpty()) "$name.md" else "$dir/$name.md"
        var number = 2
        while (path in taken) {
            path = if (dir.isEmpty()) "$name ($number).md" else "$dir/$name ($number).md"
            number += 1
        }
        return path
    }
}
