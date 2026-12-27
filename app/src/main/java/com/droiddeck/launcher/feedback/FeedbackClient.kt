package com.droiddeck.launcher.feedback

import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL

sealed interface FeedbackSubmitResult {
    data object Success : FeedbackSubmitResult
    data class HttpError(val status: Int, val error: String? = null) : FeedbackSubmitResult
    data object Timeout : FeedbackSubmitResult
    data object NetworkError : FeedbackSubmitResult
}

data class FeedbackHttpResponse(val status: Int, val body: String)

fun interface FeedbackTransport {
    fun post(url: String, body: String, timeoutMs: Int): FeedbackHttpResponse
}

object UrlConnectionFeedbackTransport : FeedbackTransport {
    override fun post(url: String, body: String, timeoutMs: Int): FeedbackHttpResponse {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = timeoutMs
            readTimeout = timeoutMs
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "DroidDeck-zh-Feedback")
        }
        try {
            connection.outputStream.use { out -> out.write(body.toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            return FeedbackHttpResponse(status, text)
        } finally {
            connection.disconnect()
        }
    }
}

class FeedbackClient(
    private val transport: FeedbackTransport = UrlConnectionFeedbackTransport,
    private val url: String = FEEDBACK_RELAY_URL,
    private val timeoutMs: Int = 15_000,
) {
    fun submit(request: FeedbackRequest): FeedbackSubmitResult {
        val response = try {
            transport.post(url, request.toJson(), timeoutMs)
        } catch (e: SocketTimeoutException) {
            return FeedbackSubmitResult.Timeout
        } catch (e: IOException) {
            return FeedbackSubmitResult.NetworkError
        } catch (e: Exception) {
            return FeedbackSubmitResult.NetworkError
        }
        return when (response.status) {
            200 -> if (OK_PATTERN.containsMatchIn(response.body)) {
                FeedbackSubmitResult.Success
            } else {
                FeedbackSubmitResult.HttpError(response.status, errorCode(response.body))
            }
            else -> FeedbackSubmitResult.HttpError(response.status, errorCode(response.body))
        }
    }

    private fun errorCode(body: String): String? =
        ERROR_PATTERN.find(body)?.groupValues?.getOrNull(1)

    private companion object {
        val OK_PATTERN = Regex("\"ok\"\\s*:\\s*true")
        val ERROR_PATTERN = Regex("\"error\"\\s*:\\s*\"([^\"]*)\"")
    }
}