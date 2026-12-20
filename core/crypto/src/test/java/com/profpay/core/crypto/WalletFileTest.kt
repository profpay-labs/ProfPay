package com.profpay.core.crypto

import java.security.SecureRandom
import java.util.UUID
import javax.crypto.AEADBadTagException
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class WalletFileTest {
    private val password = UUID.randomUUID().toString().toCharArray()
    private val payload = ByteArray(160).also(SecureRandom()::nextBytes)

    @Test
    fun twoVersionsUseDifferentNoncesAndOpenWithTheSamePassword() {
        val first = WalletFile.derive(password).use { key ->
            val first = key.encrypt(payload)
            val second = key.encrypt(payload)

            assertFalse(first.contentEquals(second))
            assertContentEquals(payload, WalletFile.open(second, password))
            first
        }

        assertContentEquals(payload, WalletFile.open(first, password))
        assertFailsWith<AEADBadTagException> {
            WalletFile.open(first, UUID.randomUUID().toString().toCharArray())
        }
    }

    @Test
    fun rejectsMutatedTruncatedAndForeignFiles() {
        val file = WalletFile.derive(password).use { it.encrypt(payload) }
        file[file.lastIndex] = (file.last().toInt() xor 1).toByte()

        assertFailsWith<AEADBadTagException> { WalletFile.open(file, password) }
        assertFailsWith<IllegalArgumentException> { WalletFile.open(file.copyOf(20), password) }
        assertFailsWith<IllegalArgumentException> { WalletFile.open(payload, password) }
        assertFailsWith<IllegalArgumentException> { WalletFile.derive(CharArray(6)) }
        assertFailsWith<IllegalArgumentException> { WalletFile.derive(CharArray(16) { ' ' }) }
    }

    @Test
    fun signatureBindsChallengeAndChangesWithTheFile() {
        val seed = WalletFile.signingSeed()
        val second = WalletFile.signingSeed()

        assertTrue(WalletFile.publicKey(seed).length == 64)
        assertNotEquals(WalletFile.publicKey(seed), WalletFile.publicKey(second))
        assertNotEquals(WalletFile.sign(seed, payload), WalletFile.sign(seed, payload.reversedArray()))
    }
}
