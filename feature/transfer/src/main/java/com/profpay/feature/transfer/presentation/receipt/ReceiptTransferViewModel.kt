package com.profpay.feature.transfer.presentation.receipt

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.profpay.core.common.di.IoDispatcher
import com.profpay.domain.transfer.exception.TransferError
import com.profpay.domain.transfer.model.TransferAuthorization
import com.profpay.domain.transfer.model.TransferUiResult
import com.profpay.domain.transfer.usecase.MoveReceiptToMainAddress
import com.profpay.domain.transfer.usecase.MoveReceiptToMainAddress.Review
import com.profpay.domain.wallet.model.local.AddressWithTokensLocal
import com.profpay.feature.transfer.presentation.model.TransferUiEvent
import com.profpay.feature.transfer.presentation.model.TransferErrorMapper
import com.profpay.feature.transfer.authorization.TransferConfirmationAccess
import dagger.hilt.android.lifecycle.HiltViewModel
import java.math.BigInteger
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
internal class ReceiptTransferViewModel @Inject constructor(
    private val transfers: MoveReceiptToMainAddress,
    private val confirmationAccess: TransferConfirmationAccess,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : ViewModel() {
    private data class Preparation(val receiptId: Long, val authorization: TransferAuthorization)

    private var preparation: Preparation? = null
    private val _review = MutableStateFlow<Review?>(null)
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
            viewModelScope.launch { transfers.acknowledge(requestId) }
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

        val started = Preparation(receiptId, authorization)
        preparation = started
        _review.value = null

        return try {
            val confirmed = transfers.prepare(addressWithTokens, amount, tokenName, receiptId, authorization)
            currentCoroutineContext().ensureActive()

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

    internal fun onConfirmTransaction(confirmed: Review) {
        if (_review.value !== confirmed) return
        if (!confirmed.authorization.isCurrent()) {
            closeReview(confirmed.receiptId)
            return
        }

        if (confirmed.commission == null || confirmed.received?.signum() != 1) return
        if (!_uiEventTransfer.compareAndSet(TransferUiEvent.Idle, TransferUiEvent.Loading)) return

        viewModelScope.launch(ioDispatcher) {
            when (val result = transfers.confirm(confirmed)) {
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
