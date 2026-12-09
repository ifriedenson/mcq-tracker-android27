package com.mcq_tracker.data

import com.mcq_tracker.domain.ProviderHttpError
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** One HTTP reply, exactly as the provider sent it. */
data class ProviderResponse(val status: Int, val body: String)

/**
 * The one place a provider call leaves the device. It is an interface so a test
 * can pass a fake and the view model never needs a network.
 */
interface ProviderTransport {
    suspend fun post(url: String, headers: Map<String, String>, body: String): ProviderResponse
}

/**
 * `HttpURLConnection` from the JDK: the build is offline, so no HTTP library was
 * added. A timeout and a bounded read keep a slow provider from holding the chat.
 */
class HttpProviderTransport(
    private val connectTimeoutMs: Int = 20_000,
    private val readTimeoutMs: Int = 60_000,
    private val maxBytes: Int = 2_000_000
) : ProviderTransport {
    override suspend fun post(url: String, headers: Map<String, String>, body: String): ProviderResponse =
        withContext(Dispatchers.IO) {
            if (url.isBlank()) throw ProviderHttpError("no_base", 0, "No base URL is set for this provider.")
            val connection = try {
                (URL(url).openConnection() as HttpURLConnection)
            } catch (e: Exception) {
                throw ProviderHttpError("unreachable", 0, "Couldn't reach the provider. Check the base URL.")
            }
            try {
                connection.requestMethod = "POST"
                connection.connectTimeout = connectTimeoutMs
                connection.readTimeout = readTimeoutMs
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                headers.forEach { (name, value) -> connection.setRequestProperty(name, value) }
                connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                val status = connection.responseCode
                val stream = if (status in 200..299) connection.inputStream else connection.errorStream
                val text = stream?.use { input ->
                    input.bufferedReader(Charsets.UTF_8).readText().take(maxBytes)
                }.orEmpty()
                ProviderResponse(status, text)
            } catch (e: IOException) {
                throw ProviderHttpError("unreachable", 0, "Couldn't reach the provider. Check your internet connection.")
            } finally {
                connection.disconnect()
            }
        }
}
