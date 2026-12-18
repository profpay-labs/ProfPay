package com.profpay.core.database

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.profpay.core.database.entities.wallet.AddressEntity
import com.profpay.core.database.entities.wallet.WalletProfileEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WalletProfileCardsTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
    private val wallets = database.getWalletProfileDao()

    @After
    fun close() = database.close()

    @Test
    fun cardsKeepTheirOwnMainAddressAndIncludeProfilesWithoutOne() = runBlocking {
        val first = addWallet("First")
        val second = addWallet("Second")
        val third = addWallet("Third")

        addAddress(first, "cell", main = false)
        addAddress(second, "second", main = true)
        addAddress(first, "first", main = true)
        addAddress(first, "duplicate-main", main = true)
        addAddress(third, "another-cell", main = false)

        val cards = wallets.getListAllWalletsFlow().first()
        assertEquals(listOf(first, second, third), cards.map { it.id })
        assertEquals("first", cards[0].generalAddress)
        assertEquals("second", cards[1].generalAddress)
        assertNull(cards[2].generalAddress)

        wallets.updateNameById(second, "Renamed")
        wallets.deleteWalletProfile(first)
        val remaining = wallets.getListAllWalletsFlow().first()
        assertEquals(listOf("Renamed", "Third"), remaining.map { it.name })
        assertEquals("second", remaining.first().generalAddress)
    }

    private suspend fun addWallet(name: String) = wallets.insert(
        WalletProfileEntity(name = name, iv = byteArrayOf(), cipherText = byteArrayOf()),
    )

    private suspend fun addAddress(walletId: Long, name: String, main: Boolean) {
        database.getAddressDao().insert(
            AddressEntity(
                walletId = walletId,
                blockchainName = "Tron",
                address = name,
                publicKey = "public-$name",
                isGeneralAddress = main,
                sotIndex = 0,
                sotDerivationIndex = 0,
            ),
        )
    }
}
