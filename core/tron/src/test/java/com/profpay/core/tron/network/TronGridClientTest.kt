package com.profpay.core.tron.network

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import okhttp3.MediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import okio.Source
import okio.Timeout
import okio.buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean

class TronGridClientTest {
    @Test(timeout = 5_000)
    fun bodyReadFailureFinishesTheRequestAndClosesTheBody() {
        val failure = IOException("Interrupted response body")
        val closed = AtomicBoolean()
        val source = object : Source {
            override fun read(sink: Buffer, byteCount: Long): Long = throw failure

            override fun timeout(): Timeout = Timeout.NONE

            override fun close() {
                closed.set(true)
            }
        }.buffer()
        val body = object : ResponseBody() {
            override fun contentType(): MediaType? = null

            override fun contentLength(): Long = -1L

            override fun source() = source
        }

        val error = assertThrows(TronGridException::class.java) {
            runBlocking { client(200, body).get<JsonObject> { addPathSegment("test") } }
        }

        assertSame(failure, error.cause)
        assertNull(error.httpCode)
        assertTrue(closed.get())
    }

    @Test(timeout = 5_000)
    fun preservesHttpStatusFromTheNode() {
        val error = assertThrows(TronGridException::class.java) {
            runBlocking { client(429, "".toResponseBody()).get<JsonObject> { addPathSegment("test") } }
        }

        assertEquals(429, error.httpCode)
    }

    private fun client(status: Int, body: ResponseBody): TronGridClient {
        val http = OkHttpClient.Builder().addInterceptor { chain ->
            Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(status)
                .message("Test response")
                .body(body)
                .build()
        }.build()

        return TronGridClient(http)
    }
}
