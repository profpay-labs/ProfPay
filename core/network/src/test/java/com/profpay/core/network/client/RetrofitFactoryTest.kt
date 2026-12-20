package com.profpay.core.network.client

import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Test
import retrofit2.Call
import retrofit2.Converter
import retrofit2.http.GET

class RetrofitFactoryTest {
    @Test
    fun eachApiUsesItsOwnOriginAndClient() {
        val factory = RetrofitFactory(
            converterFactory = object : Converter.Factory() {},
            authenticatedClient = client("signed"),
            publicClient = client("public"),
            baseUrl = "https://wallet.example/api/",
        )

        val authorized = factory.createAuthenticatedApi(StatusApi::class.java)
        val quotes = factory.createPublicApi(StatusApi::class.java, "https://quotes.example/")
        val enrollment = factory.createPublicApi(StatusApi::class.java)

        assertEquals("signed https://wallet.example/api/status", authorized.readStatus())
        assertEquals("public https://quotes.example/status", quotes.readStatus())
        assertEquals("public https://wallet.example/api/status", enrollment.readStatus())
    }

    private fun StatusApi.readStatus(): String? {
        val response = status().execute()
        return response.body()?.string()
    }

    private fun client(label: String): OkHttpClient {
        val builder = OkHttpClient.Builder()
        builder.addInterceptor { chain ->
            val request = chain.request()
            val response = Response.Builder()

            response
                .request(request)
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body("$label ${request.url}".toResponseBody())
                .build()
        }

        return builder.build()
    }

    interface StatusApi {
        @GET("status")
        fun status(): Call<ResponseBody>
    }
}
