package com.profpay.core.security.profile

import javax.crypto.AEADBadTagException
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertThrows
import org.junit.Test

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
