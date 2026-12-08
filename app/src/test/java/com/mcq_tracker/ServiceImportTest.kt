package com.mcq_tracker

import com.mcq_tracker.domain.ServiceImport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ServiceImportTest {
    @Test
    fun evernoteExportKeepsTitleHtmlBodyTagsDateAndUrl() {
        val enex = """
            <?xml version="1.0" encoding="UTF-8"?>
            <en-export>
              <note>
                <title>Cell &amp; energy</title>
                <created>20260201T101500Z</created>
                <content><![CDATA[<en-note><div>Mitochondria</div><ul><li>ATP</li></ul></en-note>]]></content>
                <tag>Biology</tag><tag>#exam prep</tag>
                <source-url>https://example.test/note</source-url>
              </note>
              <note><content></content></note>
            </en-export>
        """.trimIndent()
        val detected = ServiceImport.detectServiceExport(enex, "anything.txt")
        assertEquals("evernote", detected.kind)
        val parsed = ServiceImport.parseServiceExport(enex, detected.kind, "")
        assertTrue(parsed.ok)
        assertEquals(1, parsed.records.size)
        val record = parsed.records.single()
        assertEquals("Cell & energy", record.title)
        assertEquals("Mitochondria\n\n- ATP", record.body)
        assertEquals(listOf("biology", "exam-prep"), record.tags)
        assertEquals("2026-02-01T10:15:00Z", record.created)
        assertEquals("Evernote", record.service)
        assertEquals("https://example.test/note", record.url)
        assertEquals(2, parsed.total)
        assertEquals(1, parsed.skipped)
    }

    @Test
    fun keepJsonSkipsTrashedNotesAndBuildsListItems() {
        val json = """
            [{"title":"Shopping","listContent":[
              {"text":"milk","isChecked":false},
              {"text":"bread","isChecked":true},
              {"text":""}
            ],"labels":[{"name":"Home"}],"createdTimestampUsec":1767225600000000},
            {"title":"Gone","textContent":"x","isTrashed":true}]
        """.trimIndent()
        val detected = ServiceImport.detectServiceExport(json, "")
        assertEquals("keep", detected.kind)
        val parsed = ServiceImport.parseServiceExport(json, detected.kind, "")
        assertTrue(parsed.ok)
        val record = parsed.records.single()
        assertEquals("Shopping", record.title)
        assertEquals("- [ ] milk\n- [x] bread", record.body)
        assertEquals(listOf("home"), record.tags)
        assertEquals("2026-01-01T00:00:00Z", record.created)
        assertEquals(1, parsed.skipped)
    }

    @Test
    fun keepHtmlReadsTitleContentAndLabels() {
        val html = """
            <html><body>
            <h1 class="title">Trip ideas</h1>
            <div class="content">Go <b>north</b><br>Then east</div>
            <ul class="labels"><li>Travel</li><li>Summer</li></ul>
            </body></html>
        """.trimIndent()
        val parsed = ServiceImport.parseServiceExport(html, "keep", "")
        assertTrue(parsed.ok)
        assertEquals("Trip ideas", parsed.records.single().title)
        assertEquals("Go north\nThen east", parsed.records.single().body)
        assertEquals(listOf("travel", "summer"), parsed.records.single().tags)
    }

    @Test
    fun airtableJsonFlattensFieldsAndArrayValues() {
        val json = """
            {"records":[
              {"id":"rec1","createdTime":"2026-03-04T05:06:07.000Z","fields":{
                "Name":"Mitosis","Tags":["bio","exam"],"Notes":"Four phases","Score":8
              }}
            ]}
        """.trimIndent()
        assertEquals("airtable", ServiceImport.detectServiceExport(json, "").kind)
        val parsed = ServiceImport.parseServiceExport(json, "airtable", "")
        assertTrue(parsed.ok)
        val record = parsed.records.single()
        assertEquals("Mitosis", record.title)
        assertEquals("bio, exam", record.tags.joinToString(", "))
        assertEquals("2026-03-04T05:06:07Z", record.created)
        assertTrue(record.body.contains("## Notes\nFour phases"))
        assertTrue(record.body.contains("## Score\n8"))
    }

    @Test
    fun csvHandlesQuotedCommasNewlinesAndDoubleQuotes() {
        val csv = "Name,Tags,Created,Notes,URL\n" +
            "\"A, quoted title\",\"bio, exam\",2026-02-03,\"line one\nline \"\"two\"\"\",https://example.test/a"
        assertEquals("database", ServiceImport.detectServiceExport(csv, "export.csv").kind)
        val parsed = ServiceImport.parseServiceExport(csv, "database", "export.csv")
        assertTrue(parsed.ok)
        val record = parsed.records.single()
        assertEquals("A, quoted title", record.title)
        assertEquals(listOf("bio", "exam"), record.tags)
        assertEquals("2026-02-03", record.created)
        assertEquals("## Notes\nline one\nline \"two\"", record.body)
        assertEquals("https://example.test/a", record.url)
    }

    @Test
    fun csvWithoutHeaderIsRefused() {
        val parsed = ServiceImport.parseServiceExport("only one line", "database", "x.csv")
        assertFalse(parsed.ok)
        assertEquals(
            "That CSV export has no data rows: it needs a header row and at least one record.",
            parsed.error
        )
    }

    @Test
    fun notionMarkdownUsesHeadingAndTagLine() {
        val text = """
            # Cell transport
            tags: Biology, Exam Prep
            Diffusion moves down a gradient.
            #science
        """.trimIndent()
        assertEquals("notion", ServiceImport.detectServiceExport(text, "note.md").kind)
        val parsed = ServiceImport.parseServiceExport(text, "notion", "note.md")
        assertTrue(parsed.ok)
        val record = parsed.records.single()
        assertEquals("Cell transport", record.title)
        assertEquals(listOf("biology", "exam-prep"), record.tags)
        assertEquals("Diffusion moves down a gradient.\n#science", record.body)
    }

    @Test
    fun bearMarkdownStripsHashTagsFromTitleAndBody() {
        val text = """
            # Photosynthesis #biology #exam
            Light reactions make ATP. #study
        """.trimIndent()
        assertEquals("bear", ServiceImport.detectServiceExport(text, "note.md").kind)
        val parsed = ServiceImport.parseServiceExport(text, "bear", "note.md")
        assertTrue(parsed.ok)
        assertEquals("Photosynthesis", parsed.records.single().title)
        assertEquals("Light reactions make ATP.", parsed.records.single().body)
        assertEquals(listOf("biology", "exam"), parsed.records.single().tags)
    }

    @Test
    fun roamJsonWalksNestedBlocksAndTags() {
        val json = """
            [{"title":"Networks","create-time":1767225600000,"children":[
              {"string":"Layer #core","children":[{"string":"Physical"}]},
              {"string":"#[[exam prep]]"}
            ]}]
        """.trimIndent()
        assertEquals("roam", ServiceImport.detectServiceExport(json, "").kind)
        val parsed = ServiceImport.parseServiceExport(json, "roam", "")
        assertTrue(parsed.ok)
        val record = parsed.records.single()
        assertEquals("Networks", record.title)
        assertEquals("- Layer #core\n  - Physical\n- #[[exam prep]]", record.body)
        assertEquals(listOf("core", "exam-prep"), record.tags)
        assertEquals("2026-01-01T00:00:00Z", record.created)
    }

    @Test
    fun detectionAndErrorsUseThePluginWording() {
        assertEquals(
            "That export is empty.",
            ServiceImport.parseServiceExport("   ", "evernote", "").error
        )
        assertEquals(
            "That file starts like JSON but cannot be read as JSON.",
            ServiceImport.detectServiceExport("{broken", "").error
        )
        assertTrue(
            ServiceImport.detectServiceExport("", "notes.textbundle").error
                .startsWith("Bear's .textbundle/.textpack bundles are not imported:")
        )
        assertEquals(
            "That HTML page is not a Google Keep Takeout note (no note content container).",
            ServiceImport.detectServiceExport("<html><body>hello</body></html>", "").error
        )
        assertEquals(
            "That export is not one of the supported formats (Evernote .enex, Google Keep JSON/HTML, " +
                "Airtable JSON/CSV, Notion CSV/Markdown, Bear Markdown, Roam JSON).",
            ServiceImport.detectServiceExport("plain words", "").error
        )
    }

    @Test
    fun boundsAndNoteMarkdownMatchThePlugin() {
        val records = (1..510).joinToString(",", prefix = "[", postfix = "]") { "{\"Name\":\"Note $it\"}" }
        val parsed = ServiceImport.parseServiceExport(records, "airtable", "")
        assertTrue(parsed.ok)
        assertEquals(ServiceImport.MAX_NOTES, parsed.records.size)

        val tags = (1..70).joinToString(",") { "tag$it" }
        assertEquals(ServiceImport.MAX_TAGS, ServiceImport.normalizeTags(tags).size)
        assertEquals(ServiceImport.MAX_TAG, ServiceImport.normalizeTags("abcdefghijklmnopqrstuvwxyz0123456789LONG").single().length)
        assertEquals(ServiceImport.MAX_TITLE, ServiceImport.cleanTitle("x".repeat(300)).length)
        assertEquals(ServiceImport.MAX_BODY, ServiceImport.clampBody("x".repeat(300_000)).length)
    }

    @Test
    fun recordMarkdownAndFileNamesFollowThePlugin() {
        val record = ServiceImport.Record(
            title = "A/B: \"C\" #1",
            body = "Body",
            tags = listOf("Bio", "Exam Prep"),
            created = "2026-02-01T10:15:00Z",
            service = "Notion",
            url = "https://example.test/n"
        )
        val markdown = ServiceImport.recordMarkdown(record)
        assertTrue(markdown.startsWith("---\n\"title\": ") || markdown.startsWith("---\ntitle: "))
        assertTrue(markdown.contains("created: \"2026-02-01T10:15:00Z\""))
        assertTrue(markdown.contains("source_url: \"https://example.test/n\""))
        assertTrue(markdown.contains("imported_from: \"Notion\""))
        assertTrue(markdown.contains("  - bio\n  - exam-prep"))
        assertTrue(markdown.endsWith("# A/B: \"C\" #1\n\nBody\n"))
        assertEquals("A B C 1.md", ServiceImport.noteFileName(record.title))
        assertEquals("Untitled note.md", ServiceImport.noteFileName("***"))
        assertEquals("Imports/Note.md", ServiceImport.uniqueNotePath("Imports/", "Note", emptySet()))
        assertEquals(
            "Imports/Note (2).md",
            ServiceImport.uniqueNotePath("Imports", "Note", setOf("Imports/Note.md"))
        )
        assertEquals("Note.md", ServiceImport.uniqueNotePath("", "Note", emptySet()))
    }

    @Test
    fun htmlToTextDecodesEntitiesAndKeepsBlockBreaks() {
        val text = ServiceImport.htmlToText("<p>A&nbsp;&amp; B</p><div>C&#33;</div><script>x</script>")
        assertEquals("A & B\n\nC!", text)
    }
}
