package com.profpay.wallet.presentation.viewmodel.wallet

import androidx.lifecycle.viewModelScope
import com.profpay.core.security.lock.AppLockManager
import com.profpay.wallet.security.WalletDocumentAccess
import com.profpay.domain.user.model.local.UserProfile
import com.profpay.domain.wallet.ActiveWalletManager
import com.profpay.domain.wallet.model.RecoveredAddressData
import com.profpay.domain.wallet.model.RecoveryResult
import com.profpay.domain.wallet.model.local.WalletCipherData
import com.profpay.domain.wallet.model.local.WalletProfileSummary
import com.profpay.domain.wallet.repository.WalletCreationRepository
import com.profpay.domain.wallet.repository.WalletEnrollment
import com.profpay.domain.wallet.repository.local.WalletProfileLocalRepository
import com.profpay.wallet.initializer.RestoreLocalProfile
import com.profpay.wallet.presentation.viewmodel.createorrecovery.WalletAddedViewModel
import com.profpay.wallet.presentation.viewmodel.createorrecovery.WalletCreationState
import com.profpay.wallet.wallet.WalletOnboarding
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class WalletSystemViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val wallets = mockk<WalletProfileLocalRepository>()
    private val manager = mockk<ActiveWalletManager>()
    private val active = MutableStateFlow(1L)
    private lateinit var model: WalletSystemViewModel

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(dispatcher)

        every { wallets.observeAll() } returns flowOf(listOf(WalletProfileSummary(2, "Other")))
        coEvery { wallets.delete(any()) } returns Unit
        every { manager.activeWalletIdFlow } returns active
        coEvery { manager.setActiveWallet(any()) } answers { active.value = firstArg() }

        model = WalletSystemViewModel(wallets, manager, mockk())
    }

    @AfterEach
    fun tearDown() {
        model.viewModelScope.cancel()
        Dispatchers.resetMain()
    }

    @Test
    fun selectionWaitsForTheIdUsedByTheHomeScreen() = runTest(dispatcher) {
        coEvery { manager.setActiveWallet(2L) } returns Unit
        val selection = async { model.selectWallet(2) }

        runCurrent()
        assertFalse(selection.isCompleted)

        active.value = 2L
        selection.await()
        coVerify(exactly = 0) { wallets.getCipherData(any()) }
    }

    @Test
    fun deletingTheActiveWalletSelectsTheFirstRemainingProfile() = runTest(dispatcher) {
        model.deleteWallet(1)

        coVerify(exactly = 1) { wallets.delete(1) }
        assertEquals(2L, active.value)
    }

    @Test
    fun deletingAnInactiveWalletLeavesTheSelectionAlone() = runTest(dispatcher) {
        model.deleteWallet(2)

        coVerify(exactly = 0) { manager.setActiveWallet(any()) }
        assertEquals(1L, active.value)
    }

    @Test
    fun deletingTheLastWalletClearsTheSelectionAndRecoveryRestoresIt() = runTest(dispatcher) {
        every { wallets.observeAll() } returns flowOf(emptyList())
        model.deleteWallet(1)
        assertEquals(ActiveWalletManager.NO_WALLET_ID, active.value)

        every { manager.hasActiveWallet() } returns false
        val creation = mockk<WalletCreationRepository>()
        val registration = mockk<RestoreLocalProfile>()
        val profile = mockk<UserProfile> { every { mergeAttemptId } returns null }
        coEvery { registration.enroll(any(), true, 1L) } returns profile
        coEvery { creation.insertNewCryptoAddresses(any(), profile) } returns 7L

        val recovery = walletAddition(registration, creation)
        val root = RecoveredAddressData.AddressInfo("root", "public", 0, 0)
        val imported = RecoveryResult.Success.Import(RecoveredAddressData(byteArrayOf(), listOf(root)), 1L)
        recovery.onWalletRecoveryClicked(imported).join()

        assertEquals(WalletCreationState.Saved(needsSelection = false), recovery.creation.value)
        assertEquals(7L, active.value)
        recovery.viewModelScope.cancel()
    }

    @Test
    fun localRecoveryRestoresOnceAndPreservesTheCurrentWalletAndDevice() = runTest(dispatcher) {
        val creation = mockk<WalletCreationRepository>()
        val confirmation = RecoveryResult.Success.Local(2, emptyList(), WalletCipherData(byteArrayOf(), byteArrayOf()))
        val commit = CompletableDeferred<Unit>()
        coEvery { creation.restoreDeletedWallet(confirmation) } coAnswers { commit.await() }
        every { manager.hasActiveWallet() } returns true

        val recovery = walletAddition(mockk(), creation)
        repeat(2) { recovery.onWalletRecoveryClicked(confirmation) }
        runCurrent()
        assertEquals(WalletCreationState.Saving, recovery.creation.value)

        commit.complete(Unit)
        runCurrent()
        assertEquals(WalletCreationState.Saved(needsSelection = false), recovery.creation.value)
        coVerify(exactly = 1) { creation.restoreDeletedWallet(confirmation) }
        coVerify(exactly = 0) { manager.setActiveWallet(any()) }
        coVerify(exactly = 0) { creation.insertNewCryptoAddresses(any(), any()) }
        recovery.viewModelScope.cancel()
    }

    @Test
    fun localRecoveryAfterLastDeletionSelectsTheOriginalId() = runTest(dispatcher) {
        val creation = mockk<WalletCreationRepository>()
        val confirmation = RecoveryResult.Success.Local(9, emptyList(), WalletCipherData(byteArrayOf(), byteArrayOf()))
        coEvery { creation.restoreDeletedWallet(confirmation) } returns Unit
        active.value = ActiveWalletManager.NO_WALLET_ID
        every { manager.hasActiveWallet() } returns false

        val recovery = walletAddition(mockk(), creation)
        recovery.onWalletRecoveryClicked(confirmation).join()

        assertEquals(WalletCreationState.Saved(needsSelection = false), recovery.creation.value)
        assertEquals(9L, active.value)
        recovery.viewModelScope.cancel()
    }

    private fun walletAddition(registration: WalletEnrollment, storage: WalletCreationRepository): WalletAddedViewModel {
        val lock = mockk<AppLockManager>()
        val documentAccess = WalletDocumentAccess(manager, lock)
        val onboarding = WalletOnboarding(registration, storage, manager, mockk(), documentAccess)

        return WalletAddedViewModel(onboarding, documentAccess)
    }
}
