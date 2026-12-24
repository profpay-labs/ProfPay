package com.profpay.feature.auth.presentation.model

import com.profpay.core.security.biometric.BiometricLoginKey
import com.profpay.core.security.lock.AppLockManager
import com.profpay.domain.config.repository.BiometricSettings
import com.profpay.domain.config.repository.BiometricSettingsRepository
import com.profpay.domain.security.repository.PinManager
import com.profpay.domain.security.repository.PinMatch
import com.profpay.domain.security.repository.PinRetryAfter
import com.profpay.domain.security.repository.WalletPrivacy
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import java.io.IOException
import javax.crypto.Cipher
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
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
    private val settings = MutableStateFlow(BiometricSettings(enabled = true, hidden = false))
    private val biometrics = mockk<BiometricSettingsRepository>()
    private val biometricKey = mockk<BiometricLoginKey>()
    private val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    private var privateMode = false
    private val model = PinLockViewModel(pins, lock, dispatcher, biometrics, WalletPrivacy { privateMode }, biometricKey)

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        coEvery { pins.hasPin() } returns true
        every { biometrics.settings } returns settings
        every { biometricKey.prepare() } returns cipher
        every { biometricKey.authenticate(cipher) } returns true
        every { biometricKey.bindAfterPin() } returns true
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun firstPinUnlocksOnlyAfterSavingAndBindingBiometrics() = runTest {
        val pin = "1234"
        val saved = CompletableDeferred<Unit>()
        coEvery { pins.hasPin() } returns false
        coEvery { pins.savePin(pin) } coAnswers { saved.await() }

        model.onForeground(0L, deviceUnlocked = true)
        runCurrent()
        assertEquals(LockState.RequireCreation, model.lockState.value)

        repeat(2) { model.saveNewPin(pin) }
        runCurrent()

        assertEquals(PinUiState.Loading, model.uiState.value)
        assertTrue(lock.isLocked.value)
        coVerify(exactly = 1) { pins.savePin(pin) }
        verify(exactly = 0) { biometricKey.bindAfterPin() }

        saved.complete(Unit)
        runCurrent()

        assertFalse(lock.isLocked.value)
        assertEquals(LockState.None, model.lockState.value)
        assertEquals(PinUiState.Success, model.uiState.value)
        verify(exactly = 1) { biometricKey.bindAfterPin() }
    }

    @Test
    fun wrongPinKeepsSessionLockedAndCooldownBlocksAnotherAttempt() = runTest {
        val wrongPin = "incorrect"
        val currentPin = "current"
        coEvery { pins.login(wrongPin) } returns PinMatch.Denied andThenThrows PinRetryAfter(2)
        coEvery { pins.login(currentPin) } returns PinMatch.Current

        model.onForeground(0L, deviceUnlocked = true)
        runCurrent()
        model.validatePin(wrongPin)
        runCurrent()

        assertTrue(lock.isLocked.value)
        assertEquals(PinUiState.ValidationFailed, model.uiState.value)

        model.resetState()
        model.validatePin(wrongPin)
        runCurrent()

        assertEquals(PinUiState.Cooldown(2), model.uiState.value)

        model.validatePin(currentPin)
        advanceTimeBy(1_000)
        runCurrent()

        assertTrue(lock.isLocked.value)
        assertEquals(PinUiState.Cooldown(1), model.uiState.value)
        coVerify(exactly = 0) { pins.login(currentPin) }
        verify(exactly = 0) { biometricKey.bindAfterPin() }

        advanceTimeBy(1_000)
        runCurrent()
        assertEquals(PinUiState.Idle, model.uiState.value)

        model.validatePin(currentPin)
        runCurrent()

        assertFalse(lock.isLocked.value)
        assertEquals(PinUiState.Success, model.uiState.value)
        coVerify(exactly = 2) { pins.login(wrongPin) }
        coVerify(exactly = 1) { pins.login(currentPin) }
    }

    @Test
    fun checkingCurrentPinForSettingsKeepsTheUnlockedSession() = runTest {
        val pin = "current"
        coEvery { pins.validatePin(pin) } returns true
        lock.unlock()
        val session = lock.unlockedSession.value
        model.onForeground(0L, deviceUnlocked = true)

        model.validatePin(pin)
        runCurrent()

        assertTrue(lock.unlockedSession.value === session)
        assertEquals(LockState.None, model.lockState.value)
        assertEquals(PinUiState.Success, model.uiState.value)
        coVerify(exactly = 1) { pins.validatePin(pin) }
        coVerify(exactly = 0) { pins.login(any()) }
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
        verify(exactly = 0) { biometricKey.bindAfterPin() }
    }

    @Test
    fun delayedKeypadAndBiometricResultsCannotUnlockAfterStop() = runTest {
        model.onForeground(0, deviceUnlocked = true)
        runCurrent()
        assertTrue(model.prepareBiometric(forPinChange = false) === cipher)
        model.onBackground()

        model.completeBiometric(cipher)
        model.validatePin("test")
        runCurrent()

        assertTrue(lock.isLocked.value)
        assertEquals(PinUiState.Idle, model.uiState.value)
        coVerify(exactly = 0) { pins.login(any()) }

        model.onForeground(1_000L, deviceUnlocked = true)
        runCurrent()
        model.completeBiometric(cipher)
        runCurrent()
        assertEquals(LockState.RequireUnlock, model.lockState.value)
        verify(exactly = 0) { biometricKey.authenticate(any()) }
    }

    @Test
    fun verifiedBiometricOpensTheSessionWithoutSubmittingAPin() = runTest {
        model.onForeground(0L, deviceUnlocked = true)
        runCurrent()
        assertTrue(lock.isLocked.value)
        assertEquals(LockState.RequireUnlock, model.lockState.value)

        assertTrue(model.prepareBiometric(forPinChange = false) === cipher)
        model.completeBiometric(cipher)
        runCurrent()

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
        val session = lock.unlockedSession.value
        assertTrue(model.prepareBiometric(forPinChange = true) === cipher)
        model.completeBiometric(cipher)
        runCurrent()
        assertEquals(PinUiState.Success, model.uiState.value)
        assertTrue(lock.unlockedSession.value === session)

        model.resetState()
        assertTrue(model.prepareBiometric(forPinChange = true) === cipher)
        lock.lock()
        model.completeBiometric(cipher)
        runCurrent()

        assertTrue(lock.isLocked.value)
        assertEquals(PinUiState.Idle, model.uiState.value)
    }

    @Test
    fun privateTapRequiresCurrentPinEvenAfterPickerOrBiometricCallback() = runTest {
        model.onForeground(0L, deviceUnlocked = true)
        runCurrent()
        assertTrue(model.prepareBiometric(forPinChange = false) === cipher)

        model.requireNotificationPin()
        model.completeBiometric(cipher)
        runCurrent()
        assertEquals(null, model.prepareBiometric(forPinChange = false))
        verify(exactly = 0) { biometricKey.authenticate(any()) }

        // Результат проводника также не может снять обязательный ввод PIN.
        lock.unlock()
        val document = checkNotNull(lock.beginDocumentReturn(1L) { true })

        model.requireNotificationPin()
        lock.documentReturned(document)
        model.onForeground(2L, deviceUnlocked = true)
        runCurrent()
        model.completeBiometric(cipher)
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
    fun missingOrInvalidatedKeyCanOnlyBeBoundAfterTheCorrectPin() = runTest {
        every { biometricKey.prepare() } returns null
        coEvery { pins.login("wrong") } returns PinMatch.Denied
        coEvery { pins.login("current") } returns PinMatch.Current
        model.onForeground(0L, deviceUnlocked = true)
        runCurrent()

        assertEquals(null, model.prepareBiometric(forPinChange = false))
        model.validatePin("wrong")
        runCurrent()
        assertTrue(lock.isLocked.value)
        verify(exactly = 0) { biometricKey.bindAfterPin() }

        model.resetState()
        model.validatePin("current")
        runCurrent()

        assertFalse(lock.isLocked.value)
        verify(exactly = 1) { biometricKey.bindAfterPin() }
    }

    @Test
    fun missingOrUnusableCryptoResultLeavesTheSessionLocked() = runTest {
        every { biometricKey.authenticate(cipher) } returns false
        model.onForeground(0L, deviceUnlocked = true)
        runCurrent()
        assertTrue(model.prepareBiometric(forPinChange = false) === cipher)

        model.completeBiometric(null)
        assertTrue(model.prepareBiometric(forPinChange = false) === cipher)
        model.completeBiometric(Cipher.getInstance("AES/GCM/NoPadding"))
        runCurrent()
        verify(exactly = 0) { biometricKey.authenticate(any()) }

        assertTrue(model.prepareBiometric(forPinChange = false) === cipher)
        model.completeBiometric(cipher)
        runCurrent()
        assertTrue(lock.isLocked.value)
        assertTrue(model.prepareBiometric(forPinChange = false) === cipher)
    }

    @Test
    fun secondarySpaceAndDisabledSettingsDoNotUseTheBiometricKey() = runTest {
        privateMode = true
        coEvery { pins.login("current") } returns PinMatch.Current
        model.onForeground(0L, deviceUnlocked = true)
        runCurrent()
        assertEquals(null, model.prepareBiometric(forPinChange = false))
        model.validatePin("current")
        runCurrent()

        privateMode = false
        settings.value = BiometricSettings(enabled = false, hidden = false)
        model.onBackground()
        model.onForeground(1L, deviceUnlocked = true)
        runCurrent()
        assertEquals(null, model.prepareBiometric(forPinChange = false))

        verify(exactly = 0) { biometricKey.prepare() }
        verify(exactly = 0) { biometricKey.bindAfterPin() }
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
