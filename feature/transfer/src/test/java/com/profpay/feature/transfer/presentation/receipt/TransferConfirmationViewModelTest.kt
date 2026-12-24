package com.profpay.feature.transfer.presentation.receipt

import androidx.lifecycle.viewModelScope
import com.profpay.core.security.lock.AppLockManager
import com.profpay.domain.transfer.exception.TransferError.FeeConfigurationUnavailable
import com.profpay.domain.transfer.exception.TransferError.FeeConfigurationUnavailable.Reason
import com.profpay.domain.transfer.model.EstimateCommissionResult
import com.profpay.domain.transfer.model.TransferOutcome
import com.profpay.domain.transfer.model.TransferUiResult
import com.profpay.domain.transfer.usecase.MoveReceiptToMainAddress
import com.profpay.domain.transfer.usecase.WalletTransfers
import com.profpay.domain.wallet.ActiveWalletManager
import com.profpay.domain.wallet.model.local.AddressWithTokensLocal
import com.profpay.domain.wallet.model.local.TokenBalanceLocal
import com.profpay.domain.wallet.model.local.WalletAddressLocal
import com.profpay.domain.wallet.repository.local.AddressLocalRepository
import com.profpay.feature.transfer.authorization.TransferConfirmationAccess
import com.profpay.feature.transfer.presentation.model.TransferUiEvent
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import java.math.BigInteger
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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TransferConfirmationViewModelTest {
    private val sender = WalletAddressLocal(2, 1, "Tron", "sender", "public", false, 1, 1)
    private val amount = BigInteger.valueOf(1_000_000)
    private val fee = BigInteger.valueOf(2_000)
    private val quote = EstimateCommissionResult(fee.toString(), emptyList(), 1)
    private val token = TokenBalanceLocal(1, "USDT", amount, BigInteger.ZERO)
    private val wallet = AddressWithTokensLocal(sender, listOf(token))
    private val transfers = mockk<WalletTransfers>(relaxUnitFun = true)
    private val selection = MutableStateFlow(ActiveWalletManager.Selection(1))
    private val lock = AppLockManager(mockk()).apply { unlock() }
    private val wallets = mockk<ActiveWalletManager> {
        every { activeWalletSelection } returns selection
    }
    private val access = TransferConfirmationAccess(wallets, lock)

    @Test
    fun receiptConfirmationKeepsSendingUntilThePreviousOutcomeIsKnown() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val addresses = mockk<AddressLocalRepository> {
            coEvery { getGeneralAddressByWalletId(1) } returns "main"
        }
        Dispatchers.setMain(dispatcher)
        val viewModel = ReceiptTransferViewModel(MoveReceiptToMainAddress(addresses, transfers), access, dispatcher)
        val response = CompletableDeferred<TransferUiResult>()
        coEvery { transfers.estimateCommission(sender, "main", "USDT", amount) } returns quote
        coEvery { transfers.commissionPayer(sender, "USDT") } returns "reserve"
        coEvery {
            transfers.sendTransaction("sender", "main", amount, fee, token, quote, amount, 8, "reserve", any())
        } coAnswers { response.await() }

        try {
            assertEquals(CommissionUiState.Success(quote), viewModel.prepareTransaction(wallet, amount, "USDT", 8))
            val review = checkNotNull(viewModel.review.value)
            viewModel.onConfirmTransaction(review)
            runCurrent()

            viewModel.consumeTransferEvent()
            viewModel.onConfirmTransaction(review)
            runCurrent()

            assertEquals(TransferUiEvent.Loading, viewModel.uiEventTransfer.value)
            coVerify(exactly = 1) {
                transfers.sendTransaction(any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
            }

            response.complete(TransferUiResult.Previous("request", TransferOutcome.ONLY_COMMISSION))
            runCurrent()

            val event = viewModel.uiEventTransfer.value as TransferUiEvent.Pending
            assertEquals(TransferOutcome.ONLY_COMMISSION, event.outcome)
            assertEquals("request", event.acknowledgementId)
            coVerify(exactly = 0) { transfers.acknowledgeConfirmation(any()) }

            viewModel.consumeTransferEvent()
            runCurrent()
            coVerify(exactly = 1) { transfers.acknowledgeConfirmation("request") }
        } finally {
            viewModel.viewModelScope.cancel()
            Dispatchers.resetMain()
        }
    }

    @Test
    fun missingFeeConfigurationPreventsMovingAReceiptToTheMainAddress() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val addresses = mockk<AddressLocalRepository> {
            coEvery { getGeneralAddressByWalletId(1) } returns "main"
        }
        val viewModel = ReceiptTransferViewModel(MoveReceiptToMainAddress(addresses, transfers), access, dispatcher)
        coEvery { transfers.commissionPayer(sender, "USDT") } returns "reserve"
        coEvery { transfers.estimateCommission(sender, "main", "USDT", amount) } returns quote

        try {
            viewModel.prepareTransaction(wallet, amount, "USDT", 8)
            val oldReview = checkNotNull(viewModel.review.value)

            coEvery { transfers.estimateCommission(sender, "main", "USDT", amount) } throws
                FeeConfigurationUnavailable(Reason.MISSING)
            val result = viewModel.prepareTransaction(wallet, amount, "USDT", 8)
            viewModel.onConfirmTransaction(oldReview)
            runCurrent()

            assertEquals(CommissionUiState.Error("Комиссия пока не настроена. Попробуйте позже."), result)
            assertNull(viewModel.review.value)
            coVerify(exactly = 0) {
                transfers.sendTransaction(any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
            }
        } finally {
            viewModel.viewModelScope.cancel()
            Dispatchers.resetMain()
        }
    }

    @Test
    fun changingWalletAndReturningCannotReuseAReceiptReview() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val addresses = mockk<AddressLocalRepository> {
            coEvery { getGeneralAddressByWalletId(1) } returns "main"
        }
        val viewModel = ReceiptTransferViewModel(MoveReceiptToMainAddress(addresses, transfers), access, dispatcher)
        coEvery { transfers.estimateCommission(sender, "main", "USDT", amount) } returns quote
        coEvery { transfers.commissionPayer(sender, "USDT") } returns "reserve"

        try {
            viewModel.prepareTransaction(wallet, amount, "USDT", 8)
            val oldReview = checkNotNull(viewModel.review.value)

            selection.value = ActiveWalletManager.Selection(2)
            selection.value = ActiveWalletManager.Selection(1)
            viewModel.onConfirmTransaction(oldReview)
            runCurrent()

            assertNull(viewModel.review.value)
            coVerify(exactly = 0) {
                transfers.sendTransaction(any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
            }
        } finally {
            viewModel.viewModelScope.cancel()
            Dispatchers.resetMain()
        }
    }
}
