package com.profpay.core.security.profile

import android.content.ContentResolver
import android.net.Uri
import com.profpay.core.common.di.IoDispatcher
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

class ProfileRecoveryFile @Inject constructor(@param:IoDispatcher private val io: CoroutineDispatcher) {
    suspend fun save(
        resolver: ContentResolver,
        uri: Uri,
        password: CharArray,
        requireAccess: () -> Unit,
    ): String = withContext(io) {
        val code = ByteArray(CODE_SIZE).also(random::nextBytes)

        try {
            val file = encrypt(code, password)

            currentCoroutineContext().ensureActive()
            requireAccess()
            checkNotNull(resolver.openOutputStream(uri, "wt")).use { it.write(file) }
            check(read(resolver, uri).contentEquals(file))

            encode(code)
        } finally {
            code.fill(0)
            password.fill('\u0000')
        }
    }

    suspend fun open(resolver: ContentResolver, uri: Uri, password: CharArray): String = withContext(io) {
        try {
            val file = read(resolver, uri)
            val code = decrypt(file, password)

            try {
                encode(code)
            } finally {
                code.fill(0)
            }
        } finally {
            password.fill('\u0000')
        }
    }

    private fun read(resolver: ContentResolver, uri: Uri): ByteArray {
        val bytes = ByteArray(FILE_SIZE)
        checkNotNull(resolver.openInputStream(uri)).use { stream ->
            var offset = 0
            while (offset < bytes.size) {
                val count = stream.read(bytes, offset, bytes.size - offset)
                require(count > 0) { "Invalid profile recovery file size" }
                offset += count
            }
            require(stream.read() == -1) { "Invalid profile recovery file size" }
        }

        return bytes
    }

    internal fun encrypt(code: ByteArray, password: CharArray): ByteArray {
        require(password.size in MIN_PASSWORD..MAX_PASSWORD && password.any { !it.isWhitespace() })
        require(code.size == CODE_SIZE)

        val salt = ByteArray(SALT_SIZE).also(random::nextBytes)
        val nonce = ByteArray(NONCE_SIZE).also(random::nextBytes)
        val header = FORMAT + salt + nonce
        val cipher = cipher(Cipher.ENCRYPT_MODE, password, salt, nonce, header)

        return header + cipher.doFinal(code)
    }

    internal fun decrypt(file: ByteArray, password: CharArray): ByteArray {
        require(password.size in MIN_PASSWORD..MAX_PASSWORD)
        require(file.size == FILE_SIZE && file.copyOfRange(0, FORMAT.size).contentEquals(FORMAT))

        val salt = file.copyOfRange(FORMAT.size, FORMAT.size + SALT_SIZE)
        val nonce = file.copyOfRange(HEADER_SIZE - NONCE_SIZE, HEADER_SIZE)
        val cipher = cipher(Cipher.DECRYPT_MODE, password, salt, nonce, file.copyOfRange(0, HEADER_SIZE))

        return cipher.doFinal(file, HEADER_SIZE, file.size - HEADER_SIZE)
    }

    private fun cipher(mode: Int, password: CharArray, salt: ByteArray, nonce: ByteArray, header: ByteArray): Cipher {
        val spec = PBEKeySpec(password, salt, 600_000, 256)
        val key = try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }

        return try {
            Cipher.getInstance("AES/GCM/NoPadding").apply {
                init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce))
                updateAAD(header)
            }
        } finally {
            key.fill(0)
        }
    }

    private fun encode(code: ByteArray): String = Base64.getUrlEncoder().withoutPadding().encodeToString(code)

    companion object {
        const val MIN_PASSWORD = 15
        const val MAX_PASSWORD = 128
        private const val CODE_SIZE = 32
        private const val SALT_SIZE = 16
        private const val NONCE_SIZE = 12
        private val FORMAT = "PPPROFILE1".encodeToByteArray()
        private val HEADER_SIZE = FORMAT.size + SALT_SIZE + NONCE_SIZE
        private val FILE_SIZE = HEADER_SIZE + CODE_SIZE + 16
        private val random = SecureRandom()
    }
}
