package com.profpay.wallet.presentation.viewmodel.createorrecovery

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.profpay.domain.wallet.model.GeneratedWalletData
import com.profpay.domain.wallet.repository.WalletGenerationRepository
import com.profpay.feature.onboarding.presentation.seed.CreateNewWalletState
import com.profpay.feature.onboarding.presentation.seed.CreateNewWalletViewModel
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CreateNewWalletViewModelTest {
    private val repository = mockk<WalletGenerationRepository>()
    private lateinit var model: CreateNewWalletViewModel

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(StandardTestDispatcher())
    }

    @AfterEach
    fun tearDown() {
        if (::model.isInitialized) model.viewModelScope.cancel()
        Dispatchers.resetMain()
    }

    @Test
    fun openingConfirmationWithoutAnActiveSessionDoesNotGenerateAnotherWallet() = runTest {
        model = CreateNewWalletViewModel(repository, SavedStateHandle())
        runCurrent()

        assertSame(CreateNewWalletState.Loading, model.state.value)
        coVerify(exactly = 0) { repository.generateNewWallet() }
    }

    @Test
    fun previousWalletIsNeverShownWhileNewWalletIsBeingGenerated() = runTest {
        val finish = CompletableDeferred<Unit>()
        val fresh = mockk<GeneratedWalletData>()
        coEvery { repository.generateNewWallet() } coAnswers {
            finish.await()
            fresh
        }

        model = CreateNewWalletViewModel(repository, SavedStateHandle())
        model.start()
        model.start()
        runCurrent()
        assertSame(CreateNewWalletState.Loading, model.state.value)

        finish.complete(Unit)
        runCurrent()
        assertSame(fresh, (model.state.value as CreateNewWalletState.Success).walletData)
        coVerify(exactly = 1) { repository.generateNewWallet() }
    }

    @Test
    fun resumingKeepsTheOriginalAndRecreatingTheProcessNeverReplacesIt() = runTest {
        val saved = SavedStateHandle()
        val wallet = mockk<GeneratedWalletData>()
        coEvery { repository.generateNewWallet() } returns wallet

        model = CreateNewWalletViewModel(repository, saved)
        model.start()
        runCurrent()
        model.start()

        assertSame(wallet, (model.state.value as CreateNewWalletState.Success).walletData)
        assertSame(true, saved.get<Boolean>(saved.keys().single()))
        model.viewModelScope.cancel()

        model = CreateNewWalletViewModel(repository, saved)
        model.start()
        runCurrent()

        assertSame(CreateNewWalletState.Expired, model.state.value)
        coVerify(exactly = 1) { repository.generateNewWallet() }
    }

    @Test
    fun generationFailureDoesNotFallBackToReplayedWallet() = runTest {
        coEvery { repository.generateNewWallet() } throws IllegalStateException()

        model = CreateNewWalletViewModel(repository, SavedStateHandle())
        model.start()
        model.start()
        runCurrent()

        assertSame(CreateNewWalletState.Failed, model.state.value)
    }
}
