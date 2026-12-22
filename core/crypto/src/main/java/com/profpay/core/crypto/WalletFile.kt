package com.profpay.core.crypto

import com.profpay.core.crypto.util.ByteUtils
import org.bouncycastle.crypto.generators.Argon2BytesGenerator
import org.bouncycastle.crypto.params.Argon2Parameters
import org.bouncycastle.crypto.params.Ed25519PrivateKeyParameters
import org.bouncycastle.crypto.signers.Ed25519Signer
import java.io.Closeable
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

class WalletFile private constructor(
    private val salt: ByteArray,
    private val key: ByteArray,
) : Closeable {
    private var closed = false

    fun encrypt(payload: ByteArray): ByteArray {
        check(!closed)
        require(payload.size in 1..MAX_PAYLOAD)
        val nonce = randomBytes(NONCE_SIZE)
        val header = magic + salt + nonce
        val cipher = cipher(Cipher.ENCRYPT_MODE, nonce)

        cipher.updateAAD(header)
        return header + cipher.doFinal(payload)
    }

    private fun decrypt(file: ByteArray): ByteArray {
        val nonce = file.copyOfRange(headerSize - NONCE_SIZE, headerSize)
        val cipher = cipher(Cipher.DECRYPT_MODE, nonce)
        cipher.updateAAD(file, 0, headerSize)

        return cipher.doFinal(file, headerSize, file.size - headerSize)
    }

    private fun cipher(mode: Int, nonce: ByteArray): Cipher {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce))

        return cipher
    }

    // Материал для автоматических версий сохраняется только в зашифрованном виде через Keystore.
    fun <T> wrap(protect: (ByteArray) -> T): T {
        check(!closed)
        val material = salt + key

        return try {
            protect(material)
        } finally {
            material.fill(0)
        }
    }

    override fun close() {
        key.fill(0)
        closed = true
    }

    companion object {
        const val MAX_PAYLOAD = 256 * 1024
        private const val NONCE_SIZE = 12
        private const val SALT_SIZE = 16
        private const val KEY_SIZE = 32
        private val magic = "PPWALLET1".encodeToByteArray()
        private val headerSize = magic.size + SALT_SIZE + NONCE_SIZE
        val maxSize = headerSize + MAX_PAYLOAD + 16
        private val random = SecureRandom()

        private fun randomBytes(size: Int) = ByteArray(size).also(random::nextBytes)

        fun derive(password: CharArray): WalletFile = derive(password, randomBytes(SALT_SIZE))

        private fun derive(password: CharArray, salt: ByteArray): WalletFile {
            require(password.size in 15..128 && password.any { !it.isWhitespace() })

            // Стоимость KDF фиксирует версия формата. Входной файл не управляет памятью и временем.
            val params = Argon2Parameters.Builder(Argon2Parameters.ARGON2_id)
                .withVersion(Argon2Parameters.ARGON2_VERSION_13)
                .withMemoryAsKB(65536)
                .withIterations(3)
                .withParallelism(1)
                .withSalt(salt)
                .build()

            val key = ByteArray(KEY_SIZE)
            val generator = Argon2BytesGenerator()
            generator.init(params)
            generator.generateBytes(password, key)

            return WalletFile(salt, key)
        }

        fun unwrap(material: ByteArray): WalletFile {
            require(material.size == SALT_SIZE + KEY_SIZE)
            return WalletFile(material.copyOf(SALT_SIZE), material.copyOfRange(SALT_SIZE, material.size))
        }

        fun isIncompleteCopyOf(partial: ByteArray, complete: ByteArray): Boolean {
            // До полного заголовка доступные байты могут совпадать у разных версий.
            if (partial.size < headerSize || partial.size >= complete.size) return false

            return partial.indices.all { partial[it] == complete[it] }
        }

        fun open(file: ByteArray, password: CharArray): ByteArray {
            require(file.size in (headerSize + 17)..maxSize && file.copyOf(magic.size).contentEquals(magic))
            val salt = file.copyOfRange(magic.size, magic.size + SALT_SIZE)

            return derive(password, salt).use { it.decrypt(file) }
        }

        fun signingSeed(): ByteArray = Ed25519PrivateKeyParameters(random).encoded

        fun publicKey(seed: ByteArray): String {
            require(seed.size == KEY_SIZE)
            return ByteUtils.toHex(Ed25519PrivateKeyParameters(seed, 0).generatePublicKey().encoded)
        }

        fun sign(seed: ByteArray, message: ByteArray): String {
            require(seed.size == KEY_SIZE)
            val data = "ProfPay wallet backup v1\n".encodeToByteArray() + message
            val signer = Ed25519Signer()
            signer.init(true, Ed25519PrivateKeyParameters(seed, 0))
            signer.update(data, 0, data.size)

            return ByteUtils.toHex(signer.generateSignature())
        }
    }
}
