package com.profpay.wallet.presentation.viewmodel.wallet

import androidx.lifecycle.viewModelScope
import com.profpay.core.security.lock.AppLockManager
import com.profpay.core.security.lock.WalletDocumentAccess
import com.profpay.domain.wallet.ActiveWalletManager
import com.profpay.domain.wallet.model.RecoveryResult
import com.profpay.domain.wallet.model.local.WalletCipherData
import com.profpay.domain.wallet.model.local.WalletProfileSummary
import com.profpay.domain.wallet.repository.WalletCreationRepository
import com.profpay.domain.wallet.repository.WalletEnrollment
import com.profpay.domain.wallet.repository.local.WalletProfileLocalRepository
import com.profpay.domain.wallet.usecase.SaveOnboardingWallet
import com.profpay.feature.onboarding.operation.WalletOnboarding
import com.profpay.feature.onboarding.presentation.model.WalletAddedViewModel
import com.profpay.feature.onboarding.presentation.model.WalletCreationState
import com.profpay.feature.wallet.presentation.management.WalletSystemViewModel
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
        coEvery { manager.deleteWallet(any()) } returns Unit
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
    fun selectingWalletDelegatesToSelectionManager() = runTest(dispatcher) {
        model.selectWallet(2)

        coVerify(exactly = 1) { manager.setActiveWallet(2) }
        assertEquals(2L, model.currentWalletId.value)
    }

    @Test
    fun deletingWalletUsesOneSelectionOperation() = runTest(dispatcher) {
        model.deleteWallet(1)

        coVerify(exactly = 1) { manager.deleteWallet(1) }
        coVerify(exactly = 0) { manager.setActiveWallet(any()) }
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
        val onboarding = WalletOnboarding(SaveOnboardingWallet(registration, storage), manager, mockk(), documentAccess)

        return WalletAddedViewModel(onboarding, documentAccess)
    }
}
