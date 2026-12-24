package com.profpay.feature.settings.presentation.security.devices

import android.content.ContentResolver
import android.net.Uri
import androidx.lifecycle.viewModelScope
import com.profpay.core.network.auth.WalletAuthProvider
import com.profpay.core.network.monitor.NetworkMonitor
import com.profpay.core.security.lock.AppLockManager
import com.profpay.core.security.lock.WalletDocumentAccess
import com.profpay.core.security.profile.ProfileRecoveryFile
import com.profpay.domain.user.model.DeviceStatus
import com.profpay.domain.user.model.LinkedDevice
import com.profpay.domain.user.model.LoginAlert
import com.profpay.domain.user.model.PendingProfileDevice
import com.profpay.domain.user.model.ProfileProtectionStatus
import com.profpay.domain.user.repository.ProfileDeviceAccess
import com.profpay.domain.user.repository.ProfileProtectionRepository
import com.profpay.domain.user.usecase.ProfileDeviceOperations
import com.profpay.domain.wallet.ActiveWalletManager
import com.profpay.feature.settings.presentation.security.devices.notices.DeviceFeedback
import com.profpay.feature.settings.security.devices.WalletDeviceAccess
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.UUID
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class WalletDevicesViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val repository = mockk<ProfileProtectionRepository>()
    private val selection = MutableStateFlow(ActiveWalletManager.Selection(1L))
    private val lock = AppLockManager(mockk())
    private val file = mockk<ProfileRecoveryFile>()
    private lateinit var access: WalletDeviceAccess
    private val online = MutableStateFlow(false)
    private val alert = LoginAlert("event", "Android", 100, "wallet")
    private val status = DeviceStatus("wallet", listOf(LinkedDevice(null, true, 1, 2)), listOf(alert))
    private lateinit var model: WalletDevicesViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)

        val wallets = mockk<ActiveWalletManager>()
        val auth = mockk<WalletAuthProvider>()
        val network = mockk<NetworkMonitor>()
        every { wallets.activeWalletSelection } returns selection
        every { network.isConnected } returns online

        coEvery { auth.awaitWalletAddress(1L) } returns "wallet"
        every { auth.getWalletAddress() } returns "wallet"
        coEvery { repository.load(any(), null) } returns status

        val operations = ProfileDeviceOperations(repository) { walletId, isCurrent ->
            auth.awaitWalletAddress(walletId)?.let { wallet ->
                ProfileDeviceAccess(wallet) { isCurrent() && auth.getWalletAddress() == wallet }
            }
        }
        access = WalletDeviceAccess(operations, wallets, auth, lock, file, WalletDocumentAccess(wallets, lock))
        model = WalletDevicesViewModel(access, lock, network)
    }

    @After
    fun tearDown() {
        model.viewModelScope.cancel()
        Dispatchers.resetMain()
    }

    @Test
    fun loginAppearsWithoutPushAfterReconnectAndIsClearedWhenLocked() = runTest(dispatcher) {
        backgroundScope.launch { model.observe() }
        lock.unlock()
        runCurrent()
        coVerify(exactly = 0) { repository.load(any(), any()) }

        online.value = true
        runCurrent()
        assertEquals(status, model.state.value.status)

        online.value = false
        runCurrent()
        assertEquals(status, model.state.value.status)
        lock.lock()
        runCurrent()
        assertNull(model.state.value.status)

        online.value = true
        runCurrent()
        coVerify(exactly = 1) { repository.load(any(), null) }
        coVerify(exactly = 0) { repository.load(any(), alert.id) }
    }

    @Test
    fun failedAcknowledgementLeavesTheWarningVisibleUntilTheServerConfirms() = runTest(dispatcher) {
        lock.unlock()
        online.value = true
        backgroundScope.launch { model.observe() }
        runCurrent()

        coEvery { repository.load(any(), alert.id) } throws IOException()
        model.refresh(alert.id)
        runCurrent()
        assertTrue(model.state.value.error)
        assertEquals(DeviceFeedback.DecisionUnconfirmed, model.state.value.feedback)
        assertEquals(status, model.state.value.status)

        coEvery { repository.load(any(), alert.id) } returns status.copy(alerts = emptyList())
        model.refresh(alert.id)
        runCurrent()
        val refreshed = model.state.value
        assertEquals(emptyList<LoginAlert>(), refreshed.status?.alerts)
        assertEquals(DeviceFeedback.LoginRecognized, model.state.value.feedback)
    }

    @Test
    fun acceptedRequestIsSentOnceEvenIfRefreshingTheListFails() = runTest(dispatcher) {
        val request = PendingProfileDevice("one", createdAt = 1000)
        coEvery { repository.load(any(), null) } returns status.copy(pendingDevices = listOf(request))
        coEvery { repository.decideDevice(any(), request.id, true, null) } returns ProfileProtectionStatus(true, true)
        lock.unlock()
        model.refresh()
        runCurrent()

        coEvery { repository.load(any(), null) } throws IOException()
        model.decideDevice(model.state.value.session, request, true)
        model.decideDevice(model.state.value.session, request, false)
        assertTrue(model.state.value.busy)
        runCurrent()

        coVerify(exactly = 1) { repository.decideDevice(any(), any(), any(), any()) }
        val result = model.state.value
        assertEquals(DeviceFeedback.LoginAllowed, result.feedback)
        assertEquals(emptyList<PendingProfileDevice>(), result.status?.pendingDevices)
        assertTrue(result.error)

        model.dismissFeedback(model.state.value.session)
        assertNull(model.state.value.feedback)
    }

    @Test
    fun changedRequestCannotBeApprovedWithAnEarlierSwipe() = runTest(dispatcher) {
        val request = PendingProfileDevice("one", model = "Android", createdAt = 1000)
        val changed = request.copy(ip = "203.0.113.42")
        coEvery { repository.load(any(), null) } returns status.copy(pendingDevices = listOf(changed))

        lock.unlock()
        model.refresh()
        runCurrent()

        model.decideDevice(model.state.value.session, request, true)
        runCurrent()

        coVerify(exactly = 0) { repository.decideDevice(any(), any(), any(), any()) }
        val result = model.state.value
        assertEquals(listOf(changed), result.status?.pendingDevices)
        assertNull(result.feedback)
    }

    @Test
    fun staleOrUnconfirmedAlertCannotBeMarkedAsRecognized() = runTest(dispatcher) {
        lock.unlock()
        model.refresh()
        runCurrent()

        model.refresh("expired")
        runCurrent()
        coVerify(exactly = 0) { repository.load(any(), "expired") }

        coEvery { repository.load(any(), alert.id) } returns status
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
        coEvery { repository.load(any(), null) } returns pending andThen status
        coEvery { repository.decideDevice(any(), request.id, true, request.mergeToken) } returns status.protection

        lock.unlock()
        model.refresh()
        runCurrent()

        model.decideDevice(model.state.value.session, request.copy(mergeTarget = "previous-target"), true)
        model.decideDevice(model.state.value.session, request.copy(mergeToken = UUID.randomUUID().toString()), true)
        runCurrent()
        coVerify(exactly = 0) { repository.decideDevice(any(), any(), any(), any()) }

        model.decideDevice(model.state.value.session, request, true)
        model.decideDevice(model.state.value.session, request, false)
        runCurrent()

        coVerify(exactly = 1) { repository.decideDevice(any(), request.id, true, request.mergeToken) }
        coVerify(exactly = 0) { repository.decideDevice(any(), any(), false, any()) }
        assertEquals(DeviceFeedback.MergeAllowed, model.state.value.feedback)
        assertEquals(status, model.state.value.status)
    }

    @Test
    fun failedMergeDecisionNeverProducesSuccessOrDropsTheRequest() = runTest(dispatcher) {
        val request = PendingProfileDevice("merge", createdAt = 1000, mergeToken = UUID.randomUUID().toString())
        val pending = status.copy(pendingDevices = listOf(request))
        coEvery { repository.load(any(), null) } returns pending
        coEvery { repository.decideDevice(any(), request.id, false, request.mergeToken) } throws IOException()
        lock.unlock()
        model.refresh()
        runCurrent()

        model.decideDevice(model.state.value.session, request, true)
        runCurrent()
        coVerify(exactly = 0) { repository.decideDevice(any(), any(), any(), any()) }

        model.decideDevice(model.state.value.session, request, false)
        runCurrent()
        assertEquals(DeviceFeedback.DecisionUnconfirmed, model.state.value.feedback)
        assertEquals(pending, model.state.value.status)
        assertEquals(false, model.state.value.busy)
    }

    @Test
    fun lostMergeResponseReloadsStatusWithoutResendingTheDecision() = runTest(dispatcher) {
        val request = PendingProfileDevice("merge", createdAt = 1000, mergeToken = "merge-token", mergeTarget = "target")
        val pending = status.copy(pendingDevices = listOf(request))
        coEvery { repository.load(any(), null) } returns pending andThen status
        coEvery { repository.decideDevice(any(), request.id, true, request.mergeToken) } throws SocketTimeoutException()

        lock.unlock()
        model.refresh()
        runCurrent()
        model.decideDevice(model.state.value.session, request, true)
        runCurrent()

        assertEquals(status, model.state.value.status)
        assertEquals(DeviceFeedback.DecisionUnconfirmed, model.state.value.feedback)
        coVerify(exactly = 1) { repository.decideDevice(any(), any(), any(), any()) }
        coVerify(exactly = 2) { repository.load(any(), null) }
    }

    @Test
    fun returningToTheSameWalletCancelsTheOldDecisionAndRejectsItsSwipe() = runTest(dispatcher) {
        val request = PendingProfileDevice("login", createdAt = 1000)
        coEvery { repository.load(any(), null) } returns status.copy(pendingDevices = listOf(request))
        var oldRequestCancelled = false
        coEvery { repository.decideDevice(any(), request.id, true, null) } coAnswers {
            try {
                awaitCancellation()
            } finally {
                oldRequestCancelled = true
            }
        }

        lock.unlock()
        model.refresh()
        runCurrent()
        val oldSession = model.state.value.session
        model.decideDevice(oldSession, request, true)
        runCurrent()

        selection.value = ActiveWalletManager.Selection(2L)
        selection.value = ActiveWalletManager.Selection(1L)
        runCurrent()
        model.refresh()
        runCurrent()
        model.decideDevice(oldSession, request, true)
        runCurrent()

        assertTrue(oldRequestCancelled)
        assertNotEquals(oldSession, model.state.value.session)
        assertNull(model.state.value.feedback)
        assertEquals(listOf(request), model.state.value.status?.pendingDevices)
        coVerify(exactly = 1) { repository.decideDevice(any(), any(), any(), any()) }
    }

    @Test
    fun pickerCanResumeAfterUnlockOnlyForTheOriginalSelection() = runTest(dispatcher) {
        lock.unlock()
        val original = checkNotNull(access.currentSession())
        val document = checkNotNull(access.prepareDocument(original, status.wallet, elapsedMillis = 100L))

        lock.onBackground()
        assertTrue(model.documentReturned(document))
        val waiting = async { model.awaitDocumentSession(document) }
        runCurrent()

        lock.onForeground(elapsedMillis = 101L, deviceUnlocked = true)
        val returned = checkNotNull(waiting.await())
        assertNotEquals(original, returned)

        selection.value = ActiveWalletManager.Selection(2L)
        selection.value = ActiveWalletManager.Selection(1L)
        assertNull(model.awaitDocumentSession(document))
    }

    @Test
    fun lockDuringFileWritePreventsRegistrationEvenAfterImmediateUnlock() = runTest(dispatcher) {
        val started = CompletableDeferred<Unit>()
        val resolver = mockk<ContentResolver>()
        val uri = mockk<Uri>()
        val password = "test password for file".toCharArray()
        coEvery { file.save(resolver, uri, password, any()) } coAnswers {
            started.complete(Unit)
            awaitCancellation()
        }

        lock.unlock()
        model.refresh()
        runCurrent()
        val session = checkNotNull(model.state.value.session)
        val document = checkNotNull(access.prepareDocument(session, status.wallet, elapsedMillis = 100L))
        assertTrue(model.documentReturned(document))
        val returned = checkNotNull(model.awaitDocumentSession(document))
        model.saveRecoveryFile(returned, document, resolver, uri, password)
        started.await()

        lock.lock()
        lock.unlock()
        runCurrent()

        assertTrue(password.all { it == '\u0000' })
        assertNull(model.state.value.status)
        assertNull(model.state.value.feedback)
        coVerify(exactly = 0) { repository.setRecoveryFile(any(), any()) }
    }

    @Test
    fun existingRecoveryFileDoesNotConfirmRegistrationAfterALostResponse() = runTest(dispatcher) {
        val protected = status.copy(protection = ProfileProtectionStatus(enabled = true, hasRecoveryFile = true))
        val resolver = mockk<ContentResolver>()
        val uri = mockk<Uri>()
        val password = "test password for file".toCharArray()
        coEvery { file.save(resolver, uri, password, any()) } returns "new-test-code"
        coEvery { repository.setRecoveryFile(any(), "new-test-code") } throws SocketTimeoutException()
        coEvery { repository.load(any(), null) } returns protected

        lock.unlock()
        model.refresh()
        runCurrent()
        val session = checkNotNull(model.state.value.session)
        val document = checkNotNull(access.prepareDocument(session, status.wallet, elapsedMillis = 100L))
        assertTrue(model.documentReturned(document))
        val returned = checkNotNull(model.awaitDocumentSession(document))
        model.saveRecoveryFile(returned, document, resolver, uri, password)
        runCurrent()
        val repeatedPassword = "another test password".toCharArray()
        model.saveRecoveryFile(returned, document, resolver, uri, repeatedPassword)
        runCurrent()

        assertEquals(protected, model.state.value.status)
        assertEquals(DeviceFeedback.RecoveryUnconfirmed, model.state.value.feedback)
        assertTrue(password.all { it == '\u0000' })
        assertTrue(repeatedPassword.all { it == '\u0000' })
        coVerify(exactly = 1) { file.save(resolver, uri, any(), any()) }
        coVerify(exactly = 1) { repository.setRecoveryFile(any(), "new-test-code") }
        coVerify(exactly = 2) { repository.load(any(), null) }
    }
}
