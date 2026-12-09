package com.mcq_tracker.domain

import java.io.ByteArrayOutputStream
import java.util.zip.Inflater

/**
 * A dependency-free PDF text reader, the counterpart of the JPEG-backed PDF
 * writer in `PaperScanner.kt`. Android's `PdfRenderer` draws pages but does not
 * expose their text, so this reads the file itself:
 *
 * - the objects, scanned by `obj`/`endobj` rather than through the xref table,
 * - the page order from the `/Pages` tree, with the file order as the fallback,
 * - each page's `/Contents`, with `FlateDecode` and an unfiltered stream,
 * - the text operators `BT`/`ET`, `Tj`, `TJ`, `'`, `"`, with `Td`, `TD`, `T*`
 *   and `Tm` taken as a line or word break,
 * - a `/ToUnicode` CMap when the file has one, and Latin-1 otherwise.
 *
 * It never throws on a file it cannot read: [read] returns a [Result] whose
 * [Result.code] says why there is no text.
 */
object PdfText {
    const val CODE_OK = "ok"
    const val CODE_EMPTY = "empty"
    const val CODE_SCANNED = "scanned"
    const val CODE_ENCRYPTED = "encrypted"
    const val CODE_UNSUPPORTED = "unsupported"

    data class Page(val n: Int, val text: String)

    data class Result(val code: String, val pages: List<Page>) {
        val ok: Boolean get() = code == CODE_OK
        val text: String get() = pages.joinToString("\n") { it.text }.trim()
    }

    private data class Obj(val num: Int, val dict: String, val stream: ByteArray?)

    fun read(bytes: ByteArray): Result {
        if (bytes.isEmpty()) return Result(CODE_EMPTY, emptyList())
        val file = String(bytes, Charsets.ISO_8859_1)
        if (!file.startsWith("%PDF-")) return Result(CODE_UNSUPPORTED, emptyList())
        if (Regex("/Encrypt\\b").containsMatchIn(file)) return Result(CODE_ENCRYPTED, emptyList())
        val objects = objects(file)
        if (objects.isEmpty()) return Result(CODE_UNSUPPORTED, emptyList())
        val cmap = toUnicode(file, objects)
        val numbers = pageOrder(objects)
        if (numbers.isEmpty()) return Result(CODE_UNSUPPORTED, emptyList())
        val pages = numbers.mapIndexed { index, number ->
            val dict = objects[number]?.dict.orEmpty()
            Page(index + 1, textOf(contents(dict, objects), cmap))
        }
        if (pages.isEmpty()) return Result(CODE_UNSUPPORTED, emptyList())
        return if (pages.all { it.text.isBlank() }) Result(CODE_SCANNED, pages) else Result(CODE_OK, pages)
    }

    /* ------------------------------------------------------------ objects */

    private fun objects(file: String): Map<Int, Obj> {
        val out = LinkedHashMap<Int, Obj>()
        for (match in Regex("(\\d+)\\s+\\d+\\s+obj\\b").findAll(file)) {
            val number = match.groupValues[1].toIntOrNull() ?: continue
            val start = match.range.last + 1
            val end = file.indexOf("endobj", start)
            if (end < 0) continue
            val body = file.substring(start, end)
            val cut = body.indexOf("stream")
            val dict = if (cut < 0) body.trim() else body.substring(0, cut).trim()
            val stream = if (cut < 0) null else streamBytes(body, cut)
            out[number] = Obj(number, dict, stream)
        }
        return out
    }

    /** The bytes between `stream` and `endstream`, without the line breaks around them. */
    private fun streamBytes(body: String, cut: Int): ByteArray {
        var at = cut + "stream".length
        if (at < body.length && body[at] == '\r') at++
        if (at < body.length && body[at] == '\n') at++
        var stop = body.indexOf("endstream", at)
        if (stop < 0) stop = body.length
        while (stop > at && (body[stop - 1] == '\n' || body[stop - 1] == '\r')) stop--
        return body.substring(at, stop).toByteArray(Charsets.ISO_8859_1)
    }

    private fun decode(obj: Obj): String {
        val raw = obj.stream ?: return ""
        val text = if (Regex("/FlateDecode\\b").containsMatchIn(obj.dict)) inflate(raw) else raw
        return String(text, Charsets.ISO_8859_1)
    }

    private fun inflate(raw: ByteArray): ByteArray = try {
        val inflater = Inflater()
        inflater.setInput(raw)
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (!inflater.finished()) {
            val read = inflater.inflate(buffer)
            if (read == 0 && !inflater.finished()) break
            out.write(buffer, 0, read)
        }
        inflater.end()
        out.toByteArray()
    } catch (e: Exception) {
        ByteArray(0)
    }

    /* -------------------------------------------------------------- pages */

    private fun pageOrder(objects: Map<Int, Obj>): List<Int> {
        val roots = objects.values.filter { Regex("/Type\\s*/Pages\\b").containsMatchIn(it.dict) }
        for (root in roots) {
            val kids = Regex("/Kids\\s*\\[([^\\]]*)]").find(root.dict)?.groupValues?.get(1) ?: continue
            val flat = ArrayList<Int>()
            flatten(kids, objects, flat, 0)
            if (flat.isNotEmpty()) return flat
        }
        // No usable tree: fall back to the order the pages appear in the file.
        return objects.values
            .filter { Regex("/Type\\s*/Page\\b(?!s)").containsMatchIn(it.dict) }
            .map { it.num }
    }

    private fun flatten(kids: String, objects: Map<Int, Obj>, out: MutableList<Int>, depth: Int) {
        if (depth > 24) return
        for (match in Regex("(\\d+)\\s+\\d+\\s+R").findAll(kids)) {
            val number = match.groupValues[1].toIntOrNull() ?: continue
            val obj = objects[number] ?: continue
            when {
                Regex("/Type\\s*/Pages\\b").containsMatchIn(obj.dict) -> {
                    val inner = Regex("/Kids\\s*\\[([^\\]]*)]").find(obj.dict)?.groupValues?.get(1).orEmpty()
                    flatten(inner, objects, out, depth + 1)
                }
                Regex("/Type\\s*/Page\\b").containsMatchIn(obj.dict) -> out.add(number)
            }
        }
    }

    private fun contents(dict: String, objects: Map<Int, Obj>): String {
        val single = Regex("/Contents\\s+(\\d+)\\s+\\d+\\s+R").find(dict)
        if (single != null) {
            val number = single.groupValues[1].toIntOrNull()
            val obj = number?.let { objects[it] }
            return if (obj == null) "" else decode(obj)
        }
        val array = Regex("/Contents\\s*\\[([^\\]]*)]").find(dict) ?: return ""
        val out = StringBuilder()
        for (match in Regex("(\\d+)\\s+\\d+\\s+R").findAll(array.groupValues[1])) {
            val number = match.groupValues[1].toIntOrNull() ?: continue
            val obj = objects[number] ?: continue
            out.append(decode(obj)).append('\n')
        }
        return out.toString()
    }

    /* -------------------------------------------------------- ToUnicode */

    /** Every font's `/ToUnicode` map, merged: small files use one map per encoding. */
    private fun toUnicode(file: String, objects: Map<Int, Obj>): Map<String, String> {
        val map = HashMap<String, String>()
        val refs = Regex("/ToUnicode\\s+(\\d+)\\s+\\d+\\s+R")
            .findAll(file)
            .mapNotNull { it.groupValues[1].toIntOrNull() }
            .toSet()
        for (number in refs) {
            val obj = objects[number] ?: continue
            val cmap = decode(obj)
            if (cmap.isBlank()) continue
            readCmap(cmap, map)
        }
        return map
    }

    private fun readCmap(cmap: String, into: MutableMap<String, String>) {
        for (block in Regex("beginbfchar([\\s\\S]*?)endbfchar").findAll(cmap)) {
            val pairs = Regex("<([0-9A-Fa-f]+)>\\s*<([0-9A-Fa-f]+)>").findAll(block.groupValues[1])
            for (pair in pairs) into[key(pair.groupValues[1])] = unicode(pair.groupValues[2])
        }
        for (block in Regex("beginbfrange([\\s\\S]*?)endbfrange").findAll(cmap)) {
            val body = block.groupValues[1]
            for (match in Regex("<([0-9A-Fa-f]+)>\\s*<([0-9A-Fa-f]+)>\\s*(\\[[^\\]]*]|<[0-9A-Fa-f]+>)").findAll(body)) {
                val low = match.groupValues[1].toIntOrNull(16) ?: continue
                val high = match.groupValues[2].toIntOrNull(16) ?: continue
                val dest = match.groupValues[3]
                if (dest.startsWith("[")) {
                    val items = Regex("<([0-9A-Fa-f]+)>").findAll(dest).map { it.groupValues[1] }.toList()
                    items.forEachIndexed { index, item ->
                        val code = low + index
                        if (code <= high) into[key(hexOf(code, low))] = unicode(item)
                    }
                } else {
                    val first = dest.removePrefix("<").removeSuffix(">")
                    val base = Regex("^[0-9A-Fa-f]+$").find(first)?.value ?: continue
                    for (code in low..minOf(high, low + 255)) {
                        val width = maxOf(4, base.length)
                        val target = base.substring(0, base.length - 4) +
                            String.format("%04X", (base.takeLast(4).toIntOrNull(16) ?: 0) + (code - low))
                        val padded = if (target.length < width) target.padStart(width, '0') else target
                        into[key(hexOf(code, low))] = unicode(padded)
                    }
                }
            }
        }
    }

    private fun key(hex: String): String = hex.uppercase()

    private fun hexOf(code: Int, like: Int): String =
        if (like > 0xFF) String.format("%04X", code) else String.format("%02X", code)

    private fun unicode(hex: String): String {
        val clean = hex.filter { it in "0123456789abcdefABCDEF" }
        if (clean.isEmpty()) return ""
        val bytes = ByteArray(clean.length / 2) { index ->
            clean.substring(index * 2, index * 2 + 2).toIntOrNull(16)?.toByte() ?: 0
        }
        return String(bytes, Charsets.UTF_16BE).trimEnd('\u0000')
    }

    /* ------------------------------------------------------ content text */

    private fun textOf(content: String, cmap: Map<String, String>): String {
        if (content.isBlank()) return ""
        val out = StringBuilder()
        val operands = ArrayList<Any>()

        fun emit(value: String) {
            if (value.isEmpty()) return
            out.append(value)
        }

        fun breakLine() {
            if (out.isEmpty()) return
            if (out.last() != '\n') out.append('\n')
        }

        fun breakWord() {
            if (out.isEmpty()) return
            val last = out.last()
            if (last != ' ' && last != '\n') out.append(' ')
        }

        var index = 0
        while (index < content.length) {
            val char = content[index]
            when {
                char.isWhitespace() -> index++
                char == '(' -> {
                    val (value, next) = literal(content, index)
                    operands.add(value)
                    index = next
                }
                char == '<' && index + 1 < content.length && content[index + 1] != '<' -> {
                    val close = content.indexOf('>', index)
                    if (close < 0) break
                    operands.add(hexString(content.substring(index + 1, close)))
                    index = close + 1
                }
                char == '[' -> {
                    operands.add(ARRAY)
                    index++
                }
                char == ']' -> {
                    val start = operands.indexOfLast { it === ARRAY }
                    if (start >= 0) {
                        val items = operands.subList(start + 1, operands.size).toList()
                        while (operands.size > start) operands.removeAt(operands.size - 1)
                        operands.add(items)
                    }
                    index++
                }
                char == '/' -> {
                    val end = tokenEnd(content, index + 1)
                    operands.add(NAME)
                    index = end
                }
                else -> {
                    val end = tokenEnd(content, index)
                    if (end == index) {
                        index++
                        continue
                    }
                    val token = content.substring(index, end)
                    index = end
                    val number = token.toDoubleOrNull()
                    if (number != null) {
                        operands.add(number)
                        continue
                    }
                    when (token) {
                        "Tj" -> emit(decodeString(operands.lastOrNull() as? String ?: "", cmap))
                        "TJ" -> {
                            val items = operands.lastOrNull() as? List<*>
                            if (items != null) {
                                for (item in items) {
                                    when (item) {
                                        is String -> emit(decodeString(item, cmap))
                                        is Double -> if (item <= -100) breakWord() else if (item >= 100) breakWord()
                                    }
                                }
                            }
                        }
                        "'" -> {
                            breakLine()
                            emit(decodeString(operands.lastOrNull() as? String ?: "", cmap))
                        }
                        "\"" -> {
                            breakLine()
                            emit(decodeString(operands.lastOrNull() as? String ?: "", cmap))
                        }
                        "T*" -> breakLine()
                        "Td", "TD" -> {
                            val y = operands.getOrNull(operands.size - 1) as? Double ?: 0.0
                            if (y != 0.0) breakLine() else breakWord()
                        }
                        "Tm" -> breakLine()
                        "ET" -> breakWord()
                    }
                    operands.clear()
                }
            }
        }
        return tidy(out.toString())
    }

    private val ARRAY = Any()
    private val NAME = Any()

    private fun tokenEnd(text: String, from: Int): Int {
        var index = from
        while (index < text.length) {
            val char = text[index]
            if (char.isWhitespace() || char in "()<>[]{}/%") break
            index++
        }
        return index
    }

    /** A literal string, with the escapes the format allows. */
    private fun literal(text: String, from: Int): Pair<String, Int> {
        val out = StringBuilder()
        var index = from + 1
        var depth = 1
        while (index < text.length) {
            val char = text[index]
            when {
                char == '\\' && index + 1 < text.length -> {
                    val next = text[index + 1]
                    when (next) {
                        'n' -> out.append('\n')
                        'r' -> out.append('\r')
                        't' -> out.append('\t')
                        'b' -> out.append('\b')
                        'f' -> out.append('\u000C')
                        '(', ')', '\\' -> out.append(next)
                        in '0'..'7' -> {
                            var digits = ""
                            var cursor = index + 1
                            while (cursor < text.length && digits.length < 3 && text[cursor] in '0'..'7') {
                                digits += text[cursor]
                                cursor++
                            }
                            out.append((digits.toIntOrNull(8) ?: 0).toChar())
                            index = cursor
                            continue
                        }
                        else -> out.append(next)
                    }
                    index += 2
                }
                char == '(' -> {
                    depth++
                    out.append(char)
                    index++
                }
                char == ')' -> {
                    depth--
                    if (depth == 0) return out.toString() to index + 1
                    out.append(char)
                    index++
                }
                else -> {
                    out.append(char)
                    index++
                }
            }
        }
        return out.toString() to index
    }

    private fun hexString(hex: String): String {
        val clean = hex.filter { !it.isWhitespace() }
        if (clean.isEmpty()) return ""
        val bytes = ByteArray(clean.length / 2) { index ->
            clean.substring(index * 2, index * 2 + 2).toIntOrNull(16)?.toByte() ?: 0
        }
        return String(bytes, Charsets.ISO_8859_1)
    }

    /** Two-byte codes when the CMap has them, one-byte otherwise, Latin-1 as the last resort. */
    private fun decodeString(value: String, cmap: Map<String, String>): String {
        if (value.isEmpty()) return ""
        if (cmap.isEmpty()) return value
        val bytes = value.toByteArray(Charsets.ISO_8859_1)
        var twoByte = bytes.size % 2 == 0 && bytes.size >= 2
        if (twoByte) {
            for (index in bytes.indices step 2) {
                val code = ((bytes[index].toInt() and 0xFF) shl 8) or (bytes[index + 1].toInt() and 0xFF)
                if (!cmap.containsKey(String.format("%04X", code))) {
                    twoByte = false
                    break
                }
            }
        }
        if (twoByte) {
            val out = StringBuilder()
            for (index in bytes.indices step 2) {
                val code = ((bytes[index].toInt() and 0xFF) shl 8) or (bytes[index + 1].toInt() and 0xFF)
                out.append(cmap[String.format("%04X", code)] ?: "")
            }
            return out.toString()
        }
        val out = StringBuilder()
        for (byte in bytes) {
            val code = byte.toInt() and 0xFF
            out.append(cmap[String.format("%02X", code)] ?: code.toChar().toString())
        }
        return out.toString()
    }

    private fun tidy(value: String): String {
        val lines = value.split('\n').map { line -> line.replace(Regex("[ \\t]+"), " ").trim() }
            .filter { it.isNotEmpty() }
        return lines.joinToString("\n")
    }
}
