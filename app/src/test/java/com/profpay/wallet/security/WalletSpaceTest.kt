package com.profpay.wallet.security

import com.profpay.core.common.WalletSpace
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.util.UUID

class WalletSpaceTest {
    @Test
    fun legacyInstallationAndFileNamesStayWithPrimary() {
        val originalId = UUID.randomUUID().toString()
        val primary = WalletSpace.Primary
        val secondary = WalletSpace.Secondary

        assertEquals(originalId, primary.installationId(originalId))
        assertFalse(primary.installationId(null).startsWith("local:"))

        for (name in listOf("room_crypto_wallet.db", "secure_prefs.preferences_pb", "preferences", "submitted_transfers")) {
            assertEquals(name, primary.storageName(name))
            assertNotEquals(name, secondary.storageName(name))
        }
    }

    @Test
    fun secondaryCannotReuseThePrimaryRegistration() {
        val id = WalletSpace.Secondary.installationId(null)
        val primary = WalletSpace.Primary.installationId(null)

        assertTrue(id.startsWith("local:"))
        assertEquals(id, WalletSpace.Secondary.installationId(id))
        assertTrue(runCatching { WalletSpace.Secondary.installationId(primary) }.isFailure)
        assertTrue(runCatching { WalletSpace.Primary.installationId(id) }.isFailure)
    }

    @Test
    fun retiredInstallationCannotBecomeThePrimaryOrHiddenWallet() {
        val id = "profile:${UUID.randomUUID()}"

        assertEquals(2, WalletSpace.entries.size)
        for (space in WalletSpace.entries) {
            assertTrue(runCatching { space.installationId(id) }.isFailure)
        }
    }
}
