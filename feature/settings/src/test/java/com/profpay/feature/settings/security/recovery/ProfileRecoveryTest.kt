package com.profpay.feature.settings.security.recovery

import android.util.Log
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
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import io.mockk.verify
import java.io.IOException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ProfileRecoveryTest {
    private val appState = mockk<AppStateRepository>()
    private val restore = mockk<ProfileRecovery.Synchronizer>()
    private val file = mockk<ProfileRecoveryFile>()
    private val history = mockk<WalletHistorySync>()
    private val network = mockk<NetworkMonitor>()
    private val wallets = mockk<ActiveWalletManager>()
    private val lock = AppLockManager(mockk())
    private val documents = WalletDocumentAccess(wallets, lock)

    private val recovery = ProfileRecovery(appState, restore, file, network, lock, wallets, history, documents)
    private val restored = mutableListOf<AppState.Registered>()
    private val app = MutableStateFlow<AppState?>(AppState.NeedsProfileRestore)
    private val registered = AppState.Registered(userId = 1L, appId = "test", walletsCount = 1)

    @Before
    fun setUp() {
        mockkStatic(Log::class)
        every { Log.w("ProfileRestore", any<String>()) } returns 0

        every { network.state } returns MutableStateFlow(ConnectionState(profilePending = true))
        every { network.isConnected } returns MutableStateFlow(true)
        every { network.profilePending(any()) } returns Unit
        every { wallets.activeWalletSelection } returns MutableStateFlow(ActiveWalletManager.Selection(1L))
        every { wallets.activeWalletId } returns 1L
        every { history.reserveAddress } returns MutableStateFlow(null)
        every { history.requestBalanceRefresh(1L) } returns true
        coEvery { appState.getAppState() } returns registered

        lock.unlock()
    }

    @After
    fun tearDown() {
        unmockkStatic(Log::class)
    }

    @Test
    fun automaticRecoveryRetriesWithBackoffAndRefreshesBalancesOnce() = runTest {
        val callsAt = mutableListOf<Long>()
        coEvery { restore.synchronize(any(), null, false) } coAnswers {
            callsAt += testScheduler.currentTime
            if (callsAt.size < 3) throw IOException()

            Unit
        }

        backgroundScope.launch { recovery.observe(app, restored::add) }
        runCurrent()
        assertEquals(ProfileRestoreState.Restoring, recovery.state.value)
        assertEquals(listOf(0L), callsAt)

        advanceTimeBy(6_000)
        assertEquals(listOf(0L, 2_000L), callsAt)
        runCurrent()

        assertEquals(listOf(0L, 2_000L, 6_000L), callsAt)
        assertEquals(listOf(registered), restored)
        assertEquals(ProfileRestoreState.Restored, recovery.state.value)
        verify(exactly = 1) { history.requestBalanceRefresh(1L) }
    }

    @Test
    fun lockingDuringBackoffCancelsRecoveryForTheOldSession() = runTest {
        coEvery { restore.synchronize(any(), null, false) } throws IOException()

        backgroundScope.launch { recovery.observe(app, restored::add) }
        runCurrent()
        lock.lock()
        runCurrent()
        advanceTimeBy(6_001)

        assertNull(recovery.state.value)
        assertTrue(restored.isEmpty())
        coVerify(exactly = 1) { restore.synchronize(any(), null, false) }
        verify(exactly = 0) { history.requestBalanceRefresh(any()) }
    }

    @Test
    fun waitingForApprovalStopsRetriesAndFileCodeIsSentOnlyOnce() = runTest {
        coEvery { restore.synchronize(any(), null, false) } throws ProfileAccessRequired(RestoreAdmission.Waiting)
        coEvery { file.open(any(), any(), any()) } returns "test-file-code"
        coEvery { restore.synchronize(any(), "test-file-code", true) } throws IOException()

        backgroundScope.launch { recovery.observe(app, restored::add) }
        runCurrent()
        advanceTimeBy(6_001)
        assertEquals(ProfileRestoreState.DeviceApproval, recovery.state.value)

        val password = charArrayOf('t', 'e', 's', 't')
        recovery.restoreFromFile(checkNotNull(documents.current()), mockk(), mockk(), password)
        runCurrent()
        advanceTimeBy(6_001)

        assertEquals(ProfileRestoreState.Failed, recovery.state.value)
        assertTrue(password.all { it == '\u0000' })
        assertTrue(restored.isEmpty())
        coVerify(exactly = 1) { restore.synchronize(any(), null, false) }
        coVerify(exactly = 1) { restore.synchronize(any(), "test-file-code", true) }
    }
}
