package com.profpay.wallet.presentation.viewmodel.wallet.walletSot

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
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
import com.profpay.domain.wallet.model.local.AddressWithTokensLocal
import com.profpay.domain.wallet.model.local.TokenBalanceLocal
import com.profpay.domain.wallet.repository.local.AddressLocalRepository
import com.profpay.wallet.presentation.viewmodel.dto.transfer.CommissionUiState
import com.profpay.wallet.presentation.viewmodel.dto.transfer.TransferErrorMapper
import com.profpay.wallet.presentation.viewmodel.dto.transfer.TransferUiEvent
import dagger.hilt.android.lifecycle.HiltViewModel
import io.sentry.Sentry
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.ensureActive
import java.math.BigInteger
import javax.inject.Inject

@HiltViewModel
class GeneralTransactionViewModel @Inject constructor(
    private val addressLocalRepository: AddressLocalRepository,
    private val profileLocalRepository: ProfileLocalRepository,
    private val transferRepository: TransferRepository,
    private val transactionProcessor: TransactionProcessor,
    private val privateKeyProvider: PrivateKeyProvider,
    private val tron: Tron,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : ViewModel() {

    private val _generalAddressActivatedCommission = MutableStateFlow<BigInteger?>(null)
    val generalAddressActivatedCommission: StateFlow<BigInteger?> = _generalAddressActivatedCommission

    private val _uiEventTransfer = MutableStateFlow<TransferUiEvent>(TransferUiEvent.Idle)
    val uiEventTransfer: StateFlow<TransferUiEvent> = _uiEventTransfer.asStateFlow()

    fun consumeTransferEvent() {
        val consumed = _uiEventTransfer.value
        consumed.acknowledgementId?.let { requestId ->
            viewModelScope.launch { transactionProcessor.acknowledgeConfirmation(requestId) }
        }
        _uiEventTransfer.value = TransferUiEvent.Idle
    }

    suspend fun prepareTransaction(
        addressWithTokens: AddressWithTokensLocal,
        amount: BigInteger,
    ): CommissionUiState = withContext(ioDispatcher) {
        _generalAddressActivatedCommission.value = null
        val generalAddress = addressLocalRepository.getGeneralAddressByWalletId(addressWithTokens.address.walletId)
        val privKeyBytes = privateKeyProvider.resolve(addressWithTokens.address)

        try {
            val requiredEnergy = tron.transactions.estimateEnergy(
                fromAddress = addressWithTokens.address.address,
                toAddress = generalAddress,
                privateKey = privKeyBytes,
                amount = amount,
            )

            val requiredBandwidth = tron.transactions.estimateBandwidth(
                fromAddress = addressWithTokens.address.address,
                toAddress = generalAddress,
                privateKey = privKeyBytes,
                amount = amount,
            )

            // Проверяем активацию general address
            if (!tron.addressUtilities.isAddressActivated(generalAddress)) {
                val activationFee = tron.addressUtilities.getCreateNewAccountFeeInSystemContract()
                ensureActive()
                _generalAddressActivatedCommission.value = activationFee
            }

            // One-shot запрос комиссии
            val commissionResult = estimateCommission(
                address = addressWithTokens.address.address,
                bandwidth = requiredBandwidth.bandwidth,
                energy = requiredEnergy.energy,
            )

            commissionResult.fold(
                onSuccess = { result ->
                    CommissionUiState.Success(result)
                },
                onFailure = { error ->
                    Sentry.captureException(error)
                    CommissionUiState.Error(
                        error.message ?: "Ошибка расчёта комиссии"
                    )
                },
            )
        } catch (_: TronUnavailableException) {
            CommissionUiState.Error("Сеть TRON недоступна. Повторите попытку позже.")
        } finally {
            privKeyBytes.fill(0)
        }
    }

    /**
     * One-shot запрос комиссии через TransferRepository.
     */
    private suspend fun estimateCommission(
        address: String,
        bandwidth: Long,
        energy: Long,
    ): Result<EstimateCommissionResult> {
        val userId = profileLocalRepository.getUserId()
        return transferRepository.estimateCommission(
            EstimateCommissionParams(
                userId = userId,
                address = address,
                energyRequired = energy,
                bandwidthRequired = bandwidth,
            ),
        )
    }

    fun onConfirmTransaction(
        addressWithTokens: AddressWithTokensLocal,
        commission: BigInteger,
        walletId: Long,
        tokenEntity: TokenBalanceLocal?,
        amount: BigInteger,
        commissionResult: EstimateCommissionResult,
    ) = viewModelScope.launch(ioDispatcher) {
        if (!_uiEventTransfer.compareAndSet(TransferUiEvent.Idle, TransferUiEvent.Loading)) return@launch
        val generalAddress = addressLocalRepository.getGeneralAddressByWalletId(walletId)

        when (val result = transactionProcessor.sendTransaction(
            sender = addressWithTokens.address.address,
            receiver = generalAddress,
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
