package io.github.yuioto.anictl.data.remote

import java.io.Closeable

data class HttpResult(
    val code: Int,
    val body: String,
) {
    val isSuccessful: Boolean get() = code in 200..299
}

class ApiHttpException(
    val code: Int,
    val responseBody: String,
) : RuntimeException("HTTP $code: ${responseBody.trim().take(240).ifBlank { "request failed" }}")

interface AniflowTransport : Closeable {
    suspend fun execute(method: String, pathAndQuery: String, jsonBody: String? = null): HttpResult
    override fun close() {}
}
