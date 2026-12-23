package com.profpay.feature.settings.presentation.security.emergency

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import androidx.lifecycle.viewModelScope
import com.profpay.core.common.WalletSpace
import com.profpay.core.security.lock.AppLockManager
import com.profpay.core.security.pin.PinManagerImpl
import com.profpay.domain.security.repository.EmergencyAccess
import com.profpay.domain.security.repository.EmergencyAccess.Verification
import com.profpay.domain.wallet.ActiveWalletManager
import com.profpay.feature.settings.security.emergency.EmergencyNotices
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifyOrder
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkObject
import io.mockk.verify
import java.io.ByteArrayInputStream
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class EmergencyViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val pins = mockk<PinManagerImpl>()
    private val protection = mockk<EmergencyAccess>()
    private val notices = mockk<EmergencyNotices>(relaxed = true)
    private val lock = AppLockManager(pins)
    private val wallets = mockk<ActiveWalletManager> {
        every { activeWalletSelection } returns MutableStateFlow(ActiveWalletManager.Selection(1L))
    }
    private val context = mockk<Context>()
    private val address = "wallet"
    private lateinit var model: EmergencyViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        mockkObject(WalletSpace.Companion)

        every { WalletSpace.current } returns WalletSpace.Primary
        coEvery { pins.enabled() } returns true
        coEvery { pins.configured() } returns false
        coEvery { pins.validatePin(any()) } returns true
        coEvery { protection.armed() } returns false
        coEvery { protection.secondaryWalletReady() } returns true

        lock.unlock()
        model = EmergencyViewModel(pins, protection, notices, lock, wallets, context, dispatcher)
    }

    @After
    fun tearDown() {
        if (::model.isInitialized) model.viewModelScope.cancel()

        unmockkObject(WalletSpace.Companion)
        Dispatchers.resetMain()
    }

    @Test
    fun secondPinSuppressesNoticesBeforeEnablingTheSecondEntry() = runTest(dispatcher) {
        var enabled = false
        coEvery { pins.enabled() } answers { enabled }
        coEvery { pins.configure(any(), any()) } coAnswers {
            secondArg<() -> Unit>()()
            enabled = true
        }
        runCurrent()

        model.requestSetup()
        model.enter("1234")
        runCurrent()
        model.enter("2468")
        runCurrent()
        model.enter("2468")
        runCurrent()

        assertEquals(EmergencyStep.Overview, model.state.value.step)
        assertEquals(EmergencyMode.Ready, model.state.value.mode)
        coVerifyOrder {
            notices.suppress()
            pins.configure("2468", any())
        }
        verify(exactly = 0) { notices.resume() }
    }

    @Test
    fun repeatedPinCannotFinishSetupAfterImmediateRelock() = runTest(dispatcher) {
        coEvery { pins.enabled() } returns false
        runCurrent()

        model.requestSetup()
        model.enter("1234")
        runCurrent()
        model.enter("2468")
        runCurrent()
        val previousSession = model.state.value.session
        assertEquals(EmergencyStep.Repeat, model.state.value.step)

        lock.lock()
        lock.unlock()
        model.enter("2468")
        runCurrent()

        assertNotSame(previousSession, model.state.value.session)
        assertEquals(EmergencyStep.Overview, model.state.value.step)
        assertEquals(EmergencyMode.Unconfigured, model.state.value.mode)
        coVerify(exactly = 0) { pins.configure(any(), any()) }
    }

    @Test
    fun backupProgressMustStartOverAfterLock() = runTest(dispatcher) {
        val previous = backupCheck()
        val fresh = backupCheck()
        coEvery { protection.beginVerification() } returns previous andThen fresh
        runCurrent()

        model.startVerification()
        runCurrent()
        model.verifyPhrase("test input")
        runCurrent()
        assertEquals(EmergencyStep.Confirm, model.state.value.step)

        lock.lock()
        runCurrent()
        assertNull(model.state.value.session)

        lock.unlock()
        runCurrent()
        model.confirmRemoval()
        model.enter("1234")
        runCurrent()
        coVerify(exactly = 0) { previous.arm(any()) }

        model.startVerification()
        runCurrent()

        assertEquals(EmergencyStep.Seed, model.state.value.step)
        assertEquals(address, model.state.value.address)
    }

    @Test
    fun lateArmCannotCommitAfterLockEvenIfStorageIsStillWorking() = runTest(dispatcher) {
        val check = backupCheck()
        val started = CompletableDeferred<Unit>()
        val pendingWrite = CompletableDeferred<Unit>()
        var armed = false
        coEvery { check.arm(any()) } coAnswers {
            val requireAccess = firstArg<() -> Unit>()
            withContext(NonCancellable) {
                started.complete(Unit)
                pendingWrite.await()
                requireAccess()
                armed = true
            }
        }
        runCurrent()

        model.startVerification()
        runCurrent()
        model.verifyPhrase("test input")
        runCurrent()
        model.confirmRemoval()
        model.enter("1234")
        started.await()

        lock.lock()
        lock.unlock()
        runCurrent()
        pendingWrite.complete(Unit)
        runCurrent()

        assertFalse(armed)
        assertEquals(EmergencyStep.Overview, model.state.value.step)
        assertEquals(EmergencyMode.Ready, model.state.value.mode)
    }

    @Test
    fun quickPickerReturnContinuesTheMatchingReserveCheckOnce() = runTest(dispatcher) {
        val check = backupCheck(needsReserve = true)
        val uri = fakeDocument()
        runCurrent()

        model.startVerification()
        runCurrent()
        model.verifyPhrase("test input")
        runCurrent()
        val previousSession = model.state.value.session
        assertEquals(EmergencyStep.Reserve, model.state.value.step)

        model.pickFile(elapsedMillis = 100) {}
        val document = checkNotNull(lock.pendingDocument.value)
        lock.onBackground()
        runCurrent()
        model.fileReturned(document, uri)
        lock.onForeground(elapsedMillis = 200, deviceUnlocked = true)
        runCurrent()
        model.fileReturned(document, uri)

        assertNotSame(previousSession, model.state.value.session)
        assertEquals(EmergencyStep.Confirm, model.state.value.step)
        coVerify(exactly = 1) { check.verifyReserve(any()) }
    }

    @Test
    fun lockingWhileThePickerIsOpenDiscardsTheVerificationAndItsResult() = runTest(dispatcher) {
        val check = backupCheck(needsReserve = true)
        val uri = fakeDocument()
        runCurrent()

        model.startVerification()
        runCurrent()
        model.verifyPhrase("test input")
        runCurrent()
        model.pickFile(elapsedMillis = 100) {}
        val document = checkNotNull(lock.pendingDocument.value)

        lock.onBackground()
        lock.lock()
        model.fileReturned(document, uri)
        lock.onForeground(elapsedMillis = 200, deviceUnlocked = true)
        runCurrent()
        assertNull(model.state.value.session)

        lock.unlock()
        runCurrent()

        assertEquals(EmergencyStep.Overview, model.state.value.step)
        coVerify(exactly = 0) { check.verifyReserve(any()) }
    }

    @Test
    fun expiredPickerReturnCannotRestoreProgressAfterPinUnlock() = runTest(dispatcher) {
        val check = backupCheck(needsReserve = true)
        val uri = fakeDocument()
        runCurrent()

        model.startVerification()
        runCurrent()
        model.verifyPhrase("test input")
        runCurrent()
        model.pickFile(elapsedMillis = 100) {}
        val document = checkNotNull(lock.pendingDocument.value)

        lock.onBackground()
        model.fileReturned(document, uri)
        lock.onForeground(elapsedMillis = 60_100, deviceUnlocked = true)
        lock.unlock()
        runCurrent()

        assertEquals(EmergencyStep.Overview, model.state.value.step)
        coVerify(exactly = 0) { check.verifyReserve(any()) }
    }

    private fun backupCheck(needsReserve: Boolean = false): Verification {
        var nextAddress: String? = address
        var reserveVerified = !needsReserve

        val check = mockk<Verification> {
            every { this@mockk.nextAddress } answers { nextAddress }
            every { complete } answers { nextAddress == null && reserveVerified }
            coEvery { verifyPhrase(any()) } answers { nextAddress = null }
            coEvery { verifyReserve(any()) } answers { reserveVerified = true }
        }
        coEvery { protection.beginVerification() } returns check

        return check
    }

    private fun fakeDocument(): Uri {
        val resolver = mockk<ContentResolver>()
        val uri = mockk<Uri>()
        every { context.contentResolver } returns resolver
        every { resolver.openInputStream(uri) } answers { ByteArrayInputStream(byteArrayOf(1, 2, 3)) }

        return uri
    }
}
