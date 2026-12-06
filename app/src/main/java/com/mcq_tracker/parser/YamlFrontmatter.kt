package com.mcq_tracker.parser

/**
 * The small YAML subset a question note actually uses: `key: value`, quoted
 * strings, inline lists (`[a, b]`), block lists (`- item`) and block scalars
 * (`|`, `>`). Nested maps are ignored rather than guessed at.
 */
object YamlFrontmatter {
    fun parse(text: String): Map<String, Any> {
        val lines = text.replace("\r\n", "\n").split("\n")
        val out = LinkedHashMap<String, Any>()
        var i = 0
        while (i < lines.size) {
            val line = lines[i]
            if (line.isBlank() || line.trimStart().startsWith("#")) {
                i++
                continue
            }
            val match = Regex("^([A-Za-z0-9_][A-Za-z0-9_ \\-]*):(.*)$").find(line)
            if (match == null) {
                i++
                continue
            }
            val key = match.groupValues[1].trim()
            val rest = match.groupValues[2].trim()
            if (rest.isEmpty()) {
                val items = ArrayList<String>()
                var j = i + 1
                while (j < lines.size) {
                    val next = lines[j]
                    if (next.isBlank()) {
                        j++
                        continue
                    }
                    val indent = next.length - next.trimStart().length
                    if (indent == 0) break
                    val trimmed = next.trimStart()
                    if (trimmed.startsWith("- ")) {
                        items.add(unquote(trimmed.removePrefix("- ").trim()))
                        j++
                    } else if (trimmed == "-") {
                        j++
                    } else {
                        break
                    }
                }
                out[key] = if (items.isNotEmpty()) items else ""
                i = j
                continue
            }
            when {
                rest.startsWith("|") || rest.startsWith(">") -> {
                    val block = StringBuilder()
                    var j = i + 1
                    while (j < lines.size) {
                        val next = lines[j]
                        if (next.isBlank()) {
                            block.append('\n')
                            j++
                            continue
                        }
                        val indent = next.length - next.trimStart().length
                        if (indent == 0) break
                        if (block.isNotEmpty() && !block.endsWith("\n")) block.append('\n')
                        block.append(next.trimStart())
                        j++
                    }
                    out[key] = if (rest.startsWith(">")) {
                        block.toString().replace("\n", " ").trim()
                    } else {
                        block.toString().trim()
                    }
                    i = j
                }
                rest.startsWith("[") && rest.endsWith("]") -> out[key] = inlineList(rest)
                else -> out[key] = unquote(rest)
            }
            i++
        }
        return out
    }

    private fun inlineList(raw: String): List<String> =
        raw.removePrefix("[").removeSuffix("]")
            .split(",")
            .map { unquote(it.trim()) }
            .filter { it.isNotEmpty() }

    fun unquote(raw: String): String {
        val text = raw.trim()
        if (text.length >= 2) {
            val first = text.first()
            val last = text.last()
            if ((first == '"' && last == '"') || (first == '\'' && last == '\'')) {
                return text.substring(1, text.length - 1)
                    .replace("\\\"", "\"")
                    .replace("\\n", "\n")
            }
        }
        return text
    }
}
