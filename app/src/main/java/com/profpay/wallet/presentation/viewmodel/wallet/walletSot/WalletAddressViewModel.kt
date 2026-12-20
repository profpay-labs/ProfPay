package com.profpay.wallet.presentation.viewmodel.wallet.walletSot

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.profpay.core.common.di.IoDispatcher
import com.profpay.core.tron.Tron
import com.profpay.core.tron.network.TronUnavailableException
import com.profpay.domain.wallet.ActiveWalletManager
import com.profpay.domain.wallet.repository.local.AddressLocalRepository
import com.profpay.domain.wallet.repository.local.TransactionLocalRepository
import com.profpay.wallet.presentation.ui.feature.wallet.walletAddress.model.GroupedTransactions
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class WalletAddressViewModel @Inject constructor(
    private val addressLocalRepository: AddressLocalRepository,
    private val transactionLocalRepository: TransactionLocalRepository,
    private val activeWalletManager: ActiveWalletManager,
    private val tron: Tron,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : ViewModel() {

    // ══════════════════════════════════════════════════════════════════════
    // UI States (заменяют callback'и)
    // ══════════════════════════════════════════════════════════════════════

    private val _isActivated = MutableStateFlow<Boolean?>(null)
    val isActivated: StateFlow<Boolean?> = _isActivated.asStateFlow()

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
}
