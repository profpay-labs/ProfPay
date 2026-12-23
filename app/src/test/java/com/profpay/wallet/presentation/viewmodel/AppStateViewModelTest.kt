package com.profpay.wallet.presentation.viewmodel

import android.content.ContentResolver
import android.net.Uri
import android.util.Log
import androidx.lifecycle.viewModelScope
import com.profpay.core.network.monitor.ConnectionState
import com.profpay.core.network.monitor.NetworkMonitor
import com.profpay.core.security.lock.AppLockManager
import com.profpay.core.security.lock.WalletDocumentAccess
import com.profpay.core.security.profile.ProfileRecoveryFile
import com.profpay.domain.transfer.repository.WalletHistorySync
import com.profpay.domain.user.model.AppState
import com.profpay.domain.user.model.ProfileRestoreState
import com.profpay.domain.user.repository.AppStateRepository
import com.profpay.domain.user.repository.ProfileAccessRequired
import com.profpay.domain.user.repository.RestoreAdmission
import com.profpay.domain.wallet.ActiveWalletManager
import com.profpay.feature.settings.security.recovery.ProfileRecovery
import com.profpay.wallet.presentation.startup.AppStateUiState
import com.profpay.wallet.presentation.startup.AppStateViewModel
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import io.mockk.verify
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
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

@OptIn(ExperimentalCoroutinesApi::class)
class AppStateViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val repo = mockk<AppStateRepository>()
    private val recover = mockk<ProfileRecovery.Synchronizer>()
    private val file = mockk<ProfileRecoveryFile>()
    private val network = mockk<NetworkMonitor>(relaxUnitFun = true)
    private val wallets = mockk<ActiveWalletManager>()
    private val history = mockk<WalletHistorySync>()
    private val lock = AppLockManager(mockk())
    private val selectedWallet = MutableStateFlow(ActiveWalletManager.Selection(7L))
    private val documentAccess = WalletDocumentAccess(wallets, lock)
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
        every { wallets.activeWalletSelection } returns selectedWallet
        every { history.reserveAddress } returns reserve
        every { history.requestBalanceRefresh(7L) } returns true
        coEvery { repo.getAppState() } returns AppState.NeedsProfileRestore

        lock.unlock()
    }

    private fun start() {
        val recovery = ProfileRecovery(repo, recover, file, network, lock, wallets, history, documentAccess)
        model = AppStateViewModel(repo, recovery)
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
        coEvery { recover.synchronize(any(), null, false) } coAnswers {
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
        coVerify(exactly = 0) { recover.synchronize(any(), null, false) }

        connection.value = connection.value.copy(internet = true)
        runCurrent()

        assertEquals(ProfileRestoreState.Restoring, model.profileRestore.value)

        model.retryConnection()
        runCurrent()
        coVerify(exactly = 1) { recover.synchronize(any(), null, false) }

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
            coEvery { recover.synchronize(any(), null, false) } throws IOException()

            start()
            advanceTimeBy(5999)
            assertEquals(ProfileRestoreState.Restoring, model.profileRestore.value)

            advanceUntilIdle()
            coVerify(exactly = 3) { recover.synchronize(any(), null, false) }
            assertEquals(ProfileRestoreState.Failed, model.profileRestore.value)
            assertTrue(connection.value.profilePending)

            coEvery { recover.synchronize(any(), null, false) } returns Unit
            coEvery { repo.getAppState() } returns registered

            model.retryConnection()
            model.retryConnection()
            assertEquals(ProfileRestoreState.Restoring, model.profileRestore.value)
            advanceUntilIdle()

            coVerify(exactly = 4) { recover.synchronize(any(), null, false) }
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
        coEvery { recover.synchronize(any(), null, false) } returns Unit

        start()
        advanceUntilIdle()

        assertEquals(ProfileRestoreState.Failed, model.profileRestore.value)
        assertTrue(connection.value.profilePending)
        verify(exactly = 0) { history.requestBalanceRefresh(any()) }
    }

    @Test
    fun restoringReserveTriggersNewProofAndUpdatesBalancesWithoutRestart() = runTest(dispatcher) {
        coEvery { repo.getAppState() } returns registered
        coEvery { recover.synchronize(any(), null, false) } returns Unit
        start()
        advanceUntilIdle()

        reserve.value = "restored"
        advanceUntilIdle()

        coVerify(exactly = 2) { recover.synchronize(any(), null, false) }
        verify(exactly = 1) { history.requestBalanceRefresh(7L) }
        assertNull(model.profileRestore.value)
    }

    @Test
    fun routineVerificationStaysSilentForRegisteredWallets() = runTest(dispatcher) {
        coEvery { repo.getAppState() } returns registered
        coEvery { recover.synchronize(any(), null, false) } returns Unit

        start()
        advanceUntilIdle()

        coVerify(exactly = 1) { recover.synchronize(any(), null, false) }
        assertNull(model.profileRestore.value)
        assertFalse(connection.value.profilePending)

        model.retryConnection()
        verify(exactly = 1) { history.requestBalanceRefresh(7L) }
    }

    @Test
    fun fileAndRetryTapsCannotStartAnotherAttemptWhileFileRecoveryRuns() = runTest(dispatcher) {
        val resolver = mockk<ContentResolver>()
        val uri = mockk<Uri>()
        val password = CharArray(15) { 'x' }
        val duplicate = CharArray(15) { 'y' }
        val opened = CompletableDeferred<String>()

        coEvery { recover.synchronize(any(), null, false) } throws ProfileAccessRequired(RestoreAdmission.Waiting)
        coEvery { file.open(resolver, uri, password) } coAnswers { opened.await() }
        coEvery { recover.synchronize(any(), "test-code", true) } returns Unit

        start()
        runCurrent()
        assertEquals(ProfileRestoreState.DeviceApproval, model.profileRestore.value)

        model.profileRecovery.restoreFromFile(checkNotNull(documentAccess.current()), resolver, uri, password)
        runCurrent()
        model.profileRecovery.restoreFromFile(checkNotNull(documentAccess.current()), resolver, uri, duplicate)
        model.retryConnection()
        runCurrent()

        assertEquals(ProfileRestoreState.Restoring, model.profileRestore.value)
        assertTrue(duplicate.all { it == '\u0000' })
        coVerify(exactly = 1) { file.open(any(), any(), any()) }
        coVerify(exactly = 0) { recover.synchronize(any(), null, true) }

        coEvery { repo.getAppState() } returns registered
        opened.complete("test-code")
        advanceUntilIdle()

        assertTrue(password.all { it == '\u0000' })
        assertEquals(AppStateUiState.Loaded(registered), model.appState.value)
        assertEquals(ProfileRestoreState.Restored, model.profileRestore.value)
        assertFalse(connection.value.profilePending)
        verify(exactly = 1) { history.requestBalanceRefresh(7L) }
        coVerify(exactly = 1) { recover.synchronize(any(), "test-code", true) }
    }

    @Test
    fun quickRelockDiscardsTheOpenFileAndChecksApprovalAgainWithoutItsCode() = runTest(dispatcher) {
        val resolver = mockk<ContentResolver>()
        val uri = mockk<Uri>()
        val password = CharArray(15) { 'x' }

        coEvery { recover.synchronize(any(), null, any()) } throws ProfileAccessRequired(RestoreAdmission.Waiting)
        coEvery { file.open(resolver, uri, password) } coAnswers { awaitCancellation() }

        start()
        runCurrent()
        model.profileRecovery.restoreFromFile(checkNotNull(documentAccess.current()), resolver, uri, password)
        runCurrent()
        assertEquals(ProfileRestoreState.Restoring, model.profileRestore.value)

        lock.lock()
        lock.unlock()
        runCurrent()

        assertTrue(password.all { it == '\u0000' })
        assertEquals(ProfileRestoreState.DeviceApproval, model.profileRestore.value)
        assertTrue(connection.value.profilePending)
        coVerify(exactly = 1) { file.open(any(), any(), any()) }
        coVerify(exactly = 1) { recover.synchronize(any(), null, false) }
        coVerify(exactly = 1) { recover.synchronize(any(), null, true) }
        coVerify(exactly = 2) { recover.synchronize(any(), any(), any()) }
        verify(exactly = 0) { history.requestBalanceRefresh(any()) }
    }

    @Test
    fun losingNetworkStopsFileRecoveryAndReconnectDoesNotResendItsCode() = runTest(dispatcher) {
        val resolver = mockk<ContentResolver>()
        val uri = mockk<Uri>()
        val password = CharArray(15) { 'x' }
        var cancelled = false

        coEvery { recover.synchronize(any(), null, any()) } throws ProfileAccessRequired(RestoreAdmission.Waiting)
        coEvery { file.open(resolver, uri, password) } returns "test-code"
        coEvery { recover.synchronize(any(), "test-code", true) } coAnswers {
            try {
                awaitCancellation()
            } finally {
                cancelled = true
            }
        }

        start()
        runCurrent()
        model.profileRecovery.restoreFromFile(checkNotNull(documentAccess.current()), resolver, uri, password)
        runCurrent()

        connection.value = connection.value.copy(internet = false)
        runCurrent()
        assertEquals(ProfileRestoreState.Offline, model.profileRestore.value)
        assertTrue(cancelled)
        assertTrue(password.all { it == '\u0000' })

        connection.value = connection.value.copy(internet = true)
        runCurrent()
        assertEquals(ProfileRestoreState.DeviceApproval, model.profileRestore.value)
        coVerify(exactly = 1) { recover.synchronize(any(), "test-code", true) }
        coVerify(exactly = 1) { recover.synchronize(any(), null, true) }
    }
}
