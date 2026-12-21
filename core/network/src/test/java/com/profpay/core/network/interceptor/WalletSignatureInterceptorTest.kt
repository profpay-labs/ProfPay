package com.profpay.core.network.interceptor

import com.profpay.core.network.auth.SignedWalletRequest
import com.profpay.core.network.auth.WalletAuthProvider
import com.profpay.core.network.auth.WalletRequestAuthorization
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import java.io.IOException
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class WalletSignatureInterceptorTest {
    private val url = "https://wallet.example/users/profile-protection/device-decision"
    private val auth = mockk<WalletAuthProvider> {
        every { installation() } returns null
    }

    @Test
    fun signedRequestIsDiscardedWhenWalletChangesDuringSigning() {
        every { auth.signPayload(any()) } returns SignedWalletRequest("different-wallet", "public", "signature")
        val client = client { error("A request signed by the wrong wallet must not reach transport") }

        assertThrows(IOException::class.java) {
            client.newCall(request(WalletRequestAuthorization("wallet") { true })).execute()
        }
    }

    @Test
    fun signedRequestIsDiscardedWhenTheUnlockedSessionEndsDuringSigning() {
        var current = true
        every { auth.signPayload(any()) } answers {
            current = false
            SignedWalletRequest("wallet", "public", "signature")
        }
        val client = client { error("An expired request must not reach transport") }

        assertThrows(IOException::class.java) {
            client.newCall(request(WalletRequestAuthorization("wallet") { current })).execute()
        }
        verify(exactly = 1) { auth.signPayload(any()) }
    }

    @Test
    fun onlySessionBoundRequestsHaveNonReplayableBodies() {
        val seen = mutableListOf<Request>()
        every { auth.signPayload(any()) } returns SignedWalletRequest("wallet", "public", "signature")
        val client = client { seen.add(it) }

        client.newCall(request(WalletRequestAuthorization("wallet") { true })).execute().close()
        client.newCall(request()).execute().close()

        assertEquals("wallet", seen[0].header("X-Wallet-Address"))
        assertTrue(checkNotNull(seen[0].body).isOneShot())
        assertFalse(checkNotNull(seen[1].body).isOneShot())
    }

    private fun request(authorization: WalletRequestAuthorization? = null): Request = Request.Builder()
        .url(url)
        .tag(WalletRequestAuthorization::class.java, authorization)
        .post("{}".toRequestBody())
        .build()

    private fun client(receive: (Request) -> Unit): OkHttpClient = OkHttpClient.Builder()
        .addInterceptor(WalletSignatureInterceptor(auth, url))
        .addInterceptor { chain ->
            val request = chain.request()
            receive(request)

            Response.Builder()
                .request(request)
                .protocol(Protocol.HTTP_1_1)
                .code(204)
                .message("No Content")
                .body("".toResponseBody())
                .build()
        }
        .build()
}
