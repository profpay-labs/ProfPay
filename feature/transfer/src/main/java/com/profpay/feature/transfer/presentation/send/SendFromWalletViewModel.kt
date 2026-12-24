package com.profpay.feature.transfer.presentation.send

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.profpay.core.common.converter.toSunAmount
import com.profpay.core.common.converter.toTokenAmount
import com.profpay.core.common.di.IoDispatcher
import com.profpay.domain.market.model.BinanceSymbol
import com.profpay.domain.market.repository.ExchangeRatesLocalRepository
import com.profpay.domain.transfer.exception.TransferError
import com.profpay.domain.transfer.model.TransferAuthorization
import com.profpay.domain.transfer.model.TransferUiResult
import com.profpay.domain.transfer.usecase.WalletTransfers
import com.profpay.domain.wallet.model.TokenType
import com.profpay.domain.wallet.model.local.AddressWithTokensLocal
import com.profpay.domain.wallet.repository.local.AddressLocalRepository
import com.profpay.feature.transfer.authorization.TransferConfirmationAccess
import com.profpay.feature.transfer.presentation.model.SendQuote
import com.profpay.feature.transfer.presentation.model.TransferErrorMapper
import com.profpay.feature.transfer.presentation.model.TransferReview
import com.profpay.feature.transfer.presentation.model.TransferUiEvent
import dagger.hilt.android.lifecycle.HiltViewModel
import io.sentry.Sentry
import java.math.BigDecimal
import java.math.BigInteger
import javax.inject.Inject
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

data class TransferUiState(
    val addressWithTokens: AddressWithTokensLocal? = null,
    val isAddressActivated: Boolean = true,
    val isValidRecipientAddress: Boolean = true,
    val isEnoughBalance: Boolean = true,
    val warning: String? = null,
    val readyTransfer: SendQuote? = null,
    val isEstimatingCommission: Boolean = false,
    val tokenBalance: BigInteger = BigInteger.ZERO,
)

@HiltViewModel
class SendFromWalletViewModel @Inject constructor(
    private val addressLocalRepository: AddressLocalRepository,
    private val transfers: WalletTransfers,
    private val exchangeRatesLocalRepository: ExchangeRatesLocalRepository,
    private val confirmationAccess: TransferConfirmationAccess,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : ViewModel() {

    private var commissionJob: Job? = null
    private var quoteAuthorization: TransferAuthorization? = null

    internal val confirmationSession = confirmationAccess.sessions.stateIn(
        viewModelScope, SharingStarted.Eagerly, confirmationAccess.current(),
    )

    private val _transferEvent = MutableStateFlow<TransferUiEvent>(TransferUiEvent.Idle)
    val transferEvent: StateFlow<TransferUiEvent> = _transferEvent.asStateFlow()

    private val _uiState = MutableStateFlow(TransferUiState())
    val uiState: StateFlow<TransferUiState> = _uiState.asStateFlow()

    private val _trxToUsdtRate = MutableStateFlow(BigDecimal.ZERO)
    val trxToUsdtRate: StateFlow<BigDecimal> = _trxToUsdtRate.asStateFlow()

    private var reviewJob: Job? = null
    private val _review = MutableStateFlow<TransferReview?>(null)
    internal val review = _review.asStateFlow()

    init {
        viewModelScope.launch {
            confirmationSession.collect {
                if (quoteAuthorization?.isCurrent?.invoke() == false) suspendReview()
            }
        }
    }

    private fun networkUnavailable() {
        _uiState.update {
            it.copy(
                readyTransfer = null,
                isEstimatingCommission = false,
                warning = "Сеть TRON недоступна. Повторите попытку позже.",
            )
        }
    }

    fun consumeTransferEvent() {
        val consumed = _transferEvent.value
        if (consumed == TransferUiEvent.Loading || consumed == TransferUiEvent.Idle) return

        _review.value = null
        quoteAuthorization = null
        _uiState.update { it.copy(readyTransfer = null) }
        consumed.acknowledgementId?.let { requestId ->
            viewModelScope.launch { transfers.acknowledgeConfirmation(requestId) }
        }
        _transferEvent.value = TransferUiEvent.Idle
    }

    internal fun openReview(transfer: SendQuote) {
        if (_transferEvent.value != TransferUiEvent.Idle || _uiState.value.readyTransfer != transfer) return

        val authorization = quoteAuthorization?.takeIf { it.isCurrent() } ?: return
        val pending = TransferReview(transfer, authorization = authorization)
        if (!_review.compareAndSet(null, pending)) return

        loadTrxToUsdtRate()
        reviewJob = viewModelScope.launch {
            try {
                val status = withTimeoutOrNull(COMMISSION_TIMEOUT_MS.milliseconds) {
                    transfers.checkRecipient(
                        sender = transfer.addressWithTokens?.address,
                        receiver = transfer.addressReceiver,
                        token = transfer.token,
                    )
                }
                ensureActive()
                if (!authorization.isCurrent() || _review.value !== pending) return@launch

                if (status == null) {
                    failReview()
                    return@launch
                }

                _review.value = pending.copy(recipient = status)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                ensureActive()
                failReview(error)
            }
        }
    }

    private fun failReview(error: Exception? = null) {
        _review.value = null
        if (error != null && error !is TransferError.NetworkError) Sentry.captureException(error)

        networkUnavailable()
    }

    internal fun suspendReview() {
        if (_transferEvent.value != TransferUiEvent.Idle) return

        commissionJob?.cancel()
        quoteAuthorization = null
        closeReview()
        _uiState.update { it.copy(readyTransfer = null, isEstimatingCommission = false) }
    }

    internal fun closeReview() {
        if (_transferEvent.value != TransferUiEvent.Idle) return

        reviewJob?.cancel()
        _review.value = null
    }

    suspend fun loadAddressWithTokens(
        addressId: Long,
        blockchain: String,
        tokenName: String,
    ) = withContext(ioDispatcher) {
        val addressWithTokens = addressLocalRepository.findAddressWithTokens(addressId, blockchain)
        if (addressWithTokens == null) {
            _uiState.update { it.copy(addressWithTokens = null, warning = "Адрес отправителя недоступен") }
            return@withContext
        }
        try {
            val isActivated = transfers.isAddressActivated(addressWithTokens.address.address)
            ensureActive()
            val token = addressWithTokens.tokens.find { it.tokenName == tokenName }
            val balance = token?.availableBalance?.toTokenAmount() ?: BigDecimal.ZERO

            _uiState.update {
                it.copy(
                    addressWithTokens = addressWithTokens,
                    isAddressActivated = isActivated,
                    tokenBalance = balance.toSunAmount(),
                )
            }
        } catch (e: TransferError.NetworkError) {
            networkUnavailable()
        }
    }

    internal fun requestNewQuote(address: String, amount: String, token: TokenType) {
        consumeTransferEvent()
        updateInputs(address, amount, token)
    }

    fun updateInputs(
        addressTo: String,
        sum: String,
        token: TokenType,
    ) {
        val sender = _uiState.value.addressWithTokens
        val review = _review.value
        if (review != null) {
            if (keepOpenReview(review, addressTo, sum, token, sender)) return
            closeReview()
        }

        commissionJob?.cancel()
        quoteAuthorization = null

        if (sender == null && _uiState.value.warning != null) return

        val authorization = sender?.let { confirmationAccess.forWallet(it.address.walletId) }
        val balance = sender?.tokens?.find { it.tokenName == token.tokenName }?.availableBalance
            ?: BigInteger.ZERO
        val amount = sum.toBigDecimalOrNull()
        val amountInSun = amount?.toSunAmount() ?: BigInteger.ZERO
        val isSelfTransfer = sender?.address?.address == addressTo
        val isValidAddress = !isSelfTransfer && transfers.isValidRecipientAddress(addressTo)
        val isEnough = amount == null || amount <= balance.toTokenAmount()
        val canEstimate = sender != null && authorization != null && amount != null &&
            isValidAddress && isEnough && amountInSun.signum() > 0

        _uiState.update {
            it.copy(
                isValidRecipientAddress = isValidAddress,
                isEnoughBalance = isEnough,
                readyTransfer = null,
                isEstimatingCommission = canEstimate,
                warning = when {
                    sender != null && authorization == null ->
                        TransferErrorMapper.toUserMessage(TransferError.WalletUnavailable)

                    isSelfTransfer -> "Укажите другой адрес получателя"
                    !isEnough -> "Недостаточно средств"
                    else -> null
                },
            )
        }

        if (!canEstimate) return

        estimateQuote(sender, addressTo, token, amount, amountInSun, authorization)
    }

    private fun keepOpenReview(
        review: TransferReview,
        addressTo: String,
        sum: String,
        token: TokenType,
        sender: AddressWithTokensLocal?,
    ): Boolean {
        if (_transferEvent.value != TransferUiEvent.Idle) return true
        if (review.authorization?.isCurrent?.invoke() != true) return false

        // Пересоздание экрана сохраняет уже проверенный перевод, если параметры не изменились.
        val current = review.transfer

        return current.addressReceiver == addressTo && current.token == token &&
            current.addressWithTokens == sender && current.amount == sum.toBigDecimalOrNull()
    }

    private fun estimateQuote(
        sender: AddressWithTokensLocal,
        addressTo: String,
        token: TokenType,
        amount: BigDecimal,
        amountInSun: BigInteger,
        authorization: TransferAuthorization,
    ) {
        quoteAuthorization = authorization
        commissionJob = viewModelScope.launch {
            try {
                val estimate = withTimeoutOrNull(COMMISSION_TIMEOUT_MS.milliseconds) {
                    transfers.estimateCommission(sender.address, addressTo, token.tokenName, amountInSun)
                }
                ensureActive()
                if (!authorization.isCurrent() || quoteAuthorization !== authorization) return@launch

                val commission = estimate?.positiveCommissionSun?.toTokenAmount()
                if (estimate == null || commission == null) {
                    showCommissionError()
                    return@launch
                }
                val transfer = SendQuote(
                    amount = amount,
                    token = token,
                    addressReceiver = addressTo,
                    addressSender = sender.address.address,
                    commission = commission,
                    addressWithTokens = sender,
                    commissionResult = estimate,
                )
                _uiState.update {
                    it.copy(readyTransfer = transfer, isEstimatingCommission = false)
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                ensureActive()
                showQuoteFailure(error, authorization)
            }
        }
    }

    private fun showQuoteFailure(error: Exception, authorization: TransferAuthorization) {
        when (error) {
            is TransferError.FeeConfigurationUnavailable -> {
                if (!authorization.isCurrent() || quoteAuthorization !== authorization) return

                showCommissionError(TransferErrorMapper.toUserMessage(error))
            }

            is TransferError.NetworkError -> networkUnavailable()
            else -> {
                Sentry.captureException(error)
                showCommissionError()
            }
        }
    }

    fun loadTrxToUsdtRate() = viewModelScope.launch(ioDispatcher) {
        val rate = exchangeRatesLocalRepository.getRate(BinanceSymbol.TRX_USDT.symbol)
        _trxToUsdtRate.value = rate.toBigDecimal()
    }

    internal fun onConfirmTransaction(review: TransferReview) {
        if (_review.value !== review) return

        val authorization = review.authorization ?: return
        if (!authorization.isCurrent()) {
            suspendReview()
            return
        }

        val quote = review.transfer
        val received = review.receivedAmount?.toSunAmount() ?: return
        if (!review.canConfirm ||
            _uiState.value.readyTransfer != quote ||
            !_transferEvent.compareAndSet(TransferUiEvent.Idle, TransferUiEvent.Loading)
        ) return

        viewModelScope.launch(ioDispatcher) {
            val tokenEntity = quote.addressWithTokens?.tokens?.find {
                it.tokenName == quote.token.tokenName
            }

            when (val result = transfers.sendTransaction(
                sender = quote.addressSender,
                receiver = quote.addressReceiver,
                amount = quote.amount.toSunAmount(),
                commission = quote.commission.toSunAmount(),
                tokenEntity = tokenEntity,
                commissionResult = quote.commissionResult,
                expectedReceived = received,
                expectedPayer = review.recipient?.feePayer,
                authorization = authorization,
            )) {
                is TransferUiResult.Previous -> {
                    _transferEvent.emit(TransferErrorMapper.previous(result.state, result.requestId))
                }
                is TransferUiResult.Success -> {
                    _transferEvent.emit(TransferUiEvent.Success(result.requestId))
                }
                is TransferUiResult.Pending -> _transferEvent.emit(TransferErrorMapper.toPendingEvent(result))
                is TransferUiResult.Partial -> _transferEvent.emit(TransferErrorMapper.toPendingEvent(result))
                is TransferUiResult.Failure -> _transferEvent.emit(TransferErrorMapper.sendError(result.error))
            }
        }
    }

    private fun showCommissionError(message: String = "Не удалось рассчитать комиссию") {
        _uiState.update {
            it.copy(readyTransfer = null, isEstimatingCommission = false, warning = message)
        }
    }

    private companion object {
        const val COMMISSION_TIMEOUT_MS = 45_000L
    }
}
