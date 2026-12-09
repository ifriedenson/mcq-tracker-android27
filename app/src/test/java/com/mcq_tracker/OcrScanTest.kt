package com.mcq_tracker

import com.mcq_tracker.data.ProviderResponse
import com.mcq_tracker.data.ProviderTransport
import com.mcq_tracker.domain.AgentProviders
import com.mcq_tracker.domain.OcrImport
import com.mcq_tracker.domain.PaperScanner
import com.mcq_tracker.ui.OcrProvider
import com.mcq_tracker.ui.OcrViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private class FakeTransport(private val response: ProviderResponse) : ProviderTransport {
    var calls = 0
    var lastBody = ""
    var lastUrl = ""
    var lastHeaders: Map<String, String> = emptyMap()

    override suspend fun post(url: String, headers: Map<String, String>, body: String): ProviderResponse {
        calls += 1
        lastUrl = url
        lastHeaders = headers
        lastBody = body
        return response
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class OcrScanTest {
    private val dispatcher = StandardTestDispatcher()

    /** A tiny JPEG header; the reader only checks the magic bytes and the size. */
    private fun jpeg(size: Int = 64): ByteArray =
        ByteArray(size).also { it[0] = 0xFF.toByte(); it[1] = 0xD8.toByte() }

    private fun reply(text: String, prompt: Int = 11, completion: Int = 7): String = JSONObject()
        .put("choices", org.json.JSONArray().put(JSONObject().put("message", JSONObject().put("content", text))))
        .put("usage", JSONObject().put("prompt_tokens", prompt).put("completion_tokens", completion))
        .toString()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(
        transport: ProviderTransport?,
        key: String = "test-key",
        text: String? = null,
        built: MutableList<String> = mutableListOf()
    ) = OcrViewModel(
        transport = transport,
        keyFor = { key },
        provider = { OcrProvider(preset = "openai", baseUrl = "", model = "gpt-test") },
        onBuildNote = { built += it }
    )

    @Test
    fun `a picked file must be a JPEG of a usable size`() {
        assertEquals(OcrImport.CODE_NO_PHOTO, OcrImport.imageCode(null))
        assertEquals(OcrImport.CODE_NO_PHOTO, OcrImport.imageCode(ByteArray(0)))
        assertEquals(OcrImport.CODE_NOT_JPEG, OcrImport.imageCode(byteArrayOf(0x50, 0x4B, 1, 2)))
        assertEquals("", OcrImport.imageCode(jpeg()))
        val huge = ByteArray(OcrImport.MAX_IMAGE_BYTES + 1).also {
            it[0] = 0xFF.toByte(); it[1] = 0xD8.toByte()
        }
        assertEquals(OcrImport.CODE_TOO_LARGE, OcrImport.imageCode(huge))
    }

    @Test
    fun `the request body carries the page image and the prompt`() {
        val openAi = JSONObject(
            OcrImport.visionBody(AgentProviders.PRESETS.first { it.id == "openai" }, "gpt-test", 1, "QUJD", "image/jpeg")
        )
        val messages = openAi.getJSONArray("messages")
        assertEquals("system", messages.getJSONObject(0).getString("role"))
        val content = messages.getJSONObject(1).getJSONArray("content")
        assertEquals("text", content.getJSONObject(0).getString("type"))
        assertEquals("image_url", content.getJSONObject(1).getString("type"))
        assertEquals(
            "data:image/jpeg;base64,QUJD",
            content.getJSONObject(1).getJSONObject("image_url").getString("url")
        )

        val anthropic = JSONObject(
            OcrImport.visionBody(AgentProviders.PRESETS.first { it.id == "anthropic" }, "claude", 2, "QUJD")
        )
        assertEquals(OcrImport.OCR_SYSTEM, anthropic.getString("system"))
        val blocks = anthropic.getJSONArray("messages").getJSONObject(0).getJSONArray("content")
        assertEquals("image", blocks.getJSONObject(0).getString("type"))
        assertEquals("QUJD", blocks.getJSONObject(0).getJSONObject("source").getString("data"))
        assertEquals("text", blocks.getJSONObject(1).getString("type"))
    }

    @Test
    fun `no key means no request and a named refusal`() = runTest(dispatcher) {
        val transport = FakeTransport(ProviderResponse(200, reply("text")))
        val vm = viewModel(transport, key = "")
        vm.takenPhoto(jpeg())
        vm.readPage()
        advanceUntilIdle()
        assertEquals(OcrImport.CODE_NO_KEY, vm.state.value.errorCode)
        assertEquals(0, transport.calls)
    }

    @Test
    fun `a good reply fills the text box`() = runTest(dispatcher) {
        val transport = FakeTransport(ProviderResponse(200, reply("```text\nMitochondria make ATP.\n```")))
        val vm = viewModel(transport)
        vm.takenPhoto(jpeg())
        vm.readPage()
        advanceUntilIdle()
        assertEquals("Mitochondria make ATP.", vm.state.value.text)
        assertEquals("", vm.state.value.errorCode)
        assertTrue(transport.lastBody.contains("image_url"))
        assertEquals("Bearer test-key", transport.lastHeaders["Authorization"])
        assertTrue(transport.lastUrl.endsWith("/chat/completions"))
    }

    @Test
    fun `a provider error keeps the photo and names the code`() = runTest(dispatcher) {
        val transport = FakeTransport(
            ProviderResponse(401, JSONObject().put("error", JSONObject().put("message", "bad key sk-abcdefgh1")).toString())
        )
        val vm = viewModel(transport)
        vm.takenPhoto(jpeg())
        vm.readPage()
        advanceUntilIdle()
        assertEquals("rejected_key", vm.state.value.errorCode)
        assertTrue(vm.state.value.photo != null)
        assertEquals("", vm.state.value.text)
        assertFalse(vm.state.value.errorCode.contains("sk-"))
    }

    /**
     * A blank reply is refused inside [ProviderRequest.reply], which raises the
     * `empty_reply` code, so the screen shows that sentence rather than the
     * no-text one. The test asserts the code path that really runs.
     */
    @Test
    fun `an empty reply is reported with its code`() = runTest(dispatcher) {
        val transport = FakeTransport(ProviderResponse(200, reply("   ")))
        val vm = viewModel(transport)
        vm.takenPhoto(jpeg())
        vm.readPage()
        advanceUntilIdle()
        assertEquals("empty_reply", vm.state.value.errorCode)
        assertEquals("", vm.state.value.text)
    }

    @Test
    fun `building a note hands the text to the import path once`() = runTest(dispatcher) {
        val built = mutableListOf<String>()
        val vm = viewModel(null, built = built)
        vm.takenPhoto(jpeg())
        vm.buildNote()
        assertEquals(OcrImport.CODE_NO_TEXT, vm.state.value.errorCode)
        assertTrue(built.isEmpty())

        vm.updateText("The thylakoid membrane holds the photosystems.")
        vm.buildNote()
        assertEquals(1, built.size)
        assertTrue(built.first().contains("The thylakoid membrane holds the photosystems."))
        assertTrue(built.first().contains("ocr: true"))
        assertTrue(vm.state.value.noteBuilt)
    }

    @Test
    fun `the recognised text is capped`() {
        val long = "a".repeat(OcrImport.MAX_TEXT_CHARS + 500)
        assertEquals(OcrImport.MAX_TEXT_CHARS, OcrImport.noteText(long).length)
    }

    @Test
    fun `a crop keeps the photo inside the frame`() {
        val vm = viewModel(null)
        vm.takenPhoto(jpeg())
        vm.setCrop(PaperScanner.Crop(x = 0.9, y = 0.9, w = 1.0, h = 1.0))
        val crop = vm.state.value.crop
        assertTrue(crop.x + crop.w <= 1.0001)
        assertTrue(crop.y + crop.h <= 1.0001)
        vm.rotate(-90)
        assertEquals(270, vm.state.value.rotation)
        vm.rotate(180)
        assertEquals(90, vm.state.value.rotation)
    }
}
