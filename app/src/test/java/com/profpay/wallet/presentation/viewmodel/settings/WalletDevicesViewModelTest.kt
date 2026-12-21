package com.profpay.wallet.presentation.viewmodel.settings

import androidx.lifecycle.viewModelScope
import com.profpay.core.network.auth.WalletAuthProvider
import com.profpay.core.network.monitor.NetworkMonitor
import com.profpay.core.security.lock.AppLockManager
import com.profpay.domain.user.model.DeviceStatus
import com.profpay.domain.user.model.LinkedDevice
import com.profpay.domain.user.model.LoginAlert
import com.profpay.domain.user.model.PendingProfileDevice
import com.profpay.domain.user.model.ProfileProtectionStatus
import com.profpay.domain.user.repository.ProfileProtectionRepository
import com.profpay.domain.wallet.ActiveWalletManager
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.io.IOException
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
class WalletDevicesViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val repository = mockk<ProfileProtectionRepository>()
    private val active = MutableStateFlow(1L)
    private val locked = MutableStateFlow(true)
    private val online = MutableStateFlow(false)
    private val alert = LoginAlert("event", "Android", 100, "wallet")
    private val status = DeviceStatus("wallet", listOf(LinkedDevice(null, true, 1, 2)), listOf(alert))
    private lateinit var model: WalletDevicesViewModel

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(dispatcher)

        val wallets = mockk<ActiveWalletManager>()
        val auth = mockk<WalletAuthProvider>()
        val lock = mockk<AppLockManager>()
        val network = mockk<NetworkMonitor>()
        every { wallets.activeWalletIdFlow } returns active
        every { wallets.activeWalletId } answers { active.value }
        every { lock.isLocked } returns locked
        every { network.isConnected } returns online

        coEvery { auth.awaitWalletAddress(1L) } returns "wallet"
        every { auth.getWalletAddress() } returns "wallet"
        coEvery { repository.load(null) } returns status

        model = WalletDevicesViewModel(repository, wallets, auth, lock, network, mockk())
    }

    @AfterEach
    fun tearDown() {
        model.viewModelScope.cancel()
        Dispatchers.resetMain()
    }

    @Test
    fun loginAppearsWithoutPushAfterReconnectAndIsClearedWhenLocked() = runTest(dispatcher) {
        backgroundScope.launch { model.observe() }
        locked.value = false
        runCurrent()
        coVerify(exactly = 0) { repository.load(any()) }

        online.value = true
        runCurrent()
        assertEquals(status, model.state.value.status)

        online.value = false
        runCurrent()
        assertEquals(status, model.state.value.status)
        locked.value = true
        runCurrent()
        assertNull(model.state.value.status)

        online.value = true
        runCurrent()
        coVerify(exactly = 1) { repository.load(null) }
        coVerify(exactly = 0) { repository.load(alert.id) }
    }

    @Test
    fun failedAcknowledgementLeavesTheWarningVisibleUntilTheServerConfirms() = runTest(dispatcher) {
        locked.value = false
        online.value = true
        backgroundScope.launch { model.observe() }
        runCurrent()

        coEvery { repository.load(alert.id) } throws IOException()
        model.refresh(alert.id)
        runCurrent()
        assertTrue(model.state.value.error)
        assertEquals(DeviceFeedback.DecisionUnconfirmed, model.state.value.feedback)
        assertEquals(status, model.state.value.status)

        coEvery { repository.load(alert.id) } returns status.copy(alerts = emptyList())
        model.refresh(alert.id)
        runCurrent()
        val refreshed = model.state.value
        assertEquals(emptyList<LoginAlert>(), refreshed.status?.alerts)
        assertEquals(DeviceFeedback.LoginRecognized, model.state.value.feedback)
    }

    @Test
    fun acceptedRequestIsSentOnceEvenIfRefreshingTheListFails() = runTest(dispatcher) {
        val request = PendingProfileDevice("one", createdAt = 1000)
        coEvery { repository.load(null) } returns status.copy(pendingDevices = listOf(request))
        coEvery { repository.decideDevice(request.id, true, null) } returns ProfileProtectionStatus(true, true)
        locked.value = false
        model.refresh()
        runCurrent()

        coEvery { repository.load(null) } throws IOException()
        model.decideDevice(request, true)
        model.decideDevice(request, false)
        assertTrue(model.state.value.busy)
        runCurrent()

        coVerify(exactly = 1) { repository.decideDevice(any(), any(), any()) }
        val result = model.state.value
        assertEquals(DeviceFeedback.LoginAllowed, result.feedback)
        assertEquals(emptyList<PendingProfileDevice>(), result.status?.pendingDevices)
        assertTrue(result.error)

        model.dismissFeedback()
        assertNull(model.state.value.feedback)
    }

    @Test
    fun changedRequestCannotBeApprovedWithAnEarlierSwipe() = runTest(dispatcher) {
        val request = PendingProfileDevice("one", model = "Android", createdAt = 1000)
        val changed = request.copy(ip = "203.0.113.42")
        coEvery { repository.load(null) } returns status.copy(pendingDevices = listOf(changed))

        locked.value = false
        model.refresh()
        runCurrent()

        model.decideDevice(request, true)
        runCurrent()

        coVerify(exactly = 0) { repository.decideDevice(any(), any(), any()) }
        val result = model.state.value
        assertEquals(listOf(changed), result.status?.pendingDevices)
        assertNull(result.feedback)
    }

    @Test
    fun staleOrUnconfirmedAlertCannotBeMarkedAsRecognized() = runTest(dispatcher) {
        locked.value = false
        model.refresh()
        runCurrent()

        model.refresh("expired")
        runCurrent()
        coVerify(exactly = 0) { repository.load("expired") }

        coEvery { repository.load(alert.id) } returns status
        model.refresh(alert.id)
        runCurrent()

        assertEquals(DeviceFeedback.DecisionUnconfirmed, model.state.value.feedback)
        assertEquals(status, model.state.value.status)
    }

    @Test
    fun onlyTheReviewedMergeCanBeApprovedAndSentOnce() = runTest(dispatcher) {
        val request = PendingProfileDevice(
            id = "merge",
            createdAt = 1000,
            mergeToken = UUID.randomUUID().toString(),
            mergeTarget = "target-address",
        )
        val pending = status.copy(pendingDevices = listOf(request))
        coEvery { repository.load(null) } returns pending andThen status
        coEvery { repository.decideDevice(request.id, true, request.mergeToken) } returns status.protection

        locked.value = false
        model.refresh()
        runCurrent()

        model.decideDevice(request.copy(mergeTarget = "previous-target"), true)
        model.decideDevice(request.copy(mergeToken = UUID.randomUUID().toString()), true)
        runCurrent()
        coVerify(exactly = 0) { repository.decideDevice(any(), any(), any()) }

        model.decideDevice(request, true)
        model.decideDevice(request, false)
        runCurrent()

        coVerify(exactly = 1) { repository.decideDevice(request.id, true, request.mergeToken) }
        coVerify(exactly = 0) { repository.decideDevice(any(), false, any()) }
        assertEquals(DeviceFeedback.MergeAllowed, model.state.value.feedback)
        assertEquals(status, model.state.value.status)
    }

    @Test
    fun failedMergeDecisionNeverProducesSuccessOrDropsTheRequest() = runTest(dispatcher) {
        val request = PendingProfileDevice("merge", createdAt = 1000, mergeToken = UUID.randomUUID().toString())
        val pending = status.copy(pendingDevices = listOf(request))
        coEvery { repository.load(null) } returns pending
        coEvery { repository.decideDevice(request.id, false, request.mergeToken) } throws IOException()
        locked.value = false
        model.refresh()
        runCurrent()

        model.decideDevice(request, true)
        runCurrent()
        coVerify(exactly = 0) { repository.decideDevice(any(), any(), any()) }

        model.decideDevice(request, false)
        runCurrent()
        assertEquals(DeviceFeedback.DecisionUnconfirmed, model.state.value.feedback)
        assertEquals(pending, model.state.value.status)
        assertEquals(false, model.state.value.busy)
    }
}
