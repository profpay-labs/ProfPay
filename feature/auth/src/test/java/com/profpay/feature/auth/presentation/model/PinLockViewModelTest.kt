package com.profpay.feature.auth.presentation.model

import com.profpay.core.security.lock.AppLockManager
import com.profpay.domain.security.repository.PinManager
import com.profpay.domain.security.repository.PinMatch
import com.profpay.domain.security.repository.WalletPrivacy
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PinLockViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val pins = mockk<PinManager>()
    private val lock = AppLockManager(pins)
    private val model = PinLockViewModel(pins, lock, dispatcher, mockk(), WalletPrivacy { false })

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        coEvery { pins.hasPin() } returns true
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun documentReturnIsBoundToOneLaunchAndOneResume() = runTest {
        lock.unlock()
        val document = checkNotNull(lock.beginDocumentReturn(100) { true })
        model.onBackground()
        assertTrue(lock.isLocked.value)

        lock.documentReturned(document)
        assertTrue(lock.isLocked.value)
        model.onForeground(59_999, deviceUnlocked = true)
        assertFalse(lock.isLocked.value)
        assertEquals(LockState.None, model.lockState.value)

        model.onBackground()
        model.onForeground(60_000, deviceUnlocked = true)
        runCurrent()

        assertTrue(lock.isLocked.value)
        assertEquals(LockState.RequireUnlock, model.lockState.value)
    }

    @Test
    fun lateOrAbsentResultAndDeviceLockAlwaysRequirePin() = runTest {
        for (scenario in listOf("expired", "missing", "screenOff", "keyguard", "failedLaunch")) {
            lock.unlock()
            val document = checkNotNull(lock.beginDocumentReturn(0) { true })
            if (scenario == "failedLaunch") lock.cancelDocumentReturn(document)
            model.onBackground()

            if (scenario == "screenOff") model.onBackground(screenOff = true)
            if (scenario != "missing") lock.documentReturned(document)

            val elapsed = if (scenario == "expired") 60_000L else 500L
            model.onForeground(elapsed, deviceUnlocked = scenario != "keyguard")
            runCurrent()

            assertEquals(scenario, LockState.RequireUnlock, model.lockState.value)
            assertTrue(scenario, lock.isLocked.value)
        }
    }

    @Test
    fun leavingDuringValidationDiscardsTheOldResultAndCoalescesTaps() = runTest {
        val verification = CompletableDeferred<Boolean>()
        coEvery { pins.login(any()) } coAnswers {
            verification.await()
            PinMatch.Current
        }

        model.onForeground(0, deviceUnlocked = true)
        runCurrent()
        repeat(2) { model.validatePin("test") }
        runCurrent()
        coVerify(exactly = 1) { pins.login(any()) }

        model.onBackground()
        verification.complete(true)
        model.onForeground(200, deviceUnlocked = true)
        runCurrent()

        assertTrue(lock.isLocked.value)
        assertEquals(LockState.RequireUnlock, model.lockState.value)
        assertEquals(PinUiState.Idle, model.uiState.value)
    }

    @Test
    fun delayedKeypadAndBiometricResultsCannotUnlockAfterStop() = runTest {
        model.onForeground(0, deviceUnlocked = true)
        runCurrent()
        model.onBackground()

        model.unlockWithBiometric()
        model.validatePin("test")
        runCurrent()

        assertTrue(lock.isLocked.value)
        assertEquals(PinUiState.Idle, model.uiState.value)
        coVerify(exactly = 0) { pins.login(any()) }

        model.onForeground(1_000L, deviceUnlocked = true)
        runCurrent()
        assertEquals(LockState.RequireUnlock, model.lockState.value)
    }

    @Test
    fun verifiedBiometricOpensTheSessionWithoutSubmittingAPin() = runTest {
        model.onForeground(0L, deviceUnlocked = true)
        runCurrent()
        assertTrue(lock.isLocked.value)
        assertEquals(LockState.RequireUnlock, model.lockState.value)

        model.unlockWithBiometric()

        assertFalse(lock.isLocked.value)
        assertEquals(LockState.None, model.lockState.value)
        assertEquals(PinUiState.Success, model.uiState.value)
        coVerify(exactly = 0) { pins.login(any()) }
        coVerify(exactly = 0) { pins.validatePin(any()) }

        model.onBackground(screenOff = true)
        model.onForeground(0L, deviceUnlocked = true)
        runCurrent()

        assertTrue(lock.isLocked.value)
        assertEquals(LockState.RequireUnlock, model.lockState.value)
    }

    @Test
    fun changingPinHasNoSideEffectsOnTheGlobalLock() = runTest {
        lock.unlock()
        val settings = PinLockViewModel(pins, lock, dispatcher, mockk(), WalletPrivacy { false })
        assertFalse(lock.isLocked.value)

        lock.lock()
        settings.unlockWithBiometric()
        assertTrue(lock.isLocked.value)
    }

    @Test
    fun privateTapRequiresCurrentPinEvenAfterPickerOrBiometricCallback() = runTest {
        lock.unlock()
        model.onForeground(0L, deviceUnlocked = true)
        val document = checkNotNull(lock.beginDocumentReturn(1L) { true })

        model.requireNotificationPin()
        lock.documentReturned(document)
        model.onForeground(2L, deviceUnlocked = true)
        runCurrent()
        model.unlockWithBiometric()
        model.acceptHandoff()
        assertTrue(lock.isLocked.value)
        assertEquals(LockState.RequireUnlock, model.lockState.value)

        coEvery { pins.login(any()) } returnsMany listOf(PinMatch.Denied, PinMatch.Current)
        model.validatePin("incorrect")
        runCurrent()
        assertTrue(lock.isLocked.value)
        assertTrue(model.notificationPinOnly.value)

        model.resetState()
        model.validatePin("current")
        runCurrent()
        assertFalse(lock.isLocked.value)
        assertFalse(model.notificationPinOnly.value)
    }

    @Test
    fun otherPinDoesNotUnlockTheCurrentGraph() = runTest {
        coEvery { pins.login(any()) } returns PinMatch.Other
        model.requireNotificationPin()
        model.onForeground(0L, deviceUnlocked = true)
        runCurrent()

        model.validatePin("test")
        runCurrent()

        assertEquals(LockState.Switching, model.lockState.value)
        assertTrue(lock.isLocked.value)
    }

    @Test
    fun storageFailureNeverOffersPinCreation() = runTest {
        coEvery { pins.hasPin() } throws IOException()

        model.onForeground(0, deviceUnlocked = true)
        runCurrent()

        assertTrue(lock.isLocked.value)
        assertEquals(LockState.Unavailable, model.lockState.value)
    }
}
