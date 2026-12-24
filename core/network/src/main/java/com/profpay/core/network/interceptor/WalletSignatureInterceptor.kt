package com.profpay.core.network.interceptor

import com.profpay.core.network.auth.WalletAuthProvider
import com.profpay.core.network.auth.WalletRequestAuthorization
import com.profpay.core.network.auth.WalletRequestAuthorizationRejected
import com.profpay.core.network.qualifier.BaseUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.Response
import okio.Buffer
import okio.BufferedSink
import java.io.IOException
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Interceptor для подписи запросов приватным ключом кошелька.
 *
 * Добавляет заголовки:
 * - X-Wallet-Address
 * - X-Wallet-Public-Key
 * - X-Wallet-Signature
 * - X-Wallet-Timestamp
 */
@Singleton
class WalletSignatureInterceptor @Inject constructor(
    private val walletAuthProvider: WalletAuthProvider,
    @BaseUrl baseUrl: String,
) : Interceptor {
    private val origin = baseUrl.toHttpUrl()

    override fun intercept(chain: Interceptor.Chain): Response {
        val originalRequest = chain.request()
        val url = originalRequest.url

        if (url.scheme != origin.scheme || url.host != origin.host || url.port != origin.port) {
            throw WalletRequestAuthorizationRejected("Wallet request destination differs from the configured API")
        }

        // Пропускаем запросы без авторизации
        if (originalRequest.header(HEADER_NO_AUTH) != null) {
            return chain.proceed(
                originalRequest.newBuilder()
                    .removeHeader(HEADER_NO_AUTH)
                    .build()
            )
        }

        val authorization = originalRequest.tag(WalletRequestAuthorization::class.java)
        if (authorization != null && !authorization.isCurrent()) throw WalletRequestAuthorizationRejected()

        val signedRequest = signRequest(originalRequest, authorization)

        if (authorization != null && (chain.call().isCanceled() || !authorization.isCurrent())) {
            throw WalletRequestAuthorizationRejected()
        }

        return chain.proceed(signedRequest)
    }

    private fun signRequest(request: Request, authorization: WalletRequestAuthorization?): Request {
        val timestamp = (System.currentTimeMillis() / 1000).toString()
        val payload = buildPayload(request, timestamp)

        val signed = try {
            walletAuthProvider.signPayload(payload)
        } catch (error: IOException) {
            if (authorization != null && !authorization.isCurrent()) throw WalletRequestAuthorizationRejected()
            throw error
        }

        if (authorization != null && signed.address != authorization.address) {
            throw WalletRequestAuthorizationRejected()
        }

        return request.newBuilder()
            .header(HEADER_WALLET_ADDRESS, signed.address)
            .header(HEADER_WALLET_PUBLIC_KEY, signed.publicKey)
            .header(HEADER_WALLET_SIGNATURE, signed.signature)
            .header(HEADER_WALLET_TIMESTAMP, timestamp)
            .apply {
                if (authorization != null) {
                    request.body?.let { method(request.method, SessionRequestBody(it)) }
                }

                removeHeader("X-ProfPay-Installation")
                removeHeader("X-ProfPay-Device-Secret")

                val installation = walletAuthProvider.installation()
                if (installation != null) {
                    header("X-ProfPay-Installation", installation.id)
                    header("X-ProfPay-Device-Secret", installation.secret)
                }
            }
            .build()
    }

    // После обрыва связи результат проверяет операция, повтор тела запроса может скрыть неопределённый исход.
    private class SessionRequestBody(private val delegate: RequestBody) : RequestBody() {
        override fun contentType() = delegate.contentType()

        override fun contentLength() = delegate.contentLength()

        override fun isOneShot() = true

        override fun writeTo(sink: BufferedSink) = delegate.writeTo(sink)
    }

    /**
     * Формирует payload для подписи:
     * METHOD\n
     * PATH\n
     * TIMESTAMP\n
     * SHA256(BODY)
     */
    private fun buildPayload(request: Request, timestamp: String): String {
        val method = request.method
        val path = request.url.encodedPath
        val bodyHash = request.body?.let { body ->
            val buffer = Buffer()
            body.writeTo(buffer)
            val bodyBytes = buffer.readByteArray()
            sha256Hex(bodyBytes)
        } ?: sha256Hex(ByteArray(0)) // Пустой body → SHA256 пустой строки

        return buildString {
            append(method)
            append('\n')
            append(path)
            append('\n')
            append(timestamp)
            append('\n')
            append(bodyHash)
        }
    }

    private fun sha256Hex(data: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val hash = digest.digest(data)
        return hash.joinToString("") { "%02x".format(it) }
    }

    companion object {
        private const val HEADER_NO_AUTH = "No-Authentication"
        private const val HEADER_WALLET_ADDRESS = "X-Wallet-Address"
        private const val HEADER_WALLET_PUBLIC_KEY = "X-Wallet-Public-Key"
        private const val HEADER_WALLET_SIGNATURE = "X-Wallet-Signature"
        private const val HEADER_WALLET_TIMESTAMP = "X-Wallet-Timestamp"
    }
}
