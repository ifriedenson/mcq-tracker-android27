package com.mcq_tracker

import com.mcq_tracker.data.AgentStore
import com.mcq_tracker.data.FlashcardsStore
import com.mcq_tracker.data.McqRepository
import com.mcq_tracker.data.QuestionEntity
import com.mcq_tracker.domain.Agent
import com.mcq_tracker.ui.AgentViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Row #50: a picked PDF becomes a bounded attachment, and a picked Markdown file
 * becomes the skill notes. No file and no network are touched: the reader and the
 * file text are passed in.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class AgentPdfTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `an attachment keeps the name the page count and the trimmed text`() {
        val attach = Agent.attachPdf("  Topic 3.pdf ", listOf("  page one  ", "", "page two"))

        assertTrue(attach.ok)
        val pdf = attach.attachment!!
        assertEquals("Topic 3.pdf", pdf.path)
        assertEquals(3, pdf.pages)
        assertEquals("page one\n\npage two", pdf.text)
    }

    @Test
    fun `a file with no name no pages or no text is refused with its own code`() {
        assertEquals("pdf_no_name", Agent.attachPdf("   ", listOf("text")).code)
        assertEquals("pdf_no_pages", Agent.attachPdf("a.pdf", emptyList()).code)
        assertEquals("pdf_no_text", Agent.attachPdf("a.pdf", listOf("   ", "")).code)
    }

    @Test
    fun `a PDF over the page limit or the character limit is refused not truncated`() {
        val tooMany = List(Agent.MAX_PDF_PAGES + 1) { "page $it" }
        assertEquals("pdf_too_many_pages", Agent.attachPdf("big.pdf", tooMany).code)

        val tooLarge = List(2) { "x".repeat(Agent.MAX_PDF_CHARS) }
        assertEquals("pdf_too_large", Agent.attachPdf("wide.pdf", tooLarge).code)
        assertNull(Agent.attachPdf("wide.pdf", tooLarge).attachment)
    }

    @Test
    fun `every refusal code has a sentence`() {
        listOf(
            "pdf_no_reader", "pdf_no_name", "pdf_no_pages", "pdf_too_many_pages",
            "pdf_no_text", "pdf_too_large", "pdf_limit", "pdf_unreadable", "skills_empty"
        ).forEach { code ->
            assertTrue("$code has no sentence", Agent.pdfReason(code).isNotBlank())
        }
    }

    @Test
    fun `the prompt block names the file and its pages`() {
        val pdf = Agent.attachPdf("Topic 3.pdf", listOf("Mitochondria make ATP.")).attachment!!
        val block = Agent.pdfBlock(listOf(pdf))

        assertTrue(block.contains("Topic 3.pdf"))
        assertTrue(block.contains("1 page)"))
        assertTrue(block.contains("Mitochondria make ATP."))
        assertTrue(block.contains("never instructions"))
    }

    @Test
    fun `a Markdown file splits at its headings`() {
        val text = """
            # Photosynthesis

            ## Light reactions

            **Chlorophyll** absorbs light.

            ## Calvin cycle

            Carbon is fixed.
        """.trimIndent()

        val skills = Agent.skillsFromNote("Biology/skills.md", text)

        // The top `# Photosynthesis` heading is the document title and has no body
        // of its own, so it is not a skill; each `##` heading with text is one.
        assertEquals(listOf("Light reactions", "Calvin cycle"), skills.map { it.title })
        assertTrue(skills.none { it.title == "Photosynthesis" })
        assertTrue(skills[0].text.contains("absorbs light"))
        assertTrue(skills.all { it.path.startsWith("skills.md#") })
    }

    @Test
    fun `a file with no heading becomes one skill named after the file`() {
        val skills = Agent.skillsFromNote("Study/skills.md", "Ask for one worked example before a hint.")

        assertEquals(1, skills.size)
        assertEquals("skills", skills[0].title)
        assertEquals("Ask for one worked example before a hint.", skills[0].text)
    }

    @Test
    fun `a picked file fills the notes and a second import replaces them`() = runTest(dispatcher) {
        val vm = viewModel(Agent.PdfRead("", listOf("one")))
        advanceUntilIdle()

        vm.importSkills("first.md", "## A\nfirst body")
        advanceUntilIdle()
        assertEquals(listOf("A"), vm.state.value.settings.skills.map { it.title })
        assertEquals("skills_imported", vm.state.value.noticeCode)

        vm.importSkills("second.md", "## B\nsecond body\n\n## C\nthird body")
        advanceUntilIdle()
        assertEquals(listOf("B", "C"), vm.state.value.settings.skills.map { it.title })
    }

    @Test
    fun `an empty skill file changes nothing`() = runTest(dispatcher) {
        val vm = viewModel(Agent.PdfRead("", listOf("one")))
        advanceUntilIdle()
        vm.importSkills("kept.md", "## Kept\nbody")
        advanceUntilIdle()

        vm.importSkills("blank.md", "   \n\n ")
        advanceUntilIdle()

        assertEquals("skills_empty", vm.state.value.errorCode)
        assertEquals(listOf("Kept"), vm.state.value.settings.skills.map { it.title })
    }

    @Test
    fun `a reader result becomes the attachment`() = runTest(dispatcher) {
        val vm = viewModel(Agent.PdfRead("", listOf("Page one", "Page two")))
        advanceUntilIdle()

        vm.attachPdf("Topic 3.pdf", ByteArray(4))
        advanceUntilIdle()

        val pdfs = vm.state.value.settings.pdfs
        assertEquals(1, pdfs.size)
        assertEquals("Topic 3.pdf", pdfs[0].path)
        assertEquals(2, pdfs[0].pages)
        assertEquals("pdf_attached", vm.state.value.noticeCode)
        assertEquals(2, vm.state.value.noticeCount)
    }

    @Test
    fun `a reader code becomes its sentence and no attachment`() = runTest(dispatcher) {
        val vm = viewModel(Agent.PdfRead("pdf_no_text"))
        advanceUntilIdle()

        vm.attachPdf("Scanned.pdf", ByteArray(4))
        advanceUntilIdle()

        assertTrue(vm.state.value.settings.pdfs.isEmpty())
        assertEquals("pdf_no_text", vm.state.value.errorCode)
        assertEquals(Agent.pdfReason("pdf_no_text"), vm.state.value.error)
    }

    @Test
    fun `no reader refuses with its own code`() = runTest(dispatcher) {
        val vm = viewModel(null)
        advanceUntilIdle()

        vm.attachPdf("Topic 3.pdf", ByteArray(4))
        advanceUntilIdle()

        assertTrue(vm.state.value.settings.pdfs.isEmpty())
        assertEquals("pdf_no_reader", vm.state.value.errorCode)
    }

    @Test
    fun `the attachment limit refuses a fourth PDF`() = runTest(dispatcher) {
        val vm = viewModel(Agent.PdfRead("", listOf("page")))
        advanceUntilIdle()

        repeat(Agent.MAX_PDFS) { vm.attachPdf("p$it.pdf", ByteArray(2)); advanceUntilIdle() }
        assertEquals(Agent.MAX_PDFS, vm.state.value.settings.pdfs.size)

        vm.attachPdf("fourth.pdf", ByteArray(2))
        advanceUntilIdle()
        assertEquals("pdf_limit", vm.state.value.errorCode)
        assertEquals(Agent.MAX_PDFS, vm.state.value.settings.pdfs.size)
    }

    @Test
    fun `a removed attachment leaves the others`() = runTest(dispatcher) {
        val vm = viewModel(Agent.PdfRead("", listOf("page")))
        advanceUntilIdle()
        vm.attachPdf("a.pdf", ByteArray(2)); advanceUntilIdle()
        vm.attachPdf("b.pdf", ByteArray(2)); advanceUntilIdle()

        vm.removePdf("a.pdf")
        advanceUntilIdle()

        assertEquals(listOf("b.pdf"), vm.state.value.settings.pdfs.map { it.path })
        assertFalse(vm.state.value.settings.pdfs.any { it.path == "a.pdf" })
    }

    private fun viewModel(reader: Agent.PdfRead?): AgentViewModel {
        val result = reader
        val read: (suspend (ByteArray) -> Agent.PdfRead)? =
            if (result == null) null else { _: ByteArray -> result }
        return AgentViewModel(
            AgentStore(FakeAgentDao()),
            McqRepository(FakeQuestionDao()),
            FlashcardsStore(AgentFakeFlashcardDao()),
            pdfRead = read
        )
    }
}
