package com.profpay.wallet.wallet

import com.profpay.core.security.CryptoManager
import com.profpay.core.security.lock.AppLockManager
import com.profpay.core.tron.api.TronAddressApi
import com.profpay.data.wallet.operation.RevealWalletSeedOperation
import com.profpay.domain.wallet.ActiveWalletManager
import com.profpay.domain.wallet.model.local.WalletCipherData
import com.profpay.domain.wallet.repository.local.AddressLocalRepository
import com.profpay.domain.wallet.repository.local.WalletProfileLocalRepository
import com.profpay.domain.wallet.usecase.RevealWalletSeed
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlin.test.assertFailsWith
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RevealWalletSeedTest {
    private val dispatcher = StandardTestDispatcher()
    private val selection = MutableStateFlow(ActiveWalletManager.Selection(1L))
    private val active = mockk<ActiveWalletManager> {
        every { activeWalletSelection } returns selection
    }

    private val wallets = mockk<WalletProfileLocalRepository>()
    private val addresses = mockk<AddressLocalRepository>()
    private val crypto = mockk<CryptoManager>()
    private val tron = mockk<TronAddressApi>()
    private val lock = AppLockManager(mockk())
    private val reveal = RevealWalletSeedOperation(wallets, addresses, active, lock, crypto, tron, dispatcher)
    private val cipher = WalletCipherData(byteArrayOf(), byteArrayOf())

    @Test
    fun lockedAppOffersNoAccessAndRejectsAnExistingRequestBeforeReadingStorage() = runTest(dispatcher) {
        assertNull(reveal.access.first())
        val access = unlockedAccess()

        lock.onBackground()

        assertNull(reveal.access.first())
        assertNull(reveal(access))
        coVerify(exactly = 0) { addresses.getGeneralAddressByWalletId(any()) }
        coVerify(exactly = 0) { wallets.getCipherData(any()) }
    }

    @Test
    fun accessFromOutsideTheOperationCannotReadStorage() = runTest(dispatcher) {
        lock.unlock()
        val access = object : RevealWalletSeed.Access {
            override val walletId = 1L
        }

        assertFalse(reveal.allows(access))
        assertNull(reveal(access))
        coVerify(exactly = 0) { addresses.getGeneralAddressByWalletId(any()) }
        coVerify(exactly = 0) { wallets.getCipherData(any()) }
    }

    @Test
    fun switchingAwayAndBackWhileReadingStorageRevokesTheOriginalRequest() = runTest(dispatcher) {
        val access = unlockedAccess()
        val read = CompletableDeferred<WalletCipherData>()
        coEvery { addresses.getGeneralAddressByWalletId(1L) } returns "root"
        coEvery { wallets.getCipherData(1L) } coAnswers { read.await() }

        val request = async { reveal(access) }
        runCurrent()
        selection.value = ActiveWalletManager.Selection(2L)
        selection.value = ActiveWalletManager.Selection(1L)
        read.complete(cipher)

        assertNull(request.await())
        verify(exactly = 0) { crypto.decrypt(any(), any(), any()) }
    }

    @Test
    fun relockingAndUnlockingBeforeDecodeEndsDiscardsTheResultAndClearsEntropy() = runTest(dispatcher) {
        val access = unlockedAccess()
        val entropy = byteArrayOf(1, 2)
        stubRead(entropy)
        every { tron.getSeedPhraseByEntropy(entropy) } answers {
            lock.lock()
            lock.unlock()
            "synthetic result"
        }

        assertNull(reveal(access))
        assertArrayEquals(byteArrayOf(0, 0), entropy)
    }

    @Test
    fun failedDecodingClearsTemporaryBytes() = runTest(dispatcher) {
        val access = unlockedAccess()
        val entropy = byteArrayOf(1, 2)
        stubRead(entropy)
        every { tron.getSeedPhraseByEntropy(entropy) } throws IllegalArgumentException()

        assertFailsWith<IllegalArgumentException> { reveal(access) }
        assertArrayEquals(byteArrayOf(0, 0), entropy)
    }

    private suspend fun unlockedAccess(): RevealWalletSeed.Access {
        lock.unlock()
        return requireNotNull(reveal.access.first())
    }

    private fun stubRead(entropy: ByteArray) {
        coEvery { addresses.getGeneralAddressByWalletId(1L) } returns "root"
        coEvery { wallets.getCipherData(1L) } returns cipher
        every { crypto.decrypt("root", any(), any()) } returns entropy
    }
}
