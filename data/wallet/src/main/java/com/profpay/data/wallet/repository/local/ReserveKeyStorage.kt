package com.profpay.data.wallet.repository.local

import com.profpay.core.crypto.EcdsaSigner
import com.profpay.core.crypto.util.ByteUtils
import com.profpay.core.security.CryptoManager
import com.profpay.core.tron.api.TronAddressApi
import com.profpay.domain.wallet.model.local.CentralAddressLocal
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import javax.inject.Inject

class ReserveKeyStorage @Inject constructor(
    private val crypto: CryptoManager,
    private val tron: TronAddressApi,
) {
    fun removeKey(address: String) {
        crypto.deleteKey(PREFIX + address)
        check(!crypto.hasKey(PREFIX + address))
    }

    fun isEncrypted(value: String): Boolean = value.startsWith(PREFIX)

    internal fun keyAvailable(address: String, encrypted: Boolean, storedLength: Int): Boolean =
        if (encrypted) {
            storedLength == PREFIX.length + ENCODED_SIZE && crypto.hasKey(PREFIX + address)
        } else {
            storedLength == KEY_HEX_SIZE
        }

    internal fun generate(): CentralAddressLocal {
        val generated = tron.generateSingleAddress()

        return CentralAddressLocal(
            address = generated.address,
            publicKey = generated.publicKey,
            privateKey = generated.privateKey,
        )
    }

    fun encrypt(address: String, privateKey: String): String {
        val raw = ByteUtils.parseHex(privateKey)

        try {
            verifyAddress(address, raw)
            val (iv, encrypted) = crypto.encrypt(PREFIX + address, raw)
            val saved = PREFIX + Base64.getEncoder().encodeToString(iv + encrypted)

            // Проверяем чтение через Keystore до замены единственной копии старого ключа.
            check(decrypt(address, saved).equals(privateKey, ignoreCase = true))

            return saved
        } finally {
            raw.fill(0)
        }
    }

    fun decrypt(address: String, stored: String): String {
        val raw = if (isEncrypted(stored)) {
            val bytes = Base64.getDecoder().decode(stored.removePrefix(PREFIX))
            require(bytes.size == ENCRYPTED_SIZE)

            crypto.decrypt(PREFIX + address, bytes.copyOfRange(0, IV_SIZE), bytes.copyOfRange(IV_SIZE, bytes.size))
        } else {
            ByteUtils.parseHex(stored)
        }

        return try {
            verifyAddress(address, raw)
            ByteUtils.toHex(raw)
        } finally {
            raw.fill(0)
        }
    }

    fun seal(root: String, secret: ByteArray, reserve: CentralAddressLocal): ByteArray {
        val header = "$FORMAT|$root|${reserve.address}|".encodeToByteArray()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, backupKey(secret))
        cipher.updateAAD(header)

        val raw = ByteUtils.parseHex(reserve.privateKey)
        return try {
            verifyAddress(reserve.address, raw)
            header + cipher.iv + cipher.doFinal(raw)
        } finally {
            raw.fill(0)
        }
    }

    fun open(root: String, secret: ByteArray, file: ByteArray): CentralAddressLocal {
        require(file.size in (ENCRYPTED_SIZE + 1)..256)

        val offset = file.size - ENCRYPTED_SIZE
        val header = file.copyOfRange(0, offset)
        val fields = header.decodeToString().split('|')
        require(fields.size == 4 && fields[0] == FORMAT && fields[1] == root && fields.last().isEmpty())

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, backupKey(secret), GCMParameterSpec(128, file, offset, IV_SIZE))
        cipher.updateAAD(header)

        val raw = cipher.doFinal(file, offset + IV_SIZE, ENCRYPTED_SIZE - IV_SIZE)
        return try {
            val publicKey = verifyAddress(fields[2], raw)

            CentralAddressLocal(
                address = fields[2],
                publicKey = ByteUtils.toHex(publicKey),
                privateKey = ByteUtils.toHex(raw),
            )
        } finally {
            raw.fill(0)
        }
    }

    private fun verifyAddress(address: String, raw: ByteArray): ByteArray {
        require(raw.size == 32)
        val publicKey = EcdsaSigner.derivePublicKey(raw)
        check(tron.publicKeyToAddress(publicKey) == address)

        return publicKey
    }

    private fun backupKey(secret: ByteArray): SecretKeySpec {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(secret, "HmacSHA256"))
        val derived = mac.doFinal("ProfPay System TRX backup v1".encodeToByteArray())

        return try {
            SecretKeySpec(derived, "AES")
        } finally {
            derived.fill(0)
        }
    }

    internal companion object {
        const val PREFIX = "profpay.reserve.v1:"
        private const val FORMAT = "ProfPayTRX1"
        private const val IV_SIZE = 12
        private const val ENCRYPTED_SIZE = IV_SIZE + 32 + 16
        private const val ENCODED_SIZE = (ENCRYPTED_SIZE + 2) / 3 * 4
        private const val KEY_HEX_SIZE = 64
    }
}
