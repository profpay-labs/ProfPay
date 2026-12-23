package com.profpay.wallet.initializer

import android.util.Log
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.repeatOnLifecycle
import com.profpay.core.common.WalletSpace
import com.profpay.core.network.monitor.ConnectionState
import com.profpay.core.network.monitor.NetworkMonitor
import com.profpay.core.security.lock.AppLockManager
import com.profpay.domain.market.repository.MarketQuotesSync
import com.profpay.domain.transfer.repository.WalletHistorySync
import com.profpay.domain.wallet.ActiveWalletManager
import com.profpay.core.security.backup.ActiveWalletBackupSync
import com.profpay.core.security.lock.WalletSession
import dagger.Lazy
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import io.mockk.verify
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotSame
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ForegroundSyncTest {
    @BeforeEach
    fun mockLogging() {
        mockkStatic(Log::class)
        every { Log.w("ForegroundSync", any<String>()) } returns 0
    }

    @AfterEach
    fun restoreLogging() = unmockkStatic(Log::class)

    @Test
    fun walletSyncRequiresASelectedUnlockedWalletAndNetwork() = runTest {
        val fixture = Fixture(StandardTestDispatcher(testScheduler))
        fixture.connection.value = ConnectionState(internet = false)
        fixture.lock.lock()
        fixture.selection.value = ActiveWalletManager.Selection(ActiveWalletManager.NO_WALLET_ID)
        backgroundScope.launch { fixture.sync.observe(WalletSpace.Primary) }

        runCurrent()
        fixture.connection.value = ConnectionState()
        runCurrent()
        assertTrue(fixture.activeHistory.isEmpty())
        assertEquals(0, fixture.activeBackups)
        coVerify(exactly = 1) { fixture.initializer.registerDevice() }
        coVerify(exactly = 1) { fixture.market.refresh() }

        fixture.lock.unlock()
        runCurrent()
        assertTrue(fixture.activeHistory.isEmpty())
        assertEquals(0, fixture.activeBackups)

        fixture.selection.value = ActiveWalletManager.Selection(7L)
        runCurrent()
        assertEquals(listOf(7L), fixture.activeHistory)
        assertEquals(1, fixture.activeBackups)

        fixture.lock.lock()
        runCurrent()
        assertTrue(fixture.activeHistory.isEmpty())
        assertEquals(0, fixture.activeBackups)

        fixture.lock.unlock()
        runCurrent()
        assertEquals(listOf(7L), fixture.activeHistory)
        assertEquals(1, fixture.activeBackups)

        fixture.connection.value = ConnectionState(internet = false)
        runCurrent()
        assertTrue(fixture.activeHistory.isEmpty())
        assertEquals(0, fixture.activeBackups)

        fixture.connection.value = ConnectionState()
        runCurrent()
        assertEquals(listOf(7L), fixture.activeHistory)
        assertEquals(1, fixture.activeBackups)
        coVerify(exactly = 2) { fixture.initializer.registerDevice() }
        coVerify(exactly = 2) { fixture.market.refresh() }
    }

    @Test
    fun switchingWalletWaitsForPreviousHistoryToFinishCancelling() = runTest {
        val fixture = Fixture(StandardTestDispatcher(testScheduler))
        coEvery { fixture.history.observe(7L, any(), any()) } coAnswers {
            try {
                awaitCancellation()
            } finally {
                withContext(NonCancellable) { delay(100) }
            }
        }
        backgroundScope.launch { fixture.sync.observe(WalletSpace.Primary) }
        runCurrent()
        coVerify(exactly = 1) { fixture.history.observe(7L, any(), any()) }

        fixture.selection.value = ActiveWalletManager.Selection(9L)
        runCurrent()

        coVerify(exactly = 0) { fixture.history.observe(9L, any(), any()) }
        assertEquals(0, fixture.activeBackups)

        advanceTimeBy(100)
        runCurrent()

        assertEquals(listOf(9L), fixture.activeHistory)
        assertEquals(1, fixture.activeBackups)
        coVerify(exactly = 1) { fixture.history.observe(9L, any(), any()) }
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
            coVerify(exactly = 1) { fixture.history.observe(7L, any(), any()) }

            owner.lifecycle.currentState = Lifecycle.State.CREATED
            runCurrent()
            assertTrue(fixture.activeHistory.isEmpty())
            assertEquals(0, fixture.activeBackups)

            owner.lifecycle.currentState = Lifecycle.State.STARTED
            runCurrent()
            assertEquals(listOf(7L), fixture.activeHistory)
            assertEquals(1, fixture.activeBackups)
            coVerify(exactly = 2) { fixture.history.observe(7L, any(), any()) }
            coVerify(exactly = 2) { fixture.backups.observe(any()) }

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
        coVerify(exactly = 0) { fixture.backups.observe(any()) }
    }

    @Test
    fun aDriveFailureLeavesHistoryRunningAndOnlyRestartsDrive() = runTest {
        val fixture = Fixture(StandardTestDispatcher(testScheduler))
        val historyUpdates = MutableStateFlow(0)
        val refreshed = mutableListOf<Int>()
        var attempts = 0

        coEvery { fixture.history.observe(7L, any(), any()) } coAnswers {
            historyUpdates.collect { refreshed += it }
        }
        coEvery { fixture.backups.observe(any()) } coAnswers {
            if (++attempts == 1) throw IOException("Drive unavailable")

            fixture.observeBackups(firstArg())
        }
        backgroundScope.launch { fixture.sync.observe(WalletSpace.Primary) }
        runCurrent()

        historyUpdates.value = 1
        runCurrent()
        assertEquals(listOf(0, 1), refreshed)
        assertEquals(1, attempts)
        assertEquals(0, fixture.activeBackups)

        advanceTimeBy(30_000)
        runCurrent()

        assertEquals(1, fixture.activeBackups)
        coVerify(exactly = 1) { fixture.history.observe(7L, any(), any()) }
        coVerify(exactly = 2) { fixture.backups.observe(any()) }
    }

    @Test
    fun aHistoryFailureLeavesDriveRunningAndOnlyRestartsHistory() = runTest {
        val fixture = Fixture(StandardTestDispatcher(testScheduler))
        var attempts = 0
        coEvery { fixture.history.observe(7L, any(), any()) } coAnswers {
            if (++attempts == 1) throw IOException("History unavailable")

            awaitCancellation()
        }
        backgroundScope.launch { fixture.sync.observe(WalletSpace.Primary) }
        runCurrent()

        assertEquals(1, fixture.activeBackups)
        assertEquals(1, attempts)

        advanceTimeBy(30_000)
        runCurrent()

        assertEquals(1, fixture.activeBackups)
        coVerify(exactly = 2) { fixture.history.observe(7L, any(), any()) }
        coVerify(exactly = 1) { fixture.backups.observe(any()) }
    }

    @Test
    fun rapidUnlockWaitsForPreviousSessionAndStartsOneNewPair() = runTest {
        val fixture = Fixture(StandardTestDispatcher(testScheduler))
        val finishOldHistory = CompletableDeferred<Unit>()
        var starts = 0

        coEvery { fixture.history.observe(7L, any(), any()) } coAnswers {
            val first = ++starts == 1
            fixture.activeHistory += 7L

            try {
                awaitCancellation()
            } finally {
                if (first) withContext(NonCancellable) { finishOldHistory.await() }
                fixture.activeHistory.remove(7L)
            }
        }
        backgroundScope.launch { fixture.sync.observe(WalletSpace.Primary) }
        runCurrent()
        val previous = fixture.backupSessions.single()

        // Успешный PIN успевает вернуть доступ до следующего чтения StateFlow.
        fixture.lock.lock()
        fixture.lock.unlock()
        val unlock = checkNotNull(fixture.lock.unlockedSession.value)
        runCurrent()

        assertNotSame(previous.unlock, unlock)
        assertEquals(1, starts)
        assertEquals(listOf(7L), fixture.activeHistory)
        assertEquals(0, fixture.activeBackups)

        finishOldHistory.complete(Unit)
        runCurrent()
        fixture.lock.unlock()
        runCurrent()

        assertEquals(2, starts)
        assertEquals(listOf(7L), fixture.activeHistory)
        assertEquals(1, fixture.activeBackups)
        assertEquals(2, fixture.backupSessions.size)
        assertSame(unlock, fixture.backupSessions.last().unlock)
        assertSame(previous.wallet, fixture.backupSessions.last().wallet)
    }

    @Test
    fun returningToTheSameWalletStillReplacesThePreviousSelection() = runTest {
        val fixture = Fixture(StandardTestDispatcher(testScheduler))
        backgroundScope.launch { fixture.sync.observe(WalletSpace.Primary) }
        runCurrent()
        val previous = fixture.backupSessions.single()

        fixture.selection.value = ActiveWalletManager.Selection(9L)
        fixture.selection.value = ActiveWalletManager.Selection(7L)
        runCurrent()

        assertEquals(listOf(7L), fixture.activeHistory)
        assertEquals(1, fixture.activeBackups)
        assertEquals(2, fixture.backupSessions.size)
        assertNotSame(previous.wallet, fixture.backupSessions.last().wallet)
        assertSame(previous.unlock, fixture.backupSessions.last().unlock)
        coVerify(exactly = 2) { fixture.history.observe(7L, any(), any()) }
    }

    private class Fixture(dispatcher: CoroutineDispatcher) {
        val connection = MutableStateFlow(ConnectionState())
        val lock = AppLockManager(mockk()).apply { unlock() }
        val selection = MutableStateFlow(ActiveWalletManager.Selection(7L))
        val backupSessions = mutableListOf<WalletSession>()
        val activeHistory = mutableListOf<Long>()
        var activeBackups = 0
            private set

        val history = mockk<WalletHistorySync>()
        val backups = mockk<ActiveWalletBackupSync>()
        val lazyBackups = mockk<Lazy<ActiveWalletBackupSync>>()
        val initializer = mockk<AppInitializer>(relaxUnitFun = true)
        val market = mockk<MarketQuotesSync>(relaxUnitFun = true)

        val sync = ForegroundSync(
            network = mockk<NetworkMonitor> {
                every { state } returns connection
                every { isConnected } returns connection.map { it.internet }.distinctUntilChanged()
            },
            lock = lock,
            wallets = mockk<ActiveWalletManager> { every { activeWalletSelection } returns selection },
            history = history,
            backups = lazyBackups,
            initializer = initializer,
            market = market,
            automaticAml = mockk(relaxUnitFun = true),
            amlSettings = mockk(relaxed = true),
            privacy = { false },
            ioDispatcher = dispatcher,
        )

        init {
            every { lazyBackups.get() } returns backups
            coEvery { history.observe(any(), any(), any()) } coAnswers {
                val id = firstArg<Long>()
                activeHistory += id

                try {
                    awaitCancellation()
                } finally {
                    activeHistory.remove(id)
                }
            }
            coEvery { backups.observe(any()) } coAnswers { observeBackups(firstArg()) }
        }

        suspend fun observeBackups(session: WalletSession) {
            backupSessions += session
            activeBackups++

            try {
                awaitCancellation()
            } finally {
                activeBackups--
            }
        }
    }
}
