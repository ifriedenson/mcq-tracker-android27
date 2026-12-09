package com.mcq_tracker

import com.mcq_tracker.domain.AgentProvider
import com.mcq_tracker.domain.AgentProviderUnavailable
import com.mcq_tracker.domain.AgentRequest
import com.mcq_tracker.domain.DocumentImport
import com.mcq_tracker.domain.OcrImport
import com.mcq_tracker.domain.PaperScanner
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class DocumentImportTest {
    private fun zip(entries: Map<String, String>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            entries.forEach { (name, text) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(text.toByteArray())
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    private fun docx(body: String): ByteArray = zip(
        mapOf(
            "word/document.xml" to
                "<w:document><w:body>$body</w:body></w:document>"
        )
    )

    @Test
    fun documentKindsLabelsAndBaseNamesMatchThePlugin() {
        assertEquals("pptx", DocumentImport.documentKind("Deck.PPTX"))
        assertEquals("PowerPoint Show", DocumentImport.documentLabel("x.ppsx"))
        assertEquals("Word", DocumentImport.documentLabel("x.docm"))
        assertEquals("OpenDocument presentation", DocumentImport.documentLabel("x.odp"))
        assertEquals("", DocumentImport.documentKind("x.doc"))
        assertEquals("document", DocumentImport.documentLabel("x.doc"))
        assertEquals("unit 1", DocumentImport.documentBaseName("slides/unit 1.pptx"))
    }

    @Test
    fun docxReadsParagraphsTabsAndPageBreaks() {
        val bytes = docx(
            "<w:p><w:r><w:t>Question </w:t></w:r><w:r><w:t>one</w:t></w:r></w:p>" +
                "<w:p><w:r><w:t>A</w:t><w:tab/><w:t>B</w:t><w:br/><w:t>C</w:t></w:r></w:p>" +
                "<w:p><w:r><w:br w:type=\"page\"/></w:r><w:r><w:t>Second page</w:t></w:r></w:p>"
        )
        val read = DocumentImport.readDocumentPages(bytes, "unit.docx")
        assertEquals("docx", read.kind)
        assertEquals(2, read.total)
        assertEquals("Question one\nA\tB\nC", read.pages[0].text)
        assertEquals("Second page", read.pages[1].text)
        assertEquals(
            "That page range has no pages (the document has 2).",
            runCatching { DocumentImport.readDocumentPages(bytes, "unit.docx", "9") }.exceptionOrNull()?.message
        )
        assertEquals(
            "I couldn't read the page range \"x\". Use something like 1-10 or 2,4,6-8.",
            runCatching { DocumentImport.readDocumentPages(bytes, "unit.docx", "x") }.exceptionOrNull()?.message
        )
    }

    @Test
    fun pptxReadsSlidesInNumericOrder() {
        val bytes = zip(
            mapOf(
                "ppt/slides/slide10.xml" to "<p:sld><a:p><a:r><a:t>Ten</a:t></a:r></a:p></p:sld>",
                "ppt/slides/slide2.xml" to "<p:sld><a:p><a:r><a:t>Two</a:t></a:r></a:p></p:sld>",
                "ppt/slides/slide1.xml" to
                    "<p:sld><a:p><a:r><a:t>One</a:t></a:r></a:p><a:p><a:t>B</a:t></a:p></p:sld>"
            )
        )
        val read = DocumentImport.readDocumentPages(bytes, "deck.pptx")
        assertEquals(listOf("One\nB", "Two", "Ten"), read.pages.map { it.text })
        assertEquals(3, read.total)
    }

    @Test
    fun openDocumentTextAndPresentationUseTheirXml() {
        val odt = zip(
            mapOf(
                "content.xml" to
                    "<office:text><text:h>Title</text:h><text:p>A<text:tab/>B</text:p></office:text>"
            )
        )
        assertEquals(listOf("Title\nA B"), DocumentImport.readDocumentPages(odt, "notes.odt").pages.map { it.text })

        val odp = zip(
            mapOf(
                "content.xml" to
                    "<office:presentation><draw:page><text:p>Slide one</text:p></draw:page>" +
                    "<draw:page><text:p>Slide two</text:p></draw:page></office:presentation>"
            )
        )
        assertEquals(listOf("Slide one", "Slide two"), DocumentImport.readDocumentPages(odp, "deck.odp").pages.map { it.text })
    }

    @Test
    fun textHtmlRtfAndFormFeedsBecomePages() {
        val text = DocumentImport.readDocumentPages("one\u000c two \u000c".toByteArray(), "notes.txt")
        assertEquals(listOf("one", "two"), text.pages.map { it.text })
        assertEquals(listOf("A & B", "C"), DocumentImport.htmlText("<p>A &amp; B</p><p>C</p>").lines())
        assertTrue(DocumentImport.rtfText("{\\rtf1 First\\par Second}").contains("First\nSecond"))
    }

    @Test
    fun emptyAndBrokenDocumentsUseThePluginErrors() {
        assertEquals(
            "This PowerPoint file has no slides this plugin can read.",
            runCatching {
                DocumentImport.readDocumentPages(zip(mapOf("ppt/slides/other.xml" to "x")), "deck.pptx")
            }.exceptionOrNull()?.message
        )
        assertEquals(
            "This Word file has no readable document text.",
            runCatching { DocumentImport.readDocumentPages(zip(mapOf("word/styles.xml" to "x")), "doc.docx") }
                .exceptionOrNull()?.message
        )
        assertEquals(
            "This text file has no readable text.",
            runCatching { DocumentImport.readDocumentPages("   ".toByteArray(), "empty.txt") }
                .exceptionOrNull()?.message
        )
        assertEquals(
            "This plugin can't read .doc files. Use a PDF, PowerPoint, Word, OpenDocument, HTML, RTF, Markdown, CSV or text file.",
            runCatching { DocumentImport.readDocumentPages(byteArrayOf(1), "old.doc") }.exceptionOrNull()?.message
        )
        assertTrue(
            runCatching { DocumentImport.readDocumentPages(byteArrayOf(1, 2, 3), "broken.docx") }
                .exceptionOrNull()?.message.orEmpty().startsWith("This file isn't a valid Office file:")
        )
    }

    @Test
    fun aPdfWithNoPageObjectsSaysItCannotReadTheFile() {
        // Row #52 replaced the "needs a PDF text engine" boundary with PdfText.
        // A header and nothing else is still unreadable, so the reader must say
        // which reason it could not use, not report empty pages.
        try {
            DocumentImport.readPagesForSource("%PDF-1.4".toByteArray(), "paper.pdf")
            fail("A file with no page objects must not become pages")
        } catch (e: DocumentImport.DocumentReadException) {
            assertTrue(e.message.orEmpty().contains("can't be read as a PDF"))
        }
    }

    @Test
    fun readabilityGateMatchesThePlugin() {
        val pages = listOf(
            DocumentImport.Page(1, "1. What is 2 + 2?\nA. 3\nB. 4\nQuestion 2: Name a gas that is inert and common in the atmosphere."),
            DocumentImport.Page(2, "3. True or false: the Sun is a star?\nQ 4: Explain why the sky appears blue during the day.")
        )
        val check = DocumentImport.checkDocumentText(pages, "pdf", "paper.pdf")
        assertTrue(check.ok)
        assertEquals(4, check.likelyQuestions)
        assertEquals(2, check.pages)
        assertTrue(check.summary.startsWith("Read 2 pages ("))
        assertTrue(check.summary.endsWith("About 4 question starts spotted."))

        val scanned = DocumentImport.checkDocumentText(listOf(DocumentImport.Page(1, "tiny")), "pdf", "paper.pdf")
        assertFalse(scanned.ok)
        assertTrue(scanned.message.startsWith("This PDF has almost no readable text"))
        assertTrue(scanned.message.contains("Run it through text recognition (OCR) first"))
        assertEquals(
            "This Word file has almost no readable text. If it is a scanned document, " +
                "Run it through text recognition (OCR) first, for example by opening it in Google Drive or Adobe, then try again.",
            DocumentImport.unreadableMessage("docx", "Word")
        )
    }

    @Test
    fun chunkingUses9000CharactersFivePagesAndOnePageOverlap() {
        val pages = (1..7).map { DocumentImport.Page(it, "x".repeat(4000)) }
        val chunks = DocumentImport.chunkPages(pages)
        assertEquals(6, chunks.size)
        assertEquals(listOf(1, 2), chunks[0].map { it.n })
        assertEquals(listOf(2, 3), chunks[1].map { it.n })
        assertTrue(DocumentImport.chunkText(chunks[0]).startsWith("--- Page 1 ---"))
    }

    @Test
    fun answerKeyAndSplitNotesParseLooseMarkersAndCodeFences() {
        val key = DocumentImport.answerKeyText(
            listOf(
                DocumentImport.Page(1, "Questions"),
                DocumentImport.Page(4, "Answer Key\n1. A\n2. B\n3. C\n4. D\n5. A\n6. B\n7. C\n8. D")
            )
        )
        assertTrue(key.startsWith("--- Page 4 ---"))
        val reply = """
            Here are the notes.
            =====NOTE=====
            ---
            question_id: PREFIX-Q01
            ---
            ## Question
            One
            =====NOTE=====
            ---
            question_id: PREFIX-Q02
            ---
            ## Question
            Two
        """.trimIndent()
        assertEquals(2, DocumentImport.splitNotes(reply).size)
        assertEquals(2, DocumentImport.splitNotes("```markdown\n$reply\n```").size)
    }

    @Test
    fun extractionRequestCarriesTheExactPromptKeyAndCarryBlocks() {
        val chunk = listOf(DocumentImport.Page(2, "Q1\nA. one"), DocumentImport.Page(3, "Q2"))
        val request = DocumentImport.extractRequest(chunk, "--- Page 9 ---\n1. A", listOf("Passage"), "model")
        assertEquals(DocumentImport.API_SYSTEM, request.system)
        assertEquals(8000, request.maxTokens)
        assertEquals("model", request.model)
        val user = request.messages.single().content
        assertTrue(user.startsWith("Pages 2-3 of the document:"))
        assertTrue(user.contains("ANSWER KEY FROM ELSEWHERE IN THE DOCUMENT:"))
        assertTrue(user.contains("PASSAGES CARRIED OVER FROM EARLIER PAGES:\n[Passage 1]\nPassage"))
    }

    @Test
    fun extractionRunsThroughTheProviderSeamAndNeverInventsOne() = runBlocking {
        val requests = mutableListOf<AgentRequest>()
        val provider = AgentProvider { request ->
            requests += request
            "=====NOTE=====\n---\nquestion_id: PREFIX-Q01\n---\n\n## Question\nOne\n\n## Answer Choices\n- A. x\n- B. y\n\n## Answer\n> [!answer]- Reveal answer\n> **Correct Answer: A**\n"
        }
        val pages = listOf(DocumentImport.Page(1, "1. Question one\nA. x\nB. y"))
        val result = DocumentImport.extract(pages, provider, "test-model", "unit.docx", "UNIT")
        assertEquals(1, result.notes.size)
        assertEquals("UNIT-Q01.md", result.notes.single().first)
        assertEquals(1, requests.size)
        assertEquals(8000, requests.single().maxTokens)

        try {
            DocumentImport.extract(pages, null, "m", "unit.docx")
            fail("No provider must refuse rather than fake a reply")
        } catch (e: AgentProviderUnavailable) {
            assertTrue(e.message.orEmpty().contains("No AI provider is configured"))
        }
    }

    @Test
    fun ocrPromptCleanupAndNoteBuilderMatchThePlugin() {
        assertEquals("Transcribe page 3. Return the page text only.", OcrImport.ocrPrompt(3))
        assertEquals("Transcribe page 1. Return the page text only.", OcrImport.ocrPrompt(0))
        assertEquals("Line one\nLine two", OcrImport.cleanOcrText("```text\nLine one\nLine two\n```"))
        assertEquals("Line one", OcrImport.cleanOcrText("Here is the transcription:\nLine one"))
        val note = OcrImport.buildOcrNote(
            listOf(OcrImport.Page(1, "Page one"), OcrImport.Page(2, " ")),
            OcrImport.NoteMeta(
                title = "Scan",
                sourcePath = "Paper scans/scan.pdf",
                sourceName = "scan.pdf",
                model = "vision-model",
                date = "2026-12-06"
            )
        )
        assertEquals("Scan", note.title)
        assertTrue(note.text.contains("ocr_pages: 1"))
        assertTrue(note.text.contains("ocr_source: \"[[Paper scans/scan.pdf]]\""))
        assertTrue(note.text.contains("> [!note] AI vision transcription"))
        assertTrue(note.text.contains("## Page 1\n\nPage one"))
        assertEquals(
            "There is no OCR text to save.",
            runCatching { OcrImport.buildOcrNote(listOf(OcrImport.Page(1, "  "))) }.exceptionOrNull()?.message
        )
        val request = OcrImport.visionRequest(2, "abc", "image/jpeg", "vision-model")
        assertEquals(OcrImport.OCR_SYSTEM, request.system)
        assertEquals("Transcribe page 2. Return the page text only.", request.messages.single().content)
        assertEquals(1800, request.maxTokens)
        assertEquals(com.mcq_tracker.domain.AgentImage("abc", "image/jpeg"), request.images.single())
    }

    @Test
    fun paperScannerReadsJpegGeometryAndWritesAPdf() {
        val jpeg = byteArrayOf(
            0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xC0.toByte(),
            0x00, 0x11, 0x08, 0x00, 0x10, 0x00, 0x20,
            0x03, 0x01, 0x22, 0x00, 0x02, 0x11, 0x01, 0x03, 0x11, 0x01
        )
        assertEquals(32 to 16, PaperScanner.jpegSize(jpeg))
        assertEquals("That file is not a JPEG image.", runCatching { PaperScanner.jpegSize(byteArrayOf(1, 2)) }.exceptionOrNull()?.message)
        val geometry = PaperScanner.scanGeometry(4000, 3000, PaperScanner.Crop(0.1, 0.2, 0.5, 0.5), 90, 1200)
        assertEquals(2000, geometry.sourceWidth)
        assertEquals(1500, geometry.sourceHeight)
        assertEquals(900, geometry.width)
        assertEquals(1200, geometry.height)
        assertEquals(0.6, geometry.scale, 0.0001)
        assertEquals(90, geometry.rotation)
        assertEquals(PaperScanner.Crop(0.99, 0.0, 0.01, 1.0), PaperScanner.normalizeCrop(PaperScanner.Crop(2.0, -1.0, 0.0, 9.0)))

        val pdf = PaperScanner.buildPdfFromJpegs(listOf(PaperScanner.JpegPage(jpeg, 32, 16)))
        assertArrayEquals("%PDF-1.4".toByteArray(), pdf.copyOfRange(0, 8))
        assertTrue(pdf.toString(Charsets.ISO_8859_1).contains("/MediaBox [0 0 32 16]"))
        assertTrue(pdf.toString(Charsets.ISO_8859_1).endsWith("%%EOF\n"))
        assertEquals("Add at least one photo first.", runCatching {
            PaperScanner.buildPdfFromJpegs(emptyList())
        }.exceptionOrNull()?.message)
    }
}
