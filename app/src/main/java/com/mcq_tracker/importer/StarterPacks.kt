package com.mcq_tracker.importer

import android.content.Context
import java.io.IOException

/** The plugin's two shipped packs (`samples/starter-pack/`), read from assets. */
object StarterPacks {
    data class Pack(val id: String, val label: String, val file: String, val prefix: String, val count: Int)

    val PACKS = listOf(
        Pack("ap-world", "AP World History: Modern", "ap-world-history.txt", "STARTER-APW", 12),
        Pack("sat-math", "SAT Math", "sat-math.txt", "STARTER-SAT", 10)
    )

    fun pack(id: String): Pack? = PACKS.firstOrNull { it.id == id }

    fun read(context: Context, pack: Pack): String? = try {
        context.assets.open("starter-packs/${pack.file}").bufferedReader().use { it.readText() }
    } catch (e: IOException) {
        null
    }

    /**
     * Parse the pack and turn each block into an ordinary note. The ids are
     * prefixed per pack so the two packs never collide with each other.
     */
    fun entries(context: Context, pack: Pack): List<NoteImporter.Entry> {
        val text = read(context, pack) ?: return emptyList()
        val parsed = QuickAdd.parse(text)
        return parsed.items.mapIndexed { index, item ->
            val qid = "%s-%03d".format(pack.prefix, index + 1)
            NoteImporter.Entry("starter-packs/${pack.id}/$qid.md", QuickAdd.toNote(item, qid))
        }
    }
}
