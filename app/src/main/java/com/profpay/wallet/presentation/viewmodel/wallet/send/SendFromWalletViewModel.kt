package com.profpay.wallet.presentation.viewmodel.wallet.send

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.profpay.core.common.converter.toSunAmount
import com.profpay.core.common.converter.toTokenAmount
import com.profpay.core.common.di.IoDispatcher
import com.profpay.core.tron.Tron
import com.profpay.core.tron.network.TronUnavailableException
import com.profpay.data.transfer.service.TransactionProcessor
import com.profpay.domain.market.model.BinanceSymbol
import com.profpay.domain.market.repository.ExchangeRatesLocalRepository
import com.profpay.domain.security.PrivateKeyProvider
import com.profpay.domain.transfer.model.EstimateCommissionParams
import com.profpay.domain.transfer.model.EstimateCommissionResult
import com.profpay.domain.transfer.model.TransferUiResult
import com.profpay.domain.transfer.repository.TransferRepository
import com.profpay.domain.user.repository.local.ProfileLocalRepository
import com.profpay.domain.wallet.model.local.AddressWithTokensLocal
import com.profpay.domain.wallet.repository.local.AddressLocalRepository
import com.profpay.wallet.presentation.ui.feature.wallet.send.bottomsheet.ModelTransferFromBS
import com.profpay.wallet.presentation.viewmodel.dto.TokenName
import com.profpay.wallet.presentation.viewmodel.dto.transfer.TransferErrorMapper
import com.profpay.wallet.presentation.viewmodel.dto.transfer.TransferUiEvent
import dagger.hilt.android.lifecycle.HiltViewModel
import io.sentry.Sentry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.math.BigDecimal
import java.math.BigInteger
import javax.inject.Inject

data class TransferUiState(
    val addressWithTokens: AddressWithTokensLocal? = null,
    val isAddressActivated: Boolean = true,
    val isValidRecipientAddress: Boolean = true,
    val isEnoughBalance: Boolean = true,
    val warning: String? = null,
    val readyTransfer: ModelTransferFromBS? = null,
    val isEstimatingCommission: Boolean = false,
    val tokenBalance: BigInteger = BigInteger.ZERO,
)

@HiltViewModel
class SendFromWalletViewModel @Inject constructor(
    private val addressLocalRepository: AddressLocalRepository,
    private val profileLocalRepository: ProfileLocalRepository,
    private val transferRepository: TransferRepository,
    private val transactionProcessor: TransactionProcessor,
    private val privateKeyProvider: PrivateKeyProvider,
    private val exchangeRatesLocalRepository: ExchangeRatesLocalRepository,
    private val tron: Tron,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : ViewModel() {

    private var commissionJob: Job? = null

    private val _transferEvent = MutableStateFlow<TransferUiEvent>(TransferUiEvent.Idle)
    val transferEvent: StateFlow<TransferUiEvent> = _transferEvent.asStateFlow()

    private val _uiState = MutableStateFlow(TransferUiState())
    val uiState: StateFlow<TransferUiState> = _uiState.asStateFlow()

    private val _trxToUsdtRate = MutableStateFlow(BigDecimal.ZERO)
    val trxToUsdtRate: StateFlow<BigDecimal> = _trxToUsdtRate.asStateFlow()

    private var reviewJob: Job? = null
    private val _review = MutableStateFlow<TransferReview?>(null)
    internal val review = _review.asStateFlow()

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
        consumed.acknowledgementId?.let { requestId ->
            viewModelScope.launch { transactionProcessor.acknowledgeConfirmation(requestId) }
        }
        _transferEvent.value = TransferUiEvent.Idle
    }

    internal fun openReview(transfer: ModelTransferFromBS) {
        if (_transferEvent.value != TransferUiEvent.Idle || _uiState.value.readyTransfer != transfer) return
        if (!_review.compareAndSet(null, TransferReview(transfer))) return

        loadTrxToUsdtRate()
        reviewJob = viewModelScope.launch {
            try {
                val status = withTimeoutOrNull(COMMISSION_TIMEOUT_MS) {
                    checkRecipient(transfer)
                }
                ensureActive()

                if (status == null) {
                    _review.value = null
                    networkUnavailable()
                } else {
                    _review.value = TransferReview(transfer, status)
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                ensureActive()
                _review.value = null
                if (error !is TronUnavailableException) Sentry.captureException(error)
                networkUnavailable()
            }
        }
    }

    private suspend fun checkRecipient(transfer: ModelTransferFromBS): RecipientStatus =
        withContext(ioDispatcher) {
            val api = tron.addressUtilities
            val address = transfer.addressReceiver
            val contract = async { runInterruptible { api.isContractAddress(address) } }
            val activated = api.isAddressActivated(address)
            val activationFee = if (!activated && transfer.tokenName == TokenName.TRX) {
                runInterruptible { api.getCreateNewAccountFeeInSystemContract() }.toTokenAmount()
            } else {
                null
            }

            RecipientStatus(contract.await(), activated, activationFee)
        }

    internal fun suspendReview() {
        if (_transferEvent.value != TransferUiEvent.Idle) return

        commissionJob?.cancel()
        closeReview()
        _uiState.update { it.copy(readyTransfer = null, isEstimatingCommission = false) }
    }

    internal fun closeReview() {
        if (_transferEvent.value != TransferUiEvent.Idle) return

        reviewJob?.cancel()
        _review.value = null
    }

    /**
     * Проверить валидность TRON-адреса (синхронно, pure function).
     */
    fun isValidTronAddress(address: String): Boolean =
        tron.addressUtilities.isValidTronAddress(address)

    suspend fun loadAddressWithTokens(
        addressId: Long,
        blockchain: String,
        tokenName: String,
    ) = withContext(ioDispatcher) {
        val addressWithTokens = addressLocalRepository.getGeneralAddressWithTokens(addressId, blockchain)
        try {
            val isActivated = tron.addressUtilities.isAddressActivated(
                addressWithTokens.address.address,
            )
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
        } catch (e: TronUnavailableException) {
            networkUnavailable()
        }
    }

    fun updateInputs(
        addressTo: String,
        sum: String,
        tokenName: TokenName,
    ) {
        val sender = _uiState.value.addressWithTokens
        val review = _review.value
        if (review != null) {
            // Пересоздание экрана не должно сбросить проверенный перевод или запустить новый расчёт.
            val current = review.transfer
            if (_transferEvent.value != TransferUiEvent.Idle ||
                (current.addressReceiver == addressTo && current.tokenName == tokenName &&
                    current.addressWithTokens == sender && current.amount == sum.toBigDecimalOrNull())
            ) return

            closeReview()
        }

        commissionJob?.cancel()

        if (sender == null && _uiState.value.warning != null) return

        val balance = sender?.tokens?.find { it.tokenName == tokenName.tokenName }?.availableBalance
            ?: BigInteger.ZERO
        val amount = sum.toBigDecimalOrNull()
        val amountInSun = amount?.toSunAmount() ?: BigInteger.ZERO
        val isValidAddress = isValidTronAddress(addressTo)
        val isEnough = amount == null || amount <= balance.toTokenAmount()
        val canEstimate = sender != null && amount != null && isValidAddress && isEnough && amountInSun.signum() > 0

        _uiState.update {
            it.copy(
                isValidRecipientAddress = isValidAddress,
                isEnoughBalance = isEnough,
                readyTransfer = null,
                isEstimatingCommission = canEstimate,
                warning = if (isEnough) null else "Недостаточно средств",
            )
        }

        if (!canEstimate) return

        commissionJob = viewModelScope.launch {
            try {
                val estimate = withTimeoutOrNull(COMMISSION_TIMEOUT_MS) {
                    withContext(ioDispatcher) {
                        estimateCommission(sender, addressTo, amountInSun, tokenName)
                    }
                }
                val commission = estimate?.commission?.toBigIntegerOrNull()?.toTokenAmount()
                if (estimate == null || commission == null || commission.signum() <= 0) {
                    showCommissionError()
                    return@launch
                }
                val transfer = ModelTransferFromBS(
                    amount = amount,
                    tokenName = tokenName,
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
            } catch (_: TronUnavailableException) {
                ensureActive()
                networkUnavailable()
            } catch (error: Exception) {
                ensureActive()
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
        val modelTransferFromBS = review.transfer
        if (_review.value !== review || !review.canConfirm ||
            _uiState.value.readyTransfer != modelTransferFromBS ||
            !_transferEvent.compareAndSet(TransferUiEvent.Idle, TransferUiEvent.Loading)
        ) return

        viewModelScope.launch(ioDispatcher) {
            val tokenEntity = modelTransferFromBS.addressWithTokens?.tokens?.find {
                it.tokenName == modelTransferFromBS.tokenName.tokenName
            }

            when (val result = transactionProcessor.sendTransaction(
                sender = modelTransferFromBS.addressSender,
                receiver = modelTransferFromBS.addressReceiver,
                amount = modelTransferFromBS.amount.toSunAmount(),
                commission = modelTransferFromBS.commission.toSunAmount(),
                tokenEntity = tokenEntity,
                commissionResult = modelTransferFromBS.commissionResult,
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

    private suspend fun estimateCommission(
        addressWithTokens: AddressWithTokensLocal,
        receiver: String,
        amount: BigInteger,
        tokenName: TokenName,
    ): EstimateCommissionResult {
        val address = addressWithTokens.address.address
        val privKeyBytes = privateKeyProvider.resolve(addressWithTokens.address)

        try {
            val (energy, bandwidth) = runInterruptible(ioDispatcher) {
                val bandwidth = when (tokenName) {
                    TokenName.USDT -> tron.transactions.estimateBandwidth(address, receiver, privKeyBytes, amount)
                    TokenName.TRX -> tron.transactions.estimateBandwidthTrx(address, receiver, privKeyBytes, amount)
                }.bandwidth
                val energy = when (tokenName) {
                    TokenName.USDT -> tron.transactions.estimateEnergy(address, receiver, privKeyBytes, amount).energy
                    TokenName.TRX -> 0L
                }
                val bandwidthToPurchase = if (tron.accounts.hasEnoughBandwidth(address, bandwidth)) 0L else bandwidth
                energy to bandwidthToPurchase
            }

            return transferRepository.estimateCommission(
                EstimateCommissionParams(
                    userId = profileLocalRepository.getUserId(),
                    address = address,
                    energyRequired = energy,
                    bandwidthRequired = bandwidth,
                ),
            ).getOrThrow()
        } finally {
            privKeyBytes.fill(0)
        }
    }

    private fun showCommissionError() {
        _uiState.update {
            it.copy(isEstimatingCommission = false, warning = "Не удалось рассчитать комиссию")
        }
    }

    private companion object {
        const val COMMISSION_TIMEOUT_MS = 45_000L
    }
}
