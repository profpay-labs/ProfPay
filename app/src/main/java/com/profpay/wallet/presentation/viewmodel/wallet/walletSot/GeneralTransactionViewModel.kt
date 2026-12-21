package com.profpay.wallet.presentation.viewmodel.wallet.walletSot

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.profpay.core.common.di.IoDispatcher
import com.profpay.domain.transfer.exception.TransferError
import com.profpay.domain.transfer.model.EstimateCommissionResult
import com.profpay.domain.transfer.model.TransferAuthorization
import com.profpay.domain.transfer.model.TransferUiResult
import com.profpay.domain.transfer.usecase.WalletTransfers
import com.profpay.domain.wallet.model.local.AddressWithTokensLocal
import com.profpay.domain.wallet.model.local.TokenBalanceLocal
import com.profpay.domain.wallet.repository.local.AddressLocalRepository
import com.profpay.wallet.presentation.viewmodel.dto.transfer.CommissionUiState
import com.profpay.wallet.presentation.viewmodel.dto.transfer.TransferErrorMapper
import com.profpay.wallet.presentation.viewmodel.dto.transfer.TransferUiEvent
import com.profpay.wallet.security.TransferConfirmationAccess
import dagger.hilt.android.lifecycle.HiltViewModel
import java.math.BigInteger
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class ReceiptTransferReview(
    val receiptId: Long,
    val sender: String,
    val recipient: String,
    val payer: String,
    val token: TokenBalanceLocal,
    val amount: BigInteger,
    val quote: EstimateCommissionResult,
    val activationFee: BigInteger?,
    val authorization: TransferAuthorization,
) {
    val commission = quote.commission.toBigIntegerOrNull()?.takeIf { it.signum() > 0 }
    val received = commission?.let { fee ->
        if (token.tokenName == "TRX") amount - fee - (activationFee ?: BigInteger.ZERO) else amount
    }
}

@HiltViewModel
class GeneralTransactionViewModel @Inject constructor(
    private val addressLocalRepository: AddressLocalRepository,
    private val transfers: WalletTransfers,
    private val confirmationAccess: TransferConfirmationAccess,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : ViewModel() {
    private data class Preparation(val receiptId: Long, val authorization: TransferAuthorization)

    private var preparation: Preparation? = null
    private val _review = MutableStateFlow<ReceiptTransferReview?>(null)
    internal val review = _review.asStateFlow()

    internal val confirmationSession = confirmationAccess.sessions.stateIn(
        viewModelScope, SharingStarted.Eagerly, confirmationAccess.current(),
    )

    private val _uiEventTransfer = MutableStateFlow<TransferUiEvent>(TransferUiEvent.Idle)
    val uiEventTransfer = _uiEventTransfer.asStateFlow()

    init {
        viewModelScope.launch {
            confirmationSession.collect {
                val started = preparation ?: return@collect
                if (!started.authorization.isCurrent()) closeReview(started.receiptId)
            }
        }
    }

    fun consumeTransferEvent() {
        val consumed = _uiEventTransfer.value
        if (consumed == TransferUiEvent.Loading || consumed == TransferUiEvent.Idle) return

        consumed.acknowledgementId?.let { requestId ->
            viewModelScope.launch { transfers.acknowledgeConfirmation(requestId) }
        }
        preparation = null
        _review.value = null
        _uiEventTransfer.value = TransferUiEvent.Idle
    }

    internal fun closeReview(receiptId: Long) {
        if (_uiEventTransfer.value != TransferUiEvent.Idle || preparation?.receiptId != receiptId) return

        preparation = null
        _review.value = null
    }

    internal suspend fun prepareTransaction(
        addressWithTokens: AddressWithTokensLocal,
        amount: BigInteger,
        tokenName: String,
        receiptId: Long,
    ): CommissionUiState {
        val sender = addressWithTokens.address
        val authorization = confirmationAccess.forWallet(sender.walletId)
            ?: return quoteError(TransferError.WalletUnavailable)
        val token = addressWithTokens.tokens.firstOrNull { it.tokenName == tokenName }
            ?: return quoteError(TransferError.TokenNotFound)

        val started = Preparation(receiptId, authorization)
        preparation = started
        _review.value = null

        return try {
            val confirmed = withContext(ioDispatcher) {
                val recipient = addressLocalRepository.getGeneralAddressByWalletId(sender.walletId)
                val payer = transfers.commissionPayer(sender, tokenName)
                val estimate = transfers.estimateCommission(sender, recipient, tokenName, amount)
                val activation = if (tokenName == "TRX") transfers.activationFee(recipient) else BigInteger.ZERO

                ReceiptTransferReview(
                    receiptId, sender.address, recipient, payer, token, amount, estimate,
                    activation.takeIf { it.signum() > 0 }, authorization,
                )
            }

            if (preparation !== started || !authorization.isCurrent()) {
                return quoteError(TransferError.ConfirmationExpired)
            }

            _review.value = confirmed
            CommissionUiState.Success(confirmed.quote)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: TransferError.NetworkError) {
            CommissionUiState.Error("Сеть TRON недоступна. Повторите попытку позже.")
        } catch (failure: Exception) {
            quoteError(failure)
        }
    }

    internal fun onConfirmTransaction(confirmed: ReceiptTransferReview) {
        if (_review.value !== confirmed) return
        if (!confirmed.authorization.isCurrent()) {
            closeReview(confirmed.receiptId)
            return
        }

        val commission = confirmed.commission ?: return
        val received = confirmed.received?.takeIf { it.signum() > 0 } ?: return
        if (!_uiEventTransfer.compareAndSet(TransferUiEvent.Idle, TransferUiEvent.Loading)) return

        viewModelScope.launch(ioDispatcher) {
            when (val result = transfers.sendTransaction(
                sender = confirmed.sender,
                receiver = confirmed.recipient,
                amount = confirmed.amount,
                commission = commission,
                tokenEntity = confirmed.token,
                commissionResult = confirmed.quote,
                expectedReceived = received,
                expectedPayer = confirmed.payer,
                sourceTransactionId = confirmed.receiptId,
                authorization = confirmed.authorization,
            )) {
                is TransferUiResult.Previous -> _uiEventTransfer.emit(TransferErrorMapper.previous(result.state, result.requestId))
                is TransferUiResult.Success -> _uiEventTransfer.emit(TransferUiEvent.Success(result.requestId))
                is TransferUiResult.Pending -> _uiEventTransfer.emit(TransferErrorMapper.toPendingEvent(result))
                is TransferUiResult.Partial -> _uiEventTransfer.emit(TransferErrorMapper.toPendingEvent(result))
                is TransferUiResult.Failure -> _uiEventTransfer.emit(TransferErrorMapper.sendError(result.error))
            }
        }
    }

    private fun quoteError(failure: Throwable) = CommissionUiState.Error(TransferErrorMapper.toUserMessage(failure))
}
