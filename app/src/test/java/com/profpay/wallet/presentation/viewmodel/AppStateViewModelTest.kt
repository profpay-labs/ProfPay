package com.profpay.wallet.presentation.viewmodel

import android.util.Log
import androidx.lifecycle.viewModelScope
import com.profpay.core.network.monitor.ConnectionState
import com.profpay.core.network.monitor.NetworkMonitor
import com.profpay.core.security.lock.AppLockManager
import com.profpay.domain.transfer.repository.WalletHistorySync
import com.profpay.domain.user.model.AppState
import com.profpay.domain.user.repository.AppStateRepository
import com.profpay.domain.wallet.ActiveWalletManager
import com.profpay.wallet.initializer.RestoreLocalProfile
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class AppStateViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val repo = mockk<AppStateRepository>()
    private val recover = mockk<RestoreLocalProfile>()
    private val network = mockk<NetworkMonitor>(relaxUnitFun = true)
    private val wallets = mockk<ActiveWalletManager>()
    private val history = mockk<WalletHistorySync>()
    private val lock = AppLockManager(mockk())
    private val connection = MutableStateFlow(ConnectionState())
    private val reserve = MutableStateFlow<String?>(null)
    private val registered = AppState.Registered(1L, "app", 1)
    private lateinit var model: AppStateViewModel

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(dispatcher)

        every { network.state } returns connection
        every { network.isConnected } returns connection.map { it.internet }.distinctUntilChanged()
        every { network.profilePending(any()) } answers {
            connection.value = connection.value.copy(profilePending = firstArg())
        }

        every { wallets.activeWalletId } returns 7L
        every { history.reserveAddress } returns reserve
        every { history.requestBalanceRefresh(7L) } returns true
        coEvery { repo.getAppState() } returns AppState.NeedsProfileRestore

        lock.unlock()
    }

    private fun start() {
        model = AppStateViewModel(repo, recover, network, wallets, history, lock, mockk())
    }

    @AfterEach
    fun tearDown() {
        if (::model.isInitialized) model.viewModelScope.cancel()
        Dispatchers.resetMain()
    }

    @Test
    fun offlineWaitsForUnlockAndReconnectAndCancelsInFlightWork() = runTest(dispatcher) {
        lock.lock()
        connection.value = ConnectionState(internet = false)

        var cancelled = 0
        coEvery { recover() } coAnswers {
            try {
                awaitCancellation()
            } finally {
                cancelled++
            }
        }

        start()
        runCurrent()

        assertNull(model.profileRestore.value)

        lock.unlock()
        runCurrent()
        assertEquals(ProfileRestoreState.Offline, model.profileRestore.value)

        model.retryConnection()
        runCurrent()
        coVerify(exactly = 0) { recover() }

        connection.value = connection.value.copy(internet = true)
        runCurrent()

        assertEquals(ProfileRestoreState.Restoring, model.profileRestore.value)

        model.retryConnection()
        runCurrent()
        coVerify(exactly = 1) { recover() }

        connection.value = connection.value.copy(internet = false)
        runCurrent()
        assertEquals(1, cancelled)
        assertEquals(ProfileRestoreState.Offline, model.profileRestore.value)

        connection.value = connection.value.copy(internet = true)
        runCurrent()

        lock.lock()
        runCurrent()

        assertEquals(2, cancelled)
        assertNull(model.profileRestore.value)
        assertTrue(connection.value.profilePending)
    }

    @Test
    fun retriesAreBoundedAndManualRetryRestoresOnlyOnce() = runTest(dispatcher) {
        mockkStatic(Log::class)
        try {
            every { Log.w(any(), any<String>()) } returns 0
            coEvery { recover() } throws IOException()

            start()
            advanceTimeBy(5999)
            assertEquals(ProfileRestoreState.Restoring, model.profileRestore.value)

            advanceUntilIdle()
            coVerify(exactly = 3) { recover() }
            assertEquals(ProfileRestoreState.Failed, model.profileRestore.value)
            assertTrue(connection.value.profilePending)

            coEvery { recover() } returns Unit
            coEvery { repo.getAppState() } returns registered

            model.retryConnection()
            model.retryConnection()
            assertEquals(ProfileRestoreState.Restoring, model.profileRestore.value)
            advanceUntilIdle()

            coVerify(exactly = 4) { recover() }
            verify(exactly = 1) { history.requestBalanceRefresh(7L) }
            assertFalse(connection.value.profilePending)
            assertEquals(AppStateUiState.Loaded(registered), model.appState.value)
            assertEquals(ProfileRestoreState.Restored, model.profileRestore.value)
        } finally {
            unmockkStatic(Log::class)
        }
    }

    @Test
    fun missingIdentityAfterReturnIsNotSuccess() = runTest(dispatcher) {
        coEvery { recover() } returns Unit

        start()
        advanceUntilIdle()

        assertEquals(ProfileRestoreState.Failed, model.profileRestore.value)
        assertTrue(connection.value.profilePending)
        verify(exactly = 0) { history.requestBalanceRefresh(any()) }
    }

    @Test
    fun restoringReserveTriggersNewProofAndUpdatesBalancesWithoutRestart() = runTest(dispatcher) {
        coEvery { repo.getAppState() } returns registered
        coEvery { recover() } returns Unit
        start()
        advanceUntilIdle()

        reserve.value = "restored"
        advanceUntilIdle()

        coVerify(exactly = 2) { recover() }
        verify(exactly = 1) { history.requestBalanceRefresh(7L) }
        assertNull(model.profileRestore.value)
    }

    @Test
    fun routineVerificationStaysSilentForRegisteredWallets() = runTest(dispatcher) {
        coEvery { repo.getAppState() } returns registered
        coEvery { recover() } returns Unit

        start()
        advanceUntilIdle()

        coVerify(exactly = 1) { recover() }
        assertNull(model.profileRestore.value)
        assertFalse(connection.value.profilePending)

        model.retryConnection()
        verify(exactly = 1) { history.requestBalanceRefresh(7L) }
    }
}
