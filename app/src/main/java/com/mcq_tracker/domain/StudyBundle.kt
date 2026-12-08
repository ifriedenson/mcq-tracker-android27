package com.mcq_tracker.domain

import com.mcq_tracker.data.QuestionEntity
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import org.json.JSONArray
import org.json.JSONObject

/**
 * Port of `src/study-bundle.js` and `src/study-bundle-import.js`.
 *
 * The archive layout, manifest keys, README and restore policy match the
 * plugin. Android has no vault, so note text is rebuilt from the local row and
 * a restore writes into the local question/card stores instead of Markdown
 * files. That difference is recorded in the parity table; the archive remains
 * a real ZIP with the plugin's schema and paths.
 */
object StudyBundle {
    const val SCHEMA = 1
    const val PREFIX = "mcq-study-bundle"
    const val FOLDER_PREFIX = "mcq-folder"
    const val MAX_NOTES = 20000
    const val MAX_BYTES = 100 * 1024 * 1024
    const val MAX_ENTRY_BYTES = 32 * 1024 * 1024
    const val MAX_TOTAL_BYTES = 128 * 1024 * 1024
    const val MAX_ENTRIES = 20000

    data class Note(val path: String, val text: String, val source: String = "")
    data class NoteRef(val path: String, val source: String)
    data class Manifest(
        val schema: Int,
        val plugin: String,
        val pluginVersion: String,
        val exported: String,
        val folder: String,
        val questions: List<NoteRef>,
        val cards: List<NoteRef>
    )

    data class Built(val bytes: ByteArray, val manifest: Manifest, val entries: List<String>)
    data class Parsed(
        val manifest: Manifest,
        val questions: List<Note>,
        val cards: List<Note>,
        val invalid: List<Invalid>
    )

    data class Invalid(val kind: String, val source: String, val entry: String, val reason: String)
    data class Create(val kind: String, val path: String, val text: String)
    data class Match(val kind: String, val path: String, val reason: String)
    data class Conflict(val kind: String, val path: String, val reason: String)
    data class RestorePlan(
        val creates: List<Create>,
        val identical: List<Match>,
        val conflicts: List<Conflict>,
        val invalid: List<Invalid>,
        val cardsSkipped: Int
    )

    fun safeDay(value: String): String =
        if (Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(value.trim())) value.trim() else "export"

    fun bundleFileName(date: String): String = "$PREFIX-${safeDay(date)}.zip"

    fun folderBundleFileName(folder: String, date: String): String {
        val segment = folder.trim('/').split("/").lastOrNull { it.isNotBlank() } ?: "questions"
        val slug = cleanSegment(segment).lowercase().replace(Regex("\\s+"), "-").ifEmpty { "questions" }
        return "$FOLDER_PREFIX-$slug-${safeDay(date)}.zip"
    }

    fun cleanSegment(value: String): String {
        val clean = value.replace(Regex("[\\\\/:*?\"<>|]"), " ")
            .replace(Regex("\\s+"), " ").trim()
        return if (clean.isNotEmpty() && clean != "." && clean != "..") clean else "_"
    }

    fun bundleNotePath(prefix: String, sourcePath: String): String {
        val parts = sourcePath.replace("\\", "/").split("/")
            .map { it.trim() }.filter { it.isNotEmpty() && it != "." && it != ".." }
            .toMutableList()
        var name = parts.removeLastOrNull() ?: "note"
        if (!Regex("\\.md$", RegexOption.IGNORE_CASE).containsMatchIn(name)) name += ".md"
        val dirs = parts.map(::cleanSegment)
        val cleanName = cleanSegment(name)
        return (listOf(prefix) + dirs + cleanName).joinToString("/")
    }

    fun build(
        questions: List<QuestionEntity>,
        cards: List<Flashcards.Card>,
        date: String,
        version: String,
        folder: String = ""
    ): Built {
        val used = HashSet<String>()
        val entries = ArrayList<Note>()
        val questionRefs = ArrayList<NoteRef>()
        val cardRefs = ArrayList<NoteRef>()

        fun add(prefix: String, source: String, text: String, out: MutableList<NoteRef>) {
            if (text.trim().isEmpty()) return
            var path = bundleNotePath(prefix, source)
            val base = path.removeSuffix(".md")
            var n = 2
            while (!used.add(path.lowercase())) {
                path = "$base $n.md"
                n++
            }
            entries += Note(path, text, source)
            out += NoteRef(path, source)
        }

        for (q in questions) {
            val source = q.path.takeIf { it.isNotBlank() } ?: "Questions/${cleanSegment(q.id)}.md"
            add("questions", source, NoteMarkdown.question(q, source), questionRefs)
        }
        for (card in cards) {
            val source = card.sourcePath.takeIf { it.isNotBlank() }
                ?: "Cards/${cleanSegment(card.title.ifBlank { card.id })}.md"
            add("cards", source, NoteMarkdown.card(card), cardRefs)
        }

        val manifest = Manifest(
            schema = SCHEMA,
            plugin = "mcq-tracker",
            pluginVersion = version,
            exported = safeDay(date),
            folder = folder.trim('/'),
            questions = questionRefs,
            cards = cardRefs
        )
        val all = ArrayList<Note>()
        all += Note("README.md", bundleReadme(manifest))
        all += Note("manifest.json", manifestJson(manifest))
        all += entries
        return Built(zipStore(all), manifest, all.map { it.path })
    }

    fun bundleReadme(manifest: Manifest): String {
        val scope = manifest.folder.takeIf { it.isNotBlank() }?.let { " from the `$it` folder" } ?: ""
        val version = manifest.pluginVersion.ifBlank { "(development build)" }
        return listOf(
            "# MCQ Tracker study bundle",
            "",
            "Exported ${manifest.exported}$scope with MCQ Tracker $version.",
            "",
            "- ${manifest.questions.size} question note${plural(manifest.questions.size)} under `questions/`",
            "- ${manifest.cards.size} card note${plural(manifest.cards.size)} under `cards/`",
            "",
            "Every note is an unchanged Markdown copy, so its properties (including `history`, `next_review` and `srs`) are preserved.",
            "To restore, extract the folder back into a vault and rescan; the notes are ordinary question and card notes.",
            "",
            "`manifest.json` records each original vault path. Images, audio and PDFs stay in the vault and are not bundled.",
            ""
        ).joinToString("\n")
    }

    fun manifestJson(manifest: Manifest): String {
        val out = StringBuilder()
        out.append("{\n")
        out.append("  \"schema\": ${manifest.schema},\n")
        out.append("  \"plugin\": ${json(manifest.plugin)},\n")
        out.append("  \"plugin_version\": ${json(manifest.pluginVersion)},\n")
        out.append("  \"exported\": ${json(manifest.exported)},\n")
        out.append("  \"folder\": ${json(manifest.folder)},\n")
        out.append("  \"counts\": {\n")
        out.append("    \"questions\": ${manifest.questions.size},\n")
        out.append("    \"cards\": ${manifest.cards.size}\n")
        out.append("  },\n")
        out.append("  \"notes\": {\n")
        out.append("    \"questions\": ")
        appendRefs(out, manifest.questions, "    ")
        out.append(",\n")
        out.append("    \"cards\": ")
        appendRefs(out, manifest.cards, "    ")
        out.append("\n  }\n")
        out.append("}\n")
        return out.toString()
    }

    fun parse(bytes: ByteArray): Parsed {
        val entries = readZip(bytes)
        val manifestBytes = entries["manifest.json"]
            ?: throw IllegalArgumentException("That ZIP is not an MCQ Tracker study bundle: manifest.json is missing.")
        val manifest = try {
            JSONObject(manifestBytes.toString(Charsets.UTF_8))
        } catch (_: Exception) {
            throw IllegalArgumentException("That study bundle's manifest.json is not valid JSON.")
        }
        val schema = manifest.opt("schema")?.toString()?.toDoubleOrNull()?.toInt()
        if (schema != SCHEMA) {
            throw IllegalArgumentException(
                "This study bundle uses schema ${manifest.opt("schema")?.toString().orEmpty().ifBlank { "(missing)" }}; " +
                    "this plugin reads schema $SCHEMA."
            )
        }
        if (manifest.optString("plugin") != "mcq-tracker") {
            throw IllegalArgumentException("That ZIP is not an MCQ Tracker study bundle.")
        }
        val notes = manifest.optJSONObject("notes")
            ?: throw IllegalArgumentException("That study bundle's manifest has no note list.")
        val questionArray = notes.optJSONArray("questions")
        val cardArray = notes.optJSONArray("cards")
        if (questionArray == null || cardArray == null) {
            throw IllegalArgumentException("That study bundle's manifest has no note list.")
        }
        if (questionArray.length() + cardArray.length() > MAX_NOTES) {
            throw IllegalArgumentException("That study bundle has too many notes to import in one go.")
        }

        val invalid = ArrayList<Invalid>()
        val questions = readNotes("questions", questionArray, entries, invalid)
        val cards = readNotes("cards", cardArray, entries, invalid)
        val refsQ = refs(questionArray)
        val refsC = refs(cardArray)
        return Parsed(
            manifest = Manifest(
                schema = SCHEMA,
                plugin = "mcq-tracker",
                pluginVersion = manifest.optString("plugin_version"),
                exported = manifest.optString("exported"),
                folder = manifest.optString("folder"),
                questions = refsQ,
                cards = refsC
            ),
            questions = questions,
            cards = cards,
            invalid = invalid
        )
    }

    /**
     * The plugin restores to original vault paths and never overwrites a
     * different note. This local planner applies the same create/identical/
     * conflict decisions to the app's rows.
     */
    fun planRestore(
        bundle: Parsed,
        questions: List<QuestionEntity>,
        cards: List<Flashcards.Card>,
        cardsEnabled: Boolean = true,
        folders: Map<String, String> = emptyMap()
    ): RestorePlan {
        val creates = ArrayList<Create>()
        val identical = ArrayList<Match>()
        val conflicts = ArrayList<Conflict>()
        val invalid = bundle.invalid.toMutableList()
        var cardsSkipped = 0
        val targets = HashMap<String, Note>()

        val groups = listOf(
            Triple("questions", bundle.questions, folders["questions"].orEmpty().ifBlank { "Questions" }),
            Triple("cards", bundle.cards, folders["cards"].orEmpty().ifBlank { "Cards" })
        )
        for ((kind, notes, folder) in groups) {
            if (kind == "cards" && !cardsEnabled) {
                cardsSkipped += notes.size
                continue
            }
            for (note in notes) {
                if (!note.path.startsWith("$kind/") || note.path.startsWith("/") ||
                    note.path.split("/").any { it == ".." }
                ) {
                    invalid += Invalid(kind, "", note.path, "unsafe archive path")
                    continue
                }
                val target = if (note.source.isNotBlank()) cleanRestorePath(note.source) else restorePath(note.path, folder)
                if (target.isBlank()) {
                    invalid += Invalid(kind, "", note.path, "unsafe note path")
                    continue
                }
                val key = target.lowercase()
                val seen = targets[key]
                if (seen != null) {
                    if (seen.text != note.text) {
                        invalid += Invalid(kind, "", note.path, "two bundle notes map to the same vault path")
                    } else {
                        identical += Match(kind, target, "repeated inside the bundle")
                    }
                    continue
                }
                targets[key] = note
                val existingQ = if (kind == "questions") {
                    questions.firstOrNull { it.path.equals(target, true) || it.id == idFromPath(target) }
                } else null
                val existingC = if (kind == "cards") {
                    cards.firstOrNull { it.sourcePath.equals(target, true) || it.id == idFromPath(target) }
                } else null
                val existingText = when {
                    existingQ != null -> NoteMarkdown.question(existingQ, target)
                    existingC != null -> NoteMarkdown.card(existingC)
                    else -> null
                }
                when {
                    existingText == null -> creates += Create(kind, target, note.text)
                    existingText == note.text -> identical += Match(kind, target, "identical note already exists")
                    else -> conflicts += Conflict(kind, target, "a different note already exists")
                }
            }
        }
        return RestorePlan(creates, identical, conflicts, invalid, cardsSkipped)
    }

    fun restorePath(entry: String, folder: String): String {
        val raw = entry.replace("\\", "/").trim()
        val inner = raw.removePrefix("questions/").removePrefix("cards/")
        val base = inner.split("/").filter { it.isNotBlank() }.lastOrNull().orEmpty()
        if (base.isBlank()) return ""
        return cleanRestorePath("$folder/$base")
    }

    fun cleanRestorePath(value: String): String {
        val raw = value.replace("\\", "/").trim()
        if (raw.isEmpty() || raw.startsWith("/") || Regex("^[a-zA-Z]:/").containsMatchIn(raw)) return ""
        val parts = raw.split("/").map { it.trim() }.filter { it.isNotEmpty() && it != "." }
        if (parts.isEmpty() || parts.any { it == ".." }) return ""
        val clean = parts.map {
            it.replace(Regex("[\\\\/:*?\"<>|]"), " ").replace(Regex("\\s+"), " ").trim()
        }.filter { it.isNotEmpty() }
        if (clean.isEmpty()) return ""
        var name = clean.last()
        if (!Regex("\\.md$", RegexOption.IGNORE_CASE).containsMatchIn(name)) name += ".md"
        return (clean.dropLast(1) + name).joinToString("/")
    }

    fun readZip(bytes: ByteArray): Map<String, ByteArray> {
        if (bytes.size > MAX_BYTES) throw IllegalArgumentException("That study bundle is too large.")
        if (bytes.size < 22) throw IllegalArgumentException("That file is not a valid study bundle archive.")
        val entries = LinkedHashMap<String, ByteArray>()
        var total = 0
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            var count = 0
            while (true) {
                val entry = zip.nextEntry ?: break
                count++
                if (count > MAX_ENTRIES) throw IllegalArgumentException("That study bundle has too many ZIP entries.")
                if (entry.isDirectory) {
                    zip.closeEntry()
                    continue
                }
                val name = entry.name.replace("\\", "/")
                if (name.startsWith("/") || name.split("/").any { it == ".." }) {
                    throw IllegalArgumentException("That study bundle has an unsafe ZIP path.")
                }
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                var read = 0
                while (true) {
                    val n = zip.read(buffer)
                    if (n <= 0) break
                    read += n
                    if (read > MAX_ENTRY_BYTES) throw IllegalArgumentException("A study bundle entry is too large.")
                    out.write(buffer, 0, n)
                }
                total += read
                if (total > MAX_TOTAL_BYTES) throw IllegalArgumentException("That study bundle expands to too much data.")
                entries[name] = out.toByteArray()
                zip.closeEntry()
            }
        }
        return entries
    }

    private fun readNotes(
        kind: String,
        array: JSONArray,
        entries: Map<String, ByteArray>,
        invalid: MutableList<Invalid>
    ): List<Note> {
        val out = ArrayList<Note>()
        for (i in 0 until array.length()) {
            val row = array.optJSONObject(i) ?: continue
            val source = row.optString("source")
            val entry = row.optString("path").ifBlank { row.optString("entry") }
            if (entry.isBlank() || entry.startsWith("/") ||
                entry.split("/").any { it == ".." } || !entry.startsWith("$kind/")
            ) {
                invalid += Invalid(kind, source, entry, "unsafe archive path")
                continue
            }
            val data = entries[entry]
            if (data == null) {
                invalid += Invalid(kind, source, entry, "the note is missing from the archive")
                continue
            }
            out += Note(entry, data.toString(Charsets.UTF_8), source)
        }
        return out
    }

    private fun refs(array: JSONArray): List<NoteRef> {
        val out = ArrayList<NoteRef>()
        for (i in 0 until array.length()) {
            val row = array.optJSONObject(i) ?: continue
            out += NoteRef(row.optString("path").ifBlank { row.optString("entry") }, row.optString("source"))
        }
        return out
    }

    private fun appendRefs(out: StringBuilder, refs: List<NoteRef>, indent: String) {
        if (refs.isEmpty()) {
            out.append("[]")
            return
        }
        out.append("[\n")
        refs.forEachIndexed { index, ref ->
            out.append("$indent  {\n")
            out.append("$indent    \"path\": ${json(ref.path)},\n")
            out.append("$indent    \"source\": ${json(ref.source)}\n")
            out.append("$indent  }")
            if (index != refs.lastIndex) out.append(",")
            out.append("\n")
        }
        out.append("$indent]")
    }

    private fun zipStore(entries: List<Note>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            for (entry in entries) {
                val data = entry.text.toByteArray(Charsets.UTF_8)
                val crc = CRC32().apply { update(data) }
                val row = ZipEntry(entry.path)
                row.method = ZipEntry.STORED
                row.size = data.size.toLong()
                row.compressedSize = data.size.toLong()
                row.crc = crc.value
                zip.putNextEntry(row)
                zip.write(data)
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    private fun idFromPath(path: String): String =
        path.substringAfterLast('/').substringAfterLast('\\').removeSuffix(".md").removeSuffix(".markdown").trim()

    private fun json(value: String): String =
        "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"")
            .replace("\n", "\\n").replace("\r", "\\r").replace("\t", "\\t") + "\""

    private fun plural(count: Int): String = if (count == 1) "" else "s"
}
