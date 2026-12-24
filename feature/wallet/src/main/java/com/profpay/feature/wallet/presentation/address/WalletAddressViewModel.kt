package com.profpay.feature.wallet.presentation.address

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.profpay.core.common.di.IoDispatcher
import com.profpay.domain.wallet.ActiveWalletManager
import com.profpay.domain.wallet.model.local.AddressWithTokensLocal
import com.profpay.domain.wallet.repository.WalletAddressQueries
import com.profpay.domain.wallet.repository.local.AddressLocalRepository
import com.profpay.domain.wallet.repository.local.TransactionLocalRepository
import com.profpay.feature.wallet.presentation.history.GroupedTransactions
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel(assistedFactory = WalletAddressViewModel.Factory::class)
class WalletAddressViewModel @AssistedInject constructor(
    private val addressLocalRepository: AddressLocalRepository,
    private val transactionLocalRepository: TransactionLocalRepository,
    private val activeWalletManager: ActiveWalletManager,
    @Assisted("address") private val address: String,
    @Assisted("tokenName") val initialTokenName: String,
    private val queries: WalletAddressQueries,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : ViewModel() {

    @AssistedFactory
    interface Factory {
        fun create(
            @Assisted("address") address: String,
            @Assisted("tokenName") tokenName: String,
        ): WalletAddressViewModel
    }

    private val entry = if (address.isBlank()) {
        flowOf(null)
    } else {
        addressLocalRepository.observeAddressWithTokensByAddress(address)
    }
    val state = combine(entry, activeWalletManager.activeWalletIdFlow) { row, walletId ->
        if (row != null && row.address.walletId == walletId) {
            WalletAddressState.Ready(row)
        } else {
            WalletAddressState.Unavailable
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WalletAddressState.Loading)

    private val _isActivated = MutableStateFlow<Boolean?>(null)
    val isActivated: StateFlow<Boolean?> = _isActivated.asStateFlow()

    fun checkActivation() = viewModelScope.launch {
        val selected = activeWalletManager.activeWalletSelection.value
        if (entry.first()?.address?.walletId != selected.walletId) return@launch
        if (activeWalletManager.activeWalletSelection.value !== selected) return@launch

        val activated = queries.isActivated(address)
        ensureActive()

        if (activeWalletManager.activeWalletSelection.value === selected) {
            _isActivated.value = activated
        }
    }

    fun observeCells(walletId: Long, blockchain: String) =
        addressLocalRepository.observeSotsWithTokensByBlockchain(walletId, blockchain)
            .map { cells -> cells.associate { it.address.address to it.address } }
            .distinctUntilChanged()

    fun observeHistory(walletId: Long, tokenName: String) = combine(
        transactionLocalRepository.observeByAddressAndToken(
            walletId, address, tokenName, isSender = true, isCentralAddress = false,
        ),
        transactionLocalRepository.observeByAddressAndToken(
            walletId, address, tokenName, isSender = false, isCentralAddress = false,
        ),
    ) { sent, received ->
        GroupedTransactions.from(sent, received)
    }.flowOn(ioDispatcher)
}

sealed interface WalletAddressState {
    data object Loading : WalletAddressState
    data object Unavailable : WalletAddressState
    data class Ready(val entry: AddressWithTokensLocal) : WalletAddressState
}
