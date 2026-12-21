package com.profpay.wallet.presentation.viewmodel.createorrecovery

import androidx.lifecycle.viewModelScope
import com.profpay.core.network.exception.NetworkError
import com.profpay.core.security.lock.AppLockManager
import com.profpay.wallet.security.WalletDocumentAccess
import com.profpay.domain.user.exception.UserError
import com.profpay.domain.user.model.local.UserProfile
import com.profpay.domain.user.repository.ProfileAccessRequired
import com.profpay.domain.user.repository.ProfileMergeOffer
import com.profpay.domain.user.repository.ProfileMergeRequired
import com.profpay.domain.user.repository.RestoreAdmission
import com.profpay.domain.wallet.ActiveWalletManager
import com.profpay.domain.wallet.model.GeneratedWalletData
import com.profpay.domain.wallet.model.RecoveredAddressData
import com.profpay.domain.wallet.model.RecoveryResult
import com.profpay.domain.wallet.repository.WalletCreationRepository
import com.profpay.domain.wallet.repository.WalletEnrollment
import com.profpay.wallet.initializer.DeviceUnavailable
import com.profpay.wallet.security.ProfileRecoveryFile
import com.profpay.wallet.wallet.WalletOnboarding
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifyOrder
import io.mockk.every
import io.mockk.mockk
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
import java.io.IOException
import java.net.UnknownHostException
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
class WalletAddedViewModelTest {
    private val registration = mockk<WalletEnrollment>()
    private val profile = mockk<UserProfile>()
    private val storage = mockk<WalletCreationRepository>()
    private val active = mockk<ActiveWalletManager>()
    private val wallet = mockk<GeneratedWalletData>()
    private val file = mockk<ProfileRecoveryFile>()
    private val lock = AppLockManager(mockk())
    private val documentAccess = WalletDocumentAccess(active, lock)
    private lateinit var model: WalletAddedViewModel

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(StandardTestDispatcher())
        every { active.activeWalletSelection } returns MutableStateFlow(ActiveWalletManager.Selection(7L))
        lock.unlock()
        val onboarding = WalletOnboarding(registration, storage, active, file, documentAccess)
        model = WalletAddedViewModel(onboarding, documentAccess)

        every { wallet.entropy } returns byteArrayOf()
        every { profile.mergeAttemptId } returns null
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

    private fun pendingImport(address: String = "root"): RecoveryResult.Success.Import {
        val root = RecoveredAddressData.AddressInfo(address, "public", 0, 0)
        val data = RecoveredAddressData(byteArrayOf(), listOf(root))

        return RecoveryResult.Success.Import(data, 7L)
    }

    private suspend fun requestMerge(
        recovery: RecoveryResult.Success.Import,
        keepsRecoveryFile: Boolean = false,
    ): WalletCreationState.MergeRequired {
        val offer = ProfileMergeOffer(
            UUID.randomUUID().toString(), 1, true, true,
            protectedAfterMerge = true,
            keepsRecoveryFile = keepsRecoveryFile,
        )
        coEvery { registration.enroll(any(), true, 7L) } throws ProfileMergeRequired(offer)

        model.onWalletRecoveryClicked(recovery).join()

        return assertInstanceOf(WalletCreationState.MergeRequired::class.java, model.creation.value)
    }

    @Test
    fun refusalAlsoStopsLateConfirmationAndOrdinaryImport() = runTest {
        val recovery = pendingImport()
        val offer = requestMerge(recovery)

        model.onWalletRecoveryClicked(recovery).join()
        model.cancelRecovery()
        model.confirmMerge(recovery, offer).join()
        model.onWalletRecoveryClicked(recovery).join()

        assertEquals(WalletCreationState.Cancelled, model.creation.value)
        coVerify(exactly = 1) { registration.enroll(any(), true, 7L) }
        coVerify(exactly = 0) {
            registration.merge(any(), any(), any())
            storage.insertNewCryptoAddresses(any(), any())
            active.setActiveWallet(any())
        }
    }

    @Test
    fun consentAppliesOnlyToDisplayedWalletAndDuplicateTapsSaveOnce() = runTest {
        val recovery = pendingImport()
        val offer = requestMerge(recovery)
        every { active.hasActiveWallet() } returns true
        coEvery { registration.merge(any(), offer.offer.token, null) } returns profile

        model.confirmMerge(pendingImport("another"), offer).join()
        assertEquals(offer, model.creation.value)
        coVerify(exactly = 0) { storage.insertNewCryptoAddresses(any(), any()) }

        repeat(2) { model.confirmMerge(recovery, offer) }
        runCurrent()

        assertEquals(WalletCreationState.Saved(needsSelection = false, offerRecoveryFile = true), model.creation.value)
        coVerify(exactly = 1) {
            registration.merge(any(), offer.offer.token, null)
            storage.insertNewCryptoAddresses(any(), profile)
        }
        coVerify(exactly = 0) { active.setActiveWallet(any()) }
    }

    @Test
    fun mergeDoesNotSuggestReplacingAnActiveRecoveryFile() = runTest {
        val recovery = pendingImport()
        val offer = requestMerge(recovery, keepsRecoveryFile = true)
        every { active.hasActiveWallet() } returns true
        coEvery { registration.merge(any(), offer.offer.token, null) } returns profile

        model.confirmMerge(recovery, offer).join()

        assertEquals(WalletCreationState.Saved(needsSelection = false, offerRecoveryFile = false), model.creation.value)
    }

    @Test
    fun seedImportKeepsTheMergeAttemptUntilRoomCommits() = runTest {
        val recovery = pendingImport()
        val offer = requestMerge(recovery)
        val attempt = UUID.randomUUID().toString()
        every { active.hasActiveWallet() } returns true
        every { profile.mergeAttemptId } returns attempt
        every { registration.completeMerge(attempt) } returns Unit
        coEvery { registration.merge(any(), offer.offer.token, null) } returns profile
        coEvery { storage.insertNewCryptoAddresses(any(), profile) } throws IOException() andThen 42L

        model.confirmMerge(recovery, offer).join()
        assertInstanceOf(WalletCreationState.Failed::class.java, model.creation.value)
        coVerify(exactly = 0) { registration.completeMerge(attempt) }

        model.onWalletRecoveryClicked(recovery).join()

        assertInstanceOf(WalletCreationState.Saved::class.java, model.creation.value)
        coVerify(exactly = 1) { registration.merge(any(), offer.offer.token, null) }
        coVerifyOrder {
            storage.insertNewCryptoAddresses(any(), profile)
            registration.completeMerge(attempt)
        }
    }

    @Test
    fun localSaveCanBeRetriedWithoutOpeningTheRecoveryFileAgain() = runTest {
        val recovery = pendingImport()
        val password = UUID.randomUUID().toString().toCharArray()
        coEvery { registration.enroll(any(), true, 7L) } throws ProfileAccessRequired(RestoreAdmission.Waiting)
        coEvery { file.open(any(), any(), any()) } returns "test-file-code"
        coEvery { registration.recover(any(), 7L, "test-file-code") } returns profile
        coEvery { storage.insertNewCryptoAddresses(any(), profile) } throws IOException() andThen 42L

        model.onWalletRecoveryClicked(recovery).join()
        model.restoreFromFile(recovery, checkNotNull(documentAccess.current()), mockk(), mockk(), password).join()

        val failure = assertInstanceOf(WalletCreationState.Failed::class.java, model.creation.value)
        assertEquals(true, failure.retryable)
        assertEquals(false, failure.canOpenRecoveryFile)
        assertEquals(true, password.all { it == '\u0000' })

        model.onWalletRecoveryClicked(recovery).join()

        assertEquals(WalletCreationState.Saved(needsSelection = false), model.creation.value)
        coVerify(exactly = 1) { file.open(any(), any(), any()) }
        coVerify(exactly = 1) { registration.recover(any(), 7L, "test-file-code") }
        coVerify(exactly = 2) { storage.insertNewCryptoAddresses(any(), profile) }
    }

    @Test
    fun repeatedLoginChecksDoNotSaveUntilTheTrustedPhoneApproves() = runTest {
        val recovery = pendingImport()
        val response = CompletableDeferred<UserProfile>()
        coEvery { registration.enroll(any(), true, 7L) } throws
            ProfileAccessRequired(RestoreAdmission.Waiting) andThenThrows
            ProfileAccessRequired(RestoreAdmission.Waiting)

        model.onWalletRecoveryClicked(recovery).join()
        val waiting = assertInstanceOf(WalletCreationState.Failed::class.java, model.creation.value)
        assertEquals(true, waiting.canOpenRecoveryFile)
        assertEquals(false, waiting.mergeApproval)

        model.onWalletRecoveryClicked(recovery).join()
        val pending = assertInstanceOf(WalletCreationState.Failed::class.java, model.creation.value)
        assertEquals(RestoreAdmission.Waiting, pending.profileAdmission)
        assertEquals(true, pending.message.contains("ещё не подтверждён"))

        coEvery { registration.enroll(any(), true, 7L) } coAnswers { response.await() }
        repeat(2) { model.onWalletRecoveryClicked(recovery) }
        runCurrent()
        assertEquals(WalletCreationState.Saving, model.creation.value)
        coVerify(exactly = 0) { storage.insertNewCryptoAddresses(any(), any()) }

        response.complete(profile)
        runCurrent()
        assertEquals(WalletCreationState.Saved(needsSelection = false), model.creation.value)
        coVerify(exactly = 3) { registration.enroll(any(), true, 7L) }
        coVerify(exactly = 1) { storage.insertNewCryptoAddresses(any(), profile) }
    }

    @Test
    fun rejectedLoginIgnoresLateFileAndDoesNotSaveWallet() = runTest {
        val recovery = pendingImport()
        coEvery { registration.enroll(any(), true, 7L) } throws
            ProfileAccessRequired(RestoreAdmission.Waiting) andThenThrows ProfileAccessRequired(RestoreAdmission.Denied)

        model.onWalletRecoveryClicked(recovery).join()
        model.documentUnavailable()
        val picker = assertInstanceOf(WalletCreationState.Failed::class.java, model.creation.value)
        assertEquals(true, picker.filePickerFailed)
        assertEquals(true, picker.canOpenRecoveryFile)

        model.onWalletRecoveryClicked(recovery).join()
        val denied = assertInstanceOf(WalletCreationState.Failed::class.java, model.creation.value)
        assertEquals(RestoreAdmission.Denied, denied.profileAdmission)
        assertEquals(false, denied.canOpenRecoveryFile)

        val input = UUID.randomUUID().toString().toCharArray()
        model.restoreFromFile(recovery, checkNotNull(documentAccess.current()), mockk(), mockk(), input).join()
        model.onWalletRecoveryClicked(recovery).join()

        assertEquals(true, input.all { it == '\u0000' })
        assertEquals(denied, model.creation.value)
        coVerify(exactly = 2) { registration.enroll(any(), true, 7L) }
        coVerify(exactly = 0) {
            file.open(any(), any(), any())
            registration.recover(any(), any(), any())
            storage.insertNewCryptoAddresses(any(), any())
        }
    }

    @Test
    fun invalidFileCanBeReplacedWithoutResubmittingTheLoginRequest() = runTest {
        val recovery = pendingImport()
        val used = UUID.randomUUID().toString()
        val fresh = UUID.randomUUID().toString()

        coEvery { registration.enroll(any(), true, 7L) } throws ProfileAccessRequired(RestoreAdmission.Waiting)
        coEvery { file.open(any(), any(), any()) } returns used andThen fresh
        coEvery { registration.recover(any(), 7L, used) } throws ProfileAccessRequired(RestoreAdmission.InvalidRecoveryFile)
        coEvery { registration.recover(any(), 7L, fresh) } returns profile

        model.onWalletRecoveryClicked(recovery).join()
        val first = UUID.randomUUID().toString().toCharArray()
        model.restoreFromFile(recovery, checkNotNull(documentAccess.current()), mockk(), mockk(), first).join()

        val invalid = assertInstanceOf(WalletCreationState.Failed::class.java, model.creation.value)
        assertEquals(RestoreAdmission.InvalidRecoveryFile, invalid.profileAdmission)
        assertEquals(true, invalid.canOpenRecoveryFile)
        assertEquals(true, first.all { it == '\u0000' })
        coVerify(exactly = 0) { storage.insertNewCryptoAddresses(any(), any()) }

        val second = UUID.randomUUID().toString().toCharArray()
        model.restoreFromFile(recovery, checkNotNull(documentAccess.current()), mockk(), mockk(), second).join()

        assertEquals(true, second.all { it == '\u0000' })
        assertEquals(WalletCreationState.Saved(needsSelection = false), model.creation.value)
        coVerify(exactly = 1) {
            registration.enroll(any(), true, 7L)
            storage.insertNewCryptoAddresses(any(), profile)
        }
    }

    @Test
    fun trustedDeviceRefusalCannotBeRetriedAsAnOrdinaryImport() = runTest {
        val recovery = pendingImport()
        val offer = requestMerge(recovery)
        coEvery { registration.merge(any(), offer.offer.token, null) } throws
            ProfileAccessRequired(RestoreAdmission.Waiting) andThenThrows ProfileAccessRequired(RestoreAdmission.Denied)

        model.confirmMerge(recovery, offer).join()
        val waiting = assertInstanceOf(WalletCreationState.Failed::class.java, model.creation.value)
        assertEquals(RestoreAdmission.Waiting, waiting.profileAdmission)
        assertEquals(true, waiting.mergeApproval)
        assertEquals(true, waiting.allowRecoveryFile)

        model.documentUnavailable()
        val pickerError = assertInstanceOf(WalletCreationState.Failed::class.java, model.creation.value)
        assertEquals(true, pickerError.mergeApproval)
        assertEquals(true, pickerError.allowRecoveryFile)

        model.onWalletRecoveryClicked(recovery).join()

        val denied = assertInstanceOf(WalletCreationState.Failed::class.java, model.creation.value)
        assertEquals(RestoreAdmission.Denied, denied.profileAdmission)
        assertEquals(true, denied.mergeApproval)
        assertEquals(false, denied.retryable)

        model.documentUnavailable()
        model.onWalletRecoveryClicked(recovery).join()
        assertEquals(denied, model.creation.value)
        coVerify(exactly = 2) { registration.merge(any(), offer.offer.token, null) }
        coVerify(exactly = 1) { registration.enroll(any(), true, 7L) }
        coVerify(exactly = 0) { storage.insertNewCryptoAddresses(any(), any()) }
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
