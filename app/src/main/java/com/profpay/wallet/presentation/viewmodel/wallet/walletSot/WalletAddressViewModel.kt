package com.profpay.wallet.presentation.viewmodel.wallet.walletSot

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.profpay.core.common.di.IoDispatcher
import com.profpay.core.tron.api.TronAddressApi
import com.profpay.core.tron.network.TronUnavailableException
import com.profpay.domain.wallet.ActiveWalletManager
import com.profpay.domain.wallet.model.local.AddressWithTokensLocal
import com.profpay.domain.wallet.repository.local.AddressLocalRepository
import com.profpay.domain.wallet.repository.local.TransactionLocalRepository
import com.profpay.wallet.presentation.ui.feature.wallet.walletAddress.model.GroupedTransactions
import com.profpay.wallet.presentation.ui.navigation.Route
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class WalletAddressViewModel @Inject constructor(
    private val addressLocalRepository: AddressLocalRepository,
    private val transactionLocalRepository: TransactionLocalRepository,
    activeWalletManager: ActiveWalletManager,
    savedStateHandle: SavedStateHandle,
    private val tron: TronAddressApi,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : ViewModel() {

    private val route = savedStateHandle.toRoute<Route.WalletAddress>()
    val initialTokenName = route.tokenName

    private val address = if (route.address.isBlank()) {
        flowOf(null)
    } else {
        addressLocalRepository.observeAddressWithTokensByAddress(route.address)
    }
    val state = combine(address, activeWalletManager.activeWalletIdFlow) { entry, walletId ->
        if (entry != null && entry.address.walletId == walletId) {
            WalletAddressState.Ready(entry)
        } else {
            WalletAddressState.Unavailable
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WalletAddressState.Loading)

    private val _isActivated = MutableStateFlow<Boolean?>(null)
    val isActivated: StateFlow<Boolean?> = _isActivated.asStateFlow()

    fun checkActivation() = viewModelScope.launch(ioDispatcher) {
        try {
            _isActivated.value = tron.isAddressActivated(route.address)
        } catch (_: TronUnavailableException) {
            _isActivated.value = null
        }
    }

    fun observeCells(walletId: Long, blockchain: String) =
        addressLocalRepository.observeSotsWithTokensByBlockchain(walletId, blockchain)
            .map { cells -> cells.associate { it.address.address to it.address } }
            .distinctUntilChanged()

    internal fun observeHistory(walletId: Long, tokenName: String) = combine(
        transactionLocalRepository.observeByAddressAndToken(
            walletId, route.address, tokenName, isSender = true, isCentralAddress = false,
        ),
        transactionLocalRepository.observeByAddressAndToken(
            walletId, route.address, tokenName, isSender = false, isCentralAddress = false,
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
