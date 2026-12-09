package com.mcq_tracker

import com.mcq_tracker.domain.DocumentImport
import com.mcq_tracker.domain.PdfText
import java.io.ByteArrayOutputStream
import java.util.zip.Deflater
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PdfTextTest {

    /** One text page: `BT … Tj ET`, optionally compressed. */
    private fun pdf(
        contents: List<String>,
        compressed: Boolean = false,
        cmap: String? = null,
        encrypted: Boolean = false
    ): ByteArray {
        val objects = ArrayList<Pair<String, ByteArray?>>()
        fun text(value: String) = value.toByteArray(Charsets.ISO_8859_1)
        fun add(name: String) = name.toByteArray(Charsets.ISO_8859_1)

        val out = ByteArrayOutputStream()
        val offsets = HashMap<Int, Int>()
        // 1 catalog, 2 pages, then page/content pairs from 3, then the font objects.
        val pageNumbers = contents.indices.map { 3 + it * 2 }
        val kids = pageNumbers.joinToString(" ") { "$it 0 R" }
        val fontObject = 3 + contents.size * 2
        val cmapObject = fontObject + 1

        fun objectPart(number: Int, dict: String, stream: ByteArray? = null) {
            offsets[number] = out.size()
            out.write(add("$number 0 obj\n$dict\n"))
            if (stream != null) {
                out.write(add("stream\n"))
                out.write(stream)
                out.write(add("\nendstream\n"))
            }
            out.write(add("endobj\n"))
        }

        out.write(add("%PDF-1.4\n"))
        objectPart(1, "<< /Type /Catalog /Pages 2 0 R >>")
        objectPart(2, "<< /Type /Pages /Kids [$kids] /Count ${contents.size} >>")
        contents.forEachIndexed { index, body ->
            val page = pageNumbers[index]
            val font = if (cmap == null) "" else "/Font << /F1 $fontObject 0 R >>"
            objectPart(
                page,
                "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 612 792] " +
                    "/Resources << $font >> /Contents ${page + 1} 0 R >>"
            )
            val raw = text(body)
            val stream = if (compressed) deflate(raw) else raw
            val filter = if (compressed) " /Filter /FlateDecode" else ""
            objectPart(page + 1, "<< /Length ${stream.size}$filter >>", stream)
        }
        if (cmap != null) {
            objectPart(fontObject, "<< /Type /Font /Subtype /Type0 /BaseFont /Helvetica /ToUnicode $cmapObject 0 R >>")
            val stream = text(cmap)
            objectPart(cmapObject, "<< /Length ${stream.size} >>", stream)
        }
        val trailer = if (encrypted) "trailer\n<< /Size 9 /Root 1 0 R /Encrypt 9 0 R >>\n" else "trailer\n<< /Size 9 /Root 1 0 R >>\n"
        out.write(add(trailer))
        out.write(add("%%EOF\n"))
        return out.toByteArray()
    }

    private fun deflate(raw: ByteArray): ByteArray {
        val deflater = Deflater()
        deflater.setInput(raw)
        deflater.finish()
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(4096)
        while (!deflater.finished()) out.write(buffer, 0, deflater.deflate(buffer))
        deflater.end()
        return out.toByteArray()
    }

    @Test
    fun `one page of text is read`() {
        val result = PdfText.read(pdf(listOf("BT /F1 12 Tf 72 720 Td (Hello World) Tj ET")))
        assertEquals(PdfText.CODE_OK, result.code)
        assertEquals(1, result.pages.size)
        assertEquals("Hello World", result.pages[0].text)
    }

    @Test
    fun `a TJ array keeps a word gap`() {
        val result = PdfText.read(pdf(listOf("BT 72 720 Td [(Hello) -300 (World)] TJ ET")))
        assertEquals("Hello World", result.pages[0].text)
    }

    @Test
    fun `two pages keep the file order`() {
        val result = PdfText.read(
            pdf(listOf("BT 72 720 Td (First page) Tj ET", "BT 72 720 Td (Second page) Tj ET"))
        )
        assertEquals(PdfText.CODE_OK, result.code)
        assertEquals(2, result.pages.size)
        assertEquals("First page", result.pages[0].text)
        assertEquals("Second page", result.pages[1].text)
    }

    @Test
    fun `a flate compressed stream is inflated`() {
        val result = PdfText.read(pdf(listOf("BT 72 720 Td (Compressed text) Tj ET"), compressed = true))
        assertEquals(PdfText.CODE_OK, result.code)
        assertEquals("Compressed text", result.pages[0].text)
    }

    @Test
    fun `a ToUnicode CMap maps a code outside Latin-1`() {
        val cmap = """
            /CIDInit /ProcSet findresource begin
            begincmap
            1 begincodespacerange
            <00> <FF>
            endcodespacerange
            1 beginbfchar
            <01> <03B1>
            endbfchar
            endcmap
        """.trimIndent()
        val result = PdfText.read(pdf(listOf("BT 72 720 Td (\\001) Tj ET"), cmap = cmap))
        assertEquals(PdfText.CODE_OK, result.code)
        assertEquals("\u03B1", result.pages[0].text)
    }

    @Test
    fun `a text break becomes a new line`() {
        val result = PdfText.read(
            pdf(listOf("BT 72 720 Td (Line one) Tj T* (Line two) Tj ET"))
        )
        assertEquals("Line one\nLine two", result.pages[0].text)
    }

    @Test
    fun `a page with no text operators reads as scanned`() {
        val result = PdfText.read(pdf(listOf("q 612 0 0 792 0 0 cm Q")))
        assertEquals(PdfText.CODE_SCANNED, result.code)
        assertTrue(result.text.isEmpty())
    }

    @Test
    fun `an encrypted file says so`() {
        val result = PdfText.read(pdf(listOf("BT 72 720 Td (Hidden) Tj ET"), encrypted = true))
        assertEquals(PdfText.CODE_ENCRYPTED, result.code)
    }

    @Test
    fun `bytes that are not a PDF say unsupported`() {
        assertEquals(PdfText.CODE_UNSUPPORTED, PdfText.read("hello".toByteArray()).code)
        assertEquals(PdfText.CODE_EMPTY, PdfText.read(ByteArray(0)).code)
    }

    @Test
    fun `the document reader turns PDF pages into pages`() {
        val pages = DocumentImport.readPagesForSource(
            pdf(listOf("BT 72 720 Td (First page) Tj ET", "BT 72 720 Td (Second page) Tj ET")),
            "paper.pdf"
        )
        assertEquals(2, pages.total)
        assertEquals(2, pages.pages.size)
        assertEquals("pdf", pages.kind)
        assertEquals("First page", pages.pages[0].text)
    }

    @Test
    fun `a PDF page range past the end is refused`() {
        val bytes = pdf(listOf("BT 72 720 Td (Only page) Tj ET"))
        val error = runCatching { DocumentImport.readPagesForSource(bytes, "paper.pdf", "1-4") }
            .exceptionOrNull()
        assertTrue(error is DocumentImport.DocumentReadException)
        assertEquals("You asked for page 4, but this PDF has 1 page.", error?.message)
        assertNull(runCatching { DocumentImport.readPagesForSource(bytes, "paper.pdf", "1") }.exceptionOrNull())
    }

    @Test
    fun `a scanned PDF keeps the scanned sentence`() {
        val error = runCatching {
            DocumentImport.readPagesForSource(pdf(listOf("q 612 0 0 792 0 0 cm Q")), "scan.pdf")
        }.exceptionOrNull()
        assertTrue(error is DocumentImport.DocumentReadException)
        assertTrue(error?.message.orEmpty().contains("scanned images"))
    }
}
