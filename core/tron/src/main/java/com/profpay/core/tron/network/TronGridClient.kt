package com.profpay.core.tron.network

import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.json.Json
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * HTTP клиент для работы с TronGrid API.
 * Thread-safe, использует OkHttp с настроенными таймаутами.
 */
@Singleton
class TronGridClient internal constructor(private val client: OkHttpClient) {
    @Inject
    constructor() : this(
        OkHttpClient.Builder()
            .connectTimeout(CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .writeTimeout(WRITE_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build(),
    )

    @PublishedApi
    internal val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        isLenient = true
    }

    suspend inline fun <reified T> get(crossinline urlBuilder: HttpUrl.Builder.() -> Unit): T {
        val url = HttpUrl.Builder()
            .scheme("https")
            .host(TRON_GRID_HOST)
            .apply { urlBuilder() }
            .build()

        return read(url) { json.decodeFromString<T>(it) }
    }

    @PublishedApi
    internal suspend fun <T> read(url: HttpUrl, decode: (String) -> T): T = suspendCancellableCoroutine { continuation ->
        val request = Request.Builder()
            .url(url)
            .addHeader("Content-Type", "application/json")
            .addHeader("Accept", "application/json")
            .build()

        val call = client.newCall(request)
        continuation.invokeOnCancellation { call.cancel() }

        fun fail(error: TronGridException) {
            if (continuation.isActive) continuation.resumeWithException(error)
        }

        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                fail(TronGridException("Network error: ${e.message}", e))
            }

            override fun onResponse(call: Call, response: Response) {
                val value = try {
                    response.use {
                        // Ответ может прийти уже после отмены. Тело всё равно нужно закрыть.
                        if (!continuation.isActive) return

                        decodeResponse(it, decode)
                    }
                } catch (error: IOException) {
                    fail(TronGridException("Network error: ${error.message}", error))
                    return
                } catch (error: TronGridException) {
                    fail(error)
                    return
                }

                continuation.resume(value)
            }
        })
    }

    private fun <T> decodeResponse(response: Response, decode: (String) -> T): T {
        if (!response.isSuccessful) {
            throw TronGridException("HTTP ${response.code}: ${response.message}", httpCode = response.code)
        }

        val body = response.body.string()
        if (body.isEmpty()) throw TronGridException("Empty response body")

        return try {
            decode(body)
        } catch (error: Exception) {
            throw TronGridException("JSON parsing error: ${error.message}", error)
        }
    }

    companion object {
        @PublishedApi
        internal const val TRON_GRID_HOST = "api.trongrid.io"

        private const val CONNECT_TIMEOUT_SECONDS = 30L
        private const val READ_TIMEOUT_SECONDS = 30L
        private const val WRITE_TIMEOUT_SECONDS = 30L
    }
}

/**
 * Исключение для ошибок TronGrid API.
 */
class TronGridException(
    message: String,
    cause: Throwable? = null,
    val httpCode: Int? = null,
) : Exception(message, cause)
