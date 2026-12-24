package com.profpay.feature.transfer.presentation.send

import androidx.lifecycle.viewModelScope
import com.profpay.core.security.lock.AppLockManager
import com.profpay.domain.transfer.exception.TransferError
import com.profpay.domain.transfer.exception.TransferError.FeeConfigurationUnavailable
import com.profpay.domain.transfer.exception.TransferError.FeeConfigurationUnavailable.Reason
import com.profpay.domain.transfer.model.EstimateCommissionResult
import com.profpay.domain.transfer.model.RecipientStatus
import com.profpay.domain.transfer.model.TransferAuthorization
import com.profpay.domain.transfer.model.TransferOutcome
import com.profpay.domain.transfer.model.TransferUiResult
import com.profpay.domain.transfer.usecase.WalletTransfers
import com.profpay.domain.wallet.ActiveWalletManager
import com.profpay.domain.wallet.model.TokenType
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
import io.mockk.slot
import java.math.BigDecimal
import java.math.BigInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SendFromWalletViewModelTest {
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
    fun repeatedWalletConfirmationKeepsTheUnknownOutcomePending() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val viewModel = sendViewModel(dispatcher)
        val response = CompletableDeferred<TransferUiResult>()
        val permission = slot<TransferAuthorization>()
        stubQuote(TokenType.USDT)
        coEvery { transfers.checkRecipient(sender, "recipient", TokenType.USDT) } returns
            RecipientStatus(isContract = false, isActivated = true, activationFee = null, feePayer = "reserve")
        coEvery {
            transfers.sendTransaction(
                "sender", "recipient", amount, fee, token, quote, amount, null, "reserve", capture(permission),
            )
        } coAnswers { response.await() }

        try {
            viewModel.loadAddressWithTokens(2, "Tron", "USDT")
            viewModel.updateInputs("recipient", "1", TokenType.USDT)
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
                transfers.sendTransaction(any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
            }

            assertTrue(permission.captured.isCurrent())
            lock.lock()
            lock.unlock()
            assertFalse(permission.captured.isCurrent())
            response.complete(TransferUiResult.Pending("request"))
            runCurrent()

            val event = viewModel.transferEvent.value as TransferUiEvent.Pending
            assertEquals(TransferOutcome.PENDING, event.outcome)
            assertNull(event.acknowledgementId)

            viewModel.consumeTransferEvent()
            runCurrent()
            coVerify(exactly = 0) { transfers.acknowledgeConfirmation(any()) }
        } finally {
            viewModel.viewModelScope.cancel()
            Dispatchers.resetMain()
        }
    }

    @Test
    fun trxConfirmationUsesTheExactReceivedAmountAfterActivationAndCommission() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val trxToken = token.copy(tokenName = "TRX")
        Dispatchers.setMain(dispatcher)
        val viewModel = sendViewModel(dispatcher, wallet.copy(tokens = listOf(trxToken)))
        val expected = amount - fee - BigInteger.valueOf(250_000)
        stubQuote(TokenType.TRX)
        coEvery { transfers.checkRecipient(sender, "recipient", TokenType.TRX) } returns
            RecipientStatus(isContract = false, isActivated = false, activationFee = BigDecimal("0.25"), feePayer = "sender")
        coEvery {
            transfers.sendTransaction("sender", "recipient", amount, fee, trxToken, quote, expected, null, "sender", any())
        } returns TransferUiResult.Success("request")

        try {
            viewModel.loadAddressWithTokens(2, "Tron", "TRX")
            viewModel.updateInputs("recipient", "1", TokenType.TRX)
            runCurrent()
            viewModel.openReview(checkNotNull(viewModel.uiState.value.readyTransfer))
            runCurrent()

            val review = checkNotNull(viewModel.review.value)
            assertEquals(BigDecimal("0.748"), review.receivedAmount)
            viewModel.onConfirmTransaction(review)
            runCurrent()

            assertEquals(TransferUiEvent.Success("request"), viewModel.transferEvent.value)
            coVerify(exactly = 1) {
                transfers.sendTransaction("sender", "recipient", amount, fee, trxToken, quote, expected, null, "sender", any())
            }
        } finally {
            viewModel.viewModelScope.cancel()
            Dispatchers.resetMain()
        }
    }

    @Test
    fun unavailableRecipientCheckClearsTheQuoteAndPreventsConfirmation() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val viewModel = sendViewModel(dispatcher)
        stubQuote(TokenType.USDT)
        coEvery { transfers.checkRecipient(sender, "recipient", TokenType.USDT) } throws TransferError.NetworkError()

        try {
            viewModel.loadAddressWithTokens(2, "Tron", "USDT")
            viewModel.updateInputs("recipient", "1", TokenType.USDT)
            runCurrent()
            viewModel.openReview(checkNotNull(viewModel.uiState.value.readyTransfer))
            val loadingReview = checkNotNull(viewModel.review.value)
            assertFalse(loadingReview.canConfirm)

            runCurrent()
            viewModel.onConfirmTransaction(loadingReview)
            runCurrent()

            assertNull(viewModel.review.value)
            assertNull(viewModel.uiState.value.readyTransfer)
            assertEquals("Сеть TRON недоступна. Повторите попытку позже.", viewModel.uiState.value.warning)
            coVerify(exactly = 0) {
                transfers.sendTransaction(any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
            }
        } finally {
            viewModel.viewModelScope.cancel()
            Dispatchers.resetMain()
        }
    }

    @Test
    fun feeConfigurationErrorsExplainTheFailureAndInvalidateAnOlderQuote() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val viewModel = sendViewModel(dispatcher)
        stubQuote(TokenType.USDT)
        val cases = listOf(
            Reason.CONNECTION to "Не удалось загрузить настройки комиссии. Проверьте подключение и повторите попытку.",
            Reason.MISSING to "Комиссия пока не настроена. Попробуйте позже.",
        )

        try {
            viewModel.loadAddressWithTokens(2, "Tron", "USDT")
            viewModel.updateInputs("recipient", "1", TokenType.USDT)
            runCurrent()
            val oldQuote = checkNotNull(viewModel.uiState.value.readyTransfer)

            for ((reason, message) in cases) {
                coEvery { transfers.estimateCommission(sender, "recipient", "USDT", amount) } throws
                    FeeConfigurationUnavailable(reason)
                viewModel.updateInputs("recipient", "1", TokenType.USDT)
                runCurrent()

                viewModel.openReview(oldQuote)
                assertEquals(message, viewModel.uiState.value.warning)
                assertFalse(viewModel.uiState.value.isEstimatingCommission)
                assertNull(viewModel.uiState.value.readyTransfer)
                assertNull(viewModel.review.value)
            }

            coVerify(exactly = 0) {
                transfers.sendTransaction(any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
            }
        } finally {
            viewModel.viewModelScope.cancel()
            Dispatchers.resetMain()
        }
    }

    @Test
    fun relockInvalidatesTheOldConfirmationAndOnlyANewReviewCanSend() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val viewModel = sendViewModel(dispatcher)
        stubQuote(TokenType.USDT)
        coEvery { transfers.checkRecipient(sender, "recipient", TokenType.USDT) } returns
            RecipientStatus(isContract = false, isActivated = true, activationFee = null, feePayer = "reserve")
        coEvery { transfers.sendTransaction(any(), any(), any(), any(), any(), any(), any(), any(), any(), any()) } returns
            TransferUiResult.Success("new")

        try {
            viewModel.loadAddressWithTokens(2, "Tron", "USDT")
            viewModel.updateInputs("recipient", "1", TokenType.USDT)
            runCurrent()
            viewModel.openReview(checkNotNull(viewModel.uiState.value.readyTransfer))
            runCurrent()
            val oldReview = checkNotNull(viewModel.review.value)

            lock.lock()
            lock.unlock()
            viewModel.onConfirmTransaction(oldReview)
            runCurrent()

            assertNull(viewModel.review.value)
            assertNull(viewModel.uiState.value.readyTransfer)
            coVerify(exactly = 0) {
                transfers.sendTransaction(any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
            }

            viewModel.updateInputs("recipient", "1", TokenType.USDT)
            runCurrent()
            viewModel.openReview(checkNotNull(viewModel.uiState.value.readyTransfer))
            runCurrent()
            viewModel.onConfirmTransaction(checkNotNull(viewModel.review.value))
            runCurrent()

            assertEquals(TransferUiEvent.Success("new"), viewModel.transferEvent.value)
        } finally {
            viewModel.viewModelScope.cancel()
            Dispatchers.resetMain()
        }
    }

    private fun sendViewModel(
        dispatcher: CoroutineDispatcher,
        senderWallet: AddressWithTokensLocal = wallet,
    ) = SendFromWalletViewModel(
        addressLocalRepository = mockk {
            coEvery { findAddressWithTokens(2, "Tron") } returns senderWallet
        },
        transfers = transfers,
        exchangeRatesLocalRepository = mockk {
            coEvery { getRate(any()) } returns 0.25
        },
        confirmationAccess = access,
        ioDispatcher = dispatcher,
    )

    private fun stubQuote(token: TokenType) {
        every { transfers.isValidRecipientAddress("recipient") } returns true
        coEvery { transfers.isAddressActivated("sender") } returns true
        coEvery { transfers.estimateCommission(sender, "recipient", token.tokenName, amount) } returns quote
    }
}
