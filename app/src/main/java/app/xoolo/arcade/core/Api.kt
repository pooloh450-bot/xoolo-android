package app.xoolo.arcade.core

import kotlinx.serialization.json.JsonObject

/** The one thing the core needs from the platform: send a request, get status + body back. Android uses OkHttp. */
interface HttpEngine {
    /** Must throw [java.io.IOException] on network failure; cancelling the coroutine must cancel the request. */
    suspend fun send(method: String, url: String, body: String?, timeoutMs: Long, headers: Map<String, String> = emptyMap()): HttpResult
}

class HttpResult(val status: Int, val body: String)

class ApiError(val status: Int, val code: String, message: String, val data: JsonObject? = null) : Exception(message)

/** Calls the website's existing API (/api/...). Same endpoints the web app uses; nothing new on the server except the link code. */
class Api(base: String, private val http: HttpEngine) {
    val base: String = base.trimEnd('/')

    suspend fun call(path: String, body: JsonObject? = null, timeoutMs: Long = 15_000, method: String? = null): JsonObject {
        val res = try {
            http.send(method ?: if (body != null) "POST" else "GET", "$base/api/$path", body?.toString(), timeoutMs,
                if (body != null) mapOf("content-type" to "application/json") else emptyMap())
        } catch (e: java.io.IOException) {
            throw ApiError(0, "network", "Connection problem — retrying…")
        }
        val data: JsonObject? = try { JSONX.parseToJsonElement(res.body).asObj() } catch (_: Exception) { null }
        if (res.status !in 200..299) {
            throw ApiError(res.status, data.s("code", "http"), data.s("error", "Server error (${res.status})"), data)
        }
        return data ?: EMPTY_OBJ
    }

    fun url(path: String) = "$base/api/$path"
}

fun Throwable.userText(): String = when (this) {
    is ApiError -> message ?: "Something went wrong"
    else -> "Something went wrong — try again"
}
