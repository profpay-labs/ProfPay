package com.profpay.wallet.presentation.viewmodel.wallet.walletSot

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.profpay.core.common.di.IoDispatcher
import com.profpay.core.tron.network.TronUnavailableException
import com.profpay.domain.transfer.model.EstimateCommissionResult
import com.profpay.domain.transfer.model.TransferUiResult
import com.profpay.domain.transfer.usecase.WalletTransfers
import com.profpay.domain.wallet.model.local.AddressWithTokensLocal
import com.profpay.domain.wallet.model.local.TokenBalanceLocal
import com.profpay.domain.wallet.repository.local.AddressLocalRepository
import com.profpay.wallet.presentation.viewmodel.dto.transfer.CommissionUiState
import com.profpay.wallet.presentation.viewmodel.dto.transfer.TransferErrorMapper
import com.profpay.wallet.presentation.viewmodel.dto.transfer.TransferUiEvent
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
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
    private val transfers: WalletTransfers,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : ViewModel() {

    private data class Recipient(val address: String, val payer: String)
    private var recipient: Recipient? = null

    private val _generalAddressActivatedCommission = MutableStateFlow<BigInteger?>(null)
    val generalAddressActivatedCommission: StateFlow<BigInteger?> = _generalAddressActivatedCommission

    private val _uiEventTransfer = MutableStateFlow<TransferUiEvent>(TransferUiEvent.Idle)
    val uiEventTransfer: StateFlow<TransferUiEvent> = _uiEventTransfer.asStateFlow()

    fun consumeTransferEvent() {
        val consumed = _uiEventTransfer.value
        if (consumed == TransferUiEvent.Loading || consumed == TransferUiEvent.Idle) return

        consumed.acknowledgementId?.let { requestId ->
            viewModelScope.launch { transfers.acknowledgeConfirmation(requestId) }
        }
        _uiEventTransfer.value = TransferUiEvent.Idle
    }

    suspend fun prepareTransaction(
        addressWithTokens: AddressWithTokensLocal,
        amount: BigInteger,
        tokenName: String,
    ): CommissionUiState = withContext(ioDispatcher) {
        recipient = null
        _generalAddressActivatedCommission.value = null

        try {
            val generalAddress = addressLocalRepository.getGeneralAddressByWalletId(addressWithTokens.address.walletId)
            val payer = transfers.commissionPayer(addressWithTokens.address, tokenName)
            val result = transfers.estimateCommission(addressWithTokens.address, generalAddress, tokenName, amount)
            val activation = if (tokenName == "TRX") transfers.activationFee(generalAddress) else BigInteger.ZERO
            ensureActive()

            recipient = Recipient(generalAddress, payer)
            _generalAddressActivatedCommission.value = activation.takeIf { it.signum() > 0 }
            CommissionUiState.Success(result)
        } catch (error: CancellationException) {
            throw error
        } catch (_: TronUnavailableException) {
            CommissionUiState.Error("Сеть TRON недоступна. Повторите попытку позже.")
        } catch (error: Exception) {
            CommissionUiState.Error(TransferErrorMapper.toUserMessage(error))
        }
    }

    fun onConfirmTransaction(
        addressWithTokens: AddressWithTokensLocal,
        commission: BigInteger,
        tokenEntity: TokenBalanceLocal?,
        amount: BigInteger,
        commissionResult: EstimateCommissionResult,
        sourceTransactionId: Long,
        expectedReceived: BigInteger,
    ) = viewModelScope.launch(ioDispatcher) {
        val confirmed = recipient ?: return@launch
        if (!_uiEventTransfer.compareAndSet(TransferUiEvent.Idle, TransferUiEvent.Loading)) return@launch

        when (val result = transfers.sendTransaction(
            sender = addressWithTokens.address.address,
            receiver = confirmed.address,
            amount = amount,
            commission = commission,
            tokenEntity = tokenEntity,
            commissionResult = commissionResult,
            expectedReceived = expectedReceived,
            expectedPayer = confirmed.payer,
            sourceTransactionId = sourceTransactionId,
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
