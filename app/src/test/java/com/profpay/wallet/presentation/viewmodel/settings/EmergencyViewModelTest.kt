package com.profpay.wallet.presentation.viewmodel.settings

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import androidx.lifecycle.viewModelScope
import com.profpay.core.common.WalletSpace
import com.profpay.core.security.lock.AppLockManager
import com.profpay.core.security.pin.PinManagerImpl
import com.profpay.domain.wallet.ActiveWalletManager
import com.profpay.wallet.security.BackupCheck
import com.profpay.wallet.security.BackupRoot
import com.profpay.wallet.security.EmergencyProtection
import com.profpay.wallet.security.KeyInventory
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkObject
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
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotSame
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class EmergencyViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val pins = mockk<PinManagerImpl>()
    private val protection = mockk<EmergencyProtection>()
    private val lock = AppLockManager(pins)
    private val wallets = mockk<ActiveWalletManager> {
        every { activeWalletSelection } returns MutableStateFlow(ActiveWalletManager.Selection(1L))
    }
    private val context = mockk<Context>()
    private val root = BackupRoot(1, "wallet")
    private lateinit var model: EmergencyViewModel

    @BeforeEach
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
        model = EmergencyViewModel(pins, protection, lock, wallets, context, dispatcher)
    }

    @AfterEach
    fun tearDown() {
        if (::model.isInitialized) model.viewModelScope.cancel()

        unmockkObject(WalletSpace.Companion)
        Dispatchers.resetMain()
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
        coVerify(exactly = 0) { protection.arm(any(), any()) }

        model.startVerification()
        runCurrent()

        assertEquals(EmergencyStep.Seed, model.state.value.step)
        assertEquals(root.address, model.state.value.address)
    }

    @Test
    fun lateArmCannotCommitAfterLockEvenIfStorageIsStillWorking() = runTest(dispatcher) {
        val check = backupCheck()
        val started = CompletableDeferred<Unit>()
        val pendingWrite = CompletableDeferred<Unit>()
        var armed = false
        coEvery { protection.arm(check, any()) } coAnswers {
            val requireAccess = secondArg<() -> Unit>()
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
        val check = backupCheck("reserve")
        val uri = fakeDocument()
        coEvery { protection.verifyReserve(check, any()) } answers { check.confirmReserve("reserve") }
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
        coVerify(exactly = 1) { protection.verifyReserve(check, any()) }
    }

    @Test
    fun lockingWhileThePickerIsOpenDiscardsTheVerificationAndItsResult() = runTest(dispatcher) {
        backupCheck("reserve")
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
        coVerify(exactly = 0) { protection.verifyReserve(any(), any()) }
    }

    @Test
    fun expiredPickerReturnCannotRestoreProgressAfterPinUnlock() = runTest(dispatcher) {
        backupCheck("reserve")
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
        coVerify(exactly = 0) { protection.verifyReserve(any(), any()) }
    }

    private fun backupCheck(reserve: String? = null): BackupCheck {
        val check = BackupCheck(KeyInventory(listOf(root), reserve, "test-keyset"))
        coEvery { protection.beginVerification() } returns check
        coEvery { protection.verifyPhrase(check, any()) } answers { check.confirm(root) }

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
