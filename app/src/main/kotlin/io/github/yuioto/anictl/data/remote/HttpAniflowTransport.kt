package io.github.yuioto.anictl.data.remote

import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.Response
import okio.BufferedSink
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class HttpAniflowTransport(
    baseUrl: String,
    private val bearerToken: String,
) : AniflowTransport {
    private val base = baseUrl.trim().trimEnd('/')
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private var closed = false
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()
    private val writes = client.newBuilder()
        .followRedirects(false)
        .retryOnConnectionFailure(false)
        .readTimeout(90, TimeUnit.SECONDS)
        .build()

    override suspend fun execute(method: String, pathAndQuery: String, jsonBody: String?): HttpResult {
        val path = pathAndQuery.removePrefix("/")
        val builder = Request.Builder().url("$base/$path")
        if (bearerToken.isNotBlank()) builder.header("Authorization", "Bearer ${bearerToken.trim()}")
        val verb = method.uppercase()
        // A 503 with Retry-After: 0 can trigger a follow-up even with connection
        // retries disabled. Empty POSTs are writes too.
        val body = if (verb == "GET") null else object : RequestBody() {
            private val bytes = jsonBody.orEmpty().toByteArray(Charsets.UTF_8)
            override fun isOneShot() = true
            override fun contentType() = if (jsonBody != null) jsonMediaType else null
            override fun contentLength() = bytes.size.toLong()
            override fun writeTo(sink: BufferedSink) { sink.write(bytes) }
        }
        val request = builder.method(verb, body).build()
        val call = (if (verb == "GET") client else writes).newCall(request)
        return suspendCancellableCoroutine { continuation ->
            continuation.invokeOnCancellation { call.cancel() }
            val callback = object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    continuation.resumeWithException(e)
                }

                override fun onResponse(call: Call, response: Response) {
                    try {
                        val result = response.use { HttpResult(it.code, it.body.string()) }
                        continuation.resume(result)
                    } catch (e: IOException) {
                        continuation.resumeWithException(e)
                    }
                }
            }
            synchronized(this) {
                check(!closed) { "HTTP connection closed" }
                call.enqueue(callback)
            }
        }
    }

    @Synchronized
    override fun close() {
        closed = true
        client.dispatcher.cancelAll()
        client.connectionPool.evictAll()
    }
}
