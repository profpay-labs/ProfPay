package com.profpay.wallet.backup

import com.profpay.core.crypto.WalletFile
import java.security.SecureRandom
import java.util.UUID
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class WalletArchiveTest {
    private val random = SecureRandom()

    private fun entry(label: String) = WalletEntry(
        label, UUID.randomUUID().toString().take(34), ByteArray(16).also(random::nextBytes),
        listOf(1, 8, 3, 4, 5, 6), listOf(2, 7),
    )

    @Test
    fun roundTripPreservesReissuedCellsAndReserveAndErasesSecretsOnClose() {
        val password = UUID.randomUUID().toString().toCharArray()
        val reserve = ReserveEntry(UUID.randomUUID().toString().take(34), ByteArray(32).also(random::nextBytes))
        val original = WalletArchive(1, listOf(entry("Кошелёк"), entry("Второй")), reserve)

        val file = WalletFile.derive(password).use(original::seal)
        val restored = WalletArchive.open(file, password)
        restored.use {
            assertEquals(original.id, it.id)
            assertEquals(original.entries.map { item -> item.item }, it.entries.map { item -> item.item })
            assertEquals(original.entries.first().active, it.entries.first().active)
            assertEquals(listOf(2, 7), it.entries.last().archived)
            assertArrayEquals(original.entries.last().entropy, it.entries.last().entropy)
            assertArrayEquals(reserve.key, it.reserve?.key)
            assertArrayEquals(original.signingSeed, it.signingSeed)
        }

        assertTrue(restored.entries.all { item -> item.entropy.all { it == 0.toByte() } })
        assertTrue(requireNotNull(restored.reserve).key.all { it == 0.toByte() })
        original.close()
    }

    @Test
    fun olderCopyCanAdoptNewCellsWithoutReactivatingOrMovingOldOnes() {
        val wallet = entry("Один")
        wallet.validateCurrentCells(wallet.active)
        wallet.validateCurrentCells(listOf(9, 8, 3, 4, 5, 6))

        assertThrows(IllegalArgumentException::class.java) {
            wallet.validateCurrentCells(listOf(1, 2, 9, 4, 5, 6))
        }
        assertThrows(IllegalArgumentException::class.java) {
            wallet.validateCurrentCells(listOf(8, 1, 3, 4, 5, 6))
        }
    }

    @Test
    fun duplicateRootsAndOverlappingCellsCannotBeImported() {
        val wallet = entry("Один")
        assertThrows(IllegalArgumentException::class.java) {
            WalletArchive(1, listOf(wallet, wallet), null)
        }

        val invalid = WalletEntry(wallet.name, wallet.address, wallet.entropy, wallet.active, listOf(1))
        assertThrows(IllegalArgumentException::class.java) {
            WalletArchive(1, listOf(invalid), null)
        }
    }
}
