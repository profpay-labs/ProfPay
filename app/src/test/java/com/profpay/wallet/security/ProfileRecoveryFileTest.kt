package com.profpay.wallet.security

import javax.crypto.AEADBadTagException
import kotlinx.coroutines.Dispatchers
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class ProfileRecoveryFileTest {
    @Test
    fun correctPasswordOpensFileAndChangingPasswordOrDataFails() {
        val codec = ProfileRecoveryFile(Dispatchers.IO)
        val code = ByteArray(32) { index -> index.toByte() }
        val password = "Local test password 123".toCharArray()
        val file = codec.encrypt(code, password)

        assertArrayEquals(code, codec.decrypt(file, password))
        assertThrows(AEADBadTagException::class.java) {
            codec.decrypt(file, "Another test password".toCharArray())
        }

        val changed = file.clone().apply { this[lastIndex] = (last().toInt() xor 1).toByte() }
        assertThrows(AEADBadTagException::class.java) { codec.decrypt(changed, password) }
        assertThrows(IllegalArgumentException::class.java) { codec.decrypt(file.copyOf(12), password) }
    }
}
