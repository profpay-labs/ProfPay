package com.profpay.wallet.presentation.viewmodel.wallet.send

import com.profpay.core.tron.Tron
import com.profpay.core.tron.api.TronAddressApi
import com.profpay.domain.transfer.model.EstimateCommissionResult
import com.profpay.domain.transfer.model.TransferOutcome
import com.profpay.domain.transfer.model.TransferUiResult
import com.profpay.domain.transfer.usecase.WalletTransfers
import com.profpay.domain.wallet.model.local.AddressWithTokensLocal
import com.profpay.domain.wallet.model.local.TokenBalanceLocal
import com.profpay.domain.wallet.model.local.WalletAddressLocal
import com.profpay.domain.wallet.repository.local.AddressLocalRepository
import com.profpay.wallet.presentation.viewmodel.dto.TokenName
import com.profpay.wallet.presentation.viewmodel.dto.transfer.CommissionUiState
import com.profpay.wallet.presentation.viewmodel.dto.transfer.TransferUiEvent
import com.profpay.wallet.presentation.viewmodel.wallet.walletSot.GeneralTransactionViewModel
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.math.BigInteger

@OptIn(ExperimentalCoroutinesApi::class)
class TransferConfirmationViewModelTest {
    private val sender = WalletAddressLocal(2, 1, "Tron", "sender", "public", false, 1, 1)
    private val amount = BigInteger.valueOf(1_000_000)
    private val fee = BigInteger.valueOf(2_000)
    private val quote = EstimateCommissionResult(fee.toString(), emptyList(), 1)
    private val token = TokenBalanceLocal(1, "USDT", amount, BigInteger.ZERO)
    private val wallet = AddressWithTokensLocal(sender, listOf(token))
    private val transfers = mockk<WalletTransfers>(relaxUnitFun = true)

    @Test
    fun repeatedWalletConfirmationKeepsTheUnknownOutcomePending() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val addresses = mockk<TronAddressApi> {
            every { isValidTronAddress("recipient") } returns true
            every { isContractAddress("recipient") } returns false
            coEvery { isAddressActivated(any()) } returns true
        }
        val viewModel = SendFromWalletViewModel(
            addressLocalRepository = mockk {
                coEvery { findAddressWithTokens(2, "Tron") } returns wallet
            },
            transfers = transfers,
            exchangeRatesLocalRepository = mockk {
                coEvery { getRate(any()) } returns 0.25
            },
            tron = mockk<Tron> { every { addressUtilities } returns addresses },
            ioDispatcher = dispatcher,
        )
        val response = CompletableDeferred<TransferUiResult>()
        coEvery { transfers.estimateCommission(sender, "recipient", "USDT", amount) } returns quote
        coEvery { transfers.commissionPayer(sender, "USDT") } returns "reserve"
        coEvery {
            transfers.sendTransaction("sender", "recipient", amount, fee, token, quote, amount, null, "reserve")
        } coAnswers { response.await() }
        Dispatchers.setMain(dispatcher)

        try {
            viewModel.loadAddressWithTokens(2, "Tron", "USDT")
            viewModel.updateInputs("recipient", "1", TokenName.USDT)
            runCurrent()
            viewModel.openReview(checkNotNull(viewModel.uiState.value.readyTransfer))
            runCurrent()
            val review = checkNotNull(viewModel.review.value)

            viewModel.onConfirmTransaction(review)
            viewModel.consumeTransferEvent()
            viewModel.onConfirmTransaction(review)
            runCurrent()

            assertEquals(TransferUiEvent.Loading, viewModel.transferEvent.value)
            coVerify(exactly = 1) {
                transfers.sendTransaction(any(), any(), any(), any(), any(), any(), any(), any(), any())
            }

            response.complete(TransferUiResult.Pending("request"))
            runCurrent()

            val event = assertInstanceOf(TransferUiEvent.Pending::class.java, viewModel.transferEvent.value)
            assertEquals(TransferOutcome.PENDING, event.outcome)
            assertNull(event.acknowledgementId)

            viewModel.consumeTransferEvent()
            runCurrent()
            coVerify(exactly = 0) { transfers.acknowledgeConfirmation(any()) }
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun receiptConfirmationKeepsSendingUntilThePreviousOutcomeIsKnown() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val addresses = mockk<AddressLocalRepository> {
            coEvery { getGeneralAddressByWalletId(1) } returns "main"
        }
        val viewModel = GeneralTransactionViewModel(addresses, transfers, dispatcher)
        val response = CompletableDeferred<TransferUiResult>()
        coEvery { transfers.estimateCommission(sender, "main", "USDT", amount) } returns quote
        coEvery { transfers.commissionPayer(sender, "USDT") } returns "reserve"
        coEvery {
            transfers.sendTransaction("sender", "main", amount, fee, token, quote, amount, 8, "reserve")
        } coAnswers { response.await() }
        Dispatchers.setMain(dispatcher)

        try {
            assertEquals(CommissionUiState.Success(quote), viewModel.prepareTransaction(wallet, amount, "USDT"))
            viewModel.onConfirmTransaction(wallet, fee, token, amount, quote, 8, amount)
            runCurrent()

            viewModel.consumeTransferEvent()
            viewModel.onConfirmTransaction(wallet, fee, token, amount, quote, 8, amount)
            runCurrent()

            assertEquals(TransferUiEvent.Loading, viewModel.uiEventTransfer.value)
            coVerify(exactly = 1) {
                transfers.sendTransaction(any(), any(), any(), any(), any(), any(), any(), any(), any())
            }

            response.complete(TransferUiResult.Previous("request", TransferOutcome.ONLY_COMMISSION))
            runCurrent()

            val event = assertInstanceOf(TransferUiEvent.Pending::class.java, viewModel.uiEventTransfer.value)
            assertEquals(TransferOutcome.ONLY_COMMISSION, event.outcome)
            assertEquals("request", event.acknowledgementId)
            coVerify(exactly = 0) { transfers.acknowledgeConfirmation(any()) }

            viewModel.consumeTransferEvent()
            runCurrent()
            coVerify(exactly = 1) { transfers.acknowledgeConfirmation("request") }
        } finally {
            Dispatchers.resetMain()
        }
    }
}
