package com.profpay.wallet.initializer

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.repeatOnLifecycle
import com.profpay.core.common.WalletSpace
import com.profpay.core.network.monitor.NetworkMonitor
import com.profpay.core.security.lock.AppLockManager
import com.profpay.domain.transfer.repository.WalletHistorySync
import com.profpay.domain.wallet.ActiveWalletManager
import com.profpay.wallet.backup.WalletBackups
import dagger.Lazy
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ForegroundSyncTest {
    @Test
    fun walletSyncRequiresASelectedUnlockedWalletAndNetwork() = runTest {
        val fixture = Fixture(StandardTestDispatcher(testScheduler))
        fixture.connected.value = false
        fixture.locked.value = true
        fixture.walletId.value = ActiveWalletManager.NO_WALLET_ID
        backgroundScope.launch { fixture.sync.observe(WalletSpace.Primary) }

        runCurrent()
        fixture.connected.value = true
        runCurrent()
        assertTrue(fixture.activeHistory.isEmpty())
        assertEquals(0, fixture.activeBackups)
        coVerify(exactly = 1) { fixture.initializer.registerDevice() }
        coVerify(exactly = 1) { fixture.market.refresh() }

        fixture.locked.value = false
        runCurrent()
        assertTrue(fixture.activeHistory.isEmpty())
        assertEquals(0, fixture.activeBackups)

        fixture.walletId.value = 7L
        runCurrent()
        assertEquals(listOf(7L), fixture.activeHistory)
        assertEquals(1, fixture.activeBackups)

        fixture.locked.value = true
        runCurrent()
        assertTrue(fixture.activeHistory.isEmpty())
        assertEquals(0, fixture.activeBackups)

        fixture.locked.value = false
        runCurrent()
        assertEquals(listOf(7L), fixture.activeHistory)
        assertEquals(1, fixture.activeBackups)

        fixture.connected.value = false
        runCurrent()
        assertTrue(fixture.activeHistory.isEmpty())
        assertEquals(0, fixture.activeBackups)

        fixture.connected.value = true
        runCurrent()
        assertEquals(listOf(7L), fixture.activeHistory)
        assertEquals(1, fixture.activeBackups)
        coVerify(exactly = 2) { fixture.initializer.registerDevice() }
        coVerify(exactly = 2) { fixture.market.refresh() }
    }

    @Test
    fun switchingWalletWaitsForPreviousHistoryToFinishCancelling() = runTest {
        val fixture = Fixture(StandardTestDispatcher(testScheduler))
        coEvery { fixture.history.observe(7L) } coAnswers {
            try {
                awaitCancellation()
            } finally {
                withContext(NonCancellable) { delay(100) }
            }
        }
        backgroundScope.launch { fixture.sync.observe(WalletSpace.Primary) }
        runCurrent()
        coVerify(exactly = 1) { fixture.history.observe(7L) }

        fixture.walletId.value = 9L
        runCurrent()

        coVerify(exactly = 0) { fixture.history.observe(9L) }
        assertEquals(0, fixture.activeBackups)

        advanceTimeBy(100)
        runCurrent()

        assertEquals(listOf(9L), fixture.activeHistory)
        assertEquals(1, fixture.activeBackups)
        coVerify(exactly = 1) { fixture.history.observe(9L) }
    }

    @Test
    fun foregroundLifecycleStartsOnePairOfObserversAndStopsThemTogether() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val fixture = Fixture(dispatcher)
        val owner = object : LifecycleOwner {
            override val lifecycle = LifecycleRegistry.createUnsafe(this)
        }
        Dispatchers.setMain(dispatcher)

        try {
            owner.lifecycle.currentState = Lifecycle.State.CREATED
            val observation = backgroundScope.launch {
                owner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                    fixture.sync.observe(WalletSpace.Primary)
                }
            }
            runCurrent()
            assertTrue(fixture.activeHistory.isEmpty())

            owner.lifecycle.currentState = Lifecycle.State.RESUMED
            runCurrent()
            assertEquals(listOf(7L), fixture.activeHistory)
            assertEquals(1, fixture.activeBackups)

            owner.lifecycle.currentState = Lifecycle.State.STARTED
            runCurrent()
            coVerify(exactly = 1) { fixture.history.observe(7L) }

            owner.lifecycle.currentState = Lifecycle.State.CREATED
            runCurrent()
            assertTrue(fixture.activeHistory.isEmpty())
            assertEquals(0, fixture.activeBackups)

            owner.lifecycle.currentState = Lifecycle.State.STARTED
            runCurrent()
            assertEquals(listOf(7L), fixture.activeHistory)
            assertEquals(1, fixture.activeBackups)
            coVerify(exactly = 2) { fixture.history.observe(7L) }
            coVerify(exactly = 2) { fixture.backups.observe() }

            owner.lifecycle.currentState = Lifecycle.State.DESTROYED
            runCurrent()
            assertTrue(observation.isCompleted)
            assertTrue(fixture.activeHistory.isEmpty())
            assertEquals(0, fixture.activeBackups)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun secondarySpaceSynchronizesHistoryWithoutOpeningBackupStorage() = runTest {
        val fixture = Fixture(StandardTestDispatcher(testScheduler))
        backgroundScope.launch { fixture.sync.observe(WalletSpace.Secondary) }

        runCurrent()

        assertEquals(listOf(7L), fixture.activeHistory)
        verify(exactly = 0) { fixture.lazyBackups.get() }
        coVerify(exactly = 0) { fixture.backups.observe() }
    }

    private class Fixture(dispatcher: CoroutineDispatcher) {
        val connected = MutableStateFlow(true)
        val locked = MutableStateFlow(false)
        val walletId = MutableStateFlow(7L)
        val activeHistory = mutableListOf<Long>()
        var activeBackups = 0
            private set

        val history = mockk<WalletHistorySync>()
        val backups = mockk<WalletBackups>()
        val lazyBackups = mockk<Lazy<WalletBackups>>()
        val initializer = mockk<AppInitializer>(relaxUnitFun = true)
        val market = mockk<MarketSync>(relaxUnitFun = true)

        val sync = ForegroundSync(
            network = mockk<NetworkMonitor> { every { isConnected } returns connected },
            lock = mockk<AppLockManager> { every { isLocked } returns locked },
            wallets = mockk<ActiveWalletManager> { every { activeWalletIdFlow } returns walletId },
            history = history,
            backups = lazyBackups,
            initializer = initializer,
            market = market,
            automaticAml = mockk(relaxUnitFun = true),
            ioDispatcher = dispatcher,
        )

        init {
            every { lazyBackups.get() } returns backups
            coEvery { history.observe(any()) } coAnswers {
                val id = firstArg<Long>()
                activeHistory += id

                try {
                    awaitCancellation()
                } finally {
                    activeHistory.remove(id)
                }
            }
            coEvery { backups.observe() } coAnswers {
                activeBackups++

                try {
                    awaitCancellation()
                } finally {
                    activeBackups--
                }
            }
        }
    }
}
