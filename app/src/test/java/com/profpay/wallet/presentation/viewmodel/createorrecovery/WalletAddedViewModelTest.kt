package com.profpay.wallet.presentation.viewmodel.createorrecovery

import androidx.lifecycle.viewModelScope
import com.profpay.core.network.exception.NetworkError
import com.profpay.domain.user.exception.UserError
import com.profpay.domain.user.model.local.UserProfile
import com.profpay.domain.wallet.ActiveWalletManager
import com.profpay.domain.wallet.model.GeneratedWalletData
import com.profpay.domain.wallet.model.RecoveredAddressData
import com.profpay.domain.wallet.model.RecoveryResult
import com.profpay.domain.wallet.repository.WalletCreationRepository
import com.profpay.domain.wallet.repository.WalletEnrollment
import com.profpay.wallet.initializer.DeviceUnavailable
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import java.io.IOException
import java.net.UnknownHostException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class WalletAddedViewModelTest {
    private val registration = mockk<WalletEnrollment>()
    private val profile = mockk<UserProfile>()
    private val storage = mockk<WalletCreationRepository>()
    private val active = mockk<ActiveWalletManager>()
    private val wallet = mockk<GeneratedWalletData>()
    private lateinit var model: WalletAddedViewModel

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(StandardTestDispatcher())
        model = WalletAddedViewModel(registration, storage, active)

        every { wallet.entropy } returns byteArrayOf()
        every { wallet.addresses } returns listOf(GeneratedWalletData.GeneratedAddress("address", "public", 0, 0))

        coEvery { registration.enroll(any(), false, null) } returns profile
        coEvery { storage.insertNewCryptoAddresses(any(), profile) } returns 42L

        every { active.hasActiveWallet() } returns false
        every { active.activeWalletIdFlow } returns MutableStateFlow(42L)
        coEvery { active.setActiveWallet(42L) } returns Unit
    }

    @AfterEach
    fun tearDown() {
        model.viewModelScope.cancel()
        Dispatchers.resetMain()
    }

    @Test
    fun firstWalletWaitsForRegistrationAndIgnoresRepeatedConfirmations() = runTest {
        val response = CompletableDeferred<UserProfile>()
        coEvery { registration.enroll(any(), false, null) } coAnswers { response.await() }

        repeat(2) { model.onWalletCreatedClicked(wallet) }
        runCurrent()

        assertEquals(WalletCreationState.Saving, model.creation.value)
        coVerify(exactly = 0) { storage.insertNewCryptoAddresses(any(), any()) }

        response.complete(profile)
        runCurrent()

        model.onWalletCreatedClicked(wallet).join()

        assertEquals(WalletCreationState.Saved(needsSelection = false), model.creation.value)
        coVerify(exactly = 1) {
            registration.enroll(any(), false, null)
            storage.insertNewCryptoAddresses(any(), any())
            active.setActiveWallet(42L)
        }
    }

    @Test
    fun localRetryDoesNotRegisterAdditionalWalletTwiceOrChangeSelection() = runTest {
        every { active.hasActiveWallet() } returns true
        coEvery { storage.insertNewCryptoAddresses(any(), any()) } throws IOException() andThen 42L

        model.onWalletCreatedClicked(wallet).join()
        assertInstanceOf(WalletCreationState.Failed::class.java, model.creation.value)

        model.onWalletCreatedClicked(wallet).join()

        assertEquals(WalletCreationState.Saved(needsSelection = false), model.creation.value)
        coVerify(exactly = 1) { registration.enroll(any(), false, null) }
        coVerify(exactly = 2) { storage.insertNewCryptoAddresses(any(), any()) }
        coVerify(exactly = 0) {
            active.setActiveWallet(any())
        }
    }

    @Test
    fun offlineErrorCanBeRetriedAndSelectionFailureDoesNotRepeatTheInsert() = runTest {
        val offline = UserError.OnboardingFailed(NetworkError.ConnectionError(UnknownHostException()))
        coEvery { registration.enroll(any(), false, null) } throws offline andThen profile
        coEvery { active.setActiveWallet(42L) } throws IOException()

        model.onWalletCreatedClicked(wallet).join()

        val failure = assertInstanceOf(WalletCreationState.Failed::class.java, model.creation.value)
        assertEquals("Нет связи", failure.title)
        coVerify(exactly = 1) { registration.enroll(any(), false, null) }

        repeat(2) { model.onWalletCreatedClicked(wallet).join() }

        assertEquals(WalletCreationState.Saved(needsSelection = true), model.creation.value)
        coVerify(exactly = 2) { registration.enroll(any(), false, null) }
        coVerify(exactly = 1) { storage.insertNewCryptoAddresses(any(), any()) }
    }

    @Test
    fun missingPushTokenAllowsRetryWithoutRepeatingTheImport() = runTest {
        val root = RecoveredAddressData.AddressInfo("root", "public", 0, 0)
        val data = RecoveredAddressData(byteArrayOf(), listOf(root))
        val recovery = RecoveryResult.Success.Import(data, 1L)
        coEvery { registration.enroll(any(), true, 1L) } throws DeviceUnavailable() andThen profile

        model.onWalletRecoveryClicked(recovery).join()

        val failure = assertInstanceOf(WalletCreationState.Failed::class.java, model.creation.value)
        assertEquals(true, failure.retryable)
        coVerify(exactly = 0) { storage.insertNewCryptoAddresses(any(), any()) }

        model.onWalletRecoveryClicked(recovery).join()

        assertEquals(WalletCreationState.Saved(needsSelection = false), model.creation.value)
        coVerify(exactly = 1) { storage.insertNewCryptoAddresses(any(), profile) }
    }

    @Test
    fun restoringDeletedWalletStillOpensTheOriginalProfile() = runTest {
        val recovery = mockk<RecoveryResult.Success.Local>()
        every { recovery.walletId } returns 42L
        coEvery { storage.restoreDeletedWallet(recovery) } returns Unit

        model.onWalletRecoveryClicked(recovery).join()

        assertEquals(WalletCreationState.Saved(needsSelection = false), model.creation.value)
        coVerify(exactly = 1) {
            storage.restoreDeletedWallet(recovery)
            active.setActiveWallet(42L)
        }
        coVerify(exactly = 0) { storage.insertNewCryptoAddresses(any(), any()) }
    }

    @Test
    fun failedRecoveryRequiresReturningToThePhraseBeforeAnotherAttempt() = runTest {
        val recovery = mockk<RecoveryResult.Success.Local>()
        coEvery { storage.restoreDeletedWallet(recovery) } throws IllegalStateException()

        repeat(2) { model.onWalletRecoveryClicked(recovery).join() }

        assertInstanceOf(WalletCreationState.Failed::class.java, model.creation.value)
        coVerify(exactly = 1) { storage.restoreDeletedWallet(recovery) }
        coVerify(exactly = 0) { active.setActiveWallet(any()) }
    }

    @Test
    fun failedActivationDoesNotRequestAnotherRecovery() = runTest {
        val recovery = mockk<RecoveryResult.Success.Local>()
        every { recovery.walletId } returns 42L
        coEvery { storage.restoreDeletedWallet(recovery) } returns Unit
        coEvery { active.setActiveWallet(42L) } throws IOException()

        repeat(2) { model.onWalletRecoveryClicked(recovery).join() }

        assertEquals(WalletCreationState.Saved(needsSelection = true), model.creation.value)
        coVerify(exactly = 1) { storage.restoreDeletedWallet(recovery) }
    }
}
