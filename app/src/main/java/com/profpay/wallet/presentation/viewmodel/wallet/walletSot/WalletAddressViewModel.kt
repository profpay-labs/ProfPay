package com.profpay.wallet.presentation.viewmodel.wallet.walletSot

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.profpay.core.common.converter.toSunAmount
import com.profpay.core.common.di.IoDispatcher
import com.profpay.core.tron.Tron
import com.profpay.core.tron.network.TronUnavailableException
import com.profpay.data.transfer.service.TransactionProcessor
import com.profpay.domain.security.PrivateKeyProvider
import com.profpay.domain.transfer.model.EstimateCommissionParams
import com.profpay.domain.transfer.model.EstimateCommissionResult
import com.profpay.domain.transfer.model.TransferUiResult
import com.profpay.domain.transfer.repository.TransferRepository
import com.profpay.domain.user.repository.local.ProfileLocalRepository
import com.profpay.domain.wallet.ActiveWalletManager
import com.profpay.domain.wallet.model.local.AddressWithTokensLocal
import com.profpay.domain.wallet.model.local.TokenBalanceLocal
import com.profpay.domain.wallet.repository.local.AddressLocalRepository
import com.profpay.domain.wallet.repository.local.TransactionLocalRepository
import com.profpay.wallet.presentation.ui.feature.wallet.walletAddress.model.GroupedTransactions
import com.profpay.wallet.presentation.viewmodel.dto.transfer.CommissionUiState
import com.profpay.wallet.presentation.viewmodel.dto.transfer.TransferErrorMapper
import com.profpay.wallet.presentation.viewmodel.dto.transfer.TransferUiEvent
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.math.BigInteger
import javax.inject.Inject

@HiltViewModel
class WalletAddressViewModel @Inject constructor(
    private val addressLocalRepository: AddressLocalRepository,
    private val transactionLocalRepository: TransactionLocalRepository,
    private val profileLocalRepository: ProfileLocalRepository,
    private val transferRepository: TransferRepository,
    private val transactionProcessor: TransactionProcessor,
    private val privateKeyProvider: PrivateKeyProvider,
    private val activeWalletManager: ActiveWalletManager,
    private val tron: Tron,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : ViewModel() {

    // ══════════════════════════════════════════════════════════════════════
    // UI States (заменяют callback'и)
    // ══════════════════════════════════════════════════════════════════════

    private val _isActivated = MutableStateFlow<Boolean?>(null)
    val isActivated: StateFlow<Boolean?> = _isActivated.asStateFlow()

    private val _uiEventTransfer = MutableStateFlow<TransferUiEvent>(TransferUiEvent.Idle)
    val uiEventTransfer: StateFlow<TransferUiEvent> = _uiEventTransfer.asStateFlow()

    fun consumeTransferEvent() {
        val consumed = _uiEventTransfer.value
        consumed.acknowledgementId?.let { requestId ->
            viewModelScope.launch { transactionProcessor.acknowledgeConfirmation(requestId) }
        }
        _uiEventTransfer.value = TransferUiEvent.Idle
    }

    // ══════════════════════════════════════════════════════════════════════
    // Actions
    // ══════════════════════════════════════════════════════════════════════

    /**
     * Проверить активацию адреса.
     * Результат доступен через [isActivated] StateFlow.
     */
    fun checkActivation(address: String) = viewModelScope.launch(ioDispatcher) {
        try {
            _isActivated.value = tron.addressUtilities.isAddressActivated(address)
        } catch (_: TronUnavailableException) {
            _isActivated.value = null
        }
    }

    suspend fun requestCommission(
        addressWithTokens: AddressWithTokensLocal,
        tokenName: String,
        valueAmount: String,
        addressSending: String,
    ): CommissionUiState = withContext(ioDispatcher) {
        if (valueAmount.isEmpty() || !tron.addressUtilities.isValidTronAddress(addressSending)) {
            return@withContext CommissionUiState.Idle
        }

        val privKeyBytes = privateKeyProvider.resolve(addressWithTokens.address)

        try {
            val amount = valueAmount.toBigDecimal().toSunAmount()

            val requiredEnergy = tron.transactions.estimateEnergy(
                fromAddress = addressWithTokens.address.address,
                toAddress = addressSending,
                privateKey = privKeyBytes,
                amount = amount,
            )

            val requiredBandwidth = tron.transactions.estimateBandwidth(
                fromAddress = addressWithTokens.address.address,
                toAddress = addressSending,
                privateKey = privKeyBytes,
                amount = amount,
            )

            val hasEnoughBandwidth = tron.accounts.hasEnoughBandwidth(
                addressWithTokens.address.address,
                requiredBandwidth.bandwidth,
            )

            val userId = profileLocalRepository.getUserId()
            val result = transferRepository.estimateCommission(
                EstimateCommissionParams(
                    userId = userId,
                    address = addressWithTokens.address.address,
                    energyRequired = if (tokenName == "TRX") 0 else requiredEnergy.energy,
                    bandwidthRequired = if (hasEnoughBandwidth) 0 else requiredBandwidth.bandwidth,
                ),
            )

            ensureActive()
            result.fold(
                onSuccess = { CommissionUiState.Success(it) },
                onFailure = { error ->
                    if (error is CancellationException) throw error
                    CommissionUiState.Error("Не удалось рассчитать комиссию")
                },
            )
        } catch (_: NumberFormatException) {
            CommissionUiState.Error("Некорректная сумма")
        } catch (_: TronUnavailableException) {
            CommissionUiState.Error("Сеть TRON недоступна. Повторите попытку позже.")
        } finally {
            privKeyBytes.fill(0)
        }
    }

    fun observeAddress(address: String) =
        addressLocalRepository.observeAddressWithTokensByAddress(address)

    fun observeCells(blockchain: String) =
        addressLocalRepository.observeSotsWithTokensByBlockchain(activeWalletManager.activeWalletId, blockchain)
            .map { cells -> cells.associate { it.address.address to it.address } }
            .distinctUntilChanged()

    internal fun observeHistory(address: String, tokenName: String) = combine(
        transactionLocalRepository.observeByAddressAndToken(
            activeWalletManager.activeWalletId, address, tokenName, isSender = true, isCentralAddress = false,
        ),
        transactionLocalRepository.observeByAddressAndToken(
            activeWalletManager.activeWalletId, address, tokenName, isSender = false, isCentralAddress = false,
        ),
    ) { sent, received ->
        GroupedTransactions.from(sent, received)
    }.flowOn(ioDispatcher)

    fun isValidTronAddress(address: String): Boolean =
        tron.addressUtilities.isValidTronAddress(address)

    // ══════════════════════════════════════════════════════════════════════
    // Transaction actions
    // ══════════════════════════════════════════════════════════════════════

    fun onClickedReject(
        toAddress: String,
        addressWithTokens: AddressWithTokensLocal,
        amount: BigInteger,
        commission: BigInteger,
        tokenEntity: TokenBalanceLocal?,
        commissionResult: EstimateCommissionResult,
    ) = viewModelScope.launch(ioDispatcher) {
        if (!_uiEventTransfer.compareAndSet(TransferUiEvent.Idle, TransferUiEvent.Loading)) return@launch
        when (val result = transactionProcessor.sendTransaction(
            sender = addressWithTokens.address.address,
            receiver = toAddress,
            amount = amount,
            commission = commission,
            tokenEntity = tokenEntity,
            commissionResult = commissionResult,
        )) {
            is TransferUiResult.Previous -> {
                _uiEventTransfer.emit(TransferErrorMapper.previous(result.state, result.requestId))
            }
            is TransferUiResult.Success -> {
                _uiEventTransfer.emit(TransferUiEvent.Success(result.requestId))
            }
            is TransferUiResult.Pending -> _uiEventTransfer.emit(TransferErrorMapper.toPendingEvent(result))
            is TransferUiResult.Partial -> _uiEventTransfer.emit(TransferErrorMapper.toPendingEvent(result))
            is TransferUiResult.Failure -> {
                val userMessage = TransferErrorMapper.toUserMessage(result.error)
                _uiEventTransfer.emit(
                    TransferUiEvent.Error(
                        title = "Ошибка перевода",
                        message = userMessage,
                    ),
                )
            }
        }
    }
}
